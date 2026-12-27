$ErrorActionPreference = 'Stop'
$root = Join-Path $PSScriptRoot 'app/src/main/java/com/family/medicinereminder'
$test = Join-Path $PSScriptRoot 'tests/ReminderScheduleTest.java'
$classes = Join-Path $PSScriptRoot ('build/tests-' + [guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Force -Path $classes | Out-Null
$sources = @('Medicine.java', 'ReminderSchedule.java', 'ReminderCountdown.java', 'FollowUpSchedule.java', 'AlarmEvent.java') |
    ForEach-Object { Join-Path $root $_ }
& javac --release 8 -encoding UTF-8 -d $classes @sources $test
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
& java -cp $classes com.family.medicinereminder.ReminderScheduleTest
exit $LASTEXITCODE
