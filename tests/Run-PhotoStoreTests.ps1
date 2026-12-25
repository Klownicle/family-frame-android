#requires -Version 7.0
[CmdletBinding()]
param(
    [string]$JavaBin = (Split-Path (Get-Command javac -ErrorAction Stop).Source),
    [string]$JsonJar = (Join-Path $PSScriptRoot '..\local\test-deps\json-20180813.jar')
)
$ErrorActionPreference='Stop'
if(-not (Test-Path -LiteralPath $JsonJar -PathType Leaf)){throw 'Supply -JsonJar with an existing org.json JVM jar; this test does not download dependencies.'}
$app=[IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
$classes=Join-Path $app 'build\photo-store-tests'
[void](New-Item -ItemType Directory -Path $classes -Force)
$sources=@(Get-ChildItem -LiteralPath (Join-Path $PSScriptRoot 'host') -Filter '*.java' -Recurse -File | ForEach-Object FullName)
foreach($name in @('CacheFailureRecovery','PhotoRejected','PhotoFailurePolicy','PhotoStore','SecondaryCache','PhotoIdentity','CachePolicy','CacheLeases','CacheLiveFiles','StorageGate','HiddenStore','HiddenSync','OnlinePlayback','LibraryPlayback','DayPlayback','TodayPlayback','LatestPlayback','LibraryRotation')){$sources+=Join-Path $app "src\main\java\com\klownicle\familyframe\$name.java"}
$sources+=Join-Path $PSScriptRoot 'CacheFailureRecoveryTest.java'
$sources+=Join-Path $PSScriptRoot 'OnlinePlaybackTest.java'
$sources+=Join-Path $PSScriptRoot 'SecondaryCacheTest.java'
$sources+=Join-Path $PSScriptRoot 'LibraryPlaybackTest.java'
$sources+=Join-Path $PSScriptRoot 'OfflineCacheTest.java'
$sources+=Join-Path $PSScriptRoot 'TodayPlaybackTest.java'
$sources+=Join-Path $PSScriptRoot 'LibraryRotationTest.java'
$sources+=Join-Path $PSScriptRoot 'PhotoStoreRevisionTest.java'
$sources+=Join-Path $PSScriptRoot 'DayBufferTest.java'
$sources+=Join-Path $PSScriptRoot 'HiddenStoreTest.java'
$sources+=Join-Path $PSScriptRoot 'HiddenPreviewTest.java'
$sources+=Join-Path $PSScriptRoot 'HiddenSyncTest.java'
& (Join-Path $JavaBin 'javac.exe') --release 8 -encoding UTF-8 -classpath $JsonJar -d $classes @sources
if($LASTEXITCODE -ne 0){throw 'PhotoStore host test compilation failed.'}
& (Join-Path $JavaBin 'java.exe') -cp "$classes;$JsonJar" com.klownicle.familyframe.PhotoStoreRevisionTest (Join-Path $app 'build\photo-store-test-data')
if($LASTEXITCODE -ne 0){throw 'PhotoStore revision lifecycle tests failed.'}

& (Join-Path $JavaBin 'java.exe') -cp "$classes;$JsonJar" com.klownicle.familyframe.HiddenStoreTest (Join-Path $app 'build\photo-store-test-data')
if($LASTEXITCODE -ne 0){throw 'Hidden state/outbox tests failed.'}

& (Join-Path $JavaBin 'java.exe') -cp "$classes;$JsonJar" com.klownicle.familyframe.HiddenPreviewTest (Join-Path $app 'build\photo-store-test-data')
if($LASTEXITCODE -ne 0){throw 'Shared hidden preview tests failed.'}

& (Join-Path $JavaBin 'java.exe') -cp "$classes;$JsonJar" com.klownicle.familyframe.HiddenSyncTest (Join-Path $app 'build\photo-store-test-data')
if($LASTEXITCODE -ne 0){throw 'Hidden serial-sync tests failed.'}

& (Join-Path $JavaBin 'java.exe') -cp "$classes;$JsonJar" com.klownicle.familyframe.DayBufferTest
if($LASTEXITCODE -ne 0){throw 'Day buffer cache preservation tests failed.'}
& (Join-Path $JavaBin 'java.exe') -cp "$classes;$JsonJar" com.klownicle.familyframe.OnlinePlaybackTest
if($LASTEXITCODE -ne 0){throw 'Online-first playback lifecycle tests failed.'}
& (Join-Path $JavaBin 'java.exe') -cp "$classes;$JsonJar" com.klownicle.familyframe.TodayPlaybackTest
if($LASTEXITCODE -ne 0){throw 'Today playback lifecycle tests failed.'}
& (Join-Path $JavaBin 'java.exe') -cp "$classes;$JsonJar" com.klownicle.familyframe.LibraryRotationTest
if($LASTEXITCODE -ne 0){throw 'Library rotation lifecycle tests failed.'}

& (Join-Path $JavaBin 'java.exe') -cp "$classes;$JsonJar" com.klownicle.familyframe.SecondaryCacheTest
if($LASTEXITCODE -ne 0){throw 'Secondary cache lifecycle tests failed.'}

& (Join-Path $JavaBin 'java.exe') -cp "$classes;$JsonJar" com.klownicle.familyframe.LibraryPlaybackTest
if($LASTEXITCODE -ne 0){throw 'Library override lifecycle tests failed.'}
& (Join-Path $JavaBin 'java.exe') -cp "$classes;$JsonJar" com.klownicle.familyframe.OfflineCacheTest
if($LASTEXITCODE -ne 0){throw 'Offline two-tier cache tests failed.'}

& (Join-Path $JavaBin 'java.exe') -cp "$classes;$JsonJar" com.klownicle.familyframe.CacheFailureRecoveryTest
if($LASTEXITCODE -ne 0){throw 'Failed-photo replacement lifecycle tests failed.'}
