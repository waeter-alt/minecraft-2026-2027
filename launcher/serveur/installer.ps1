<#
.SYNOPSIS
  Installe ou met a jour le serveur de L'Interregne dans un dossier (Windows, Java 21).

.DESCRIPTION
  A relancer tel quel pour chaque mise a jour : il ne refait que ce qui manque ou a change.
   1. NeoForge 21.1.268 (version figee du projet), si absent ;
   2. les mods serveur du pack des joueurs (packwiz, cote serveur seulement) ;
   3. les configs de ce dossier (config/, user_jvm_args.txt ; server.properties seulement s'il manque) ;
   4. le monde Couronne_vacante (release env-saves), seulement s'il n'existe pas encore :
      un monde deja joue n'est jamais ecrase.
  L'EULA reste a accepter a la main (eula.txt, eula=true).

.EXAMPLE
  .\installer.ps1 -Dossier C:\ServeurInterregne
#>
param(
    [Parameter(Mandatory = $true)][string]$Dossier,
    [string]$PackUrl = 'https://raw.githubusercontent.com/waeter-alt/minecraft-2026-2027/main/launcher/pack/pack.toml',
    [string]$SavesUrl = 'https://raw.githubusercontent.com/waeter-alt/minecraft-2026-2027/main/mod/env/saves.json',
    [string]$Monde = 'Couronne_vacante'
)
$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'
$neo = '21.1.268'
$kit = $PSScriptRoot
New-Item -ItemType Directory -Force $Dossier | Out-Null
$Dossier = (Resolve-Path $Dossier).Path

# Par cmd : sous Windows PowerShell 5.1, "2>&1" sur java leve une erreur fatale avec ErrorActionPreference = Stop
$javaVersion = (cmd /c 'java -version 2>&1' | Out-String)
if ($javaVersion -notmatch 'version "21') { throw "Java 21 requis (java -version dit : $($javaVersion.Trim()))" }

Push-Location $Dossier
try {
    # 1. NeoForge
    if (-not (Test-Path "libraries\net\neoforged\neoforge\$neo")) {
        Write-Host "NeoForge $neo : installation"
        $inst = "neoforge-$neo-installer.jar"
        Invoke-WebRequest "https://maven.neoforged.net/releases/net/neoforged/neoforge/$neo/$inst" -OutFile $inst
        & java -jar $inst --installServer | Out-Null
        if ($LASTEXITCODE -ne 0) { throw "L'installeur NeoForge a echoue" }
        Remove-Item $inst, "$inst.log" -ErrorAction SilentlyContinue
    } else { Write-Host "NeoForge $neo : deja la" }

    # 2. Mods serveur du pack
    if (-not (Test-Path 'packwiz-installer-bootstrap.jar')) {
        Invoke-WebRequest 'https://github.com/packwiz/packwiz-installer-bootstrap/releases/latest/download/packwiz-installer-bootstrap.jar' -OutFile 'packwiz-installer-bootstrap.jar'
    }
    Write-Host "Mods : synchro avec $PackUrl"
    & java -jar packwiz-installer-bootstrap.jar -g -s server $PackUrl
    if ($LASTEXITCODE -ne 0) { throw "packwiz n'a pas pu installer les mods" }

    # 3. Configs
    New-Item -ItemType Directory -Force 'config' | Out-Null
    Copy-Item (Join-Path $kit 'config\*') 'config' -Recurse -Force
    Copy-Item (Join-Path $kit 'user_jvm_args.txt') . -Force
    if (-not (Test-Path 'server.properties')) { Copy-Item (Join-Path $kit 'server.properties') . }

    # 4. Monde
    if (-not (Test-Path "$Monde\level.dat")) {
        $save = (Invoke-RestMethod $SavesUrl).saves | Where-Object { $_.name -eq $Monde }
        if (-not $save) { throw "Monde $Monde absent de $SavesUrl" }
        $zip = "$Monde.zip"
        Write-Host "Monde $Monde : telechargement ($([math]::Round($save.size / 1MB)) Mo)"
        Invoke-WebRequest $save.url -OutFile $zip
        if ((Get-FileHash $zip -Algorithm SHA256).Hash.ToLowerInvariant() -ne $save.sha256) { throw "Hash incorrect pour $zip" }
        Expand-Archive $zip -DestinationPath . -Force
        Remove-Item $zip
    } else { Write-Host "Monde $Monde : deja la, garde tel quel" }
} finally { Pop-Location }

Write-Host ''
Write-Host "Pret. Accepter l'EULA (eula.txt : eula=true) au premier lancement, puis demarrer avec run.bat."
