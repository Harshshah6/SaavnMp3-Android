#Requires -Version 5.1
<#
.SYNOPSIS
  One-run launcher for testing the app with the Android Auto
  Desktop Head Unit (DHU) emulator and a real phone over USB.

  Run it from your own terminal (not from an AI session, which cannot
  keep the DHU window alive):

    powershell -ExecutionPolicy Bypass -File .\run-dhu.ps1

  Optional: -Serial <phone-serial>  (default 7f0866e)
            -CheckOnly              (run all checks, do not launch DHU)
#>
[CmdletBinding()]
param(
  [string]$Serial = '7f0866e',
  [switch]$CheckOnly
)

$ErrorActionPreference = 'Stop'

$SdkRoot = Join-Path $env:LOCALAPPDATA 'Android\Sdk'
$Adb     = Join-Path $SdkRoot 'platform-tools\adb.exe'
$Dhu     = Join-Path $SdkRoot 'extras\google\auto\desktop-head-unit.exe'
$DhuDir  = Split-Path $Dhu

function Say-Step([string]$Msg) { Write-Host "`n==> $Msg" -ForegroundColor Cyan }
function Say-Ok([string]$Msg)   { Write-Host "  [OK] $Msg" -ForegroundColor Green }
function Say-Bad([string]$Msg)  { Write-Host "  [!!] $Msg" -ForegroundColor Red }

Write-Host @'

==============================================================
 PHONE CHECKLIST (the script cannot do these -- do them now):
  1. Android Auto settings > tap Version 10x (developer mode on)
  2. 3-dot menu > Developer settings > Start head unit server
     (leave its notification showing)
  3. Phone plugged into this PC, USB mode = File transfer
  4. Accept the "Allow USB debugging?" prompt if shown
==============================================================

'@ -ForegroundColor Yellow

# 1. PC tools exist
Say-Step 'Checking PC tools ...'
if (-not (Test-Path $Adb)) { Say-Bad "adb not found: $Adb"; exit 1 }
Say-Ok 'adb found'
if (-not (Test-Path $Dhu)) { Say-Bad "DHU not found: $Dhu"; exit 1 }
Say-Ok 'DHU found'

# 2. Phone visible and authorized over ADB
Say-Step 'Looking for the phone ...'
$devices = & $Adb devices | Select-String '^(?<s>\S+)\s+device\s*$' |
  ForEach-Object { $_.Matches[0].Groups['s'].Value } | Where-Object { $_ -ne '' }
$phone = if ($devices -contains $Serial) {
  $Serial
} else {
  $devices | Where-Object { $_ -notlike 'adb-*' } | Select-Object -First 1
}
if (-not $phone) {
  Say-Bad 'No authorized USB phone found on ADB.'
  Write-Host '  Fix: enable USB debugging, set USB mode to File transfer,'
  Write-Host '  accept the RSA prompt, try another cable/port. Raw output:'
  & $Adb devices
  exit 1
}
Say-Ok "phone on ADB: $phone"
if ($phone -ne $Serial) { Write-Host "  (note: using $phone instead of default $Serial)" }

# 3. Port forward phone:5277 -> PC:5277
Say-Step 'Setting up port forward (phone:5277 -> PC:5277) ...'
& $Adb -s $phone forward tcp:5277 tcp:5277 | Out-Null
$fw = & $Adb forward --list | Select-String ([regex]::Escape($phone))
if (-not $fw) { Say-Bad 'forward did not stick, aborting.'; exit 1 }
Say-Ok $fw.Line.Trim()

# 4. Head unit server actually listening on the phone?
Say-Step 'Checking head unit server on the phone ...'
function Test-HeadUnitServer {
  $ss = & $Adb -s $phone shell 'ss -ltn 2>/dev/null' 2>$null
  if ($ss | Select-String ':5277') { return $true }
  $tcp = & $Adb -s $phone shell 'cat /proc/net/tcp /proc/net/tcp6 2>/dev/null' 2>$null
  return ($null -ne ($tcp | Select-String '1491'))
}
while (-not (Test-HeadUnitServer)) {
  Say-Bad 'Phone port 5277 is closed: head unit server is NOT running.'
  Write-Host '  On the phone: Android Auto > Developer settings > Start head unit server.' -ForegroundColor Yellow
  $ans = Read-Host '  Press Enter to re-check, or Q to quit'
  if ($ans -match '^[qQ]') { exit 1 }
}
Say-Ok 'head unit server listening on phone:5277'

if ($CheckOnly) {
  Write-Host ''
  Write-Host 'All checks passed. Run without -CheckOnly to launch the DHU.' -ForegroundColor Green
  exit 0
}

# 5. Launch the emulator
Say-Step 'Launching Desktop Head Unit ...'
Start-Process -FilePath $Dhu -WorkingDirectory $DhuDir
Say-Ok 'DHU launched -- pick your app in its window to test browse + Now Playing.'
Write-Host '  If it sits on "connecting", allow localhost:5277 through the PC firewall.' -ForegroundColor Yellow
