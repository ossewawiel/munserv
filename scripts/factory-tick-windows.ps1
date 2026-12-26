# Runs one factory tick (scripts/factory-tick.sh) inside WSL and keeps Windows awake until it ends.
# A PC that woke for a scheduled task goes back to sleep after a few minutes, also in the middle of a run.
# scripts/install-factory-tick-windows.ps1 copies this file and registers the task that starts it.
param(
    [Parameter(Mandatory)][string]$Distro,
    [Parameter(Mandatory)][string]$Repo
)
$ErrorActionPreference = 'Stop'

Add-Type -Namespace MunServ -Name Power -MemberDefinition @'
[DllImport("kernel32.dll")] public static extern uint SetThreadExecutionState(uint esFlags);
'@
$continuous = [uint32]2147483648 # ES_CONTINUOUS: the request holds until it is withdrawn
$systemRequired = [uint32]1      # ES_SYSTEM_REQUIRED: no sleep; the screen may still go off

$exitCode = 1
[void][MunServ.Power]::SetThreadExecutionState($continuous -bor $systemRequired)
try {
    & "$env:SystemRoot\System32\wsl.exe" -d $Distro -- bash "$Repo/scripts/factory-tick-wsl.sh"
    $exitCode = $LASTEXITCODE
}
finally {
    [void][MunServ.Power]::SetThreadExecutionState($continuous)
}
exit $exitCode
