<#
.SYNOPSIS
Gets a device ready and runs the device tests on it, taking turns with other sessions.

.EXAMPLE
.\tools\device.ps1 setup
Makes the test emulator's AVD if it is missing. Run once per PC.

.EXAMPLE
.\tools\device.ps1 ready
Starts the shared emulator if it is not running, and returns once Android has booted.

.EXAMPLE
.\tools\device.ps1 restart
Stops the shared emulator, cold-boots it, and returns once Android has booted.

.EXAMPLE
.\tools\device.ps1 ready -Device 38231FDJG00136
Returns once the phone is attached and booted.

.EXAMPLE
.\tools\device.ps1 test
Cold-boots the test emulator, runs every module's device tests on it, and stops it. Fails
unless tests ran and the emulator stayed up.

.EXAMPLE
.\tools\device.ps1 test -Class AppListTest
Runs one device test class in :app. A name without a package is taken to be in com.stungeye.any.

.EXAMPLE
.\tools\device.ps1 test -Device emulator-5554
Runs the device tests on the shared emulator, starting it if it is not running.
#>
param(
    [Parameter(Mandatory)][ValidateSet('setup', 'ready', 'restart', 'test')][string]$Action,
    # By default, test uses the test emulator, and ready and restart the shared one.
    [string]$Device,
    [string]$Class
)

# For demos and the smoke test. Other sessions may be using it.
$SharedEmulator = 'emulator-5554'
$SharedAvd = 'Medium_Phone_API_36.1'
# For test only. Left running, it slows down and crashes (issue 55), so each run cold-boots it
# and stops it after.
$TestPort = 5556
$TestEmulator = "emulator-$TestPort"
$TestAvd = 'Any_Test'
$TestImage = 'system-images/android-37.0/google_atd/x86_64'
$Sdk = Join-Path $env:LOCALAPPDATA 'Android\Sdk'
$AvdHome = Join-Path $HOME '.android\avd'
$RepoRoot = Split-Path $PSScriptRoot
$WaitMinutes = 5
# Gradle prints nothing while the tests run, so this must be well above the whole test phase.
$SilenceMinutes = 15
# A well device answers in about 50 ms, even mid-run.
$AnswerSeconds = 10

if (-not $Device) { $Device = if ($Action -eq 'test') { $TestEmulator } else { $SharedEmulator } }
# The AVD behind $Device, or none for the phone.
$Avd = @{ $SharedEmulator = $SharedAvd; $TestEmulator = $TestAvd }[$Device]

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
            $bytes = [Text.Encoding]::UTF8.GetBytes("$RepoRoot (process $PID, since $(Get-Date -Format s))")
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

# Found while the emulator runs, even before adb lists it as a device.
function Get-EmulatorProcess {
    Get-CimInstance Win32_Process -Filter "Name LIKE 'qemu-system%'" |
        Where-Object { $_.CommandLine -like "*$Avd*" }
}

function Test-EmulatorRunning {
    [bool](Get-EmulatorProcess)
}

function Get-BootId {
    (adb -s $Device shell cat /proc/sys/kernel/random/boot_id 2>$null | Out-String).Trim()
}

# A stuck device still answers getprop, but its activity manager does not (issue 51).
function Test-Responsive {
    $info = New-Object Diagnostics.ProcessStartInfo 'adb', "-s $Device shell am get-current-user"
    $info.UseShellExecute = $false
    $info.RedirectStandardOutput = $true
    $info.RedirectStandardError = $true
    $adb = [Diagnostics.Process]::Start($info)
    $answer = $adb.StandardOutput.ReadToEndAsync()
    $null = $adb.StandardError.ReadToEndAsync()
    if (-not $adb.WaitForExit($AnswerSeconds * 1000)) {
        $adb.Kill()
        return $false
    }
    $answer.Wait(1000) -and $answer.Result.Trim() -match '^\d+$'
}

# Changes if the device reboots. A snapshot start keeps the emulator's boot ID,
# so the emulator's Windows process ID is part of it too. A crashed system_server
# restarts without a reboot, so its start count is part of it as well.
function Get-DeviceRun {
    $bootId = Get-BootId
    if (-not $bootId) { $bootId = 'none (not reachable)' }
    $starts = (adb -s $Device shell getprop sys.system_server.start_count 2>$null | Out-String).Trim()
    $run = "boot ID $bootId, system_server start $starts"
    if ($Avd) {
        $process = Get-EmulatorProcess
        $processId = if ($process) { $process.ProcessId } else { 'none' }
        $run += ", emulator process $processId"
    }
    $run
}

function Start-Emulator([switch]$Cold) {
    if ($Avd -eq $TestAvd) {
        # `android emulator start` takes the first free port, which is the shared emulator's
        # when that one is stopped. With no snapshot, every start is a cold boot.
        $program = Join-Path $Sdk 'emulator\emulator.exe'
        $arguments = @('-avd', $Avd, '-port', $TestPort, '-no-window', '-no-snapshot', '-no-boot-anim', '-no-audio')
        Write-Host "Starting $Avd (cold boot, no window)."
    } else {
        $program = 'android'
        $arguments = @('emulator', 'start')
        if ($Cold) { $arguments += '--cold' }
        $arguments += $Avd
        Write-Host "Starting $Avd$(if ($Cold) { ' (cold boot)' })."
    }
    # Detached, so this script owns the wait and its time limit.
    $starter = Start-Process $program -ArgumentList $arguments -WindowStyle Hidden -PassThru -ErrorAction Stop
    $null = $starter.Handle # Without the handle, ExitCode stays empty in PowerShell 5.1.
    $starter
}

function Wait-Booted($starter) {
    $deadline = (Get-Date).AddMinutes($WaitMinutes)
    # The loop runs here, in PowerShell. A loop sent as a quoted script through adb shell
    # loses its quotes in Windows PowerShell 5.1 (issue 27).
    while ((adb -s $Device shell getprop sys.boot_completed 2>$null | Out-String).Trim() -ne '1') {
        if ($starter -and $starter.HasExited -and $starter.ExitCode -ne 0) {
            throw "$Avd did not start: the start command exited with code $($starter.ExitCode)."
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

function Restart-Emulator {
    if (Test-EmulatorRunning) { Stop-Emulator }
    Wait-Booted (Start-Emulator -Cold)
}

# No script downloads the image: it is about 900 MB, so a person decides when.
function Assert-TestImage {
    if (Test-Path (Join-Path $Sdk "$TestImage\system.img")) { return }
    throw "The test emulator's system image is missing. Ask the human, then install it once (about 900 MB):`n  android sdk install $TestImage`nThen run .\tools\device.ps1 setup."
}

# The settings the spike for issue 55 tested: no Play Store, 4 GB of RAM, 4 cores, host GPU.
function Install-TestAvd {
    Assert-TestImage
    $folder = Join-Path $AvdHome "$TestAvd.avd"
    $files = [ordered]@{
        (Join-Path $AvdHome "$TestAvd.ini") = @(
            'avd.ini.encoding=UTF-8'
            "path=$folder"
            "path.rel=avd\$TestAvd.avd"
            'target=android-37.0'
        )
        (Join-Path $folder 'config.ini') = @(
            "AvdId=$TestAvd"
            'PlayStore.enabled=false'
            'abi.type=x86_64'
            'avd.ini.displayname=Any Test'
            'avd.ini.encoding=UTF-8'
            'disk.dataPartition.size=6G'
            'fastboot.forceColdBoot=yes'
            'fastboot.forceFastBoot=no'
            'hw.accelerometer=yes'
            'hw.audioInput=no'
            'hw.battery=yes'
            'hw.camera.back=none'
            'hw.camera.front=none'
            'hw.cpu.arch=x86_64'
            'hw.cpu.ncore=4'
            'hw.dPad=no'
            'hw.device.manufacturer=Generic'
            'hw.device.name=medium_phone'
            'hw.gps=no'
            'hw.gpu.enabled=yes'
            'hw.gpu.mode=host'
            'hw.initialOrientation=portrait'
            'hw.keyboard=yes'
            'hw.lcd.density=420'
            'hw.lcd.height=2400'
            'hw.lcd.width=1080'
            'hw.mainKeys=no'
            'hw.ramSize=4096'
            'hw.sdCard=no'
            'hw.trackBall=no'
            "image.sysdir.1=$($TestImage.Replace('/', '\'))\"
            'runtime.network.latency=none'
            'runtime.network.speed=full'
            'showDeviceFrame=no'
            'tag.display=Google APIs ATD'
            'tag.id=google_atd'
            'target=android-37.0'
            'vm.heapSize=512'
        )
    }
    foreach ($path in $files.Keys) {
        if (Test-Path $path) { continue }
        $null = New-Item -ItemType Directory -Force (Split-Path $path)
        Set-Content $path $files[$path] -Encoding ASCII
        Write-Host "Wrote $path."
    }
    Write-Host "$TestAvd is set up. .\tools\device.ps1 test runs on it."
}

function Assert-TestAvd {
    Assert-TestImage
    if (-not (Test-Path (Join-Path $AvdHome "$TestAvd.ini"))) {
        throw "The test emulator's AVD, $TestAvd, is missing. Run .\tools\device.ps1 setup once."
    }
}

function Get-ResultFiles($module) {
    $folder = Join-Path $RepoRoot "$module\build\outputs\androidTest-results\connected\debug"
    Get-ChildItem $folder -Filter 'TEST-*.xml' -ErrorAction SilentlyContinue
}

# Returns the modules whose connectedDebugAndroidTest task ran, Gradle's exit code, and
# whether Gradle was stopped for printing nothing for $SilenceMinutes.
function Invoke-Gradle {
    $arguments = @('--console=plain')
    if ($Class) {
        $fullName = if ($Class.Contains('.')) { $Class } else { "com.stungeye.any.$Class" }
        $arguments += ':app:connectedDebugAndroidTest', "-Pandroid.testInstrumentationRunnerArguments.class=$fullName"
    } else {
        $arguments += 'connectedDebugAndroidTest'
    }
    # A process, not a pipeline, so it can be stopped when it goes silent.
    $info = New-Object Diagnostics.ProcessStartInfo 'cmd.exe', "/c .\gradlew.bat $arguments 2>&1"
    $info.WorkingDirectory = $RepoRoot
    $info.UseShellExecute = $false
    $info.RedirectStandardOutput = $true
    $info.EnvironmentVariables['ANDROID_SERIAL'] = $Device # Otherwise Gradle tests on every attached device.
    $gradle = [Diagnostics.Process]::Start($info)
    $ran = @()
    $silent = $false
    $lastLine = Get-Date
    $read = $gradle.StandardOutput.ReadLineAsync()
    while ($true) {
        if ($read.Wait(1000)) {
            $line = $read.Result
            if ($null -eq $line) { break }
            $lastLine = Get-Date
            Write-Host $line
            if ($line -match '^> Task :(\w+):connectedDebugAndroidTest') { $ran += $Matches[1] }
            $read = $gradle.StandardOutput.ReadLineAsync()
        } elseif ($gradle.HasExited) {
            # A Gradle daemon this run started keeps the output open, so its end may never come.
            break
        } elseif (((Get-Date) - $lastLine).TotalMinutes -ge $SilenceMinutes) {
            Write-Host "Gradle printed nothing for $SilenceMinutes minutes. Stopping it."
            taskkill /PID $gradle.Id /T /F 2>$null | Out-Null
            $silent = $true
            break
        }
    }
    $exitCode = $null
    if (-not $silent) {
        $gradle.WaitForExit()
        $exitCode = $gradle.ExitCode
    }
    , @($ran | Select-Object -Unique)
    $exitCode
    $silent
}

# The tests go on running on the device after Gradle is stopped.
function Stop-DeviceTests {
    $apps = adb -s $Device shell ps -A -o NAME 2>$null |
        Where-Object { $_ -like 'com.stungeye.*' } |
        ForEach-Object { ($_ -split ':')[0].Trim() } |
        Select-Object -Unique
    foreach ($app in $apps) {
        Write-Host "Stopping $app on $Device."
        adb -s $Device shell am force-stop $app 2>$null | Out-Null
    }
}

# Throws if the tests fail. Returns why, if the device may be to blame.
function Invoke-DeviceTests {
    # Old results could pass a run that wrote none.
    Get-ChildItem $RepoRoot -Directory | ForEach-Object { Get-ResultFiles $_.Name } | Remove-Item
    $before = Get-DeviceRun
    $ran, $exitCode, $silent = Invoke-Gradle
    if ($silent) {
        $problem = "Gradle printed nothing for $SilenceMinutes minutes"
        if (Test-Responsive) {
            Stop-DeviceTests
            throw "$problem, so the run was stopped. $Device still answers, so a test may be stuck. If this happens again, run .\tools\device.ps1 restart, then test again."
        }
        return "$problem, and $Device did not answer within $AnswerSeconds s"
    }
    $after = Get-DeviceRun
    if ($after -ne $before) {
        return "$Device restarted during the run, so its results cannot be trusted. Before: $before. After: $after"
    }
    if (-not $ran) { throw 'No connectedDebugAndroidTest task ran. See the Gradle output above.' }

    $problems = @()
    $total = 0
    foreach ($module in $ran) {
        $files = @(Get-ResultFiles $module)
        if (-not $files) {
            $problems += "${module} wrote no TEST-*.xml"
            continue
        }
        $tests = 0
        $failed = 0
        foreach ($file in $files) {
            $suites = ([xml](Get-Content $file.FullName -Raw)).testsuites
            $tests += [int]$suites.tests
            $failed += [int]$suites.failures + [int]$suites.errors
        }
        Write-Host "${module}: $tests tests, $failed failed."
        if ($tests -eq 0) { $problems += "${module} ran 0 tests" }
        $total += $tests
    }
    if ($exitCode -ne 0) { throw "Gradle failed with exit code $exitCode. See the output above." }
    if ($problems) { throw "The run is not a pass: $($problems -join ', ')." }
    Write-Host "Device tests passed: $total tests on $Device, which stayed up ($after)."
}

# A stuck or crashed test emulator is cold-booted, once. Any other device may be in use
# for something else, so the script leaves it alone.
function Test-Device {
    for ($try = 1; ; $try++) {
        $problem = if (Test-Responsive) { Invoke-DeviceTests } else { "$Device did not answer within $AnswerSeconds s" }
        if (-not $problem) { return }
        if ($Device -ne $TestEmulator) { throw "$problem. Check $Device, then test again." }
        if ($try -eq 2) { throw "$problem, even after a cold boot. Tell the human." }
        Write-Host "$problem. Cold-booting $Device, then running the tests once more."
        Restart-Emulator
    }
}

if ($Action -eq 'setup') {
    Install-TestAvd
    return
}
if ($Action -eq 'restart' -and $Device -ne $SharedEmulator) {
    throw "restart works only on the shared emulator ($SharedEmulator), not $Device."
}
if ($Action -eq 'ready' -and $Device -eq $TestEmulator) {
    throw "ready does not work on the test emulator ($TestEmulator). test starts and stops it itself."
}
if ($Class -and $Action -ne 'test') {
    throw '-Class works only with test.'
}
if ($Device -eq $TestEmulator) { Assert-TestAvd }

$lock = Enter-DeviceLock
try {
    if ($Action -eq 'restart' -or $Device -eq $TestEmulator) {
        Restart-Emulator
    } else {
        $starter = $null
        if ($Device -eq $SharedEmulator) {
            if (-not (Test-EmulatorRunning)) { $starter = Start-Emulator }
        } elseif (-not (Test-Attached)) {
            throw "$Device is not attached. Connect it, unlock it, and allow USB debugging."
        }
        Wait-Booted $starter
    }
    if ($Action -eq 'test') {
        Test-Device
    } else {
        Write-Host "$Device is ready. Boot ID: $(Get-BootId)"
    }
} finally {
    try {
        # It frees 3 to 4 GB, and the next run cold-boots it anyway.
        if ($Device -eq $TestEmulator -and (Test-EmulatorRunning)) { Stop-Emulator }
    } finally {
        $lock.Dispose()
    }
}
