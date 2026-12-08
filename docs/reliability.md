# Time, certificates, security and interrupted power

## Public time and local clock

App startup (not launcher startup) attempts public time synchronization by default. It first restores a last-successful saved time lower bound if needed, then tries literal
Cloudflare NTP addresses, NIST and Cloudflare hostnames, each with an approximately
3.5-second timeout, then normal-trust
HTTPS Date from `https://www.time.gov/` as a roughly four-second fallback. This is ordinary NTP,
not authenticated NTS. The frame needs permitted outbound UDP 123 for NTP; no inbound port
forward is needed. Firewall and public-network filtering can prevent either method.

The app uses its existing root/Android AlarmManager path to set system/RTC time. An offline
failure does not stop cached playback. Failed startup attempts retry no more frequently than
30 seconds until success, and on reconnect; manual sync is limited to one attempt per 30 seconds. Date-setting
range is 2020–2037 for this 32-bit device. Timezone is separately configurable locally and from
the manager. The sleep schedule and On This Day use that zone.

A stale 2025 clock made a valid 2026 TLS certificate appear not yet valid in the pilot. Correct
time in Date & time, then run Connection's certificate check for hostname and validity dates. HTTPS
always uses normal certificate validation; HTTP has no certificate to inspect. No insecure TLS
bypass, custom trust-all manager or certificate-warning workaround is part of this app.

Warm-reboot retention was observed with startup sync disabled, but battery-backed RTC retention
after a long power outage is not proven. Keep startup sync enabled unless intentionally testing.

## Shutdown and power-loss limits

Restart/Power off are confirmed root-assisted Android system operations, allowing Android to
shut down normally. Prefer them or the physical long-press power menu before disconnecting the
power/USB cable. Entirely off cannot be reversed remotely. An OS restart is different from an
application process restart and a firmware boot image update.

Atomic configuration/manifest/outbox promotion, verified staged downloads, collection generations
and partial-file cleanup reduce damage from interruptions. They are not a guarantee against
flash/filesystem corruption: preferences can be asynchronous, directory flush behavior is limited,
and no hard power-cut endurance test was completed. On restart the app reloads durable settings,
uses surviving valid cache, cleans partial work and resumes synchronization when possible.
Do not claim an emergency firmware restore based only on recovery access; see the setup guide.

## Credentials and root boundaries

The app holds only its controller URL, proxy headers and distinct device credential in private
app storage, with Android backup disabled. Immich API keys/admin access keys remain server-side.
Requests are same-origin; redirects are rejected so credentials cannot follow a redirected host.
Cloudflare edge-header auth is additional to device-token auth. Rooted/permissive stock Android
means another privileged actor can read local data; this is not a secure enclave appliance.
No arbitrary shell command endpoint, public ADB or silent remote installation is offered.

The foreground VPN guardian protects the selected pinned Rethink/Frameo-blocked arrangement.
Hardware-specific checks fail closed; unsupported firmware is not automatically rooted or patched.
Always keep original Frameo, the Home rollback command, private controller backup and private
APK signers available. Do not replace the red firmware boot splash as a cosmetic app update.

## Backlight sleep

App0.10.0 uses the stock frame's guarded backlight control while Android stays awake. A pipe-owned root helper has an eight-second lease and restoration checks; no system suspend is used. See [sleep, touch wake and limits](backlight-sleep.md).

Version0.10.1 uses PWM capability checks instead of firmware-build matching and fixes the registered-frame startup placeholder during sleep. See backlight-sleep.md.
