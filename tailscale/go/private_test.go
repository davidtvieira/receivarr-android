package tailnet

import (
	"bytes"
	"context"
	"errors"
	"log"
	"net"
	"net/netip"
	"strings"
	"testing"

	"tailscale.com/ipn"
)

type memory map[string]string

func (m memory) Read(k string) (string, error) { return m[k], nil }
func (m memory) Write(k, v string) error {
	if v == "" {
		delete(m, k)
	} else {
		m[k] = v
	}
	return nil
}

func TestStateGoesToTheAppsSecrets(t *testing.T) {
	m := memory{}
	s := state{m}
	if _, err := s.ReadState("_machinekey"); !errors.Is(err, ipn.ErrStateNotExist) {
		t.Fatalf("nothing saved yet: %v", err)
	}
	key := []byte{0, 1, 2, 255}
	if err := s.WriteState("_machinekey", key); err != nil {
		t.Fatal(err)
	}
	got, err := s.ReadState("_machinekey")
	if err != nil || !bytes.Equal(got, key) {
		t.Fatal(got, err)
	}
	s.WriteState("_machinekey", nil)
	if len(m) != 0 {
		t.Errorf("not removed: %v", m)
	}
}

func TestNothingOfGoReachesTheLog(t *testing.T) {
	var out bytes.Buffer
	old := log.Writer()
	log.SetOutput(&out)
	defer log.SetOutput(old)
	s := newServer(t.TempDir(), "phone", memory{})
	s.UserLogf("go to: %s", "https://login.tailscale.com/a/secret")
	s.Logf("go to: %s", "https://login.tailscale.com/a/secret")
	log.Print("https://login.tailscale.com/a/secret")
	if strings.Contains(out.String(), "secret") {
		t.Errorf("logged %q", out.String())
	}
	if s.Store == nil {
		t.Error("tsnet would write its own state file")
	}
}

func TestDialsThroughTheTailnetOrNotAtAll(t *testing.T) {
	dialled := 0
	d := tailnetOnly(
		func(_ context.Context, _, a string) (netip.AddrPort, error) { return netip.ParseAddrPort(a) },
		func(a netip.Addr) bool { return netip.MustParsePrefix("192.168.1.0/24").Contains(a) },
		func(context.Context, netip.AddrPort) (net.Conn, error) { dialled++; return nil, nil },
	)
	if _, err := d(context.Background(), "tcp", "192.168.1.2:9191"); err != nil || dialled != 1 {
		t.Fatal("a routed address", err, dialled)
	}
	if _, err := d(context.Background(), "tcp", "10.0.0.2:9191"); !errors.Is(err, errNotOnTailnet) || dialled != 1 {
		t.Fatal("an address without a route", err, dialled)
	}
}
