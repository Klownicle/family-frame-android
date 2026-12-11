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

See [GitHub mirroring, approvals, pins and persistent notices](github-releases.md). Exact0.12.0/code42 APK/source hashes are in release-manifest.json. Preserve the original signer.
