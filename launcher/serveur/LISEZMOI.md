# Serveur de L'Interrègne (V1) : mode d'emploi pour Luca

Ce dossier monte le serveur du test multijoueur V1 : NeoForge **21.1.268**, les mods serveur du pack des joueurs, les configs du projet et le monde **Couronne_vacante** (cité impériale et donjons déjà en place).

## Installer (une fois)

Il faut **Java 21** (`java -version` doit dire 21).

**Sur un PC Windows** (le tien ou celui qui fait tourner le serveur), depuis ce dossier, dans PowerShell :

```powershell
.\installer.ps1 -Dossier C:\ServeurInterregne
```

Le script installe NeoForge, les mods, les configs et le monde (1,5 Go à télécharger). Ensuite :

1. Ouvre `C:\ServeurInterregne\eula.txt` (il apparaît au premier lancement) et mets `eula=true`.
2. Lance `run.bat`. Le serveur est prêt quand la console affiche `Done (…s)!`.
3. Dans la console : `op <ton pseudo>`.
4. Ouvre les ports `25565/TCP` (jeu) et `24454/UDP` (chat vocal).

**Chez un hébergeur (FTP seulement)** : lance le même script sur ton PC, puis envoie tout le dossier obtenu en FTP à la racine du serveur. Dans le panneau de l'hébergeur, choisis NeoForge **21.1.268** et Java 21, et règle « nom du monde » sur `Couronne_vacante` si le panneau le demande.

## Lancer

`run.bat`, et c'est tout. Les joueurs passent par le launcher, puis Multijoueur, puis l'adresse du serveur.

## Mettre à jour

Quand Duncan annonce une nouvelle version : arrête le serveur, relance `.\installer.ps1 -Dossier C:\ServeurInterregne` depuis un dossier du dépôt à jour, redémarre.

- Les mods et les configs suivent.
- Le monde n'est jamais remplacé : la partie continue.
- Chez un hébergeur, renvoie en FTP les dossiers `mods/` et `config/`.

Les joueurs n'ont rien à faire : leur launcher se met à jour tout seul au lancement. Si le serveur a une version d'avance ou de retard sur leur pack, il les refuse : mets toujours le serveur à jour en même temps que le pack.

**Une seule fois pour la V1, côté joueurs** : le mod demande NeoForge 21.1.268, et le launcher installé avant le 24/12 est en 21.1.216. Deux façons de corriger : retélécharger le launcher depuis le site, ou dans Prism, clic droit sur l'instance, Modifier, Version, NeoForge, « Changer de version », 21.1.268.

## Si ça coince

- **Un joueur est refusé à la connexion** (« mismatched mod » ou registres) : le serveur et le pack n'ont pas les mêmes mods. Relance `installer.ps1`, et le joueur relance son launcher.
- **Repartir d'un monde neuf** : supprime le dossier `Couronne_vacante`, puis relance le script.
- **Rejouer avec les réglages de production** au lieu des timers courts du test : supprime `config/interregne-server.toml` et redémarre.

## Contenu du dossier

| Fichier | Rôle |
|---|---|
| `installer.ps1` | Installation et mise à jour. |
| `config/` | Configs serveur du projet (copie de `mod/env/config`, sans les réglages client). `interregne-server.toml` est le profil de test : chantiers de 5 à 15 s, guerre et routes rapides, trésor de départ 500. `minecolonies-server.toml` coupe les raids de barbares et la commande d'officier pour les joueurs. |
| `server.properties` | Monde `Couronne_vacante`, comptes Microsoft (`online-mode=true`), PvP, vol autorisé, 10 joueurs. |
| `user_jvm_args.txt` | 6 Go de mémoire. Monte à 8 Go si la machine a 16 Go ou plus. |
