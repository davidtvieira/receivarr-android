package tailnet

import (
	"context"
	"encoding/base64"
	"encoding/json"
	"errors"
	"io"
	"io/fs"
	"log"
	"net"
	"net/netip"
	"os"

	"tailscale.com/ipn"
)

// Secrets is where the app keeps Tailscale's keys and state, encrypted.
// Read gives "" for what isn't there; Write with "" removes it.
type Secrets interface {
	Read(key string) (string, error)
	Write(key string, value string) error
}

// state is Tailscale's state store on top of the app's Secrets: nothing of it is written by Go.
type state struct{ secrets Secrets }

func (s state) ReadState(id ipn.StateKey) ([]byte, error) {
	v, err := s.secrets.Read(string(id))
	if err != nil {
		return nil, err
	}
	if v == "" {
		return nil, ipn.ErrStateNotExist
	}
	return base64.StdEncoding.DecodeString(v)
}

func (s state) WriteState(id ipn.StateKey, b []byte) error {
	if b == nil {
		return s.secrets.Write(string(id), "")
	}
	return s.secrets.Write(string(id), base64.StdEncoding.EncodeToString(b))
}

// adopt moves the state file of an earlier build into the store and removes it. A file that
// can't be read as one is only removed; if saving fails it stays, for the next try.
func adopt(path string, secrets Secrets) error {
	b, err := os.ReadFile(path)
	if errors.Is(err, fs.ErrNotExist) {
		return nil
	}
	if err != nil {
		return err
	}
	var old map[ipn.StateKey][]byte
	if json.Unmarshal(b, &old) == nil {
		s := state{secrets}
		for id, v := range old {
			// What the store already has is newer.
			if _, err := s.ReadState(id); !errors.Is(err, ipn.ErrStateNotExist) {
				continue
			}
			if err := s.WriteState(id, v); err != nil {
				return err
			}
		}
	}
	return os.Remove(path)
}

// quiet keeps Go's messages out of the Android log: among them is the login link,
// which is enough to add this device to someone else's account.
func quiet() { log.SetOutput(io.Discard) }

func silent(string, ...any) {}

var errNotOnTailnet = errors.New("not reachable over the tailnet")

// tailnetOnly dials through Tailscale or not at all. Tailscale's own Dial connects directly
// to what it has no route for, which away from home could be a stranger's machine.
func tailnetOnly(
	resolve func(ctx context.Context, network, address string) (netip.AddrPort, error),
	routed func(netip.Addr) bool,
	dial func(context.Context, netip.AddrPort) (net.Conn, error),
) dialer {
	return func(ctx context.Context, network, address string) (net.Conn, error) {
		to, err := resolve(ctx, network, address)
		if err != nil {
			return nil, err
		}
		if !routed(to.Addr()) {
			return nil, errNotOnTailnet
		}
		return dial(ctx, to)
	}
}
