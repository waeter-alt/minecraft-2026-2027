# Lance la dernière version du jeu (branche locale « jouer »), sans Claude ni jeton.
# Si la dernière version ne compile pas, lance la dernière qui a démarré (tag « jouer-ok »).

$ErrorActionPreference = 'Continue'
$racine = Split-Path $PSScriptRoot -Parent
$mod = Join-Path $racine 'mod'
$journal = Join-Path $PSScriptRoot 'dernier-lancement.log'
$erreurs = Join-Path $PSScriptRoot 'dernier-lancement-erreurs.log'
$Host.UI.RawUI.WindowTitle = 'Kodistan - lancement'
[Console]::OutputEncoding = [Text.Encoding]::UTF8

function Attendre-Et-Quitter([int]$code) {
    Write-Host ''
    Read-Host 'Appuie sur Entrée pour fermer' | Out-Null
    exit $code
}

$verrou = New-Object System.Threading.Mutex($false, 'Kodistan-Jouer')
try { $libre = $verrou.WaitOne(0) } catch [System.Threading.AbandonedMutexException] { $libre = $true }
if (-not $libre) {
    Write-Host 'Le jeu est déjà en cours de lancement ou ouvert.' -ForegroundColor Yellow
    Start-Sleep 4
    exit 0
}

# Lancé depuis l'Explorateur : fenêtre visible, son, souris normale
$env:INTERREGNE_ARRIERE_PLAN = '0'
if (-not $env:JAVA_HOME) {
    $jdk = Get-ChildItem "$env:ProgramFiles\Eclipse Adoptium\jdk-21*" -Directory -ErrorAction SilentlyContinue | Select-Object -Last 1
    if ($jdk) { $env:JAVA_HOME = $jdk.FullName }
}

Set-Location $racine
git checkout -q jouer 2>$null
Write-Host ''
Write-Host '  KODISTAN - dernière version' -ForegroundColor Yellow
Write-Host ''
Write-Host '  Derniers ajouts :' -ForegroundColor Cyan
git -c i18n.logOutputEncoding=utf-8 log -6 --first-parent --date=format:'%d/%m %Hh%M' --format='    %ad  %s' |
    ForEach-Object { $_ -replace 'Jouer : intègre ', '' }

# Branches qui ont du travail récent pas encore dans cette version
$enAttente = git for-each-ref --no-merged jouer --format='%(committerdate:unix) %(refname:short)' refs/heads |
    ForEach-Object { $d, $b = $_ -split ' ', 2; if ([long]$d -gt 1797102000 -and $b -notlike 'worktree-*') { $b } }
if ($enAttente) {
    Write-Host ''
    Write-Host '  Pas encore dans cette version (chantiers en cours) :' -ForegroundColor DarkYellow
    $enAttente | ForEach-Object { Write-Host "    $_" -ForegroundColor DarkYellow }
}

Set-Location $mod
function Compiler {
    Write-Host ''
    Write-Host '  Préparation du jeu... (1 à 3 minutes)' -ForegroundColor Cyan
    & .\gradlew.bat classes processResources --console=plain -q *> $journal
    return $LASTEXITCODE -eq 0
}

if (-not (Compiler)) {
    git rev-parse -q --verify refs/tags/jouer-ok *> $null
    if ($LASTEXITCODE -ne 0) {
        Get-Content $journal -Tail 25
        Write-Host "  Le jeu ne compile pas. Détail : $journal" -ForegroundColor Red
        Attendre-Et-Quitter 1
    }
    Write-Host '  La toute dernière version a une erreur : je lance la précédente qui marchait.' -ForegroundColor Red
    Write-Host "  À signaler à Claude : $journal" -ForegroundColor Red
    Copy-Item $journal (Join-Path $PSScriptRoot 'erreur-de-compilation.log') -Force
    git checkout -q --detach jouer-ok
    if (-not (Compiler)) { Get-Content $journal -Tail 25; Attendre-Et-Quitter 1 }
}

Write-Host ''
Write-Host '  Démarrage de Minecraft...' -ForegroundColor Cyan
Write-Host '  NE FERME PAS cette fenêtre : elle se réduit toute seule, et le jeu s''arrête avec elle.' -ForegroundColor Yellow

$p = Start-Process -FilePath (Join-Path $mod 'gradlew.bat') -ArgumentList 'runClient', '--console=plain' `
    -WorkingDirectory $mod -NoNewWindow -PassThru -RedirectStandardOutput $journal -RedirectStandardError $erreurs
$null = $p.Handle

$demarre = $false
while (-not $p.HasExited) {
    Start-Sleep -Seconds 2
    if (-not $demarre -and (Select-String -Path $journal -Pattern 'Sound engine started' -Quiet)) {
        $demarre = $true
        git -C $racine tag -f jouer-ok HEAD *> $null
        Add-Type -Name Fenetre -Namespace Kodistan -MemberDefinition '[DllImport("kernel32.dll")] public static extern System.IntPtr GetConsoleWindow(); [DllImport("user32.dll")] public static extern bool ShowWindow(System.IntPtr h, int n);'
        [Kodistan.Fenetre]::ShowWindow([Kodistan.Fenetre]::GetConsoleWindow(), 6) | Out-Null
    }
}

if (-not $demarre) {
    Get-Content $erreurs -Tail 25
    Write-Host "  Le jeu n'a pas démarré. Détail : $journal" -ForegroundColor Red
    Attendre-Et-Quitter 1
}
exit 0
