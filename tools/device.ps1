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
# A test run holds its locks for about 6 minutes, and about 40 with a rerun (issue 59).
$LockMinutes = if ($Action -eq 'test') { 45 } else { 5 }
$BootMinutes = 5
$StopMinutes = 1
# Gradle prints nothing while the tests run, so this must be well above the whole test phase.
$SilenceMinutes = 15
# A well device answers in about 50 ms, even mid-run.
$AnswerSeconds = 10

if (-not $Device) { $Device = if ($Action -eq 'test') { $TestEmulator } else { $SharedEmulator } }
# The AVD behind $Device, or none for the phone.
$Avd = @{ $SharedEmulator = $SharedAvd; $TestEmulator = $TestAvd }[$Device]

# Locks live outside the repo: the device lock so sessions in other folders share it, the
# folder lock so `gradlew clean` cannot delete it. A lock is an open file handle, so Windows
# frees it when the process ends, even if killed.
$DeviceLockPath = Join-Path ([IO.Path]::GetTempPath()) "any-device-$Device.lock"
# Runs on two devices from one folder share build/ and its test results (issue 58).
$folderHash = [Security.Cryptography.SHA256]::Create().ComputeHash([Text.Encoding]::UTF8.GetBytes($RepoRoot.ToLowerInvariant()))
$folderHash = [BitConverter]::ToString($folderHash, 0, 8).Replace('-', '').ToLowerInvariant()
$FolderLockPath = Join-Path ([IO.Path]::GetTempPath()) "any-folder-$folderHash.lock"

function Read-LockHolder($path) {
    try {
        $reader = New-Object IO.StreamReader ([IO.File]::Open($path, 'Open', 'Read', 'ReadWrite'))
        $holder = $reader.ReadToEnd()
        $reader.Dispose()
        if ($holder) { return $holder }
    } catch {}
    'another session'
}

# $what names the thing locked, for the messages. $holder is written to the file, so a
# waiting session can say who it waits for.
function Enter-Lock($path, $what, $holder) {
    $deadline = (Get-Date).AddMinutes($LockMinutes)
    $shown = $null
    while ($true) {
        try {
            $lock = [IO.File]::Open($path, 'OpenOrCreate', 'ReadWrite', 'Read')
            $bytes = [Text.Encoding]::UTF8.GetBytes("$holder (process $PID, since $(Get-Date -Format s))")
            $lock.SetLength(0)
            $lock.Write($bytes, 0, $bytes.Length)
            $lock.Flush()
            return $lock
        } catch {
            $other = Read-LockHolder $path
            if ((Get-Date) -gt $deadline) {
                throw "Gave up after $LockMinutes minutes. $what is still in use by $other."
            }
            if ($other -ne $shown) {
                Write-Host "Waiting for $what. In use by $other."
                $shown = $other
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

# Another AVD may hold the serial, such as one started from Android Studio (issue 57).
# Nothing on the serial is fine: that is how a start begins.
function Assert-OwnAvd {
    $found = (adb -s $Device emu avd name 2>$null | Select-Object -First 1 | Out-String).Trim()
    if ($found -and $found -ne $Avd) {
        throw "$Device is $found, not $Avd. Leaving $found running. Stop it, or ask the human, then try again."
    }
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
    Assert-OwnAvd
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
    $deadline = (Get-Date).AddMinutes($BootMinutes)
    # The loop runs here, in PowerShell. A loop sent as a quoted script through adb shell
    # loses its quotes in Windows PowerShell 5.1 (issue 27).
    while ((adb -s $Device shell getprop sys.boot_completed 2>$null | Out-String).Trim() -ne '1') {
        if ($starter -and $starter.HasExited -and $starter.ExitCode -ne 0) {
            throw "$Avd did not start: the start command exited with code $($starter.ExitCode)."
        }
        if ((Get-Date) -gt $deadline) { throw "$Device did not finish booting within $BootMinutes minutes." }
        Start-Sleep -Seconds 2
    }
    if ($Avd) { Assert-OwnAvd }
}

# A new emulator will not start while the old one still holds the AVD.
function Wait-EmulatorGone($minutes) {
    $deadline = (Get-Date).AddMinutes($minutes)
    while (Test-EmulatorRunning) {
        if ((Get-Date) -gt $deadline) { return $false }
        Start-Sleep -Seconds 1
    }
    $true
}

function Stop-Emulator {
    Assert-OwnAvd
    Write-Host "Stopping $Device."
    adb -s $Device emu kill 2>$null | Out-Null
    if (Wait-EmulatorGone $StopMinutes) { return }
    # Each test run cold-boots the test emulator, so ending it loses nothing. The shared one
    # may hold another session's work.
    if ($Avd -ne $TestAvd) {
        throw "$Device did not stop within $StopMinutes minute. Ask the human to close $Avd."
    }
    Write-Host "$Device did not stop within $StopMinutes minute. Ending its process."
    Get-EmulatorProcess | ForEach-Object { Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue }
    if (-not (Wait-EmulatorGone 1)) { throw "$Device did not stop, even after ending its process." }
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

$folderLock = $null
$deviceLock = $null
$failed = $true
try {
    # Folder first, then device, always in that order, so two runs cannot each hold the
    # lock the other waits for.
    if ($Action -eq 'test') { $folderLock = Enter-Lock $FolderLockPath "this folder ($RepoRoot)" "test on $Device" }
    $deviceLock = Enter-Lock $DeviceLockPath $Device $RepoRoot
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
    $failed = $false
} finally {
    try {
        # It frees 3 to 4 GB, and the next run cold-boots it anyway. Without the device
        # lock, the emulator may be another run's.
        if ($deviceLock -and $Device -eq $TestEmulator -and (Test-EmulatorRunning)) { Stop-Emulator }
    } catch {
        # A throw here would replace the run's own error.
        if (-not $failed) { throw }
        Write-Warning "Could not stop ${Device}: $_"
    } finally {
        if ($deviceLock) { $deviceLock.Dispose() }
        if ($folderLock) { $folderLock.Dispose() }
    }
}
