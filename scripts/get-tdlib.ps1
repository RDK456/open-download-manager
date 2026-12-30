# Fetches TDLib, built from official source by .github/workflows/tdlib.yml, into tdlib/.
# The artifacts expire after 90 days: run that workflow again when they have.
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot
$repo = 'RDK456/open-download-manager'
$run = gh run list --repo $repo --workflow tdlib.yml --status success --limit 1 --json databaseId --jq '.[0].databaseId'
if (-not $run) { throw 'No successful tdlib.yml run' }
$work = Join-Path ([IO.Path]::GetTempPath()) "tdlib-$run"
if (Test-Path $work) { Remove-Item $work -Recurse -Force }
gh run download $run --repo $repo --dir $work
if ($LASTEXITCODE -ne 0) { throw 'Download failed: the artifacts may have expired' }
Expand-Archive "$work\tdlib-android\tdlib.zip" "$work\android"
$to = "$root\tdlib"
New-Item -ItemType Directory -Force "$to\java\org\drinkless\tdlib", "$to\windows", "$to\android" | Out-Null
Copy-Item "$work\tdlib-windows\java\org\drinkless\tdlib\*.java" "$to\java\org\drinkless\tdlib" -Force
Copy-Item "$work\tdlib-windows\tdlib\bin\tdjni.dll" "$to\windows" -Force
Copy-Item "$work\android\tdlib\libs\*" "$to\android" -Recurse -Force
Remove-Item $work -Recurse -Force
Write-Host "TDLib is in $to"
