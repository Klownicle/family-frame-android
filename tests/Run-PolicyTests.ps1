#requires -Version 7.0
[CmdletBinding()]
param(
    [string]$SdkRoot = 'C:\DevTools\android-sdk',
    [string]$CompilePlatform = 'android-33',
    [string]$JavaBin = (Split-Path (Get-Command javac -ErrorAction Stop).Source)
)
$ErrorActionPreference = 'Stop'
$app = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
$classes = Join-Path $app 'build\policy-tests'
$android = Join-Path $SdkRoot "platforms\$CompilePlatform\android.jar"
[void](New-Item -ItemType Directory -Path $classes -Force)
$sources = @(
    (Join-Path $app 'src\main\java\com\klownicle\familyframe\PhotoRejected.java'),
    (Join-Path $app 'src\main\java\com\klownicle\familyframe\PhotoFailurePolicy.java'),
    (Join-Path $app 'tests\PhotoFailurePolicyTest.java'),
    (Join-Path $app 'src\main\java\com\klownicle\familyframe\DimmingPolicy.java'),
    (Join-Path $app 'src\main\java\com\klownicle\familyframe\DisplaySettings.java'),
    (Join-Path $app 'src\main\java\com\klownicle\familyframe\LibraryTogglePolicy.java'),
    (Join-Path $app 'tests\DimmingPolicyTest.java'),
    (Join-Path $app 'src\main\java\com\klownicle\familyframe\BacklightHardware.java'),
    (Join-Path $app 'src\main\java\com\klownicle\familyframe\SleepPolicy.java'),
    (Join-Path $app 'tests\SleepPolicyTest.java'),
    (Join-Path $app 'src\main\java\com\klownicle\familyframe\OverlayPolicy.java'),
    (Join-Path $app 'tests\OverlayPolicyTest.java'),
    (Join-Path $app 'src\main\java\com\klownicle\familyframe\ClockRecovery.java'),
    (Join-Path $app 'tests\RecoveryPolicyTest.java'),
    (Join-Path $app 'src\main\java\com\klownicle\familyframe\DayPlayback.java'),
    (Join-Path $app 'tests\DayPlaybackTest.java'),
    (Join-Path $app 'src\main\java\com\klownicle\familyframe\FrameConfig.java'),
    (Join-Path $app 'src\main\java\com\klownicle\familyframe\FrameClient.java'),
    (Join-Path $app 'src\main\java\com\klownicle\familyframe\SyncBatch.java'),
    (Join-Path $app 'src\main\java\com\klownicle\familyframe\PhotoIdentity.java'),
    (Join-Path $app 'src\main\java\com\klownicle\familyframe\WifiPolicy.java'),
    (Join-Path $app 'src\main\java\com\klownicle\familyframe\CoalescingSync.java'),
    (Join-Path $app 'src\main\java\com\klownicle\familyframe\NewPhotoQueue.java'),
    (Join-Path $app 'src\main\java\com\klownicle\familyframe\PhotoZoom.java'),
    (Join-Path $app 'tests\PhotoZoomTest.java'),
    (Join-Path $app 'src\main\java\com\klownicle\familyframe\PlaybackChoice.java'),
    (Join-Path $app 'tests\PlaybackChoiceTest.java'),
    (Join-Path $app 'src\main\java\com\klownicle\familyframe\ClockPolicy.java'),
    (Join-Path $app 'tests\ClockPolicyTest.java'),
    (Join-Path $app 'src\main\java\com\klownicle\familyframe\MaintenanceProbe.java'),
    (Join-Path $app 'src\main\java\com\klownicle\familyframe\UsbDebugging.java'),
    (Join-Path $app 'src\main\java\com\klownicle\familyframe\VpnRecoveryPolicy.java'),
    (Join-Path $app 'src\main\java\com\klownicle\familyframe\UpdatePolicy.java'),
    (Join-Path $app 'src\main\java\com\klownicle\familyframe\AppUpdatePermission.java'),
    (Join-Path $app 'src\main\java\com\klownicle\familyframe\StartupUpdate.java'),
    (Join-Path $app 'src\main\java\com\klownicle\familyframe\DisplayText.java'),
    (Join-Path $app 'src\main\java\com\klownicle\familyframe\TransportDiagnostics.java'),
    (Join-Path $app 'src\main\java\com\klownicle\familyframe\PhotoTransform.java'),
    (Join-Path $app 'src\main\java\com\klownicle\familyframe\FocusRegion.java'),
    (Join-Path $app 'src\main\java\com\klownicle\familyframe\RenderGate.java'),
    (Join-Path $app 'src\main\java\com\klownicle\familyframe\PhotoCountdown.java'),
    (Join-Path $app 'src\main\java\com\klownicle\familyframe\PhotoGesture.java'),
    (Join-Path $app 'src\main\java\com\klownicle\familyframe\SlideshowTouch.java'),
    (Join-Path $app 'src\main\java\com\klownicle\familyframe\SyncProgress.java'),
    (Join-Path $app 'src\main\java\com\klownicle\familyframe\StartupWifi.java'),
    (Join-Path $app 'src\main\java\com\klownicle\familyframe\CachePolicy.java'),
    (Join-Path $app 'src\main\java\com\klownicle\familyframe\CacheLeases.java'),
    (Join-Path $app 'src\main\java\com\klownicle\familyframe\CacheLiveFiles.java'),
    (Join-Path $app 'src\main\java\com\klownicle\familyframe\StorageGate.java'),
    (Join-Path $PSScriptRoot 'ConfigPolicyTest.java'),
    (Join-Path $PSScriptRoot 'SyncBehaviorTest.java'),
    (Join-Path $PSScriptRoot 'UsbDebuggingTest.java'),
    (Join-Path $PSScriptRoot 'VpnRecoveryTest.java'),
    (Join-Path $PSScriptRoot 'UpdatePolicyTest.java'),
    (Join-Path $PSScriptRoot 'AppUpdatePermissionTest.java'),
    (Join-Path $PSScriptRoot 'StartupUpdateTest.java'),
    (Join-Path $PSScriptRoot 'PresentationPolicyTest.java'),
    (Join-Path $PSScriptRoot 'PhotoTransformTest.java'),
    (Join-Path $PSScriptRoot 'FaceFramingTest.java'),
    (Join-Path $PSScriptRoot 'RenderGateTest.java'),
    (Join-Path $PSScriptRoot 'PhotoCountdownTest.java'),
    (Join-Path $PSScriptRoot 'PhotoGestureTest.java'),
    (Join-Path $PSScriptRoot 'SyncProgressTest.java'),
    (Join-Path $PSScriptRoot 'StartupWifiTest.java'),
    (Join-Path $PSScriptRoot 'SavedWifiTest.java'),
    (Join-Path $PSScriptRoot 'CachePolicyTest.java')
)
& (Join-Path $JavaBin 'javac.exe') --release 8 -encoding UTF-8 -classpath $android -d $classes @sources
if ($LASTEXITCODE -ne 0) { throw 'Policy test compilation failed.' }
& (Join-Path $JavaBin 'java.exe') -cp "$classes;$android" com.klownicle.familyframe.ConfigPolicyTest
if ($LASTEXITCODE -ne 0) { throw 'Policy tests failed.' }
& (Join-Path $JavaBin 'java.exe') -cp "$classes;$android" com.klownicle.familyframe.SyncBehaviorTest
if ($LASTEXITCODE -ne 0) { throw 'Reconnection and priority tests failed.' }
& (Join-Path $JavaBin 'java.exe') -cp "$classes;$android" com.klownicle.familyframe.PhotoZoomTest
if ($LASTEXITCODE -ne 0) { throw 'Pinch viewport tests failed.' }
& (Join-Path $JavaBin 'java.exe') -cp "$classes;$android" com.klownicle.familyframe.PlaybackChoiceTest
if ($LASTEXITCODE -ne 0) { throw 'Random playback tests failed.' }
& (Join-Path $JavaBin 'java.exe') -cp "$classes;$android" com.klownicle.familyframe.ClockPolicyTest
if ($LASTEXITCODE -ne 0) { throw 'Public time packet validation tests failed.' }
& (Join-Path $JavaBin 'java.exe') -cp "$classes;$android" com.klownicle.familyframe.UsbDebuggingTest
if ($LASTEXITCODE -ne 0) { throw 'USB debugging state/failure tests failed.' }
& (Join-Path $JavaBin 'java.exe') -cp "$classes;$android" com.klownicle.familyframe.VpnRecoveryTest
if ($LASTEXITCODE -ne 0) { throw 'VPN recovery guard/backoff tests failed.' }
& (Join-Path $JavaBin 'java.exe') -cp "$classes;$android" com.klownicle.familyframe.UpdatePolicyTest
if ($LASTEXITCODE -ne 0) { throw 'Update offering tests failed.' }
& (Join-Path $JavaBin 'java.exe') -cp "$classes;$android" com.klownicle.familyframe.AppUpdatePermissionTest
if ($LASTEXITCODE -ne 0) { throw 'App update permission state/failure tests failed.' }
& (Join-Path $JavaBin 'java.exe') -cp "$classes;$android" com.klownicle.familyframe.StartupUpdateTest
if ($LASTEXITCODE -ne 0) { throw 'Startup update decision tests failed.' }
& (Join-Path $JavaBin 'java.exe') -cp "$classes;$android" com.klownicle.familyframe.PresentationPolicyTest
if ($LASTEXITCODE -ne 0) { throw 'Presentation and diagnostic privacy tests failed.' }
& (Join-Path $JavaBin 'java.exe') -cp "$classes;$android" com.klownicle.familyframe.PhotoTransformTest
if ($LASTEXITCODE -ne 0) { throw 'Photo fill/fit geometry tests failed.' }
& (Join-Path $JavaBin 'java.exe') -cp "$classes;$android" com.klownicle.familyframe.StartupWifiTest
if ($LASTEXITCODE -ne 0) { throw 'Startup Wi-Fi policy tests failed.' }
& (Join-Path $JavaBin 'java.exe') -cp "$classes;$android" com.klownicle.familyframe.SavedWifiTest
if ($LASTEXITCODE -ne 0) { throw 'Saved Wi-Fi matching tests failed.' }
& (Join-Path $JavaBin 'java.exe') -cp "$classes;$android" com.klownicle.familyframe.CachePolicyTest
if ($LASTEXITCODE -ne 0) { throw 'Cache budget/priority/floor/lease tests failed.' }

& (Join-Path $JavaBin 'java.exe') -cp "$classes;$android" com.klownicle.familyframe.FaceFramingTest
if ($LASTEXITCODE -ne 0) { throw 'Face framing and preview revision tests failed.' }

& (Join-Path $JavaBin 'java.exe') -cp "$classes;$android" com.klownicle.familyframe.RenderGateTest
if ($LASTEXITCODE -ne 0) { throw 'Rendered-photo confirmation fence tests failed.' }

& (Join-Path $JavaBin 'java.exe') -cp "$classes;$android" com.klownicle.familyframe.PhotoCountdownTest
if ($LASTEXITCODE -ne 0) { throw 'Photo countdown timeline tests failed.' }

& (Join-Path $JavaBin 'java.exe') -cp "$classes;$android" com.klownicle.familyframe.PhotoGestureTest
if ($LASTEXITCODE -ne 0) { throw 'Photo swipe and overlay touch tests failed.' }

& (Join-Path $JavaBin 'java.exe') -cp "$classes;$android" com.klownicle.familyframe.SyncProgressTest
if ($LASTEXITCODE -ne 0) { throw 'Sync progress and bounded activity tests failed.' }

& (Join-Path $JavaBin 'java.exe') -cp "$classes;$android" com.klownicle.familyframe.RecoveryPolicyTest
if ($LASTEXITCODE -ne 0) { throw 'Clock and endpoint alias policy tests failed.' }

& (Join-Path $JavaBin 'java.exe') -cp "$classes;$android" com.klownicle.familyframe.DayPlaybackTest
if($LASTEXITCODE -ne 0){throw 'Adaptive date mixing failed.'}
& (Join-Path $JavaBin 'java.exe') -cp "$classes;$android" com.klownicle.familyframe.OverlayPolicyTest
if($LASTEXITCODE -ne 0){throw 'Clock/weather presentation policies failed.'}

& (Join-Path $JavaBin 'java.exe') -cp "$classes;$android" com.klownicle.familyframe.SleepPolicyTest
if($LASTEXITCODE -ne 0){throw 'Sleep policy tests failed.'}

& (Join-Path $JavaBin 'java.exe') -cp "$classes;$android" com.klownicle.familyframe.DimmingPolicyTest
if($LASTEXITCODE -ne 0){throw 'Dimming policy tests failed.'}

& (Join-Path $JavaBin 'java.exe') -cp "$classes;$android" com.klownicle.familyframe.PhotoFailurePolicyTest
if($LASTEXITCODE -ne 0){throw 'Photo failure skip/replacement policy failed.'}
