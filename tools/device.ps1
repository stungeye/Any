<#
.SYNOPSIS
Gets a device ready for device tests, taking turns with other sessions.

.EXAMPLE
.\tools\device.ps1 ready
Starts the emulator if it is not running, and returns once Android has booted.

.EXAMPLE
.\tools\device.ps1 restart
Stops the emulator, cold-boots it, and returns once Android has booted.

.EXAMPLE
.\tools\device.ps1 ready -Device 38231FDJG00136
Returns once the phone is attached and booted.
#>
param(
    [Parameter(Mandatory)][ValidateSet('ready', 'restart')][string]$Action,
    [string]$Device = 'emulator-5554'
)

$Emulator = 'emulator-5554'
$Avd = 'Medium_Phone_API_36.1'
$WaitMinutes = 5

# One lock per device, outside the repo, so sessions in other folders share it.
# The lock is an open file handle, so Windows frees it when the process ends, even if killed.
$LockPath = Join-Path ([IO.Path]::GetTempPath()) "any-device-$Device.lock"

function Read-LockHolder {
    try {
        $reader = New-Object IO.StreamReader ([IO.File]::Open($LockPath, 'Open', 'Read', 'ReadWrite'))
        $holder = $reader.ReadToEnd()
        $reader.Dispose()
        if ($holder) { return $holder }
    } catch {}
    'another session'
}

function Enter-DeviceLock {
    $deadline = (Get-Date).AddMinutes($WaitMinutes)
    $shown = $null
    while ($true) {
        try {
            $lock = [IO.File]::Open($LockPath, 'OpenOrCreate', 'ReadWrite', 'Read')
            $folder = Split-Path $PSScriptRoot
            $bytes = [Text.Encoding]::UTF8.GetBytes("$folder (process $PID, since $(Get-Date -Format s))")
            $lock.SetLength(0)
            $lock.Write($bytes, 0, $bytes.Length)
            $lock.Flush()
            return $lock
        } catch {
            $holder = Read-LockHolder
            if ((Get-Date) -gt $deadline) {
                throw "Gave up after $WaitMinutes minutes. $Device is still in use by $holder."
            }
            if ($holder -ne $shown) {
                Write-Host "Waiting for $Device. In use by $holder."
                $shown = $holder
            }
            Start-Sleep -Seconds 5
        }
    }
}

function Test-Attached {
    # Native stderr is dropped: "not found" is an answer here, not an error.
    (adb -s $Device get-state 2>$null) -eq 'device'
}

# True while the emulator runs, even before adb lists it as a device.
function Test-EmulatorRunning {
    [bool](Get-CimInstance Win32_Process -Filter "Name LIKE 'qemu-system%'" |
        Where-Object { $_.CommandLine -like "*$Avd*" })
}

function Get-BootId {
    (adb -s $Device shell cat /proc/sys/kernel/random/boot_id 2>$null | Out-String).Trim()
}

function Start-Emulator([switch]$Cold) {
    $arguments = @('emulator', 'start')
    if ($Cold) { $arguments += '--cold' }
    $arguments += $Avd
    Write-Host "Starting $Avd$(if ($Cold) { ' (cold boot)' })."
    # Detached, so this script owns the wait and its time limit.
    $starter = Start-Process android -ArgumentList $arguments -WindowStyle Hidden -PassThru -ErrorAction Stop
    $null = $starter.Handle # Without the handle, ExitCode stays empty in PowerShell 5.1.
    $starter
}

function Wait-Booted($starter) {
    $deadline = (Get-Date).AddMinutes($WaitMinutes)
    # The loop runs here, in PowerShell. A loop sent as a quoted script through adb shell
    # loses its quotes in Windows PowerShell 5.1 (issue 27).
    while ((adb -s $Device shell getprop sys.boot_completed 2>$null | Out-String).Trim() -ne '1') {
        if ($starter -and $starter.HasExited -and $starter.ExitCode -ne 0) {
            throw "The emulator did not start: android emulator start exited with code $($starter.ExitCode)."
        }
        if ((Get-Date) -gt $deadline) { throw "$Device did not finish booting within $WaitMinutes minutes." }
        Start-Sleep -Seconds 2
    }
}

function Stop-Emulator {
    Write-Host "Stopping $Device."
    adb -s $Device emu kill 2>$null | Out-Null
    $deadline = (Get-Date).AddMinutes(1)
    # A new emulator will not start while the old one still holds the AVD.
    while (Test-EmulatorRunning) {
        if ((Get-Date) -gt $deadline) { throw "$Device did not stop within 1 minute." }
        Start-Sleep -Seconds 1
    }
}

if ($Action -eq 'restart' -and $Device -ne $Emulator) {
    throw "restart works only on the emulator ($Emulator), not $Device."
}

$lock = Enter-DeviceLock
try {
    $starter = $null
    if ($Action -eq 'restart') {
        if (Test-EmulatorRunning) { Stop-Emulator }
        $starter = Start-Emulator -Cold
    } elseif ($Device -eq $Emulator) {
        if (-not (Test-EmulatorRunning)) { $starter = Start-Emulator }
    } elseif (-not (Test-Attached)) {
        throw "$Device is not attached. Connect it, unlock it, and allow USB debugging."
    }
    Wait-Booted $starter
    Write-Host "$Device is ready. Boot ID: $(Get-BootId)"
} finally {
    $lock.Dispose()
}
