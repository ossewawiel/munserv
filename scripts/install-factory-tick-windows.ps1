# Registers the factory tick as a Windows scheduled task that runs in WSL (no administrator needed).
# scripts/install-factory-tick.sh calls it from WSL with the hours of tick.env; do not run it by hand.
#
# The task is switched off unless -OnSchedule is given: the owner starts each run. It never wakes the PC and never
# runs two ticks at once. It runs while you are logged in, also behind a locked screen.
param(
    [Parameter(Mandatory)][string]$Distro,
    [Parameter(Mandatory)][string]$Repo,
    [Parameter(Mandatory)][ValidateRange(0, 23)][int]$FirstHour,
    [Parameter(Mandatory)][ValidateRange(0, 23)][int]$LastHour,
    [Parameter(Mandatory)][ValidateRange(1, 24)][int]$EveryHours,
    [switch]$OnSchedule
)
$ErrorActionPreference = 'Stop'
$taskName = 'MunServ factory tick'

# A copy on the Windows disk: the task must be able to start while WSL is still down.
$starterDir = Join-Path $env:LOCALAPPDATA 'munserv-factory'
New-Item -ItemType Directory -Force $starterDir | Out-Null
$starter = Join-Path $starterDir 'factory-tick-windows.ps1'
Copy-Item -Force (Join-Path $PSScriptRoot 'factory-tick-windows.ps1') $starter

$action = New-ScheduledTaskAction -Execute "$env:SystemRoot\System32\conhost.exe" -Argument (
    "--headless `"$env:SystemRoot\System32\WindowsPowerShell\v1.0\powershell.exe`" -NoProfile -NonInteractive " +
    "-ExecutionPolicy Bypass -File `"$starter`" -Distro $Distro -Repo `"$Repo`"")

# One trigger for each start of the day: simpler to read in Task Scheduler than a repetition.
$triggers = for ($hour = $FirstHour; $hour -le $LastHour; $hour += $EveryHours) {
    New-ScheduledTaskTrigger -Daily -At ([datetime]::Today.AddHours($hour))
}
$settings = New-ScheduledTaskSettingsSet -StartWhenAvailable -MultipleInstances IgnoreNew `
    -ExecutionTimeLimit (New-TimeSpan -Hours 6) -AllowStartIfOnBatteries -DontStopIfGoingOnBatteries `
    -Disable:(-not $OnSchedule)

Register-ScheduledTask -TaskName $taskName -Action $action -Trigger $triggers -Settings $settings -Force `
    -Description 'Builds ready MunServ stories in WSL. See "Factory tick" in the README of munserv.' | Out-Null
$state = (Get-ScheduledTask -TaskName $taskName).State
Write-Output "Installed the Windows task '$taskName' (${FirstHour}:00 to ${LastHour}:00, every $EveryHours hours): $state."
