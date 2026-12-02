<#
.SYNOPSIS
Reads the screen of a device and taps by text, for the smoke test.

.EXAMPLE
.\tools\screen.ps1 texts
Lists each text and content description on screen, with its bounds.

.EXAMPLE
.\tools\screen.ps1 tap "Add provider"
Taps the first element whose text or content description is exactly "Add provider".
#>
param(
    [Parameter(Mandatory)][ValidateSet('texts', 'tap')][string]$Action,
    [string]$Text,
    # Which match to tap, from 1, when the text is on screen more than once.
    [int]$Index = 1,
    [string]$Device = 'emulator-5554'
)

function Read-Screen {
    # The first dump after the screen changes sometimes has no root node, so try twice.
    foreach ($try in 1..2) {
        adb -s $Device shell uiautomator dump /sdcard/ui.xml | Out-Null
        $dump = (adb -s $Device shell cat /sdcard/ui.xml) -join "`n"
        if ($dump -like '<?xml*') { return [xml]$dump }
    }
    throw 'Could not read the screen.'
}

function Get-Label($node) {
    if ($node.text) { $node.text } else { $node.'content-desc' }
}

$nodes = (Read-Screen).SelectNodes('//node') | Where-Object { Get-Label $_ }

if ($Action -eq 'texts') {
    $nodes | ForEach-Object { '{0}  {1}' -f (Get-Label $_), $_.bounds }
    return
}

$matched = @($nodes | Where-Object { (Get-Label $_) -ceq $Text })
if ($matched.Count -lt $Index) { throw "Not on screen: '$Text' (match $Index)." }
$numbers = [regex]::Matches($matched[$Index - 1].bounds, '\d+') | ForEach-Object { [int]$_.Value }
$x = [int](($numbers[0] + $numbers[2]) / 2)
$y = [int](($numbers[1] + $numbers[3]) / 2)
adb -s $Device shell input tap $x $y
