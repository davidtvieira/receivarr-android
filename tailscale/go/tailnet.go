// Package tailnet puts the app itself on the viewer's tailnet: no VPN and no Tailscale app.
// It runs an HTTP proxy on 127.0.0.1 whose connections are made through Tailscale.
// Built into an Android library (../tailnet) by build.sh.
package tailnet

import (
	"context"
	"crypto/rand"
	"encoding/base64"
	"encoding/hex"
	"io"
	"log"
	"net"
	"net/http"
	"net/http/httputil"
	"net/netip"
	"os"
	"path/filepath"
	"strconv"
	"strings"
	"sync"
	"time"

	"tailscale.com/ipn"
	"tailscale.com/ipn/ipnstate"
	"tailscale.com/net/netmon"
	"tailscale.com/tsnet"
)

// Interfaces says which network interfaces the device has; Android keeps Go from asking itself.
// One per line: "name index mtu up loopback | address/bits address/bits".
type Interfaces interface {
	List() string
}

var (
	mu     sync.Mutex
	server *tsnet.Server
	proxy  *http.Server
	port   int
	secret string
)

// SetInterfaces must be called before Start.
func SetInterfaces(src Interfaces) {
	netmon.RegisterInterfaceGetter(func() ([]netmon.Interface, error) {
		return parseInterfaces(src.List()), nil
	})
}

func parseInterfaces(list string) []netmon.Interface {
	var out []netmon.Interface
	for _, line := range strings.Split(list, "\n") {
		head, tail, ok := strings.Cut(line, "|")
		f := strings.Fields(head)
		if !ok || len(f) != 5 {
			continue
		}
		index, _ := strconv.Atoi(f[1])
		mtu, _ := strconv.Atoi(f[2])
		i := netmon.Interface{Interface: &net.Interface{Name: f[0], Index: index, MTU: mtu}, AltAddrs: []net.Addr{}}
		if f[3] == "true" {
			i.Flags |= net.FlagUp | net.FlagRunning
		}
		if f[4] == "true" {
			i.Flags |= net.FlagLoopback
		}
		for _, a := range strings.Fields(tail) {
			if p, err := netip.ParsePrefix(a); err == nil {
				i.AltAddrs = append(i.AltAddrs, &net.IPNet{IP: p.Addr().AsSlice(), Mask: net.CIDRMask(p.Bits(), p.Addr().BitLen())})
			}
		}
		out = append(out, i)
	}
	return out
}

// Start joins the tailnet, keeping its keys in dir, and starts the proxy.
func Start(dir, hostname string, secrets Secrets) error {
	mu.Lock()
	defer mu.Unlock()
	if server != nil {
		return nil
	}
	// There is no home folder on Android for the libraries to write to.
	os.Setenv("HOME", dir)
	os.Setenv("TS_LOGS_DIR", dir)
	os.Setenv("TS_NO_LOGS_NO_SUPPORT", "true")
	// An earlier build kept the login in a readable file: it is sealed, so the update asks for nothing.
	if err := adopt(filepath.Join(dir, "tailscaled.state"), secrets); err != nil {
		return err
	}
	s := newServer(dir, hostname, secrets)
	if err := s.Start(); err != nil {
		s.Close()
		return err
	}
	l, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		s.Close()
		return err
	}
	// Other apps can reach 127.0.0.1 too: only who knows this gets through.
	b := make([]byte, 24)
	rand.Read(b)
	secret = hex.EncodeToString(b)
	server = s
	port = l.Addr().(*net.TCPAddr).Port
	proxy = &http.Server{Handler: handler(dialThrough(s), "Basic "+base64.StdEncoding.EncodeToString([]byte("app:"+secret)))}
	go proxy.Serve(l)
	go acceptRoutes(s)
	return nil
}

func newServer(dir, hostname string, secrets Secrets) *tsnet.Server {
	quiet()
	return &tsnet.Server{Dir: dir, Hostname: hostname, Store: state{secrets}, Logf: silent, UserLogf: silent}
}

func dialThrough(s *tsnet.Server) dialer {
	d := s.Sys().Dialer.Get()
	return tailnetOnly(
		func(ctx context.Context, network, address string) (netip.AddrPort, error) {
			to, _, err := d.UserDialPlan(ctx, network, address)
			return to, err
		},
		func(a netip.Addr) bool { return d.UseNetstackForIP(a) },
		func(ctx context.Context, to netip.AddrPort) (net.Conn, error) { return d.NetstackDialTCP(ctx, to) },
	)
}

// Subnet routers make home addresses (192.168.x.x) reachable.
func acceptRoutes(s *tsnet.Server) {
	lc, err := s.LocalClient()
	if err != nil {
		return
	}
	lc.EditPrefs(context.Background(), &ipn.MaskedPrefs{Prefs: ipn.Prefs{RouteAll: true}, RouteAllSet: true})
}

// Stop leaves the tailnet; the login is kept for next time.
func Stop() {
	mu.Lock()
	defer mu.Unlock()
	if server == nil {
		return
	}
	proxy.Close()
	server.Close()
	server, proxy, port, secret = nil, nil, 0, ""
}

// Logout forgets the login and removes this device from the tailnet.
func Logout() error {
	mu.Lock()
	s := server
	mu.Unlock()
	if s == nil {
		return nil
	}
	lc, err := s.LocalClient()
	if err != nil {
		return err
	}
	ctx, cancel := context.WithTimeout(context.Background(), 10*time.Second)
	defer cancel()
	return lc.Logout(ctx)
}

// Status is "state\nloginURL\ntailnet\nnode": node is this device's name in the tailnet, and state is Off, Starting, NeedsLogin, NeedsMachineAuth or Running.
func Status() string {
	mu.Lock()
	s := server
	mu.Unlock()
	if s == nil {
		return "Off\n\n\n"
	}
	lc, err := s.LocalClient()
	if err != nil {
		return "Starting\n\n\n"
	}
	ctx, cancel := context.WithTimeout(context.Background(), 3*time.Second)
	defer cancel()
	st, err := lc.StatusWithoutPeers(ctx)
	if err != nil {
		return "Starting\n\n\n"
	}
	if st.BackendState == "Running" {
		if p, err := lc.GetPrefs(ctx); err == nil && !p.RouteAll {
			acceptRoutes(s)
		}
	}
	name := ""
	if st.CurrentTailnet != nil {
		name = st.CurrentTailnet.Name
	}
	return st.BackendState + "\n" + st.AuthURL + "\n" + name + "\n" + nodeName(st.Self)
}

// nodeName is the name the tailnet gave this device, which can differ from the one it asked for (a number at the end).
func nodeName(self *ipnstate.PeerStatus) string {
	if self == nil {
		return ""
	}
	if name, _, _ := strings.Cut(self.DNSName, "."); name != "" {
		return name
	}
	return self.HostName
}

// Login asks for a fresh login page; it shows up in Status.
func Login() {
	mu.Lock()
	s := server
	mu.Unlock()
	if s == nil {
		return
	}
	if lc, err := s.LocalClient(); err == nil {
		ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
		defer cancel()
		lc.StartLoginInteractive(ctx)
	}
}

// Port of the proxy, 0 when off.
func Port() int {
	mu.Lock()
	defer mu.Unlock()
	return port
}

// Secret is the proxy password (user "app").
func Secret() string {
	mu.Lock()
	defer mu.Unlock()
	return secret
}

type dialer func(ctx context.Context, network, address string) (net.Conn, error)

func handler(dial dialer, auth string) http.Handler {
	forward := &httputil.ReverseProxy{
		Rewrite:       func(r *httputil.ProxyRequest) {},
		Transport:     &http.Transport{DialContext: dial, DisableCompression: true, MaxIdleConnsPerHost: 8, IdleConnTimeout: time.Minute},
		FlushInterval: -1,
		ErrorLog:      log.New(io.Discard, "", 0),
	}
	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if r.Header.Get("Proxy-Authorization") != auth {
			w.Header().Set("Proxy-Authenticate", `Basic realm="tailnet"`)
			w.WriteHeader(http.StatusProxyAuthRequired)
			return
		}
		r.Header.Del("Proxy-Authorization")
		if r.Method != http.MethodConnect {
			forward.ServeHTTP(w, r)
			return
		}
		// https: a plain pipe to the other end.
		there, err := dial(r.Context(), "tcp", r.Host)
		if err != nil {
			w.WriteHeader(http.StatusBadGateway)
			return
		}
		defer there.Close()
		here, buf, err := w.(http.Hijacker).Hijack()
		if err != nil {
			return
		}
		defer here.Close()
		io.WriteString(here, "HTTP/1.1 200 Connection established\r\n\r\n")
		done := make(chan struct{}, 2)
		go func() { io.Copy(there, buf); done <- struct{}{} }()
		go func() { io.Copy(here, there); done <- struct{}{} }()
		<-done
	})
}
