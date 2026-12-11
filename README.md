# Family Frame for Android

> **Personal AI-created project — no warranty or support.** Project-specific code and
> documentation were created entirely with AI for the owner's personal use. Free to use
> under the [MIT License](LICENSE). Software and instructions are provided **as is**;
> correctness, completeness, functionality, compatibility and security are not guaranteed.
> There is no obligation to provide assistance, maintenance, fixes or updates. Use at your
> own risk; warranty and liability limitations apply to the extent permitted by law.
> Read [the full usage and support disclaimer](DISCLAIMER.md). Third-party rights remain unchanged.

A native, photo-only Immich-connected family frame with offline caching, touch controls,
on-device settings and user-approved software updates. **0.13.0 / version code 43**;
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





## Secondary cache and per-library playback0.12.0

Android **0.12.0 / build42** and manager **0.12.0** add an automatic secondary cache for encountered online photos and per-library Photo Order, Image Alignment and Photo Fit overrides. Primary offline selection stays unchanged; Default inherits the main setting. Clear cache clears both tiers. See [behavior, storage safeguards and validation](docs/secondary-cache-and-libraries.md).





## Offline playback and compact libraries0.13.0

Android **0.13.0 / build43** and manager **0.13.0** use one **Save libraries** action for attachments and overrides, compact library rows, explicitly primary-only cache galleries, and offline playback from both cache tiers with saved/local slideshow and per-library settings. See [behavior, legacy metadata migration and storage safeguards](docs/secondary-cache-and-libraries.md).
