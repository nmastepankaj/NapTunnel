$ErrorActionPreference = "Stop"

$RepoRoot = Resolve-Path (Join-Path $PSScriptRoot "..\..")
$SourceJar = Join-Path $RepoRoot "tunnel-cli\target\naptunnel-cli.jar"
$SourceCmd = Join-Path $PSScriptRoot "naptunnel.cmd"

if (-not (Test-Path $SourceJar)) {
    Write-Error "naptunnel-cli.jar not found at $SourceJar. Run 'mvn clean package' first."
    exit 1
}

$InstallRoot = Join-Path $env:USERPROFILE ".naptunnel"
$BinDir = Join-Path $InstallRoot "bin"
New-Item -ItemType Directory -Force -Path $BinDir | Out-Null

Copy-Item -Force $SourceJar (Join-Path $InstallRoot "naptunnel-cli.jar")
Copy-Item -Force $SourceCmd (Join-Path $BinDir "naptunnel.cmd")

$UserPath = [Environment]::GetEnvironmentVariable("Path", "User")
if (-not ($UserPath -split ';' | Where-Object { $_ -eq $BinDir })) {
    $NewPath = if ([string]::IsNullOrWhiteSpace($UserPath)) { $BinDir } else { "$UserPath;$BinDir" }
    [Environment]::SetEnvironmentVariable("Path", $NewPath, "User")
    Write-Host "Added $BinDir to your User PATH. Restart your terminal to use 'naptunnel' globally."
} else {
    Write-Host "$BinDir is already on your User PATH."
}

Write-Host "NapTunnel CLI installed! Try: naptunnel --help"
