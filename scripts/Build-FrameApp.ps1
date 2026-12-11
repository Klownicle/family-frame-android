#requires -Version 7.0
<# Build the native Family Frame app with the existing Android SDK. No device access. Preserves a dedicated private signing key across builds. #>
[CmdletBinding()]
param(
    [string]$SdkRoot = 'C:\DevTools\android-sdk',
    [string]$BuildToolsVersion = '36.0.0',
    [string]$CompilePlatform = 'android-33',
    [string]$JavaBin = (Split-Path (Get-Command javac -ErrorAction Stop).Source),
    [ValidateRange(1,2147483647)][int]$VersionCode = 44,
    [ValidatePattern('^[0-9]+\.[0-9]+\.[0-9]+(?:-[A-Za-z0-9.-]+)?$')][string]$VersionName = '0.14.0'
)
$ErrorActionPreference = 'Stop'
$project = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
$app = $project
$source = Join-Path $app 'src\main'
$buildTools = Join-Path $SdkRoot "build-tools\$BuildToolsVersion"
$androidJar = Join-Path $SdkRoot "platforms\$CompilePlatform\android.jar"
$aapt = Join-Path $buildTools 'aapt2.exe'
$align = Join-Path $buildTools 'zipalign.exe'
$d8 = Join-Path $buildTools 'lib\d8.jar'
$signer = Join-Path $buildTools 'lib\apksigner.jar'
$java = Join-Path $JavaBin 'java.exe'
$javac = Join-Path $JavaBin 'javac.exe'
$jar = Join-Path $JavaBin 'jar.exe'
$keytool = Join-Path $JavaBin 'keytool.exe'
foreach($path in @($androidJar,$aapt,$align,$d8,$signer,$java,$javac,$jar,$keytool,(Join-Path $source 'AndroidManifest.xml'))) {
    if(-not (Test-Path -LiteralPath $path -PathType Leaf)) { throw "Required build input missing: $path" }
}
function Invoke-BuildTool([string]$Tool,[string[]]$ToolArguments) {
    & $Tool @ToolArguments
    if($LASTEXITCODE -ne 0) { throw "Build tool failed ($LASTEXITCODE): $Tool" }
}
$run = Join-Path $app ('build\' + [DateTimeOffset]::UtcNow.ToString('yyyyMMddTHHmmssZ') + '-' + [guid]::NewGuid().ToString('N').Substring(0,6))
$classes = Join-Path $run 'classes'
$generated = Join-Path $run 'generated'
$dex = Join-Path $run 'dex'
foreach($dir in @($run,$classes,$generated,$dex)) { [void](New-Item -ItemType Directory -Path $dir -Force) }
$resources = Join-Path $run 'resources.zip'
$unsigned = Join-Path $run 'unsigned.apk'
$aligned = Join-Path $run 'aligned.apk'
$signed = Join-Path $run 'Family-Frame.apk'
Invoke-BuildTool $aapt @('compile','--dir',(Join-Path $source 'res'),'-o',$resources)
# AAPT treats command-line version values as defaults when the manifest already
# declares them. Stamp a build-local manifest so requested and installed versions agree.
$stampedManifest = Join-Path $run 'AndroidManifest.xml'
[xml]$manifestXml = Get-Content -LiteralPath (Join-Path $source 'AndroidManifest.xml') -Raw
$manifestXml.DocumentElement.SetAttribute('versionCode','http://schemas.android.com/apk/res/android',"$VersionCode") | Out-Null
$manifestXml.DocumentElement.SetAttribute('versionName','http://schemas.android.com/apk/res/android',$VersionName) | Out-Null
$manifestXml.Save($stampedManifest)
Invoke-BuildTool $aapt @('link','-o',$unsigned,'--manifest',$stampedManifest,'-I',$androidJar,'--java',$generated,'--min-sdk-version','27','--target-sdk-version','27',$resources)
$javaSources = @((Get-ChildItem -LiteralPath (Join-Path $source 'java'),$generated -Recurse -Filter '*.java' -File).FullName)
if($javaSources.Count -eq 0) { throw 'No Java sources found.' }
Invoke-BuildTool $javac (@('--release','8','-encoding','UTF-8','-classpath',$androidJar,'-d',$classes) + $javaSources)
$classesJar = Join-Path $run 'classes.jar'
Invoke-BuildTool $jar @('--create','--file',$classesJar,'-C',$classes,'.')
Invoke-BuildTool $java @('-cp',$d8,'com.android.tools.r8.D8','--min-api','27','--lib',$androidJar,'--output',$dex,$classesJar)
# ZIP APIs preserve resource entries while adding the single DEX file.
$archive = [IO.Compression.ZipFile]::Open($unsigned,[IO.Compression.ZipArchiveMode]::Update)
try {
    foreach($dexFile in Get-ChildItem -LiteralPath $dex -File -Filter '*.dex') {
        [void][IO.Compression.ZipFileExtensions]::CreateEntryFromFile($archive,$dexFile.FullName,$dexFile.Name,[IO.Compression.CompressionLevel]::Optimal)
    }
} finally { $archive.Dispose() }
Invoke-BuildTool $align @('-f','4',$unsigned,$aligned)
$keyDirectory = Join-Path $project 'local\family-frame-signing'
[void](New-Item -ItemType Directory -Path $keyDirectory -Force)
$keystore = Join-Path $keyDirectory 'family-frame.jks'
$passwordFile = Join-Path $keyDirectory 'signing-password.txt'
if ((Test-Path -LiteralPath $keystore) -and -not (Test-Path -LiteralPath $passwordFile)) { throw 'Signing key exists but password file is missing. Restore the original signing material; never replace an existing key.' }
if (-not (Test-Path -LiteralPath $passwordFile)) {
    $secretBytes = [byte[]]::new(48)
    [Security.Cryptography.RandomNumberGenerator]::Fill($secretBytes)
    [IO.File]::WriteAllText($passwordFile,[Convert]::ToBase64String($secretBytes),[Text.UTF8Encoding]::new($false))
}
# Windows ACLs limit signing material to this user and SYSTEM. Keep an offline backup.
$identity = [Security.Principal.WindowsIdentity]::GetCurrent().Name
& icacls.exe $keyDirectory '/inheritance:r' '/grant:r' "${identity}:(OI)(CI)F" 'SYSTEM:(OI)(CI)F' | Out-Null
if ($LASTEXITCODE -ne 0) { throw 'Could not restrict signing directory permissions.' }
if (-not (Test-Path -LiteralPath $keystore)) {
    Invoke-BuildTool $keytool @('-genkeypair','-keystore',$keystore,'-storetype','JKS','-storepass:file',$passwordFile,'-keypass:file',$passwordFile,'-alias','family-frame','-keyalg','RSA','-keysize','3072','-validity','10000','-dname','CN=Family Frame Private Release','-noprompt')
}
Invoke-BuildTool $java @('-jar',$signer,'sign','--ks',$keystore,'--ks-key-alias','family-frame','--ks-pass',"file:$passwordFile",'--min-sdk-version','27','--out',$signed,$aligned)
Invoke-BuildTool $java @('-jar',$signer,'verify','--verbose','--print-certs','--min-sdk-version','27',$signed)
Invoke-BuildTool $align @('-c','4',$signed)
$badging = & $aapt dump badging $signed
if($LASTEXITCODE -ne 0) { throw 'APK manifest inspection failed.' }
$badging | Set-Content -LiteralPath (Join-Path $run 'apk-badging.txt') -Encoding utf8
if (($badging -join "`n") -notmatch "package: name='com.klownicle.familyframe'" ) { throw 'Unexpected app package.' }
if (($badging -join "`n") -notmatch ("versionCode='" + $VersionCode + "' versionName='" + [regex]::Escape($VersionName) + "'")) { throw 'APK version differs from the requested release.' }
$receipt = [ordered]@{
    CreatedUtc=[DateTimeOffset]::UtcNow.ToString('o'); Apk=$signed
    Sha256=(Get-FileHash -LiteralPath $signed -Algorithm SHA256).Hash.ToLowerInvariant()
    CompilePlatform=$CompilePlatform; BuildTools=$BuildToolsVersion; MinSdk=27; TargetSdk=27; VersionCode=$VersionCode; VersionName=$VersionName
    Sources=@(Get-ChildItem -LiteralPath $source -Recurse -File | Sort-Object FullName | ForEach-Object {
        @{Path=[IO.Path]::GetRelativePath($app,$_.FullName);Sha256=(Get-FileHash -LiteralPath $_.FullName -Algorithm SHA256).Hash.ToLowerInvariant()}
    })
}
$receipt | ConvertTo-Json -Depth 5 | Set-Content -LiteralPath (Join-Path $run 'build-receipt.json') -Encoding utf8
Write-Host "APK built and verified: $signed"
Write-Host "SHA256: $($receipt.Sha256)"
