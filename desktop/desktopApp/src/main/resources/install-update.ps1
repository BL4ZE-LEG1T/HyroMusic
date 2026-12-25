# Installs a downloaded Hyro Music update after the app has closed, then opens the app again.
# Written and started by the app itself (UpdateInstaller.kt).
param(
    [Parameter(Mandatory)][string]$Msi,
    [Parameter(Mandatory)][string]$Sha256,
    [Parameter(Mandatory)][string]$Exe,
    [Parameter(Mandatory)][string]$Folder,
    [Parameter(Mandatory)][string]$Website
)
$ErrorActionPreference = 'Stop'
$result = 'failed'
try {
    # Tells the app that it can close now.
    Set-Content -LiteralPath (Join-Path $Folder 'started.txt') -Value 'ok' -Encoding ASCII

    function Get-Running { @(Get-Process -Name ([IO.Path]::GetFileNameWithoutExtension($Exe)) -ErrorAction SilentlyContinue | Where-Object { $_.Path -eq $Exe }) }
    for ($i = 0; $i -lt 120 -and (Get-Running).Count -gt 0; $i++) { Start-Sleep -Milliseconds 250 }
    if ((Get-Running).Count -gt 0) { $result = 'running'; return }

    # Checked again here, because the file could have changed since the app looked at it. Kept open
    # for reading until the installer is done, so that nothing can replace it in between.
    $file = [IO.File]::Open($Msi, 'Open', 'Read', 'Read')
    try {
        $sha = [Security.Cryptography.SHA256]::Create()
        $actual = -join ($sha.ComputeHash($file) | ForEach-Object { $_.ToString('x2') })
        if ($actual -ne $Sha256) { $result = 'checksum'; return }

        $home_ = (Split-Path -Parent $Exe).TrimEnd('\')
        $log = Join-Path $Folder 'installer.log'
        $options = "/i `"$Msi`" /passive /norestart INSTALLDIR=`"$home_`" /l* `"$log`""
        for ($try = 0; $try -lt 6; $try++) {
            # Waits for the installer only; Start-Process -Wait would also wait for everything it starts.
            $installer = [Diagnostics.Process]::Start("$env:SystemRoot\System32\msiexec.exe", $options)
            $installer.WaitForExit()
            $code = $installer.ExitCode
            # 1618: another installation is running.
            if ($code -ne 1618) { break }
            Start-Sleep -Seconds 10
        }
        $result = if ($code -in 0, 1641, 3010) { 'ok' } else { "$code" }
    } finally { $file.Dispose() }
} catch {
    $result = 'failed'
} finally {
    Set-Content -LiteralPath (Join-Path $Folder 'result.txt') -Value $result -Encoding ASCII
    if (Test-Path -LiteralPath $Exe) {
        Start-Process -FilePath $Exe -WorkingDirectory (Split-Path -Parent $Exe)
    } else {
        # A failed installation leaves the old version alone (see safe-upgrade.ps1), so this should never happen.
        Add-Type -AssemblyName System.Windows.Forms
        [void][Windows.Forms.MessageBox]::Show("The update didn't finish. Your library and login are safe. Download Hyro Music again from the website that opens now.", 'Hyro Music')
        Start-Process $Website
    }
}
