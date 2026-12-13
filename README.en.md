# Hisn (حصن)

[العربية](README.md)

Open-source Android self-commitment blocker for adult websites. You enable
protection and lock it on yourself for 7 or 30 days; during the lock there
is no disable button. After the lock expires, disabling requires a request
plus a 24-hour wait. Your strong moment protects your weak moment — no
accountability partner required.

## Download and get started
1. Download the latest recommended release,
   [v0.1.4](https://github.com/abdulrhman-developer2/Hisn/releases/tag/v0.1.4),
   and install the APK. Older releases are kept for the record and some
   have documented bugs in their notes — do not use them.
2. Before your first test: turn off Chrome Secure DNS (Settings >
   Privacy and security > Use secure DNS > Off) and make sure Android
   Private DNS is Off or Automatic. Otherwise the browser can bypass
   the filtering and blocking will look broken.
3. Start with the **1-hour test lock**, not 7 or 30 days. Enable
   protection, approve the VPN permission, run the in-app self-test,
   then try a blocked site and a normal one.
4. If the test passes, choose the 7- or 30-day lock. Remember: there
   is no disable button during the lock, and afterwards disabling
   requires a request plus a 24-hour wait.

## How it works
- Local on-device VPN capturing DNS traffic only.
- Blocked domains (76,868) get NXDOMAIN; allowed queries forward to 1.1.1.1.
- No accounts, ads, or analytics. Blocked-attempt counter is local only.
- INTERNET permission exists solely to forward allowed DNS queries from the
  VPN service; Hisn has no servers.
- Optional, transparent Device Admin makes uninstall harder during lock.
- No disguising as a system app, no hiding from Settings. Optional quiet
  mode hides only the launcher icon while protection is on; the app stays
  visible in Settings > Apps, and the persistent notification is the way
  back in.

## Honest limits
- Browser DoH / Private DNS can bypass DNS filtering; known DoH provider
  hostnames are blocklisted to reduce this.
- Another VPN stops Hisn (Android allows one VPN).
- Safe mode, factory reset, or uninstall after removing Device Admin ends
  protection. Hisn is friction against a weak moment, not a prison.
  Clearing app data or force-stopping also ends it; enabling Android's
  Always-on VPN + "Block connections without VPN" (an in-app card guides
  you) closes that door as far as Android allows.
- Moving the device clock forward or back does not shorten the lock: it
  runs on real elapsed time, and even set-date-then-reboot fails when
  automatic time is off (each boot credits at most 24h).
- The list may miss new sites or occasionally over-block.

## Build
`bash tools/manual-build.sh` (JDK 17 + Android SDK build-tools 35).

## Attribution
Blocklist from [StevenBlack/hosts](https://github.com/StevenBlack/hosts)
(porn extension), MIT license, plus known DoH provider hostnames.
Hisn itself is MIT — see LICENSE and NOTICE.
