package tailnet

import (
	"context"
	"net/http/httptest"
	"os"
	"path/filepath"
	"testing"
	"time"

	"tailscale.com/ipn"
	"tailscale.com/ipn/store"
	"tailscale.com/tsnet"
	"tailscale.com/tstest/integration"
	"tailscale.com/tstest/integration/testcontrol"
)

// An update restarts the app over the same storage: it has to be on the tailnet again
// without anyone signing in, also coming from a build that kept a plain state file.
func TestTheLoginSurvivesAnUpdate(t *testing.T) {
	control := &testcontrol.Server{RequireAuth: true, DERPMap: integration.RunDERPAndSTUN(t, silent, "127.0.0.1")}
	control.HTTPTestServer = httptest.NewUnstartedServer(control)
	control.HTTPTestServer.Start()
	defer control.HTTPTestServer.Close()
	url := control.HTTPTestServer.URL

	// run starts the node, signs in if signIn, and gives its key once it is Running.
	run := func(t *testing.T, s *tsnet.Server, signIn bool) string {
		s.ControlURL = url
		if err := s.Start(); err != nil {
			t.Fatal(err)
		}
		defer s.Close()
		lc, err := s.LocalClient()
		if err != nil {
			t.Fatal(err)
		}
		done, last := false, ""
		for end := time.Now().Add(20 * time.Second); time.Now().Before(end); time.Sleep(100 * time.Millisecond) {
			st, err := lc.StatusWithoutPeers(context.Background())
			if err != nil {
				continue
			}
			if now := st.BackendState + " " + st.AuthURL; now != last {
				last = now
				t.Log(now)
			}
			if st.BackendState == ipn.Running.String() {
				return st.Self.PublicKey.String()
			}
			if st.AuthURL != "" && !done {
				if !signIn {
					t.Fatal("asked to sign in again")
				}
				done = control.CompleteAuth(st.AuthURL)
			}
		}
		t.Fatal("never connected")
		return ""
	}

	t.Run("same build", func(t *testing.T) {
		m, dir := memory{}, t.TempDir()
		first := run(t, newServer(dir, "phone", m), true)
		if again := run(t, newServer(dir, "phone", m), false); again != first {
			t.Error("came back as another device")
		}
	})

	t.Run("from a plain state file", func(t *testing.T) {
		m, dir := memory{}, t.TempDir()
		file := filepath.Join(dir, "tailscaled.state")
		plain, err := store.NewFileStore(t.Logf, file)
		if err != nil {
			t.Fatal(err)
		}
		first := run(t, &tsnet.Server{Dir: dir, Hostname: "phone", Store: plain, Logf: silent, UserLogf: silent}, true)
		if err := adopt(file, m); err != nil {
			t.Fatal(err)
		}
		if _, err := os.Stat(file); !os.IsNotExist(err) {
			t.Error("the readable file is still there")
		}
		if again := run(t, newServer(dir, "phone", m), false); again != first {
			t.Error("came back as another device")
		}
	})
}
