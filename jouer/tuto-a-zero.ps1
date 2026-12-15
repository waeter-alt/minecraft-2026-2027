# Remet le monde du tutoriel à neuf : joueur jamais venu, terrain vierge, tutoriel depuis le début.
#
#   powershell -ExecutionPolicy Bypass -File jouer\tuto-a-zero.ps1
#
# Copie un monde neuf gardé de côté (mod/run/tuto-modele). Il n'est refabriqué (serveur, quelques minutes) que s'il
# manque ou si le fabricant du monde a changé. L'ancienne partie est rangée dans saves-old (les 3 dernières).

$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [Text.Encoding]::UTF8
$racine = Split-Path $PSScriptRoot -Parent
$mod = Join-Path $racine 'mod'
$nom = 'Tuto_premiere_connexion'
$monde = Join-Path $mod "run\client\saves\$nom"
$anciens = Join-Path $mod 'run\client\saves-old'
$modele = Join-Path $mod 'run\tuto-modele'
$marque = "$modele.version"

function Ranger-Monde {
    if (-not (Test-Path $monde)) { return }
    $verrou = Join-Path $monde 'session.lock'
    if (Test-Path $verrou) {
        try { [IO.File]::Open($verrou, 'Open', 'ReadWrite', 'None').Close() }
        catch {
            Write-Host 'Le monde tuto est ouvert : dans le jeu, Échap puis « Sauvegarder et quitter », et relance la commande.' -ForegroundColor Yellow
            exit 1
        }
    }
    New-Item -ItemType Directory -Force $anciens | Out-Null
    [IO.Directory]::Move($monde, (Join-Path $anciens "$nom.$(Get-Date -Format yyyyMMdd-HHmmss)"))
    Get-ChildItem $anciens -Directory -Filter "$nom.2*" | Sort-Object Name -Descending | Select-Object -Skip 3 |
        Remove-Item -Recurse -Force
}

$version = git -C $racine log -1 --format=%H -- mod/tools/tuto_world.sh mod/src/main/java/fr/kodistan/interregne/dev/TutorielScenario.java
$aRefaire = -not (Test-Path (Join-Path $modele 'level.dat')) -or -not (Test-Path $marque) -or (Get-Content $marque) -ne $version

if (-not $aRefaire) {
    Ranger-Monde
    Copy-Item $modele $monde -Recurse
} else {
    $jeu = New-Object System.Threading.Mutex($false, 'Kodistan-Jouer')
    try { $ferme = $jeu.WaitOne(0) } catch [System.Threading.AbandonedMutexException] { $ferme = $true }
    if (-not $ferme) {
        Write-Host 'Le tutoriel a changé, il faut refabriquer le monde : ferme le jeu et relance la commande.' -ForegroundColor Yellow
        exit 1
    }
    $bash = Join-Path $env:ProgramFiles 'Git\bin\bash.exe'
    if (-not (Test-Path $bash)) { throw "Git Bash introuvable : $bash" }
    Ranger-Monde
    Write-Host 'Fabrication d''un monde tuto neuf (quelques minutes)...' -ForegroundColor Cyan
    Set-Location $mod
    & $bash tools/tuto_world.sh
    if ($LASTEXITCODE -ne 0) { throw 'La fabrication a échoué (détail ci-dessus). L''ancienne partie est dans saves-old.' }
    if (Test-Path $modele) { Remove-Item $modele -Recurse -Force }
    Copy-Item $monde $modele -Recurse
    Set-Content $marque $version
}

Write-Host "Monde tuto remis à neuf. Dans le jeu : Solo, puis $nom." -ForegroundColor Green
