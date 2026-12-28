param([string] $SdkPath = $(if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { "$PSScriptRoot/.android-sdk" }))

$ErrorActionPreference = 'Stop'
$SdkPath = (Resolve-Path -LiteralPath $SdkPath).Path
$platform = Join-Path $SdkPath 'platforms/android-35/android.jar'
$buildTools = Join-Path $SdkPath 'build-tools/35.0.1'
if (-not (Test-Path -LiteralPath $platform)) { $platform = Join-Path $SdkPath 'android-35/android.jar' }
if (-not (Test-Path -LiteralPath $buildTools)) { $buildTools = Join-Path $SdkPath 'android-15' }
if (-not (Test-Path -LiteralPath $platform) -or -not (Test-Path -LiteralPath (Join-Path $buildTools 'aapt2.exe'))) {
    throw 'Install Android SDK Platform 35 and Build Tools 35.0.1, then supply -SdkPath.'
}

function Invoke-Checked {
    param([string] $Command, [string[]] $Arguments)
    & $Command @Arguments
    if ($LASTEXITCODE -ne 0) { throw "$Command failed with exit code $LASTEXITCODE." }
}

$source = Join-Path $PSScriptRoot 'app/src/main'
$build = Join-Path $PSScriptRoot ('build/apk-' + [guid]::NewGuid().ToString('N'))
$classes = Join-Path $build 'classes'
$dex = Join-Path $build 'dex'
$generated = Join-Path $build 'generated'
$output = Join-Path $PSScriptRoot 'outputs'
$signing = Join-Path $PSScriptRoot '.signing'
New-Item -ItemType Directory -Force -Path $classes, $dex, $generated, $output, $signing | Out-Null
$aapt = Join-Path $buildTools 'aapt2.exe'
$compiled = Join-Path $build 'resources.zip'
$manifestPath = Join-Path $build 'AndroidManifest.xml'
$manifest = (Get-Content -Raw -LiteralPath (Join-Path $source 'AndroidManifest.xml')).Replace(
    '<manifest ', '<manifest package="com.family.medicinereminder" ')
[System.IO.File]::WriteAllText($manifestPath, $manifest)
$unsigned = Join-Path $build 'unsigned.apk'
$aligned = Join-Path $build 'aligned.apk'

Invoke-Checked $aapt @('compile', '--dir', (Join-Path $source 'res'), '-o', $compiled)
Invoke-Checked $aapt @('link', '-I', $platform, '--manifest', $manifestPath, '--java', $generated,
    '--min-sdk-version', '26', '--target-sdk-version', '35', '--version-code', '4', '--version-name', '1.3',
    '-o', $unsigned, $compiled)
$javaFiles = @(Get-ChildItem -Recurse -File -Filter '*.java' -Path (Join-Path $source 'java'), $generated |
    Select-Object -ExpandProperty FullName)
Invoke-Checked 'javac' (@('--release', '8', '-encoding', 'UTF-8', '-cp', $platform, '-d', $classes) + $javaFiles)
$jar = Join-Path $build 'classes.jar'
Invoke-Checked 'jar' @('--create', '--file', $jar, '-C', $classes, '.')
Invoke-Checked (Join-Path $buildTools 'd8.bat') @('--min-api', '26', '--lib', $platform, '--output', $dex, $jar)
Invoke-Checked 'jar' @('--update', '--file', $unsigned, '-C', $dex, 'classes.dex', '-C', $source, 'assets')
Invoke-Checked (Join-Path $buildTools 'zipalign.exe') @('-f', '4', $unsigned, $aligned)

$keystore = Join-Path $signing 'debug.keystore'
if (-not (Test-Path -LiteralPath $keystore)) {
    Invoke-Checked 'keytool' @('-genkeypair', '-keystore', $keystore, '-storetype', 'JKS',
        '-storepass', 'android', '-keypass', 'android', '-alias', 'androiddebugkey',
        '-keyalg', 'RSA', '-keysize', '2048', '-validity', '10000', '-dname', 'CN=Android Debug,O=Android,C=US')
}
$apksigner = Join-Path $buildTools 'apksigner.bat'
$candidate = Join-Path $build 'MedicineReminder.apk'
Invoke-Checked $apksigner @('sign', '--ks', $keystore, '--ks-key-alias', 'androiddebugkey',
    '--ks-pass', 'pass:android', '--key-pass', 'pass:android', '--v4-signing-enabled', 'false',
    '--out', $candidate, $aligned)
Invoke-Checked $apksigner @('verify', '--verbose', '--print-certs', $candidate)
$apk = Join-Path $output 'MedicineReminder.apk'
Copy-Item -LiteralPath $candidate -Destination $apk -Force
Get-FileHash -Algorithm SHA256 -LiteralPath $apk
