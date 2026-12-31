package tailnet

import (
	"bufio"
	"context"
	"io"
	"net"
	"net/http"
	"net/http/httptest"
	"net/url"
	"testing"

	"tailscale.com/ipn/ipnstate"
)

const password = "Basic YXBwOng=" // app:x

// through starts the proxy, dialling directly instead of over a tailnet.
func through(t *testing.T) *httptest.Server {
	d := &net.Dialer{}
	p := httptest.NewServer(handler(d.DialContext, password))
	t.Cleanup(p.Close)
	return p
}

func TestProxyNeedsThePassword(t *testing.T) {
	asked := false
	home := httptest.NewServer(http.HandlerFunc(func(http.ResponseWriter, *http.Request) { asked = true }))
	defer home.Close()
	proxy, _ := url.Parse(through(t).URL)
	for _, user := range []*url.Userinfo{nil, url.UserPassword("app", "wrong")} {
		proxy.User = user
		c := &http.Client{Transport: &http.Transport{Proxy: http.ProxyURL(proxy)}}
		res, err := c.Get(home.URL)
		if err != nil {
			t.Fatal(err)
		}
		res.Body.Close()
		if res.StatusCode != http.StatusProxyAuthRequired {
			t.Errorf("with %v: status %d", user, res.StatusCode)
		}
	}
	if asked {
		t.Error("a request without the password got through")
	}
}

func TestProxyForwardsAndKeepsThePasswordToItself(t *testing.T) {
	var got http.Header
	home := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		got = r.Header.Clone()
		io.WriteString(w, r.URL.RequestURI())
	}))
	defer home.Close()
	proxy, _ := url.Parse(through(t).URL)
	proxy.User = url.UserPassword("app", "x")
	c := &http.Client{Transport: &http.Transport{Proxy: http.ProxyURL(proxy)}}
	req, _ := http.NewRequest("GET", home.URL+"/live/1.ts?a=b", nil)
	req.Header.Set("Authorization", "Bearer token")
	res, err := c.Do(req)
	if err != nil {
		t.Fatal(err)
	}
	defer res.Body.Close()
	body, _ := io.ReadAll(res.Body)
	if string(body) != "/live/1.ts?a=b" {
		t.Errorf("asked for %q", body)
	}
	if got.Get("Authorization") != "Bearer token" || got.Get("Proxy-Authorization") != "" {
		t.Errorf("headers that arrived: %v", got)
	}
}

func TestProxyPipesAConnection(t *testing.T) {
	l, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		t.Fatal(err)
	}
	defer l.Close()
	go func() {
		c, err := l.Accept()
		if err != nil {
			return
		}
		defer c.Close()
		io.Copy(c, c)
	}()
	c, err := net.Dial("tcp", through(t).Listener.Addr().String())
	if err != nil {
		t.Fatal(err)
	}
	defer c.Close()
	io.WriteString(c, "CONNECT "+l.Addr().String()+" HTTP/1.1\r\nHost: "+l.Addr().String()+"\r\nProxy-Authorization: "+password+"\r\n\r\n")
	r := bufio.NewReader(c)
	res, err := http.ReadResponse(r, &http.Request{Method: "CONNECT"})
	if err != nil || res.StatusCode != 200 {
		t.Fatal(res, err)
	}
	io.WriteString(c, "hello\n")
	if line, _ := r.ReadString('\n'); line != "hello\n" {
		t.Errorf("came back %q", line)
	}
}

func TestProxySaysWhenTheOtherEndIsUnreachable(t *testing.T) {
	no := func(context.Context, string, string) (net.Conn, error) { return nil, net.ErrClosed }
	p := httptest.NewServer(handler(no, password))
	defer p.Close()
	proxy, _ := url.Parse(p.URL)
	proxy.User = url.UserPassword("app", "x")
	c := &http.Client{Transport: &http.Transport{Proxy: http.ProxyURL(proxy)}}
	res, err := c.Get("http://192.168.1.2/")
	if err != nil {
		t.Fatal(err)
	}
	res.Body.Close()
	if res.StatusCode != http.StatusBadGateway {
		t.Errorf("status %d", res.StatusCode)
	}
}

func TestInterfacesAsAndroidListsThem(t *testing.T) {
	got := parseInterfaces("lo 1 65536 true true | 127.0.0.1/8 ::1/128\nwlan0 30 1500 true false | 192.168.1.145/24 nonsense\nbroken line\nrmnet0 4 1400 false false | ")
	if len(got) != 3 {
		t.Fatalf("%d interfaces", len(got))
	}
	wlan := got[1]
	if wlan.Name != "wlan0" || wlan.Index != 30 || wlan.MTU != 1500 || wlan.Flags&net.FlagUp == 0 || wlan.Flags&net.FlagLoopback != 0 {
		t.Errorf("%+v %v", wlan.Interface, wlan.Flags)
	}
	if len(wlan.AltAddrs) != 1 || wlan.AltAddrs[0].String() != "192.168.1.145/24" {
		t.Errorf("addresses %v", wlan.AltAddrs)
	}
	if got[0].Flags&net.FlagLoopback == 0 || got[2].Flags&net.FlagUp != 0 {
		t.Errorf("flags %v %v", got[0].Flags, got[2].Flags)
	}
}

func TestNodeName(t *testing.T) {
	for _, c := range []struct {
		self *ipnstate.PeerStatus
		want string
	}{
		{nil, ""},
		{&ipnstate.PeerStatus{HostName: "receivarr-tv", DNSName: "receivarr-tv-1.example.ts.net."}, "receivarr-tv-1"},
		{&ipnstate.PeerStatus{HostName: "receivarr-tv"}, "receivarr-tv"},
	} {
		if got := nodeName(c.self); got != c.want {
			t.Errorf("nodeName(%v) = %q, want %q", c.self, got, c.want)
		}
	}
}
