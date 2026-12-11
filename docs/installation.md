# Installation, enrollment and first launch

1. Complete the setup repository's hardware check, private backups and offline update protection.
   Keep Frameo installed and enabled. The frame must already have working factory root for the
   privileged maintenance/firewall controls; the APK does not root a device.
2. Download Family-Frame-0.11.1.apk and compare SHA256SUMS, package and signer. Install through
   authorized USB with `adb -s <FRAME_SERIAL> install -r Family-Frame-0.11.1.apk`.
3. Open `com.klownicle.familyframe/.MainActivity` or choose it in the launcher. Configure a controller
   URL such as `https://frames.example.com` and its custom proxy header name/value. The original
   pilot hostname is a non-secret prefilled value; replace it with your own. Changing the host
   retains the header field. Cancel discards edits. Never paste an Immich source key into this app.
4. Create a frame in the manager, select its source and assignments, and generate its one-use
   12-character setup code (15-minute validity). Enter it in the app. Enrollment stores a distinct
   frame token in private app storage. A different controller requires a new setup code.
5. If no Wi-Fi is connected, startup offers connection with a 15-second timeout. No interaction
   continues offline; engaging opens our Wi-Fi page and stops that timeout. Grant scan/location
   permission and enable location services if this Android build requires them. Connect using
   the app's navigation, which always offers a way back to playback/settings.
6. Confirm Date & time is correct before HTTPS. Startup public-time sync is on by default; if
   blocked/offline, set time manually. Do not disable certificate validation.
7. About & controls → Maintenance controls exposes USB debugging and permission to install
   app updates. Each change is explicit/confirmed. Turn on install-from-this-source when preparing
   for the first remote update. Android still requires the user's final install approval.
8. Check Sync & activity while the first selected photos cache. No photos are available offline
   before a successful download. Test cached playback before giving the frame to its recipient.
9. Make our chooser Home using the launcher repository's guarded installation script. Reboot
   gracefully and confirm it defaults to Family Frame while retaining Frameo fallback.

HTTPS is the normal transport. Connection Setup has an **Allow Insecure HTTP Connections**
option for a deliberately trusted LAN endpoint; it does not relax HTTPS certificate checking.
The custom header is still required on device endpoints even if the LAN admin page needs none.
Connection credentials persist across process exits/reboots. Clearing app data/uninstalling can
remove enrollment and cache; a normal update with the same signer preserves them.
