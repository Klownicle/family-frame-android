# Building, testing, signing and releases

Windows prerequisites: PowerShell 7, JDK 21, Android SDK platform 33, build-tools 36.0.0.
Plain Java/XML builds use Java 8 bytecode and target/min API27. No Gradle project is required.

```powershell
pwsh -File .\tests\Run-PolicyTests.ps1 -SdkRoot 'C:\DevTools\android-sdk' -JavaBin '<JDK-bin>'
pwsh -File .\tests\Run-PhotoStoreTests.ps1 -JavaBin '<JDK-bin>' -JsonJar '<org.json-20180813.jar>'
pwsh -File .\scripts\Build-FrameApp.ps1 -SdkRoot 'C:\DevTools\android-sdk' -JavaBin '<JDK-bin>'
```

The cache host tests need a separately obtained org.json JVM jar, version 20180813; the script
does not download it. Obtain from [Maven Central](https://repo.maven.apache.org/maven2/org/json/json/20180813/).
The default test location is ignored `local/test-deps/json-20180813.jar`; do not commit the jar.
Tests include pure policies and production-backed cache/hidden classes with host Android adapters.
APK build alone does not substitute for device tests of gestures, permissions, clock and VPN.

The build script emits ignored `build/<timestamp>/Family-Frame.apk`, aligned/signed APK verification,
manifest badging and source/hash receipt. Signing material is generated privately under
`local/family-frame-signing/`: family-frame.jks and signing-password.txt. Back up both with restrictive
permissions. To update an existing installation, restore its **same original** key/password there
before building. A new generated key cannot update an installed pilot. Never put those files in
Git, release assets, logs or screenshots. The release's public signer digest is in release-manifest.json.

Future versions must increment both `-VersionCode` and `-VersionName` and the corresponding
published metadata. Do not replace an already published immutable version with different bytes.
Verify package, signer, hash, API27 compatibility and install on a test frame while preserving
identity/cache. Publish the verified APK, SHA256SUMS and sanitized source provenance.

## Managed update flow

The manager accepts an APK release (maximum 64 MiB), computes/stores immutable metadata and can
assign it to a frame. The app checks startup by default and offers a dismissible 15-second
countdown; the default is **not to install**. Manual App updates checks/downloads remain available.
It validates digest, size, package, increasing version and matching signer before offering Android's
installer. Enable install-from-this-source in our maintenance UI; Android's final user confirmation
still applies. Installer completion returns to the chooser/Family Frame path. There is no silent
OTA, firmware update, automatic rollback or launcher/Rethink update through this protocol.

Release 0.2.3 is the exact code26 pilot APK installed for this release. Source hashes prove its unchanged core
sources; script-path adaptations support this standalone layout. Preserve the original signer to
maintain update compatibility. See docs/validation.md and the sanitized release manifest.
