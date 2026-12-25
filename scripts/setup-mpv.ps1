# setup-mpv.ps1 - Downloads and sets up libmpv-2.dll for Hyro Music Desktop
param(
    [switch]$Force
)

$ErrorActionPreference = "Stop"

$scriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$repoRoot = Split-Path -Parent $scriptDir
$targetDir = Join-Path $repoRoot "desktop\desktopApp\mpv"
$targetDll = Join-Path $targetDir "libmpv-2.dll"

Write-Host "==========================================" -ForegroundColor Cyan
Write-Host "  Hyro Music Desktop - libmpv Setup       " -ForegroundColor Cyan
Write-Host "==========================================" -ForegroundColor Cyan
Write-Host "Target directory: $targetDir"

if (-not (Test-Path $targetDir)) {
    New-Item -ItemType Directory -Path $targetDir -Force | Out-Null
}

if ((Test-Path $targetDll) -and (-not $Force)) {
    $dllSize = (Get-Item $targetDll).Length
    if ($dllSize -gt 1000000) {
        Write-Host "libmpv-2.dll is already present ($([math]::Round($dllSize / 1MB, 2)) MB)." -ForegroundColor Green
        Write-Host "Use -Force to redownload if needed."
        exit 0
    }
}

# Locate 7-Zip executable
$sevenZip = $null
if (Get-Command 7z -ErrorAction SilentlyContinue) {
    $sevenZip = (Get-Command 7z).Source
} elseif (Test-Path "C:\Program Files\7-Zip\7z.exe") {
    $sevenZip = "C:\Program Files\7-Zip\7z.exe"
} elseif (Test-Path "C:\Program Files (x86)\7-Zip\7z.exe") {
    $sevenZip = "C:\Program Files (x86)\7-Zip\7z.exe"
}

if (-not $sevenZip) {
    Write-Warning "7-Zip (7z.exe) not found on PATH or standard installation paths."
    Write-Host "Attempting extraction with Windows tar.exe..." -ForegroundColor Yellow
}

# Determine download URL from GitHub releases
Write-Host "Checking GitHub releases for 64-bit mpv-dev-x86_64 build..." -ForegroundColor Yellow
$repos = @("shinchiro/mpv-winbuild-cmake", "zhongfly/mpv-winbuild")
$downloadUrl = $null
$assetName = $null

foreach ($repo in $repos) {
    try {
        $apiUrl = "https://api.github.com/repos/$repo/releases/latest"
        $headers = @{ "User-Agent" = "HyroMusic-Desktop-Setup" }
        $release = Invoke-RestMethod -Uri $apiUrl -Headers $headers -Method Get
        foreach ($asset in $release.assets) {
            # Pick standard x86_64 (not v3, not aarch64, not i686)
            if ($asset.name -like "mpv-dev-x86_64-*.7z" -and $asset.name -notlike "*v3*") {
                $downloadUrl = $asset.browser_download_url
                $assetName = $asset.name
                Write-Host "Found build from $repo`: $assetName" -ForegroundColor Green
                break
            }
        }
        if ($downloadUrl) { break }
    } catch {
        Write-Warning "Could not fetch release info from $repo`: $_"
    }
}

if (-not $downloadUrl) {
    Write-Error "Failed to find a suitable mpv-dev-x86_64 build. Please manually download libmpv-2.dll and place it in $targetDir."
    exit 1
}

$tempArchive = Join-Path ([System.IO.Path]::GetTempPath()) $assetName
Write-Host "Downloading $assetName..." -ForegroundColor Yellow
Write-Host "URL: $downloadUrl"

try {
    [System.Net.ServicePointManager]::SecurityProtocol = [System.Net.SecurityProtocolType]::Tls12 -bor [System.Net.SecurityProtocolType]::Tls13
    $webClient = New-Object System.Net.WebClient
    $webClient.Headers.Add("User-Agent", "HyroMusic-Desktop-Setup")
    $webClient.DownloadFile($downloadUrl, $tempArchive)
} catch {
    Write-Error "Failed to download mpv development archive: $_"
    exit 1
}

Write-Host "Extracting libmpv to $targetDir..." -ForegroundColor Yellow
$extracted = $false

if ($sevenZip) {
    # Extract only DLLs into target directory
    $extractOutput = & $sevenZip e "$tempArchive" "-o$targetDir" "*.dll" -r -y
    if ($LASTEXITCODE -eq 0) {
        $extracted = $true
    } else {
        Write-Warning "7-Zip extraction returned exit code $LASTEXITCODE"
    }
}

if (-not $extracted) {
    # Try tar.exe
    if (Get-Command tar -ErrorAction SilentlyContinue) {
        try {
            $extractTemp = Join-Path ([System.IO.Path]::GetTempPath()) "mpv_extracted_$([System.Guid]::NewGuid().ToString('N'))"
            New-Item -ItemType Directory -Path $extractTemp -Force | Out-Null
            & tar.exe -xf "$tempArchive" -C "$extractTemp"
            Get-ChildItem -Path $extractTemp -Recurse -Filter "*.dll" | ForEach-Object {
                Copy-Item -Path $_.FullName -Destination $targetDir -Force
            }
            Remove-Item -Path $extractTemp -Recurse -Force -ErrorAction SilentlyContinue
            $extracted = $true
        } catch {
            Write-Warning "tar.exe extraction failed: $_"
        }
    }
}

# Clean up temp archive
Remove-Item -Path $tempArchive -Force -ErrorAction SilentlyContinue

# Verify DLL presence and handle naming
if (-not (Test-Path $targetDll)) {
    $altDll = Join-Path $targetDir "mpv-2.dll"
    if (Test-Path $altDll) {
        Copy-Item -Path $altDll -Destination $targetDll -Force
        Write-Host "Copied mpv-2.dll to libmpv-2.dll" -ForegroundColor Green
    }
}

if (Test-Path $targetDll) {
    $finalSize = (Get-Item $targetDll).Length
    Write-Host "SUCCESS! libmpv-2.dll is installed in $targetDir ($([math]::Round($finalSize / 1MB, 2)) MB)." -ForegroundColor Green
} else {
    Write-Error "Extraction finished, but libmpv-2.dll was not found in $targetDir. Please extract it manually."
    exit 1
}

