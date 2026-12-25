# Privacy notes

LixNet does not collect browsing history, DNS queries, destination IPs, URLs, packet contents, or account details.

The app reads Android device-wide RX/TX byte counters using `TrafficStats`, and network capabilities/type using `ConnectivityManager`. The RX/TX values are stored in local SharedPreferences. The optional Telegram button opens the public `Abulixpanel` channel only when the user taps it. No Telegram bot or membership check is present.

Network change notifications are generated locally while the activity is active. The app does not run an always-on background monitoring service.
