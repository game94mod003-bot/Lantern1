# Architecture

- `MainActivity`: Persian RTL screen (Vazirmatn), connect control, and a single menu for device monitoring, reset, the Abulix channel, and about.
- `LixVpnService`: VpnService on the Lantern engine. Startup matches upstream: `startAndroidIPCServer`, `setupRadiance`, underlying network, then `Mobile.startVPN()`. The engine's own result decides success. There is no extra HTTPS probe.
- `TrafficFormatter`: pure formatting helper for byte counters and rates.
- `TrafficMonitor`: device-wide TrafficStats deltas, kept separate from tunnel counters.
- `SharedPreferences`: launch counter, one-time channel intro, and cumulative monitor counters.
