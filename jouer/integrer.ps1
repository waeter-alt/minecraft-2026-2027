# Fait entrer le travail terminé d'une branche dans la version que Duncan lance par son raccourci.
#
#   powershell -ExecutionPolicy Bypass -File jouer\integrer.ps1 feature/x [fix/y ...]
#
# En cas de conflit : le résoudre dans ce dossier, commiter, relancer avec les branches restantes.
# Ensuite : vérifier que ça compile (cd mod ; ./gradlew classes processResources) si le jeu est fermé.
param([Parameter(Mandatory, ValueFromRemainingArguments)][string[]]$Branches)

$racine = Split-Path $PSScriptRoot -Parent
Set-Location $racine
git checkout -q jouer
if ($LASTEXITCODE -ne 0) { throw 'Impossible de revenir sur la branche jouer.' }

function Lire-Mondes {
    $h = @{}
    (Get-Content 'mod\env\saves.json' -Raw -Encoding UTF8 | ConvertFrom-Json).saves | ForEach-Object { $h[$_.name] = $_.sha256 }
    $h
}
$avant = Lire-Mondes

foreach ($b in $Branches) {
    git merge --no-ff -m "Jouer : intègre $b" $b
    if ($LASTEXITCODE -ne 0) { throw "Conflit avec $b : à résoudre dans $racine, puis commiter." }
}

# Un monde publié a changé : l'ancienne copie est rangée, le prochain lancement installe la nouvelle
$apres = Lire-Mondes
foreach ($nom in $apres.Keys) {
    $dossier = "mod\run\client\saves\$nom"
    if ($avant[$nom] -and $avant[$nom] -ne $apres[$nom] -and (Test-Path $dossier)) {
        New-Item -ItemType Directory -Force 'mod\run\client\saves-old' | Out-Null
        try {
            Move-Item $dossier "mod\run\client\saves-old\$nom.$(Get-Date -Format yyyyMMdd-HHmmss)" -ErrorAction Stop
            Write-Host "Monde « $nom » mis à jour (ancienne copie dans saves-old)."
        } catch {
            Write-Warning "Monde « $nom » ouvert dans le jeu : à mettre à jour plus tard (syncEnv -PresetSave=`"$nom`")."
        }
    }
}
git log --oneline -$($Branches.Count) --first-parent
