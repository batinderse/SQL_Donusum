# Creates a shortcut on the current user's Desktop that points to the project's run.bat
# Run this script from PowerShell (may require ExecutionPolicy change):
#   powershell -ExecutionPolicy Bypass -File create_desktop_shortcut.ps1

$projectRoot = Split-Path -Parent $MyInvocation.MyCommand.Definition
$batPath = Join-Path $projectRoot 'run.bat'

if (-not (Test-Path $batPath)) {
    Write-Error "run.bat bulunamadi: $batPath"
    exit 1
}

$desktop = [Environment]::GetFolderPath('Desktop')
$linkPath = Join-Path $desktop 'JSON-SQL Converter.lnk'

$wsh = New-Object -ComObject WScript.Shell
$shortcut = $wsh.CreateShortcut($linkPath)
$shortcut.TargetPath = $batPath
$shortcut.WorkingDirectory = Split-Path $batPath
$shortcut.WindowStyle = 1
# Optional: set an icon if you have one in the project
# $shortcut.IconLocation = Join-Path $projectRoot 'icon.ico'
$shortcut.Description = "JSON → SQL Converter (click to run)"
$shortcut.Save()

Write-Output "Kısayol oluşturuldu: $linkPath"
