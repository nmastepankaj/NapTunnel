$ErrorActionPreference = "Stop"

$Repo = "nmastepankaj/NapTunnel"
$Asset = "naptunnel-windows-amd64.zip"
$Url = "https://github.com/$Repo/releases/latest/download/$Asset"
$InstallDir = Join-Path $env:USERPROFILE ".naptunnel\bin"

New-Item -ItemType Directory -Force -Path $InstallDir | Out-Null

$TmpZip = Join-Path $env:TEMP $Asset
Write-Host "Downloading NapTunnel for Windows (amd64)..." -ForegroundColor Cyan
Invoke-WebRequest -Uri $Url -OutFile $TmpZip -UseBasicParsing

Expand-Archive -Path $TmpZip -DestinationPath $InstallDir -Force
Remove-Item -Path $TmpZip -Force -ErrorAction SilentlyContinue

$UserPath = [Environment]::GetEnvironmentVariable("Path", "User")
if (-not ($UserPath -split ";" | Where-Object { $_ -eq $InstallDir })) {
  $NewPath = if ([string]::IsNullOrWhiteSpace($UserPath)) { $InstallDir } else { "$UserPath;$InstallDir" }
  [Environment]::SetEnvironmentVariable("Path", $NewPath, "User")
  $env:Path = "$env:Path;$InstallDir"
  Write-Host "Added $InstallDir to your User PATH." -ForegroundColor Green
}

$ExePath = Join-Path $InstallDir "naptunnel.exe"
Write-Host ""
Write-Host "Installed NapTunnel to $ExePath" -ForegroundColor Green
& $ExePath --version
Write-Host ""
Write-Host "Next steps (restart your terminal if 'naptunnel' is not recognized yet):" -ForegroundColor Cyan
Write-Host "  1. Get your API key at https://naptunnel.codingnap.com/dashboard"
Write-Host "  2. naptunnel auth <YOUR_API_KEY> --server wss://tunnel.codingnap.com"
Write-Host "  3. naptunnel http 3000"
