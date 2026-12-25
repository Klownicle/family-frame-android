# Family Frame for Android

> **Personal AI-created project — no warranty or support.** Project-specific code and
> documentation were created entirely with AI for the owner's personal use. Free to use
> under the [MIT License](LICENSE). Software and instructions are provided **as is**;
> correctness, completeness, functionality, compatibility and security are not guaranteed.
> There is no obligation to provide assistance, maintenance, fixes or updates. Use at your
> own risk; warranty and liability limitations apply to the extent permitted by law.
> Read [the full usage and support disclaimer](DISCLAIMER.md). Third-party rights remain unchanged.

A native, photo-only Immich-connected family frame with offline caching, touch controls,
on-device settings and user-approved software updates. **0.15.0 / version code 47**;
package `com.klownicle.familyframe`; tested on the rooted stock Android 8.1/API27 frame.

The app talks to the [Family Frames manager](https://github.com/klownicle/family-frames-manager).
Immich source API keys remain on that server. Each physical frame has its own saved credential,
independent assignments and source scope. No repeated login is needed during normal use.

* [Install and first launch](docs/installation.md)
* [Slideshow and every settings area](docs/settings.md)
* [Caching, synchronization, hidden photos and date selection](docs/cache-and-sync.md)
* [Clock, offline operation, security and shutdown](docs/reliability.md)
* [Build, tests, signing and updates](docs/development.md)
* [Test evidence and limits](docs/validation.md)
* [Hardware, recovery, VPN and Cloudflare setup](https://github.com/klownicle/family-frame-setup)

No videos, arbitrary remote commands, network ADB or unattended APK installs are provided.
Factory root is used only by explicit hardware/maintenance controls and the VPN guardian.

* [Multiple libraries, Camera uploads, remote support and current management behavior](docs/multiple-libraries-and-management.md)

* [Weather, location search and clock](docs/weather-and-clock.md)
* [GitHub APK mirroring, approval and persistent notices](docs/github-releases.md)


## Screenshots

Actual Android 0.6.1 on the pilot frame. A temporary public scenic image and generic
**User's Library** label were used; the existing private configuration and 500-photo cache
were restored afterward. The controls-hidden and touched views use the same image.

![Slideshow with touch controls hidden](docs/images/app-slideshow.png)

![Slideshow after tapping to show controls](docs/images/app-slideshow-controls.png)

![Display and sound settings on the physical frame](docs/images/app-display-sound.png)

Scenic photograph: [David McLenachan on Unsplash](https://unsplash.com/photos/K8IlloSJ4fI),
used under the [Unsplash License](https://unsplash.com/license). The photograph is third-party
material and is not covered by this project's MIT License. No endorsement is implied.

* [Online-first playback, cache reuse and offline fallback](docs/online-playback.md)

* [Today: current-day chronological photos and new uploads](docs/today-playback.md)

* [Alternate Libraries: Daily, Weekly and Monthly rotation](docs/alternate-libraries.md)

* [Backlight-off sleep and configurable touch wake](docs/backlight-sleep.md)

* [Scheduled dimming, brightness restoration, photo alignment and library controls](docs/display-controls.md)



## Presentation-only library overrides0.14.0

Android **0.14.0 / build44** and manager **0.14.0** remove per-library Photo Order. Image Alignment and Photo Fit remain in two compact columns with Default inheritance. The main Photo Order controls every eligible library, online and offline. Old order fields are ignored/retired without changing sharing or the primary cache. See [behavior and migration](docs/secondary-cache-and-libraries.md).


## Failed-photo recovery0.14.1

Android **0.14.1/build45** skips an isolated unusable preview and requests a replacement while keeping verified cached files. Online playback advances past bad previews. No manager deployment is needed; manager **0.14.0** is compatible. See [behavior, safeguards and validation](docs/failed-photo-handling.md).


## Known Wi-Fi networks0.14.2

Android **0.14.2 / build46** adds Wi-Fi → Known Networks and confirmed per-network Forget actions, including saved networks outside scan range. Frame enrollment, cached photos and VPN protection are preserved. See [behavior and validation](docs/known-wifi-networks.md).

## Latest Only (Static)

Use manager 0.15.0 with Family Frame 0.15.0 (build 47) or later. Share a whole album in **Photos & albums**, then open **Frame settings**, set **Photo order** to **Latest Only (Static)**, choose the album and save. The frame can change Photo order. Only the administrator can change the album.

Leave **All enabled libraries** selected to follow every shared album and individually assigned photo across libraries enabled on the frame. A selected album never falls back to a different library. An empty, unshared or switched-off album waits until there is an eligible photo. The usual timer, manual slide changes and alternating libraries are suspended in this mode.

The frame checks its manager during normal sync, typically every 10 seconds. Album data may be cached for 25 seconds. The manager notices new album members between checks, even when a scan was taken years ago. On first use and for additions discovered together, Immich upload time breaks the tie, followed by photo ID. Exact past album-add order cannot be reconstructed. The manager persists current membership and ranks in its data volume across restarts.

The frame switches once the new photo is available. It can keep the previous eligible photo visible while downloading if cache space allows. Offline it holds the saved selection until it can sync again.
