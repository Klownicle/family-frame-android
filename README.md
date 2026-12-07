# Family Frame for Android

A native, photo-only Immich-connected family frame with offline caching, touch controls,
on-device settings and user-approved software updates. **0.6.1 / version code 34**;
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

Actual on-device settings from Android 0.6.0; this screen is unchanged in 0.6.1. Private photos and connection credentials are omitted.

![Display and sound settings on the physical frame](docs/images/app-display-sound.png)
