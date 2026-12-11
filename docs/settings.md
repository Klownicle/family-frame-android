# Playback and settings reference

Tap the photo to show the overlay. Album/date text appears in readable bubbles on the left;
direct photos without an album display **Camera**. Playback controls are on the right and
highlight when pressed. Next/Previous, Pause/Resume and Settings are touch targets. Swipe
horizontally for next/previous. Previous follows history and forward retraces it. Controls hide
again during playback so the photo is unobstructed. The settings use a fixed side navigation;
only content lists such as Wi-Fi, logs and cached photos scroll/page within their areas.

## Display, sound and playback

| Setting | Behavior / range |
|---|---|
| Brightness | 0Ã¢â‚¬â€œ100; app/window control subject to device minimum |
| Volume | 0Ã¢â‚¬â€œ100 of the device media-volume range |
| Photo duration | 5Ã¢â‚¬â€œ3,600 seconds; default 15 |
| Image mode | Fill default; Fit shows the whole photo |
| Fade transition | Photo crossfade option |
| Album/date overlays | Shown on interaction; corresponding visibility preferences |
| Photo countdown | Optional thin reverse progress line along the bottom, on by default |
| Order | Shuffle; Chronological; Photos On This Day (Mixed) |

Fill scales without stretching and normally aligns to the bottom. When valid anonymous face
geometry is available from Immich it protects the group when choosing a crop. If faces cannot
all fit safely, a whole-photo Fit fallback can leave borders even when Fill is selected. Missing
or unusable face hints use bottom-aligned Fill; unusual edited assets may lack compatible hints.
The server needs optional `face.read`; no recognized person names/identities are sent to the app.

Pinch out to zoom the current photo; pinch in to the minimum whole-photo view. One-finger drag
pans while zoomed, so use explicit Next/Previous buttons when needed. Zoom resets on photo
change and uses the cached image resolution. Pause freezes the countdown; resume begins a new
interval. Random playback avoids the immediately preceding photo, but is not a shuffle-bag
guarantee that every cached item must appear before any repeat.

## Sleep and clock

Sleep defaults to 22:00-07:00 in the frame time zone; equal times disable it. App0.10.0 switches the verified hardware backlight off while Android stays awake and slideshow playback pauses. Tap to wake for one minute by default; Display & sound offers 1, 2, 5, 10, 15 or 30 minutes. Scheduled wake restores the light. See [backlight behavior and safeguards](backlight-sleep.md). A completely powered-off device needs physical power-on. Date & time offers startup time sync (default On), Sync now, confirmed manual date/time,
and timezone. Connection has certificate/hostname/validity checks. See reliability.md for sources/limits.

## Wi-Fi and connection

Wi-Fi → **Known Networks** lists all saved networks, even out of range. Use a row’s **Forget** action and confirm to remove its saved connection/password. The connected network disconnects if forgotten; another saved network may be selected by Android. **Nearby Networks** returns to scanning. See [details and limitations](known-wifi-networks.md).

Our Wi-Fi section lists networks, connects/reconnects saved networks, shows network details and
offers Disconnect. Scanning can require Android location permission/services. Connection Setup
edits HTTPS server URL and configurable custom headers, retains the header when host changes,
and explicitly opts into insecure HTTP. The address can be changed without re-enrolling; leave Setup Code blank to keep the saved login. A genuinely different controller identity needs a new setup code. Header and login
are saved privately; a Cloudflare header alone is not the frame's identity credential.

## Storage, Cached Library and Hidden Images

Storage graphs show photo/staging/other/free space on the data filesystem, not the advertised
32 GB raw flash. The default cache budget is 512 MiB with a 1 GiB free-space floor. Local cache
budget is configurable between 64 MiB and 16 GiB, subject to actual capacity. Clear cache asks
for confirmation, retains enrollment/assignments and downloads a fresh cache generation.

Cached Library shows 12 small, non-enlargeable previews per page in a three-column scrolling
grid, with Previous/Next/Refresh. The red X confirms removing that cache selection and queues
another eligible photo if available. This does not delete the Immich asset or permanently hide it.

The slideshow's red X instead confirms **Do Not Show Again** for that frame/source. Hidden
Images is **on the physical app only**, with previews and Unhide. Offline hides queue for replay;
no Immich deletion or library mutation occurs. Other frames are unaffected. See cache-and-sync.md.

## Sync, updates and maintenance

Sync & activity shows phase, photos N of target, downloaded bytes, average current-pass request
speed, last successful sync and errors/retries. The on-device temporary log is bounded to 100
entries **and** 32 KiB, paged six rows at a time; clearing it does not clear photos. It resets
with the process rather than growing on disk indefinitely.

App updates has automatic startup checking (On by default), manual check/download/install and
version information. An available startup offer remains visible until Update or Do Not Update is chosen; it does not auto-install.
An update always needs the user's approval; see development.md for integrity checks.

About & controls shows manufacturer/model, Android/firmware, display, memory and app details;
root/maintenance controls expose USB debugging, app-install permission, startup chooser,
and confirmed graceful Restart/Power off. USB debugging Off interrupts
the PC's connection; the same touchscreen control can turn it back On. No network ADB is enabled.

## Shared settings and remote support

Brightness, volume, interval, Fit/Fill, sleep and cache-budget edits sync in both directions.
They apply locally immediately and queue durably offline. If the manager changed that same field
while the device was offline, the newer manager value wins; unrelated edits both apply.
Connected settings polling continues about every10seconds even while automatic photo processing
is paused in Settings. Server-backed order, timezone and On This Day preferences remain shared.
Fades, countdown, Wi-Fi, USB, startup checks and unattended-session consent are local preferences.

Slideshow configuration lets the owner disable any attached source locally without detaching its assignments.
Remote support requires on-frame approval by default, shows a Stop control and expires after three
minutes. Allow Unattended Remote Session is configurable only on the physical device. It cannot
be enabled by an administrator. See the multiple-library guide for protected screens and limits.

Horizontal drags follow the finger. A short drag springs back; a committed drag slides to the
next/previous photo. Pinch/pan remains available; fades govern automatic changes separately.
On This Day (Settings) is nested under Slideshow configuration, rather than a separate sidebar section.

## Current settings organization

Display & sound retains brightness/volume. Slideshow configuration contains playback settings and library switches. Geographic contains map/search, coordinates, units and weather placement/details/text size. Date & time contains the clock overlay. Connection contains Check server certificate. See weather-and-clock.md and github-releases.md.



## Hardware information

About & controls → Device information shows chipset and board, also reported to the manager. On the pilot these derive from `ro.board.platform`, Android hardware properties and `/proc/device-tree/model`: Rockchip RK3326 and RK30 / rk3326 S101 LCD101. Unsupported devices use available board/hardware properties rather than guessing a model.

## Today photo order

Slideshow configuration includes Today. It cycles through the current date's assigned captures in time order, includes Camera uploads only when shared, and waits when the day has no photos. The frame time zone and full year/month/day apply. See [Today behavior and offline handling](today-playback.md).

## Alternate Libraries

Slideshow configuration includes Alternate Libraries: Off (mix), Daily, Weekly and Monthly. Play one enabled shared account library per frame-local calendar period while preserving the main offline sample. All Photo orders apply within that library. See [calendar rotation, offline handling and rollout](alternate-libraries.md).

## Scheduled dimming and slideshow controls

Display & sound offers simulated dimming, Off by default, with 1–6 hour lead time, manual-override return/cancellation and restoration of normal brightness for wake. Slideshow configuration offers Top/Bottom alignment and a Libraries submenu; at least one library must remain enabled. Vertical drags inspect cropped photos. See [all defaults, startup/wake behavior and limits](display-controls.md).

## Touch-wake idle timer0.11.1

During scheduled sleep, each subsequent touch or ongoing swipe restarts the Touch-wake duration from the latest interaction. The original wake gesture remains consumed. Playback and background network work do not extend it. After the configured time without touch activity, supported backlight sleep resumes. See [sleep and touch wake](backlight-sleep.md).




## Compact library controls and offline playback0.14.0

Slideshow configuration → Libraries uses one compact row per library: switch, Image Alignment and Photo Fit. Default inherits the main setting. Offline playback applies saved/local dates, order, rotation, library choices, Fit/alignment, duration, transitions and sleep across both cache tiers. Cached Library shows only the primary offline selection; secondary and temporary playback/day-buffer files are excluded. See [complete behavior](secondary-cache-and-libraries.md).
