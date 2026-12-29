# Builds the mod. Downloads a private copy of Java 25 and Gradle into .tools (nothing is installed system-wide).
$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
Set-Location $PSScriptRoot
$tools = Join-Path $PSScriptRoot '.tools'
New-Item -ItemType Directory -Force $tools | Out-Null

function Get-Zip($url, $name) {
    $done = Join-Path $tools "$name.ok"
    if (Test-Path $done) { return }
    Write-Host "Downloading $name (first run only)..."
    $zip = Join-Path $tools "$name.zip"
    Invoke-WebRequest -Uri $url -OutFile $zip -UseBasicParsing
    Expand-Archive -Path $zip -DestinationPath (Join-Path $tools $name) -Force
    Remove-Item $zip
    New-Item -ItemType File $done | Out-Null
}

Get-Zip 'https://api.adoptium.net/v3/binary/latest/25/ga/windows/x64/jdk/hotspot/normal/eclipse' 'jdk'
Get-Zip 'https://services.gradle.org/distributions/gradle-9.6.1-bin.zip' 'gradle'

$env:JAVA_HOME = (Get-ChildItem (Join-Path $tools 'jdk') -Directory | Select-Object -First 1).FullName
$gradle = Join-Path $tools 'gradle\gradle-9.6.1\bin\gradle.bat'

Write-Host 'Building (the first time takes a few minutes)...'
& $gradle build --no-daemon
if ($LASTEXITCODE -ne 0) { Write-Host 'BUILD FAILED - copy the red text above and send it to me.' -ForegroundColor Red; exit 1 }
Write-Host "Done! Your mod: $PSScriptRoot\build\libs\slayer-rng-1.0.0.jar" -ForegroundColor Green
