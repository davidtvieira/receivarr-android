package tailnet

import "tailscale.com/net/netmon"

// NetworkChanged tells Tailscale the device moved to another network.
func NetworkChanged(defaultInterface string) {
	netmon.UpdateLastKnownDefaultRouteInterface(defaultInterface)
	mu.Lock()
	s := server
	mu.Unlock()
	if s != nil {
		if m, ok := s.Sys().NetMon.GetOK(); ok {
			m.InjectEvent()
		}
	}
}
