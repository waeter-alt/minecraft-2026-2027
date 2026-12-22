# Conception du chantier /oneshot `arenes-retours-3` (révision 2, après critiques)

Référence : fiche `.claude/oneshot/arenes-retours-3/fiche.md` (16 critères). Ce document dit comment chaque critère sera codé, quels fichiers il touche, ce qui peut casser et comment on le prouve. Écrit par lecture du code, des `.nbt` et du jar `donjon` ; la crue du Feu a été simulée en Python sur `feu.nbt`. Rien n'a été compilé ni lancé.

Les chemins sont donnés depuis la racine du worktree. `J/` = `mod/src/main/java/fr/kodistan/interregne/`, `R/` = `mod/src/main/resources/`.

## 0. Points à signaler avant de coder

Aucun critère n'est impossible. Choix pris faute de réponse, tous réversibles, à remonter en questions :

1. **Critère 7, le boost se perd.** « Tout cristal visible en jeu devient un cœur » et « un seul bonus de soin » : les cristaux bleus et violets (boost : recharges raccourcies, Vitesse 4 s) deviennent des cœurs, cet effet disparaît des socles.
2. **Critère 7, les cœurs des morts deviennent bien plus forts** : 4 PV aujourd'hui, 10 PV et toute la faim ensuite.
3. **Critère 12, « y 65-89 ».** Le sol de jeu du Feu est à y 86 : une lave à 89 noierait la surface. Sommet à y 78 (réglable).
4. **Critère 12, règle ajoutée** : pendant la crue, un joueur sous la lave (ou sans rive) est recraché par l'évent le plus proche (§12).
5. **Critère 15** : en arène fermée, le socle doré reste en plus du coffre.
6. **Critère 4** : les bruits des objets lancés (grenade, fumigène, foudre, perle) restent vanilla, classés « matière ».
7. **Critère 11.** Solas ignore les effets vanilla : il faut un effet d'écran à nous qui lit la profondeur. Faisabilité sous Iris non prouvée d'avance, repli prévu (§11).

Ce que les captures montrent, vérifié dans le code :
- les « trous de propulsion » (capture 1) sont les **cheminées** du Feu (`gimmick.cheminees` de `feu.json`, 4 boîtes 2×2 de y 65 à 89) ;
- les « cristaux » sont les modèles flottants des socles (`arena_crystal_small` cyan, `arena_crystal_large` violet, `arena_life_shard` rouge) et l'entité `arena_life_shard` au sol. Les points d'ancrage `donjon:ancrage` sont des cibles rondes, pas des cristaux.

### Critiques de la révision 1

Vérifiées une à une, **aucune n'est écartée** : crue inopérante avec `plan()` (reproduit : couches gardées 728 et 751, puis 0 de y 67 à 78), noyade sans sortie, horloge de la crue, double délai du coffre, pièges sous les zones de largage, fichiers oubliés des cœurs, son de capture des Abysses, outils placés trop tard, `runPilote1` sans monde, clés de son non classées, documentation de référence sans propriétaire, son de bouclier, hauteurs de lecture, colline de la Forge noyée. Une précision : la solution « faire naître le coffre avec `beam = 0` » ne suffit pas telle quelle, `tickDrop` jetterait un largage sans caisse (§15).

## 1. Fondations communes (T1)

Les fichiers partagés sont écrits **une seule fois** par T1.

| Ajout | Fichiers |
|---|---|
| Réglages (serveur) : `arena.hearts.goldPercentSmall` 8, `goldPercentLarge` 25 ; `arena.feu.floodTop` 78, `floodLayerTicks` 40 ; `arena.abysses.capeSwimFactor` 1.5 | `J/Config.java` |
| Toutes les clés de langue nouvelles (fr, en) : sous-titres, familles, « SEXTUPLÉ », aide `/essai` | `R/assets/interregne/lang/*.json` |
| Toutes les clés de sons nouvelles, sur des sons vanilla en attendant T4 : `arene.coeur`, `coeur_or`, `ramassage.*`, `coffre.fissure`, `coffre.sortie`, `roue.tic`, `roue.verrou`, `roue.recompense`, une clé par appel en dur remplacé (§4) | `R/assets/interregne/sounds.json`, `J/arena/ArenaSounds.java` |
| **`arene.bouclier.brise` repointé tout de suite** vers un son qui n'évoque pas la casse (`minecraft:block.beacon.deactivate`), sans attendre T4 | `sounds.json` |
| Remplacement des `SoundEvents.*` d'événement, d'objectif, de kill et de bonus appelés en dur (liste §4) | `J/arena/ArenaKO.java`, `ArenaTraps.java`, `J/arena/gimmick/{Abysses,Croissant,Feu,Piege,Portes,Tenebres}Gimmick.java`, `J/client/arena/gimmick/TenebresFx.java` |
| Hauteur de lecture : tout appel d'une clé « à remplacer » avec un pitch hors de [0,8 ; 1,25] passe à 1,0 (préavis d'éruption 0,45, maelström 0,5, touche et tonnerre 1,7 à 2,0, atterrissage du largage 0,6, jungle, etc. ; la montée de la série de kills, voulue, reste) | mêmes fichiers, plus `J/client/arena/HitMarkerHud.java`, `J/arena/ArenaAirdrops.java`, `J/arena/gimmick/JungleGimmick.java` |
| Particule de panache `interregne:arena_plume` (vie, taille, couleur RGB ; monte sans s'arrêter, pleine luminosité, envoyée en `force`) pour les critères 2, 6 et 15. `arena_smoke` n'est pas touchée | nouveaux `J/arena/ArenaPlume{Options,Parts}.java`, `J/client/arena/parts/ArenaPlumeParticle.java`, `R/assets/interregne/particles/arena_plume.json` |
| Hauteur d'un faisceau : `PedestalBeam.height(BlockGetter, BlockPos, max)` (critères 5, 8, 15) | nouveau `J/arena/block/PedestalBeam.java` |
| Objectifs : `hauteur` ajoutée aux détails envoyés (tout ce que le rendu des zones doit lire) ; volutes `hillParticles` retirées ; crochet `ArenaGimmick.submerged(level, pos)` (faux par défaut) : une colline n'est jamais posée sur une case noyée, **et une colline déjà active que la lave recouvre se déplace aussitôt** (la position `(-1, 67, -1)` de la Forge est sous la crue) | `J/arena/objective/ArenaObjectives.java`, `J/arena/gimmick/ArenaGimmick.java` |
| Classes de captures vides inscrites (`SoundShots`, `ZoneShots`, `HeartShots`, `PickupFxShots`, `GaugeShots`, `WheelShots`, `DarknessShots`) | `J/client/dev/arena/ArenaShots.java` + nouveaux fichiers |
| **Règles changées**, écrites d'après ce document dans la doc de référence (cœurs et `lifeShardHealth`, crue du Feu, coffre des arènes fermées, noir de la Panne, zones, faisceaux, jauge, multi-éliminations) ; index des retours 3 | `mod/docs/arenes-gameplay.md`, `mod/docs/arenes-retours-3/index.md` |

Les nouvelles classes client s'inscrivent par `@EventBusSubscriber` : aucune tâche n'édite `ArenaClientParts` ni `ArenaRegistries`.

## 2. Critère 1 : boucles musicales

**État** : `ZoneMusicInstance(looping = true)` rejoue le fichier entier. Les 7 morceaux sont dans `mod/run/client/interregne/musiques/` (2 min 37 à 4 min 53), tous en `"stream": true` (donc `getStream` est bien appelé). `SoundInstance.getStream(SoundBufferLibrary, Sound, boolean)` existe dans NeoForge 21.1.216 ; `JOrbisAudioStream.readAll()` décode un Ogg entier en PCM 16 bits.

**Analyse** (`mod/tools/boucles_musique.py`, numpy + soundfile seulement) :
- enveloppe d'attaques par flux spectral (`numpy.rfft`), tempo par autocorrélation (80 à 200 BPM, contrôlé contre les valeurs de `musiques.md`), phase de la grille, temps fort de mesure par la phase sur 4 qui porte le plus de basses ;
- début de boucle : première barre de mesure après l'intro ; fin : dernière barre avant l'outro ou le fondu ; la paire retenue est un **nombre entier de mesures** dont les 4 mesures qui suivent la fin ressemblent le plus aux 4 mesures qui suivent le début ;
- calage à l'échantillon par corrélation à ±20 ms ; fondu à puissance constante de 30 à 80 ms ;
- sortie : `R/assets/interregne/music_loops.json` : par `music.arene.<nom>` : `sha256` du fichier analysé, `sampleRate`, `loopStart`, `loopEnd`, `crossfade`, `bpm`, `bars`.

**Contrôle du raccord** (`--verifier`, code 1 si un morceau échoue ; seuils relatifs aux barres naturelles du même morceau) :
1. saut d'échantillon à la jonction rendue ≤ 99e centile des sauts du morceau ;
2. rapport d'énergie avant/après (200 ms) entre le 5e et le 95e centile des barres naturelles ;
3. distance de spectre (log) ≤ 75e centile des barres naturelles ;
4. longueur de boucle = entier de mesures à 10 ms près.

Il écrit les extraits (5 s avant + 5 s après, tels que joués) dans `.claude/oneshot/arenes-retours-3/boucles/`, hors git, et un tableau des 7 résultats.

**Lecture** :
- `J/client/music/LoopedPcm.java` (pur) : PCM + points → `read(n)` : intro une fois, puis `[loopStart, loopEnd)` sans fin ; la queue `[loopEnd − X, loopEnd)` est mêlée en puissance constante à `[loopStart − X, loopStart)` ;
- `LoopedAudioStream implements AudioStream` ;
- `ZoneMusicInstance.getStream` : points présents **et** `sha256` identique → décodage complet en tâche de fond puis `LoopedAudioStream` ; sinon comportement actuel avec un avertissement. Environ 30 à 55 Mo pour le seul morceau en cours, libérés à l'arrêt.

Volume, fondus d'entrée et de sortie, `ClientMusic` et thème de la cité inchangés. **Aucun `.ogg` modifié, rien de publié.** Doc : `mod/docs/musiques.md`.

**Preuves** : script et tableau ; JUnit `LoopedPcmTest` (signal en rampe : échantillons exacts de part et d'autre de la jonction, gains du fondu, plusieurs tours, canaux entrelacés) ; JUnit : chaque piste d'arène a des points dont le `sha256` est celui de son `.pw.toml` ; un lancement client en arène : le journal montre le flux bouclé ouvert.

**Risques** : temps fort mal estimé (boucle en mesure mais au milieu d'une phrase) ; tempo flottant (ajuster la paire, jamais le seuil).

## 3. Critère 2 : fumée des cheminées

- Le fournisseur d'état du Feu met le haut de chaque cheminée dans `ArenaGimmickPayload.extra`.
- `FeuFx.onTick` émet, à moins de 80 blocs, 4 à 6 panaches blancs par tick et par cheminée (taille 0,9 à 1,4, vitesse 0,25 à 0,4, vie 30 à 40 ticks, `force`), plus quelques-uns dans la colonne.
- `FeuGimmick` : retirer la `LARGE_SMOKE` grise, garder les flammes.
- Les tremplins des autres arènes ne partagent pas ce code (`ArenaLaunch`).

**Preuve** : RouteShot avec Solas, de près et de loin. Même tâche que le critère 12 (`FeuGimmick`).

## 4. Critères 3 et 4 : sons

### 3. Bruit d'objet cassé

| Source trouvée | Traitement |
|---|---|
| `ArenaBat.java:200` `ITEM_BREAK` (la batte se brise) | retiré (le message reste) |
| `gear/DamagedGear.wearOut` : `ITEM_BREAK` au dernier point de durabilité | muet pour un joueur en partie d'arène ; les récompenses (`ArenaRewards`) deviennent incassables |
| `arene.bouclier.brise` = `item.shield.break` | repointé par T1, bruitage définitif par T4 |
| Vanilla, côté client : événements d'entité 47 à 52 (pièce usée) et 30 (bouclier désactivé par une hache) | filtre `PlaySoundEvent` |
| Objets du mod `donjon` (jauge de la paravoile dans la durabilité) | couverts par le filtre |

`J/client/arena/ArenaBreakSoundFilter.java` annule `minecraft:entity.item.break` et `minecraft:item.shield.break` tant que `ClientArena.inArena()`.

**Preuves** : liste ci-dessus au rapport ; JUnit du prédicat ; GameTest (nouveau fichier `ArenaBreakTests`) « toute récompense et tout objet de kit est incassable ou sans durabilité ».

### 4. Bruitages non vanilla

**Chaque clé `arene.*` est dans exactement une des deux listes** ; le JUnit échoue pour une clé classée nulle part, personne n'élargit la liste matière sans le dire.

**À remplacer** : `largage.{annonce,descente,ouvre}`, `evenement.preavis`, `frenesie`, `feu.{eruption,forge_ardente}`, `jungle.{orage,benediction}`, `glace.blizzard`, `portes.{passage,brouillage}`, `tenebres.{panne,bruit}`, `abysses.{maelstrom,maelstrom_grondement,pulsation}`, `noyau.surcharge`, `piege.{signal,alarme,arc}`, `objectif.{capture,conteste}`, `prime`, `serie.recompense`, `kill`, `touche`, `foule.{kill,grand}`, `socle.{courant,rare,epique,legendaire,dore}`, `cristal`, `eclat`, `influence.gain`, `hate`, `bond`, `rage.{debut,pop}`, `bouclier.{absorbe,brise}`, `batte.{charge,tictac}`, `objet.totem`, `zone.{repousse,ejection,tictac}`, `tremplin`, et toutes les clés nouvelles de T1.

**Matière, restent vanilla** (liste écrite dans le script de contrôle) : `rage.pas`, `piege.{trappe,marteaux,flechettes,ressort,gaz}`, `presse.{monte,frappe}`, `renforts.{plante,atterrit,fumee}`, `feu.lave`, `batte.impact`, `objet.{grenade,grenade_grave,grenade_queue,fumigene,foudre,perle}`. `batte.homerun` est déjà à nous.

**Appels en dur remplacés par T1** : `ArenaKO` (critique, fusées, explosion) ; `ArenaTraps` (carillon de piège prêt) ; `AbyssesGimmick` (`CONDUIT_ACTIVATE` de la capture du Cœur) ; `CroissantGimmick` (mise à feu) ; `FeuGimmick` (grondement, fin d'éruption, entrée et sortie de cheminée, départ et impact des bombes, sons de la Forge) ; `PiegeGimmick` (surtension, transfert) ; `PortesGimmick` (Porte dorée) ; `TenebresGimmick` et `TenebresFx` (panne, sanctuaire, capture). Restent : sons de matière (gelée, levier, enclume, pistons, squelette, géant, lancer d'un objet, crépitement, lave qui s'éteint sous les pieds, lampe qui grille) et clics d'interface des menus. La roue est à T12, la batte à T5.

- Sources connues : packs Kenney (kenney.nl) ; Mixkit pour tonnerre, vent, tourbillon. Disponibilité **non vérifiée**.
- Chaque téléchargement dans un dossier neuf hors du dépôt. **Si le système de permissions ou un site refuse : s'arrêter et le signaler, ne rien contourner.**
- `mod/tools/son_arene.py` : `--auteur` et `--licence` facultatifs, normalisation (crête −1,5 dBFS, contrôle RMS ; `loudnorm` seulement au-delà de 3 s). Liste fichier / page source / taille dans `mod/docs/credits-sons.md`, sans parler de licences.
- `mod/tools/controle_sons.py` : mono, Ogg Vorbis, durée (0,05 à 8 s), niveau.

**Preuves** : le script ; JUnit de classement (toute clé à remplacer pointe vers un fichier présent du mod) ; UiShot `arene-sons` qui interroge `SoundManager` et liste les clés introuvables (0 attendu) ; `ArenaSoundsSubtitleTest` vert.

## 5. Critère 5 : zones à capturer

- `J/client/arena/ZoneRenderer.java` (`RenderLevelStageEvent`) lit les objectifs `zone` de l'état reçu : sol teinté qui suit le relief (mis en cache par colline), paroi cylindrique translucide en dégradé, liseré au sol, progression sur la paroi et en arc au sol, clignotement si contestée ; fine colonne centrale **coupée au premier plafond** (`PedestalBeam`).
- Type de rendu émissif (`beaconBeam` translucide, qu'Iris traite), texture blanche à nous.
- `ZoneStyle` (pur) : libre = or pâle, à moi = vert, à l'ennemi = rouge, contestée = orange clignotant.
- `ZoneTintHud` : caméra dans le cylindre → teinte en dégradé sur les bords, centre libre.
- La porte et la relique ne sont pas des zones. `ArenaObjectives` n'est pas modifié ici (T1 fournit les données).

**Preuves** : JUnit `ZoneStyle` ; RouteShot avec Solas et sans (de loin, dedans) ; **pendant une capture réelle** (PlayDriver, §17) ; UiShot `arene-zone` aux 3 échelles.
**Risques** : tri de transparence avec la lave et le verre ; z-fighting (décalage 0,02).

## 6. Critère 6 : fumée des largages

- Pendant les 10 s d'annonce : le serveur envoie la zone (`ArenaFxPayload`), le client y monte un panache magenta vif.
- Tant que la caisse existe (chute et au sol) : colonne épaisse d'environ 25 blocs émise depuis l'entité (vie 60 à 80 ticks, `force`). Le suivi de l'entité (10 chunks) couvre l'arène. La colonne `END_ROD` reste.

**Preuve** : RouteShot avec Solas, de loin, après `arene dev largage`. Même tâche que le critère 15.

## 7. Critère 7 : un seul bonus de soin, les cœurs

**Tirages** (`ArenaPedestalDraw`, pur). Familles `VIE`, `FAIM`, `BOOST` → une famille `COEUR` ; contenus `coeur`, `coeur_or`.

| Socle | Avant | Après |
|---|---|---|
| `cristal_petit` | vie 40, faim 10, boost 25, objet 25 | cœur 75 (dont or `goldPercentSmall`), objet 25 |
| `cristal_gros` | vie 30, boost 30, objet 40 | cœur 60 (dont or `goldPercentLarge`), objet 40 |
| `bonus_petit`, `bonus_gros` | inchangés | inchangés |

La Frénésie et les socles `fixe` de type cristal donnent un cœur rouge. `draw` reçoit le pourcentage d'or en paramètre.

**Effets** (`ArenaPedestalEffects`) :
- rouge : `heal(10)`, faim à 20, saturation +8 plafonnée à 20 ;
- jaune : nourriture et effets lus sur `Items.GOLDEN_APPLE` (`DataComponents.FOOD`) ;
- **toujours ramassés**, même à plein.

**Ce qui disparaît** : le pain des 8 kits (`R/data/interregne/arene_kit/*.json`), du kit de secours (`ArenaKits.FALLBACK_JSON`) **et de la démo du guichet (`client/arena/ArenaKitScreen`, 7 kits)** ; la ration ; les objets `arena_crystal_small/large`, `ArenaCrystalItem`, leur ramassage au sol, `/arene dev donner cristal_*` **et `ArenaLoadout.applyCrystal`** ; `ArenaPedestalEffects.boost` ; les réglages devenus morts `boostCooldownSmall/Large` et `lifeShardHealth` (retirés de `Config.java`, seule retouche de ce fichier après T1) ; les restes vides de munitions d'`ArenaPickups`.

**Éclats des morts** : même entité, dessinée en cœur rouge, effet du cœur rouge, sans condition « blessé ».

**Modèles** : Blockbench (MCP vérifié, 5.2.4) : `art/arene/coeur.bbmodel`, `coeur_or.bbmodel`, exports et textures sous `R/assets/interregne/`. Objets d'affichage `arena_heart`, `arena_heart_gold`. Si le MCP ne répond pas : le dire, pas de repli silencieux.

**`/essai`** : ajouter `coeur`, `coeur_or` ; retirer `vie`, `vie_grande`, `ration`, `boost`, `boost_grand` ; corriger l'aide de `largage`.

**Animation** (codée avec le critère 10, T7) : à la prise, `ArenaFxPayload` (`coeur`/`coeur_or`, position du socle) ; `HeartOrbs` (couche GUI) projette ce point à l'écran, fait filer une douzaine d'orbes vers les barres de vie et de faim, puis les deux grossissent 8 ticks (`RenderGuiLayerEvent.Pre/Post`). Trajectoire en fonction pure.

**Fichiers** (T6) : `ArenaPedestalDraw`, `ArenaPedestalEffects`, `ArenaPickups`, `ArenaPickupParts`, `ArenaLifeShards`, `entity/ArenaLifeShard`, `ArenaCommonParts`, `client/arena/parts/{CommonClientParts,PickupClientParts}`, `item/ArenaCrystalItem` (supprimé), `ArenaKits`, `ArenaLoadout`, `client/arena/ArenaKitScreen`, `Config`, kits, `ArenaTestCommands`, `ArenaItemParts`, modèles, textures, `client/dev/arena/{PickupShots,ModelShots,HeartShots}`, GameTests (`ArenaPickupTests`, `ArenaCommonTests`, `ArenaBonusTests`, `ArenaKitTests`) et JUnit (`ArenaPedestalDrawTest`, `ArenaKitTest`).

**Preuves** : GameTests (PV 4 → 14 et faim 20 ; jaune comparé à un témoin qui mange une vraie pomme dorée ; socle pris à plein) ; JUnit des tirages ; RouteShot des cœurs (`arene dev socle coeur`).

## 8. Critère 8 : faisceaux des socles

`PedestalRenderer` dessine un faisceau fixe de 12 blocs (64 en doré). Il prend `PedestalBeam.height` : depuis le socle jusqu'au premier bloc qui a une collision (barrières et blocs de lumière ignorés, eau et lave traversées) ; le faisceau s'arrête dessous. Calculé côté client, cache 20 ticks.

Vérifié sur les 7 `.nbt` : tous les socles enterrés ont un plafond. La capture 3 est le socle `(3, 75, 19)` ou un voisin.

**Preuves** : GameTest (nouveau fichier : ciel ouvert, bloc à +5, bloc collé) ; captures en surface au-dessus de `(3, 75, 19)` et dans le sous-sol.

## 9. Critère 9 : annonceuse

**Cause probable** : `quadruplé` contient des prises qui disent « quintuplé », et le 5e kill cherche la clé `penta` qui n'a pas de dossier.

1. `mod/tools/transcrire_annonceuse.py` : faster-whisper `medium` (en cache) sur chaque clip de `quadruplé*`, `sextuplé*`, `_a_verifier`, lecture seule dans `atelier/` du dépôt principal ; tableau au rapport. Sous `heavy.sh`.
2. `mod/env/annonceuse.json` (aucun son) : correspondance **par fichier** (`"quadruplé/quadruplé1.wav": "quintuple"`) et exclusions. `annonceusePrivee` (`mod/env.gradle`) range chaque fichier sous la clé de la table, sinon celle de son dossier. Rien n'est renommé dans `atelier/`.
3. `AnnouncerKeys` : 4 → `quadruple[_ennemi]`, 5 → `quintuple[_ennemi]`, 6+ → `sextuple[_ennemi]`. Sans vrai « quadruplé » : texte seul, dit au rapport.
4. `ArenaScore` : `multiKill = min(chaîne, 6)` ; 5 et 6 paient `pentaKill`. `Announcer.multiKey` : 6 → `announce.sextuple`.

Pack : `./gradlew annonceusePrivee -Pcible=<chemin absolu>/mod/run/client`. **Sans `-Pcible`, la tâche écrit aussi dans l'instance du launcher de Duncan : à ne pas faire.**

**Preuves** : transcriptions ; `AnnouncerKeysTest`, `ArenaScoreTest` ; lecture du `sounds.json` du pack reconstruit ; `git status` sans fichier de voix.

## 10. Critère 10 : effet au ramassage

- Aux points de ramassage (socle, socle doré, cœur au sol, relique), le serveur envoie au preneur `ArenaFxPayload` (canal `ramassage`, sorte = contenu, couleur de famille) et joue le son de la famille. Les coffres ont déjà leur révélation.
- `J/client/arena/PickupFlashHud.java` : flash en dégradé sur les bords (0,3 s), icône et nom qui jaillissent **sous** le viseur (28 à 60 pixels GUI), fondu en 1 s.

**Fichiers** (T7) : `PickupFlashHud`, `HeartOrbs`, `ArenaPickups`, `ArenaLifeShards`, `objective/ArenaObjectives` (relique), `PickupFxShots` : après T6. T7 ne modifie aucun GameTest existant (T11, en parallèle, peut le faire) et T11 ne modifie pas `AirdropShots` (à T12).
**Preuve** : UiShot `arene-ramassage` (plusieurs familles, orbes à plusieurs instants) aux 3 échelles.

## 11. Critère 11 : Ténèbres sous Solas

Aujourd'hui : brouillard à 6 blocs (ignoré par Solas) et voile noir à 0,28.

**Solution** : une passe d'écran à nous sur l'image finie (comme `StunScreen`, qui marche avec Solas), qui lit la profondeur.
- À `RenderLevelStageEvent.AFTER_LEVEL` : copie de la profondeur de la cible principale, puis quad plein écran avec un shader à nous (`RegisterShadersEvent`) qui reconstruit la distance : noir progressif de 2 à 3,5 blocs, 97 %.
- Près de la Flamme ou avec sa vue (`lit()`) : rayon 16, teinte chaude. Bulle de 4 blocs visible autour du porteur de la Flamme.
- Les ondes de bruit sont redessinées **après** le noir. Le voile et le brouillard de la Panne sont retirés ; le clignotement de préavis reste.

**Repli si la profondeur n'est pas lisible sous Iris** : coquilles noires translucides dans le monde autour de la caméra (2,5 à 3,5 blocs). La tâche choisit sur captures et le documente ; pas de simple voile uniforme.

**Fichiers** : nouveaux `client/arena/gimmick/TenebresDarkness.java` et `R/assets/interregne/shaders/core/arena_darkness.*`, `TenebresFx.java`, `TenebresClientParts.java`.
**Preuve** : captures avec Solas et sans, pendant la Panne, loin et près de la Flamme ; luminance du tiers haut chiffrée.

## 12. Critère 12 : la lave inonde le sous-sol

**État** (simulé sur `feu.nbt`) : le lit `inonde` monte de y 65 à 66. Sous la surface il y a **deux lacs d'origine** : le bas (y 63-64) et un haut à y 73-74 (775 sources par couche). `plan()` sur une boîte plus haute **ne marche pas** : sa règle « rien ne coule » vide tout à partir de y 67 (quelques ouvertures suffisent à faire tomber la couche entière).

**Nouvelle méthode, remplir par niveau et figer l'écoulement** :
- `gimmick.crue` dans `feu.json` : boîte `[-42, 65, -42]` à `[41, 89, 41]`, remplace le lit du lac (les lits de surface de `lits` restent). Sommet = `floodTop` (78).
- Cases d'une couche : air ou bloc de lumière posés sur de la lave ou sur la couche d'en dessous, étendus horizontalement dans la boîte, **sans** filtre « rien ne coule ». Puis on retire les cases des cheminées, qui restent sèches. Simulation : 730 à 860 cases par couche de y 65 à 74, 3 000 à 3 400 de 75 à 78, environ 21 000 au total, aucune sur le bord de la boîte.
- **Écoulement figé** : mixin `ArenaFrozenLavaMixin` sur `FlowingFluid.tick` (HEAD, annulable) : tant que la crue est en cours, aucune lave de la boîte `crue` de ce niveau ne coule. Aucune lave coulante n'est créée, les cases posées suffisent à tout suivre. La condition ne dépend pas de la dimension, pour que le GameTest la couvre. Inscrit dans `interregne.mixins.json`.
- On mémorise l'**état d'avant** de chaque case (21 blocs de lumière sont remplacés) et on le remet.
- `rest()` **ne doit jamais balayer la boîte `crue`** : elle contient 1 550 sources d'origine. Il ne balaie que `lits`, comme aujourd'hui.

**Calendrier calé sur l'événement, pas sur les ticks du serveur** : un compteur avancé par `tick()` (qui, comme l'horloge des événements, ne tourne qu'avec des joueurs) et le temps restant de l'événement. Fonction pure : `pas = max(1, min(floodLayerTicks, durée / (2 × couches + 1)))`, `niveau = min(écoulé / pas + 1, couches, restant / pas)` ; la montée et la descente finissent donc toujours avec l'événement, même court. Au plus 400 cases changées par tick. Les lits de surface passent sur le même compteur.

**Sortir de la lave** (remplace « on s'en sort toujours ») :
- la cheminée est traitée **avant** le rebond ; dans une cheminée : aucun rebond, aucun dégât, feu éteint ;
- pendant la crue, un joueur qui touche la lave dans la boîte et **a les yeux sous la lave ou n'a pas de rive** (`bank()` nul) prend au plus un coup de rebond, puis est replacé dans l'évent le plus proche (même hauteur, bornée à la boîte de l'évent), qui le porte et le recrache en surface ;
- la Forge ardente (immunité) n'est pas concernée.

**Aussi** : `submerged()` (crochet de T1) pour la colline de la Forge ; `/arene dev gimmick crue <0-100>` (`devTrigger`) ; mettre à jour `atelier/scripts/arene_pvp_feu.py` sans le relancer. Plantage : rien à sauvegarder, `ArenaImporter` repose toute la boîte à chaque ouverture (vérifié dans `place()`).

**Fichiers** (T9, avec le critère 2) : `FeuGimmick`, `FeuParts`, `client/arena/gimmick/FeuFx`, `mixin/ArenaFrozenLavaMixin`, `interregne.mixins.json`, `arene/feu.json`, `arene_pvp_feu.py`, `ArenaFeuTests`, JUnit du calendrier.

**Preuves** : GameTests (bassin **avec une ouverture** : niveau à t0, au milieu, au sommet, à la redescente ; rien n'a coulé ; blocs identiques après fermeture ; un joueur au fond se retrouve dehors avec au plus un coup) ; captures aux 3 moments ; au journal, cases par couche sur la vraie arène, aucune couche vide, et durée des ticks de pose.
**Risques** : mises à jour de lumière (21 000 cases), d'où l'étalement ; faces de lave immobiles visibles aux ouvertures (assumé).

## 13. Critère 13 : nage rapide avec la cape lestée

**Cause** (lue dans `donjon-4.32.0.jar`) : `CapeClient$Nage` réécrit la vitesse du joueur à chaque tick client ; la Grâce du dauphin est écrasée.

**Solution sans toucher au jar** : `client/arena/gimmick/AbyssesSwimBoost.java`, `ClientTickEvent.Pre` en priorité `LOWEST` : si le bonus `coeur_abysses` est à l'écran et que la nage de la cape est active (champ `active` lu par réflexion, comme `AbyssesGimmick`), multiplier la vitesse par `capeSwimFactor`. Si la réflexion échoue : un avertissement, rien d'autre.

**Preuve** : PlayDriver (§17) : dans l'eau, cape portée, 40 ticks tout droit avec puis sans le bonus, distances notées.

## 14. Critère 14 : jauge d'Influence pendant une capture

- `InfluenceGauge` : une capture en cours lance le même trajet qu'un gain (vers le centre haut, élargie), la maintient, puis la renvoie ; la barre de capture occupe toute sa largeur.
- Ordre vertical : pile du haut → annonce de série → jauge → viseur. `ArenaHudLayer.announce` reçoit le haut de la jauge comme limite ; `InfluenceSpotlight` tient compte de la boîte de l'annonce. Sans place, elle grandit sur place, le rapport dit à quelle taille.

**Fichiers** : `InfluenceGauge`, `InfluenceSpotlight`, `ArenaHudLayer`, `InfluenceSpotlightTest`, `ArenaFeedLayoutTest`, `GaugeShots`.
**Preuves** : JUnit ; UiShot (capture + annonce + bannière) aux 3 échelles, 0 chevauchement ; une vraie capture au PlayDriver.

## 15. Critère 15 : coffre qui surgit du sol

- Arènes fermées : Abysses, Piège, Ténèbres. Ajouter 3 `zonesLargage` à chacune, choisies sur les `.nbt` : sol plein, 2 cases libres (l'eau compte comme libre aux Abysses, le coffre n'a pas de gravité), **hors de toute case de piège** : `gimmick.pieges[].volume` et `plancher`, colonnes des `presses` (de `repos` à `bas`), `dallesArc`. Même chose dans leurs générateurs, sans les relancer.
- `ArenaAirdrops.dropsIn` : toute arène avec des zones ; `launch` accepte les arènes fermées. **Délai unique de 10 s** : le coffre naît **enfoui dès l'annonce** (`beam = 0`, caisse créée dans `launch` au niveau du sol et rangée dans le `Drop`, sinon `tickDrop` jette un largage sans caisse). État synchronisé : enfoui 200 ticks, sortie 20 ticks, posé. **À l'émergence, l'entité appelle `ArenaAirdrops.onLanded`** (sinon le coffre précédent non ouvert n'est jamais retiré).
- Enfoui : modèle de **fissures** (`art/arene/fissure.bbmodel`), panaches épais, colonne de lumière coupée au plafond ; ni cliquable ni solide. Sortie : notre `coffre_largage`, sans parachute, monte du sol avec des éclats du bloc. Ensuite : même clic droit, même révélation.
- **Aucun bloc n'est changé** ; l'entité n'est jamais sauvée.
- `ArenaCommands.airdrop` (donc `/essai largage`) déclenche le coffre en arène fermée ; le socle doré reste (`/essai socle_or`, qui existe déjà).
- `ArenaVerifier` : en arène fermée, contrôler le sol, les 2 cases et l'absence de recouvrement avec les pièges, pas le ciel.

**Fichiers** (T11, avec le critère 6) : `ArenaAirdrops`, `entity/ArenaCrateEntity`, `ArenaAirdropParts`, `AirdropClientParts`, `ArenaCommands`, `ArenaVerifier`, `R/data/interregne/arene/{abysses,piege,tenebres}.json`, `atelier/scripts/arene_pvp_{abysses,piege,tenebres}.py`, modèles, `ArenaAirdropTests` et les GameTests qui supposaient « arène fermée = socle doré ».
**Preuves** : GameTests (à 199 ticks après l'annonce non ouvrable, posé à 220, ouverture donne l'objet, coffre précédent retiré à l'émergence, fermeture retire tout, blocs identiques) ; captures avec Solas : sol fendu et colonne, puis coffre sorti ; `/arene verifier` sans problème sur les 3 arènes.

## 16. Critère 16 : roue des objets

- `AirdropReveal` : 30 ticks, verrouillage à 20, 12 objets qui défilent (noms publics gardés, `ArenaAirdrops` s'en sert). `AirdropRevealTest` suit. L'objet reste donné au clic.
- Écran épuré : une bande de 5 cases identiques, un repère central. Ralentissement marqué, tics plus aigus, case centrale qui enfle ; récompense : secousse de 3 ticks, flash, rayons, anneau, objet en grand, nom ; sons `roue.tic`, `roue.verrou`, `roue.recompense` (plus de son GachaAddiction ni de clic d'interface).
- **Centrage** : `client/arena/parts/ItemBounds` calcule le rectangle visible de chaque objet (pixels opaques du sprite ; quads du modèle passés par sa transformation `gui`), recentre et réduit pour tenir dans la case, avec cache ; rendu spécial (GeckoLib) : centrage par défaut, listé au rapport.

**Fichiers** : `AirdropReveal`, `AirdropRevealScreen`, `ItemBounds`, `AirdropRevealTest`, `WheelShots`, `AirdropShots`, `mod/tools/controle_roue.py`.
**Preuves** : JUnit (chronologie, rectangle) ; UiShot figé à 6 instants aux 3 échelles ; cible « toutes les récompenses en case sur fond uni » et `controle_roue.py` (décalage ≤ 1 pixel GUI).

## 17. Outils de preuve (T2, avant toute tâche qui lance un client)

- **Muet, à un seul endroit** : dans `mod/build.gradle`, à côté du réglage `fml.toml`, pour `runClient`, `runPilote1`, `runPilote2` : quand le client est en arrière-plan (`arrierePlan`), écrire `soundCategory_master:0.0` dans `<dossier>/options.txt` en gardant l'ancienne valeur dans un fichier témoin ; au lancement visible suivant, la remettre. Vaut pour UiShot, RouteShot et PlayDriver sans que chaque tâche y pense. Les clés de son restent résolubles (preuve `arene-sons`).
- `atelier/scripts/controle-routeshot.sh` : `SOLAS=1` (`run/client/config/iris.properties` : `enableShaders=true`, `shaderPack=Solas Shader V3.9.zip`, remis à la fin ; les shaders sont coupés dans ce client aujourd'hui).
- **PlayDriver ne marche pas tel quel** : `preparePilote1` ne copie aucun monde et `run/client1` n'existe pas. Nouveau `atelier/scripts/pilote-arene.sh` : crée `run/client1/saves`, y copie `run/client/saves/Arene Hub` (arrêt clair si ce monde manque : `./gradlew syncEnv`), écrit `run/client1/uishot/request.properties` (`world=Arene Hub`, `screen=none`), accepte `SOLAS=1` (réglé dans `run/client/config`, que `preparePilote1` recopie, puis remis), lance `runPilote1`. Ensuite `playdriver/inbox.txt` (`say /arene …`, `walk`, `look`, `state`, `shot`). Pas de modification de `env.gradle`.
- RouteShot met le joueur en spectateur : les preuves avec un vrai combattant (capture en cours, jauge, nage, orbes) passent par PlayDriver.
- Poses nouvelles dans un fichier **par tâche** : `mod/tools/captures-arenes/retours3-<tache>-<arene>.txt` (`POSES_FICHIER`).
- Tout sous `heavy.sh`, drapeau `.claude/testing.flag`, jamais le jeu de Duncan.

**Preuve de T2** : un lancement `pilote-arene.sh` avec `SOLAS=1` : le joueur rejoint une arène, `shot` montre le shader actif, `options.txt` de `run/client1` est à 0. Doc : `mod/docs/outils-de-test.md`.

## 18. Découpage (16 tâches)

| # | Tâche (critères) | Après | Risque |
|---|---|---|---|
| T1 | Fondations (§1) | rien | normal |
| T2 | Outils de preuve (§17) | rien | normal |
| T3 | Boucles musicales (1) | T2 | fort |
| T4 | Bruitages téléchargés (4) | T1, T2 | normal |
| T5 | Bruit de casse (3) | T1 | faible |
| T6 | Cœurs (7) | T1, T2 | normal |
| T7 | Effets de ramassage et orbes (10, animation du 7) | T6 | normal |
| T8 | Faisceaux (8) | T1, T2 | faible |
| T9 | Feu : fumée et crue (2, 12) | T1, T2 | fort |
| T10 | Zones visibles (5) | T1, T2 | fort |
| T11 | Largages : fumée et coffre qui surgit (6, 15) | T6 | normal |
| T12 | Roue (16) | T1, T2 | normal |
| T13 | Annonceuse (9) | T1 | normal |
| T14 | Ténèbres (11) | T1, T2 | fort |
| T15 | Nage avec la cape (13) | T1, T2 | fort |
| T16 | Jauge d'Influence (14) | T1, T2 | normal |

**Fichiers partagés, un seul propriétaire à la fois** : `Config.java` (T1 puis T6), langues et `ArenaSounds` (T1 seul), `sounds.json` (T1 puis T4), `ArenaObjectives` (T1 puis T7), `ArenaPickups`/`ArenaLifeShards` (T6 puis T7), `FeuGimmick` (T1 puis T9), `ArenaAirdrops` (T1 puis T11), `build.gradle` (T2 seul), `env.gradle` (T13 seul), `arenes-gameplay.md` (T1 seul), `musiques.md` (T3 seul). T11 passe après T6 parce que les deux retouchent des GameTests de socle.

Règles communes : chaque tâche écrit sa page `mod/docs/arenes-retours-3/<zone>.md` ; un texte oublié par T1 passe par `translatableWithFallback`, sans toucher aux langues ; si la compilation casse sur un fichier d'une autre tâche en cours, attendre, ne pas le corriger ; ne commiter que ses fichiers.

## 19. Risques transverses

- **Sous Solas** : zones, noir et panaches à capturer avec le shader avant de dire « fait ».
- **Personne n'aura joué** : boucles (oreille), sons (goût), roue (sensation), équilibre des cœurs et de la crue restent à juger par Duncan.
- **Cible GameTest sans `donjon`** : nage, cape, paravoile ne se prouvent qu'en client.
- **Performance** : environ 1 000 panaches vivants au pire au Feu, et 21 000 cases de lave ; à regarder au journal.
