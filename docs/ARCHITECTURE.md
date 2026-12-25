# Architecture

- `MainActivity`: Persian RTL dashboard, launch prompts, user explanations and connectivity listener.
- `TrafficFormatter`: pure formatting helper for byte counters and rates.
- `ConnectivityManager`: reports the active network and Android's validated-network capability.
- `TrafficStats`: supplies device-wide traffic counters; the app calculates deltas while monitoring is enabled.
- `SharedPreferences`: stores the optional launch counter, one-time channel intro flag and cumulative monitor counters.

No VPN service, proxy, packet interception, tunneling, or route changes are implemented.
