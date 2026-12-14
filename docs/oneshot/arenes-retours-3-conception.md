# Conception du chantier /oneshot `arenes-retours-3`

Référence : fiche `.claude/oneshot/arenes-retours-3/fiche.md` (16 critères). Ce document dit comment chaque critère sera codé, quels fichiers il touche, ce qui peut casser et comment on le prouve. Écrit par lecture seule du code, des `.nbt` et du jar `donjon` : rien n'a été compilé ni lancé.

Les chemins sont donnés depuis la racine du worktree. `J/` = `mod/src/main/java/fr/kodistan/interregne/`, `R/` = `mod/src/main/resources/`.

## 0. Points à signaler avant de coder

Aucun critère n'est impossible. Quatre points touchent à ce que la fiche déclare fixe ou se contredisent :

1. **Critère 7, le boost se perd.** « Tout cristal visible en jeu devient un cœur » et « un seul bonus de soin » : les cristaux bleus et violets (boost : recharges raccourcies, Vitesse 4 s) deviennent donc des cœurs, et cet effet disparaît des socles. Appliqué tel quel, signalé en question.
2. **Critère 7, les cœurs des morts deviennent bien plus forts.** L'éclat lâché à chaque mort rend 4 PV aujourd'hui ; devenu cœur rouge (le seul bonus de soin), il rend 10 PV et toute la faim. Appliqué, signalé en question.
3. **Critère 12, « y 65-89 ».** Le sol de jeu du Feu est à y 86 : une lave à 89 noierait la surface, ce n'est plus « le sous-sol ». Recommandation : sommet à y 78 (réglable), signalé en question.
4. **Critère 11.** Les effets vanilla (brouillard, Darkness) sont ignorés par Solas : il faut un effet d'écran à nous, lisant la profondeur. C'est le seul point dont la faisabilité sous Iris n'est pas prouvée d'avance ; un repli est prévu (§11).

Ce que les captures montrent, vérifié dans le code :
- les « trous de propulsion » (capture 1) sont les **cheminées** du Feu (`gimmick.cheminees` de `feu.json`, tube 4×4, vide 2×2) ;
- les « cristaux » sont les modèles flottants des socles (`arena_crystal_small` cyan, `arena_crystal_large` violet, `arena_life_shard` rouge) et l'entité `arena_life_shard` au sol. Les points d'ancrage `donjon:ancrage` sont des cibles rondes, pas des cristaux.

## 1. Fondations communes (tâche T1, avant les autres)

Les fichiers partagés sont écrits **une seule fois** par cette tâche, pour que les tâches suivantes ne se marchent pas dessus.

| Ajout | Fichiers |
|---|---|
| Réglages (serveur) : `arena.hearts.goldPercentSmall` 8, `goldPercentLarge` 25 ; `arena.feu.floodTop` 78, `floodLayerTicks` 40 ; `arena.abysses.capeSwimFactor` 1.5 | `J/Config.java` |
| Toutes les clés de langue nouvelles (fr, en) : sous-titres, familles, « SEXTUPLÉ », aide `/essai` | `R/assets/interregne/lang/*.json` |
| Toutes les clés de sons nouvelles, d'abord sur des sons vanilla (remplacés par T3) : `arene.coeur`, `coeur_or`, `ramassage.{boost,vie,bonus,objet,grand_bonus,dore}` selon besoin, `coffre.fissure`, `coffre.sortie`, `roue.tic`, `roue.verrou`, `roue.recompense`, et une clé pour chaque `SoundEvents.*` d'événement ou de kill appelé en dur (liste §4) | `R/assets/interregne/sounds.json`, `J/arena/ArenaSounds.java` |
| Remplacement mécanique de ces `SoundEvents.*` en dur | `J/arena/ArenaKO.java`, `ArenaTraps.java`, `J/arena/gimmick/{Feu,Piege,Portes,Tenebres,Croissant}Gimmick.java`, `client/arena/gimmick/TenebresFx.java` |
| Particule de panache `interregne:arena_plume` (vie, taille, couleur RGB ; monte sans s'arrêter, pleine luminosité, envoyée en `force`) : sert aux critères 2, 6 et 15. La fumigène (`arena_smoke`) n'est pas touchée | nouveaux `J/arena/ArenaPlume{Options,Parts}.java`, `J/client/arena/parts/ArenaPlumeParticle.java`, `R/assets/interregne/particles/arena_plume.json` |
| Hauteur d'un faisceau : `PedestalBeam.height(BlockGetter, BlockPos, max)` (sert aux critères 5, 8, 15) | nouveau `J/arena/block/PedestalBeam.java` |
| Objectifs : ajouter `hauteur` aux détails envoyés ; retirer les volutes `hillParticles` (remplacées par le rendu client) ; ne jamais poser une colline sur une case noyée de lave | `J/arena/objective/ArenaObjectives.java` |
| Classes de captures vides inscrites (`SoundShots`, `ZoneShots`, `HeartShots`, `PickupFxShots`, `GaugeShots`, `WheelShots`, `DarknessShots`) | `J/client/dev/arena/ArenaShots.java` + nouveaux fichiers |
| Page d'index de la doc des retours 3 | `mod/docs/arenes-retours-3/index.md` ; une page par zone, écrite par la tâche qui la code |

Les nouvelles classes client s'inscrivent par `@EventBusSubscriber` : aucune tâche n'édite `ArenaClientParts` ni `ArenaRegistries`.

## 2. Critère 1 : boucles musicales

**État** : `ZoneMusicInstance(looping = true)` rejoue le fichier entier. Les 7 morceaux sont dans `mod/run/client/interregne/musiques/` (2 min 37 à 4 min 53). `SoundInstance.getStream(SoundBufferLibrary, Sound, boolean)` existe dans NeoForge 21.1.216 (vérifié dans le jar) ; `JOrbisAudioStream.readAll()` décode un Ogg entier en PCM 16 bits.

**Analyse** (`mod/tools/boucles_musique.py`, numpy + soundfile seulement) :
- enveloppe d'attaques par flux spectral (`numpy.rfft`), tempo par autocorrélation (80 à 200 BPM, contrôlé contre les valeurs connues de `musiques.md` : 129, 129, 123, 112), phase de la grille de temps, temps fort de mesure par la phase sur 4 qui porte le plus de basses ;
- début de boucle : première barre de mesure après l'intro (l'énergie atteint le corps du morceau) ; fin : dernière barre avant l'outro ou le fondu ; la paire retenue est un **nombre entier de mesures** dont les 4 mesures qui suivent la fin ressemblent le plus aux 4 mesures qui suivent le début ;
- calage à l'échantillon par corrélation à ±20 ms ; fondu à puissance constante de 30 à 80 ms (par morceau) ;
- sortie : `R/assets/interregne/music_loops.json` : par événement `music.arene.<nom>` : `sha256` du fichier analysé, `sampleRate`, `loopStart`, `loopEnd`, `crossfade` (échantillons), `bpm`, `bars`.

**Contrôle du raccord** (même script, `--verifier`, code de sortie 1 si un morceau échoue). Les seuils sont relatifs aux barres de mesure naturelles du même morceau :
1. saut d'échantillon à la jonction rendue ≤ 99e centile des sauts du morceau ;
2. rapport d'énergie avant/après (fenêtres de 200 ms) entre le 5e et le 95e centile des barres naturelles ;
3. distance de spectre (log) avant/après ≤ 75e centile des barres naturelles ;
4. longueur de boucle = entier de mesures à 10 ms près.

Il écrit les extraits (5 s avant + 5 s après, tels que joués) dans `.claude/oneshot/arenes-retours-3/boucles/`, hors git, et un tableau des 7 résultats.

**Lecture** :
- `J/client/music/LoopedPcm.java` (pur) : PCM décodé + points → `read(n)` : intro une fois, puis `[loopStart, loopEnd)` sans fin ; à la jonction, la queue `[loopEnd − X, loopEnd)` est mêlée en puissance constante à `[loopStart − X, loopStart)` ;
- `LoopedAudioStream implements AudioStream` l'enveloppe ;
- `ZoneMusicInstance.getStream` : si le morceau a des points **et** que le `sha256` de la ressource correspond, décodage complet en tâche de fond puis `LoopedAudioStream` ; sinon comportement actuel, avec un avertissement au journal. Le décodage complet évite tout repositionnement dans le décodeur (environ 30 à 55 Mo de mémoire pour le seul morceau en cours, libérés à l'arrêt).

Le volume, les fondus d'entrée et de sortie et `ClientMusic` ne changent pas. Le thème de la cité ne change pas. **Aucun `.ogg` modifié, rien de publié.**

**Preuves** : script et tableau ; JUnit `LoopedPcmTest` (signal en rampe : échantillons exacts de part et d'autre de la jonction, gains du fondu, plusieurs tours, canaux entrelacés) ; JUnit : chaque piste d'arène du pack a des points dont le `sha256` est celui de son `.pw.toml` ; extraits pour l'oreille de Duncan.

**Risques** : temps fort mal estimé (la boucle reste en mesure, mais peut tomber au milieu d'une phrase) ; morceau à tempo flottant (le seuil échoue : ajuster la paire, jamais le seuil).

## 3. Critère 2 : fumée des cheminées

- Le fournisseur d'état du Feu met le haut de chaque cheminée dans `ArenaGimmickPayload.extra`.
- `FeuFx.onTick` émet, à moins de 80 blocs, 4 à 6 panaches blancs par tick et par cheminée (taille 0,9 à 1,4, vitesse 0,25 à 0,4 vers le haut, vie 30 à 40 ticks, `force`), plus quelques-uns dans la colonne.
- `FeuGimmick` : retirer la `LARGE_SMOKE` grise, garder les flammes.
- Les tremplins des autres arènes ne partagent pas ce code (mécanique `ArenaLaunch`) : non concernés.

**Fichiers** : `FeuGimmick.java`, `FeuParts.java`, `client/arena/gimmick/FeuFx.java`.
**Preuve** : RouteShot avec Solas, poses de près et de loin.

## 4. Critères 3 et 4 : sons

### 3. Bruit d'objet cassé

| Source trouvée | Traitement |
|---|---|
| `ArenaBat.java:200` `ITEM_BREAK` (la batte se brise) | retiré (le message reste) |
| `gear/DamagedGear.wearOut` : `ITEM_BREAK` au dernier point de durabilité | muet pour un joueur en partie d'arène ; les récompenses d'arène (`ArenaRewards`) deviennent incassables |
| `ArenaBonuses` `arene.bouclier.brise` = `item.shield.break` | nouveau bruitage non « casse » (critère 4) |
| Vanilla, côté client : événements d'entité 47 à 52 (pièce d'équipement usée) et 30 (bouclier désactivé par une hache : le paladin a un bouclier, deux kits ont des haches) | filtre `PlaySoundEvent` |
| Objets du mod `donjon` (jauge de la paravoile écrite dans la durabilité) | couverts par le filtre |

Le filtre (`J/client/arena/ArenaBreakSoundFilter.java`) annule `minecraft:entity.item.break` et `minecraft:item.shield.break` tant que `ClientArena.inArena()`. C'est le filet ; les sources serveur sont aussi corrigées.

**Preuves** : liste ci-dessus au rapport ; JUnit du prédicat ; GameTest « toute récompense et tout objet de kit est incassable ou sans durabilité ».

### 4. Bruitages non vanilla

À remplacer (au minimum) : `largage.*`, `evenement.preavis`, `frenesie`, `feu.eruption`, `jungle.orage`, `glace.blizzard`, `tenebres.panne`, `tenebres.bruit`, `abysses.maelstrom*`, `portes.brouillage`, `objectif.*`, `prime`, `serie.recompense`, `kill`, `touche`, `foule.*`, `socle.*`, `cristal`, `eclat`, `influence.gain`, `hate`, `bond`, `rage.debut`, `rage.pop`, `bouclier.*`, `zone.*`, `tremplin`, et les clés nouvelles de T1 (dont celles qui remplacent les appels en dur : `ArenaKO` feux d'artifice, critique, explosion ; surtension du Piège ; panne des Ténèbres ; Porte dorée ; humeur et cloche de la Forge).

Restent vanilla (matière), liste écrite dans le script de contrôle : `rage.pas`, `piege.{trappe,marteaux,flechettes,ressort}`, `presse.*`, `renforts.plante`, levier, rebond sur gelée, tir de squelette, balayage et écrasement du géant.

- Sources connues : packs Kenney (kenney.nl : Interface, Impact, Digital, Sci-fi, RPG Audio, Music Jingles) ; Mixkit pour tonnerre, vent, tourbillon. Disponibilité **non vérifiée** à la conception.
- Chaque téléchargement dans un dossier neuf hors du dépôt. La fiche dit que Duncan l'autorise ; **si le système de permissions ou un site refuse : s'arrêter et le signaler, ne rien contourner.**
- `mod/tools/son_arene.py` : `--auteur` et `--licence` deviennent facultatifs, ajout d'une normalisation (crête à −1,5 dBFS, contrôle RMS ; `loudnorm` seulement au-delà de 3 s). Liste fichier / page source / taille dans `mod/docs/credits-sons.md`, sans parler de licences.
- `mod/tools/controle_sons.py` : mono, Ogg Vorbis, durée (0,05 à 8 s), niveau.

**Preuves** : le script ; JUnit : toute clé `arene.*` hors liste matière pointe vers un fichier présent du mod ; en jeu, cible UiShot `arene-sons` qui interroge `SoundManager` et liste les clés introuvables (0 attendu) ; `ArenaSoundsSubtitleTest` reste vert.

## 5. Critère 5 : zones à capturer

- `J/client/arena/ZoneRenderer.java` (`RenderLevelStageEvent`) lit les objectifs de type `zone` de l'état reçu : sol teinté qui suit le relief (faces hautes des blocs du disque, mis en cache par colline), paroi cylindrique translucide en dégradé sur la hauteur de la zone, liseré au sol, progression qui monte sur la paroi et en arc au sol, clignotement si contestée ; fine colonne centrale pour la distance, **coupée au premier plafond** (`PedestalBeam`).
- Type de rendu émissif (`beaconBeam` translucide, qu'Iris sait traiter : les faisceaux des socles ressortent sous Solas), texture blanche à nous.
- `ZoneStyle` (pur) : libre = or pâle, à moi = vert, à l'ennemi = rouge, contestée = orange clignotant (couleurs de `ObjectiveHud`).
- `ZoneTintHud` : quand la caméra est dans le cylindre, teinte en dégradé sur les bords de l'écran, centre libre.
- La porte (`porte`) et la relique ne sont pas des zones : inchangées.

**Preuves** : JUnit `ZoneStyle` ; captures avec Solas et sans : de loin et dedans (RouteShot), **pendant une capture réelle** (client piloté, §17) ; UiShot `arene-zone` de la teinte aux 3 échelles.
**Risques** : tri de la transparence avec la lave et le verre ; z-fighting au sol (décalage de 0,02).

## 6. Critère 6 : fumée des largages

- Pendant les 10 s d'annonce : le serveur envoie la zone (`ArenaFxPayload`), le client y monte un panache coloré (magenta vif, qu'on ne confond avec rien dans les 4 arènes ouvertes).
- Tant que la caisse existe (chute et au sol) : le client émet depuis l'entité une colonne épaisse d'environ 25 blocs (vie 60 à 80 ticks, `force`). La portée de suivi de l'entité (10 chunks) couvre l'arène.
- La colonne `END_ROD` reste.

**Fichiers** : `ArenaAirdrops.java`, `client/arena/parts/AirdropClientParts.java` (même tâche que le critère 15).
**Preuve** : RouteShot avec Solas, de loin, après `arene dev largage`.

## 7. Critère 7 : un seul bonus de soin, les cœurs

**Tirages** (`ArenaPedestalDraw`, pur). Familles `VIE`, `FAIM`, `BOOST` → une famille `COEUR` ; contenus `coeur` et `coeur_or`.

| Socle | Avant | Après |
|---|---|---|
| `cristal_petit` | vie 40, faim 10, boost 25, objet 25 | cœur 75 (dont or `goldPercentSmall`), objet 25 |
| `cristal_gros` | vie 30, boost 30, objet 40 | cœur 60 (dont or `goldPercentLarge`), objet 40 |
| `bonus_petit`, `bonus_gros` | inchangés | inchangés |

La Frénésie et les socles `fixe` de type cristal donnent un cœur rouge. `draw` reçoit le pourcentage d'or en paramètre.

**Effets** (`ArenaPedestalEffects`) :
- rouge : `heal(10)`, faim à 20, saturation +8 plafonnée à 20 ;
- jaune : nourriture et effets lus sur `Items.GOLDEN_APPLE` (`DataComponents.FOOD`), donc exactement ceux de la pomme dorée ;
- **toujours ramassés**, même à plein.

**Ce qui disparaît** : le pain des 8 kits et du kit de secours (`ArenaKits.FALLBACK_JSON`) ; l'objet et le modèle de la ration ; les objets `arena_crystal_small/large`, `ArenaCrystalItem`, leur ramassage au sol, `/arene dev donner cristal_*`, les restes vides de munitions d'`ArenaPickups` ; `lifeShardHealth`.

**Éclats des morts** : même entité, dessinée en cœur rouge, effet du cœur rouge, sans condition « blessé ».

**Modèles** : Blockbench (MCP vérifié, version 5.2.4) : `art/arene/coeur.bbmodel` et `coeur_or.bbmodel` (cœur du HUD en volume), exports et textures sous `R/assets/interregne/`. Objets d'affichage `arena_heart`, `arena_heart_gold`.

**Animation** : le serveur envoie `ArenaFxPayload` (sorte `coeur`/`coeur_or`, position du socle). `HeartOrbs` (couche GUI) projette ce point à l'écran (matrice mémorisée au rendu du monde), fait filer une douzaine d'orbes vers la barre de vie et la barre de faim, puis les deux barres grossissent 8 ticks (`RenderGuiLayerEvent.Pre/Post` sur `PLAYER_HEALTH` et `FOOD_LEVEL`). Trajectoire en fonction pure.

**`/essai`** : ajouter `coeur`, `coeur_or` ; retirer `vie`, `vie_grande`, `ration`, `boost`, `boost_grand` ; corriger l'aide de `largage`.

**Fichiers** : `ArenaPedestalDraw`, `ArenaPedestalEffects`, `ArenaPickups`, `ArenaPickupParts`, `ArenaLifeShards`, `entity/ArenaLifeShard`, `ArenaCommonParts`, `client/arena/parts/CommonClientParts`, `item/ArenaCrystalItem` (supprimé), `ArenaKits`, `R/data/interregne/arene_kit/*.json`, `ArenaTestCommands`, `ArenaItemParts` (commandes), modèles et textures, `client/dev/arena/{PickupShots,ModelShots,HeartShots}`, les GameTests (`ArenaPickupTests`, `ArenaCommonTests`, `ArenaBonusTests`, `ArenaKitTests`…) et JUnit (`ArenaPedestalDrawTest`, `ArenaKitTest`) qui citent pain, ration, éclat ou cristal.

**Preuves** : GameTests (PV 4 → 14 et faim 20 ; jaune comparé à un joueur témoin qui mange une vraie pomme dorée ; socle pris à vie et faim pleines) ; JUnit des tirages (totaux à 100, part d'or) ; captures des cœurs (RouteShot `arene dev socle coeur`) et des orbes (UiShot à plusieurs instants).

## 8. Critère 8 : faisceaux des socles

`PedestalRenderer` dessine un faisceau fixe de 12 blocs (64 en doré). Il prend désormais `PedestalBeam.height` : on monte depuis le socle jusqu'au premier bloc qui a une collision (barrières et blocs de lumière ignorés, eau et lave traversées) ; le faisceau s'arrête sous ce bloc. Calculé côté client, mis en cache 20 ticks.

Vérifié sur les 7 `.nbt` : tous les socles enterrés ont un plafond (au Feu : y 75 → basalte à +3 et netherrack à +4 ; y 68 → basalte à +11), donc aucun puits ne laisse un faisceau remonter. La capture 3 est le socle `(3, 75, 19)` ou un voisin, dont le faisceau de 12 perce le sol.

**Preuves** : GameTest (ciel ouvert, bloc à +5, bloc collé) ; captures en surface au-dessus de `(3, 75, 19)` et dans le sous-sol.

## 9. Critère 9 : annonceuse

**Cause probable** : le dossier `quadruplé` contient des prises qui disent « quintuplé », et le 5e kill cherche la clé `penta` qui n'a pas de dossier.

1. `mod/tools/transcrire_annonceuse.py` (versionné) : faster-whisper `medium` (en cache) sur chaque clip de `quadruplé*`, `sextuplé*`, `_a_verifier`, lecture seule dans `atelier/` du dépôt principal ; tableau au rapport. Calcul lourd : sous `heavy.sh`.
2. `mod/env/annonceuse.json` (versionné, aucun son) : correspondance **par fichier** `"quadruplé/quadruplé1.wav": "quintuple"` (un même dossier peut mêler deux phrases) et exclusions. `annonceusePrivee` range chaque fichier sous la clé de la table, sinon celle de son dossier ; `_a_verifier` seulement si la table le nomme. Rien n'est renommé dans `atelier/`.
3. `AnnouncerKeys` : 4 → `quadruple[_ennemi]`, 5 → `quintuple[_ennemi]`, 6+ → `sextuple[_ennemi]`. S'il n'existe aucun vrai « quadruplé », la clé n'a pas de son : texte seul, dit au rapport.
4. `ArenaScore` : `multiKill = min(chaîne, 6)` ; 5 et 6 paient `pentaKill` (montants inchangés). `Announcer.multiKey` : 6 → `announce.sextuple`. Textes : « QUINTUPLÉ », « SEXTUPLÉ ».

Construction du pack : `./gradlew annonceusePrivee -Pcible=<chemin absolu>/mod/run/client`. **Sans `-Pcible`, la tâche écrit aussi dans l'instance du launcher de Duncan : à ne pas faire.**

**Preuves** : transcriptions ; `AnnouncerKeysTest` et `ArenaScoreTest` mis à jour ; lecture du `sounds.json` du pack reconstruit (clés présentes) ; `git status` sans aucun fichier audio de voix.

## 10. Critère 10 : effet au ramassage

- Aux points de ramassage (socle, socle doré, cœur au sol, relique), le serveur envoie au preneur `ArenaFxPayload` (canal `ramassage`, sorte = contenu : `coeur`, `bonus:hate`, `objet:grenade`…, couleur de famille) et joue le son de la famille. Les coffres ont déjà leur révélation.
- `J/client/arena/PickupFlashHud.java` : flash en dégradé sur les bords (0,3 s), puis icône et nom qui jaillissent **sous** le viseur (à 28 à 60 pixels GUI), fondu en 1 s ; ne recouvre ni viseur ni barres.

**Fichiers** : nouveau HUD, `ArenaPickups`, `ArenaLifeShards`, `objective/ArenaObjectives` (relique) : après le critère 7.
**Preuve** : UiShot `arene-ramassage` (plusieurs familles, plusieurs instants) aux 3 échelles.

## 11. Critère 11 : Ténèbres sous Solas

Aujourd'hui : brouillard à 6 blocs (ignoré par Solas) et voile noir à 0,28 : sous Solas on voit presque tout.

**Solution** : une passe d'écran à nous, sur l'image finie (même idée que `StunScreen`, qui marche avec Solas), mais qui lit la profondeur.
- À `RenderLevelStageEvent.AFTER_LEVEL` (avant que le jeu efface la profondeur pour la main) : copie de la profondeur de la cible principale, puis quad plein écran avec un shader à nous (`RegisterShadersEvent`) qui reconstruit la distance (matrice de projection inverse) : noir progressif de 2 à 3,5 blocs, 97 %.
- Près de la Flamme ou avec sa vue (`lit()` existant) : rayon 16, teinte chaude. Autour du porteur de la Flamme, une bulle de 4 blocs reste visible de loin.
- Les ondes de bruit, qui traversent les murs, sont redessinées **après** le noir pour rester visibles. Le voile et le brouillard de la Panne sont retirés ; le clignotement de préavis reste.

**Repli si la profondeur n'est pas lisible sous Iris** (la capture le dira) : coquilles noires translucides dessinées dans le monde autour de la caméra (2,5 à 3,5 blocs), testées en profondeur par le jeu. La tâche choisit sur captures et le documente ; elle ne livre pas un simple voile uniforme.

**Fichiers** : nouveaux `client/arena/gimmick/TenebresDarkness.java` et `R/assets/interregne/shaders/core/arena_darkness.*`, `TenebresFx.java`.
**Preuve** : captures avec Solas et sans, pendant la Panne, loin et près de la Flamme ; contrôle chiffré de la luminance du tiers haut de l'image.

## 12. Critère 12 : la lave inonde le sous-sol

**État** : le lit du lac (`y 65-66, inonde`) ne monte que de 2. La caverne du lac mesure environ 730 à 860 cases par couche de y 65 à 74 ; au-dessus (75 à 82), un niveau plus large d'environ 3 000 cases par couche.

- Nouveau champ `gimmick.crue` dans `feu.json` (boîte `[-42, 65, -42]` à `[41, 89, 41]`), remplace le lit du lac ; les lits de surface restent. Sommet = `floodTop` (78).
- Le calcul réutilise `FeuGimmick.plan` (qui ne garde que les cases d'où rien ne peut couler). Les tubes des cheminées se remplissent ; le souffle de cheminée reste prioritaire sur le rebond, on s'en sort toujours.
- Pendant l'Éruption : une couche toutes les `floodLayerTicks`, au plus 400 cases par tick ; palier ; puis **redescente couche par couche** pour finir avec l'événement.
- Remise en état : `onClose` et arrêt du serveur retirent tout d'un coup. Les cases posées sont aussi **enregistrées dans `ArenaState`** : après un plantage, l'ouverture suivante les retire sans toucher à la lave d'origine ; une case d'un chunk déchargé reste enregistrée.
- `/arene dev gimmick crue <0-100>` pour les captures.
- Forge sur l'îlot noyé : la rotation des collines saute les positions sous la lave (crochet posé par T1).
- Mettre à jour `atelier/scripts/arene_pvp_feu.py` (il écrit `feu.json`) sans le relancer.

**Preuves** : GameTest (bassin de test : niveau à t0, au milieu, au sommet, à la redescente, air après fermeture) ; captures aux 3 moments ; au journal, le nombre de cases par couche sur la vraie arène, sans couche vide.
**Risques** : une ouverture dans la caverne vide des couches entières (règle « rien ne coule »), visible au journal ; pic de lumière, d'où l'étalement.

## 13. Critère 13 : nage rapide avec la cape lestée

**Cause** (lue dans `donjon-4.32.0.jar`) : `CapeClient$Nage` réécrit la vitesse du joueur à chaque tick client avec sa propre valeur ; la Grâce du dauphin donnée par la capture est écrasée.

**Solution sans toucher au jar** : `client/arena/gimmick/AbyssesSwimBoost.java`, écouteur `ClientTickEvent.Pre` en priorité `LOWEST` (donc après la cape) : si le bonus `coeur_abysses` est à l'écran et que la nage de la cape est active (champ `active` lu par réflexion, comme `AbyssesGimmick` le fait déjà), multiplier la vitesse par `capeSwimFactor`. La cape garde sa propre vitesse de référence : aucun emballement. Si la réflexion échoue (autre version de `donjon`) : un avertissement, rien d'autre.

**Preuve** : client piloté (§17) : dans l'eau, cape portée, 40 ticks tout droit avec puis sans le bonus, distances notées.

## 14. Critère 14 : jauge d'Influence pendant une capture

- `InfluenceGauge` : une capture en cours lance le même trajet qu'un gain (vers le centre haut, élargie), la maintient tant que dure la capture, puis la renvoie ; la barre de capture occupe toute sa largeur.
- Ordre vertical : pile du haut (bannière, objectifs) → annonce de série → jauge → viseur. `ArenaHudLayer.announce` reçoit le haut de la jauge comme limite (l'annonce se réduit s'il manque de la place) ; `InfluenceSpotlight` tient compte de la boîte de l'annonce. Sans place (petite fenêtre), elle grandit sur place comme aujourd'hui, et le rapport dit à quelle taille.

**Fichiers** : `InfluenceGauge`, `InfluenceSpotlight`, `ArenaHudLayer`, `InfluenceSpotlightTest`, `ArenaFeedLayoutTest`, `GaugeShots`.
**Preuves** : JUnit ; UiShot (capture + annonce + bannière) aux 3 échelles, 0 chevauchement ; une vraie capture au client piloté.

## 15. Critère 15 : coffre qui surgit du sol

- Arènes fermées : Abysses, Piège, Ténèbres. Ajouter 3 `zonesLargage` à chacune (sol plein, 2 cases libres, choisies sur les `.nbt`), et dans leurs générateurs sans les relancer.
- `ArenaAirdrops.dropsIn` : toute arène avec des zones. En arène fermée, même horloge, même annonce, mêmes récompenses ; `ArenaCrateEntity` naît **enfouie** (état synchronisé : enfouie 200 ticks, sortie 20 ticks, posée).
- Enfouie : modèle de **fissures** posé sur le sol (`art/arene/fissure.bbmodel`, à nous), panaches épais, colonne de lumière coupée au plafond ; non cliquable. Sortie : le coffre (notre `coffre_largage`, sans parachute) monte du sol avec des éclats du bloc. Ensuite : même clic droit, même révélation.
- **Aucun bloc n'est changé** : rien à réparer ; l'entité n'est jamais sauvée, elle part à la fermeture et à l'arrêt.
- `ArenaCommands.airdrop` (donc `/essai largage`) déclenche le coffre en arène fermée ; le socle doré reste, avec sa commande `/essai socle_or`.
- `ArenaVerifier` : en arène fermée, contrôler le sol et les 2 cases, pas le ciel.

**Fichiers** : `ArenaAirdrops`, `entity/ArenaCrateEntity`, `ArenaAirdropParts`, `AirdropClientParts`, `ArenaCommands`, `ArenaVerifier`, `R/data/interregne/arene/{abysses,piege,tenebres}.json`, générateurs, modèles, GameTests de largage.
**Preuves** : GameTests (enfoui et non ouvrable à 199 ticks, posé à 220, ouverture donne l'objet, fermeture retire, blocs identiques avant/après) ; captures avec Solas : sol fendu et colonne, puis coffre sorti ; `/arene verifier` sans problème sur les 3 arènes.

## 16. Critère 16 : roue des objets

- `AirdropReveal` : 30 ticks au total, verrouillage à 20, 12 objets qui défilent. `AirdropRevealTest` suit. L'objet reste donné au clic.
- Écran épuré : une bande horizontale de 5 cases identiques, un repère central, rien d'autre. Tension : ralentissement marqué, tics de plus en plus aigus, case centrale qui enfle. Récompense : secousse de 3 ticks, flash, rayons, anneau, objet en grand, nom ; sons `roue.tic`, `roue.verrou`, `roue.recompense` (plus de son GachaAddiction ni de clic d'interface).
- **Centrage** : `client/arena/parts/ItemBounds` calcule le rectangle visible de chaque objet (pixels opaques du sprite pour un objet plat ; quads du modèle passés par sa transformation `gui` pour un volume), puis le recentre et le réduit pour tenir dans la case. Calcul mis en cache ; rendu spécial (GeckoLib) : centrage par défaut, listé au rapport.

**Fichiers** : `AirdropReveal`, `AirdropRevealScreen`, `ItemBounds`, `AirdropRevealTest`, `WheelShots`, `AirdropShots`.
**Preuves** : JUnit (chronologie, calcul du rectangle) ; UiShot figé à 6 instants aux 3 échelles ; cible « toutes les récompenses en case sur fond uni » et `mod/tools/controle_roue.py` qui mesure le décalage de chaque objet (≤ 1 pixel GUI).

## 17. Outils de preuve

- `atelier/scripts/controle-routeshot.sh` : ajouter `SOLAS=1` (`run/client/config/iris.properties` : `enableShaders=true`, `shaderPack=Solas Shader V3.9.zip`, remis ensuite ; aujourd'hui les shaders sont coupés dans ce client) et couper le son (`soundCategory_master:0.0`) avant chaque lancement.
- Poses nouvelles dans des fichiers à part, `mod/tools/captures-arenes/retours3-<arene>.txt` (avec `POSES_FICHIER`), pour ne pas être écrasées par les générateurs.
- RouteShot met le joueur en spectateur : pour les preuves qui demandent un vrai combattant (capture en cours, jauge, nage, orbes en jeu), utiliser **PlayDriver** : `runPilote1` (client caché, muet dans `run/client1`) avec une demande UiShot `world=Arene Hub`, `screen=none`, puis `playdriver/inbox.txt` (`say /arene …`, `walk`, `look`, `state`, `shot`). Aucun nouvel outil à écrire ; `preparePilotes` à vérifier au premier passage.
- Tout sous `heavy.sh`, drapeau `.claude/testing.flag`, jamais le jeu de Duncan.

## 18. Découpage proposé (16 tâches au plus)

| # | Tâche (critères) | Après | Risque |
|---|---|---|---|
| T1 | Fondations (§1) | rien | normal |
| T2 | Boucles musicales (1) | rien | fort |
| T3 | Bruitages téléchargés (4) : `sounds.json`, `sounds/arene/`, outils, crédits | T1 | normal |
| T4 | Bruit de casse (3) | T1 | faible |
| T5 | Cœurs (7) | T1 | normal |
| T6 | Effets de ramassage et orbes (10, animation du 7) | T5 | normal |
| T7 | Faisceaux (8) | T1 | faible |
| T8 | Feu : fumée et crue (2, 12) | T1 | fort |
| T9 | Zones visibles (5) | T1 | fort |
| T10 | Largages : fumée et coffre qui surgit (6, 15) | T1, T5 | fort |
| T11 | Roue (16) | T1 | normal |
| T12 | Annonceuse (9) | T1 | normal |
| T13 | Ténèbres (11) | T1 | fort |
| T14 | Nage avec la cape (13) | T1 | fort |
| T15 | Jauge d'Influence (14) | T1 | normal |
| T16 | Outils de capture : Solas, silence, poses, PlayDriver (§17) | rien | faible |

Conflits évités : `FeuGimmick` n'est touché qu'après T1 et seulement par T8 ; `AirdropClientParts` et `ArenaAirdrops` seulement par T10 ; `ArenaPickups` par T5 puis T6 (l'orbe et le flash partagent l'envoi). T10 après T5 à cause des GameTests de socle et de `ArenaCommands`/textes. `docs` : une page par tâche.

## 19. Risques transverses

- **Sous Solas** : les trois effets nouveaux (zones, noir, panaches) doivent être capturés avec le shader avant de dire « fait ».
- **Personne n'aura joué** : les boucles (oreille), les sons (goût), la roue (sensation) et l'équilibre des cœurs restent à juger par Duncan.
- **Cible GameTest sans `donjon`** : la nage, la cape et la paravoile ne se prouvent qu'en client.
- **Performance** : environ 1 000 panaches vivants au pire au Feu ; sans conséquence attendue, à regarder au journal.
