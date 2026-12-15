# Run in a separate terminal; Ctrl+C stops the foreground service.
$ErrorActionPreference = 'Stop'
$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot '../..')).Path
$portable = Join-Path $repoRoot '.local-data/ollama-runtime/ollama.exe'
$installed = Get-Command ollama -ErrorAction SilentlyContinue
if (Test-Path -LiteralPath $portable) { $ollamaBinary = $portable }
elseif ($installed) { $ollamaBinary = $installed.Source }
else { throw 'Ollama fehlt. Offizieller Download: https://ollama.com/download/windows' }
$env:OLLAMA_HOST = '127.0.0.1:11434'
$env:OLLAMA_MODELS = Join-Path $repoRoot '.local-data/ollama-models'
Write-Host 'Ollama nur lokal auf http://127.0.0.1:11434. Beenden mit Strg+C.'
& $ollamaBinary serve
exit $LASTEXITCODE
