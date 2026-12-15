param(
    [string]$Pdf,
    [string]$Pages = '1-2',
    [string]$Model = 'qwen3.5:4b-q4_K_M',
    [string]$Python
)
$ErrorActionPreference = 'Stop'
$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot '../..')).Path
if (-not $Pdf) { $Pdf = Join-Path $repoRoot 'output/pdf/smart10-unterrichtsbeispiel.pdf' }
$pythonArgs = @()
$localPythonFile = Join-Path $repoRoot '.local-data/ollama-smart10-python.txt'
if (-not $Python -and (Test-Path -LiteralPath $localPythonFile)) {
    $Python = (Get-Content -LiteralPath $localPythonFile -Raw).Trim()
}
if (-not $Python) {
    $launcher = Get-Command py -ErrorAction SilentlyContinue
    $interpreter = Get-Command python -ErrorAction SilentlyContinue
    if ($launcher) { $Python = $launcher.Source; $pythonArgs = @('-3') }
    elseif ($interpreter -and $interpreter.Source -notmatch 'Microsoft[\\/]WindowsApps[\\/]python.exe$') { $Python = $interpreter.Source }
    else { throw 'Python 3.11+ installieren oder den Interpreter mit -Python angeben. Siehe README.' }
}
if (-not (Test-Path -LiteralPath $Python)) { throw "Python nicht gefunden: $Python. Bitte -Python angeben." }
& $Python @pythonArgs (Join-Path $PSScriptRoot 'smart10_ollama.py') generate --pdf $Pdf --pages $Pages --model $Model
exit $LASTEXITCODE
