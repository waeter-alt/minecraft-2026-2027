# Musiques : cité impériale, Domaine impérial, colonies, mini-jeux, survie élargie

Ce document dit comment la musique du jeu est branchée, comment ajouter un morceau, et ce qui reste à vérifier en jeu. Le code est dans `mod/src/main/java/fr/kodistan/interregne/music/` (logique pure et serveur) et `client/music/` (lecture).

> **État (2026-12-02)** : la mécanique est complète et testée par JUnit. Thème de la cité publié. La pool **colonie est abandonnée** (décision de Duncan) : plus aucun morceau dedans, donc une colonie joue la musique de Minecraft comme partout ailleurs. La pool **arène** a un morceau par arène (`TrackPools.ARENA_TRACKS`), joué en boucle (voir « Boucles des morceaux d'arène ») tant qu'on est dans l'arène : Ténèbres = megalomaniac, Piège = spider_eggs, Feu = karacho, Jungle = starjunk_lx_777, Abysses = starjunk_groove_district, Portes = starjunk_grimestar, Croissant = blizzard_kalopsia. **La lecture réelle n'a pas été vérifiée en jeu** (voir la liste à la fin).

## Qui décide de la musique

De la plus forte à la plus faible :

| Source | Quand | Ce qui joue |
|---|---|---|
| **Mini-jeu** | le serveur dit qu'une partie est en cours pour ce joueur (stand de tir…), où qu'il soit | le morceau que le jeu demande dans la pool `minijeu`, **une seule fois, sans boucle ni relance** (la partie dure le morceau, voir « Les mini-jeux »), devant tout, cité comprise. La musique de Minecraft est coupée. À la fin de la partie, la source suivante reprend en fondu. |
| **Donjon** | le serveur dit que le joueur est dans le donjon 1, 2 ou 3 (la dimension où mène son portail) | le thème du donjon, **en boucle**, tant qu'on y reste. Passe devant tout sauf le mini-jeu et l'arène (un donjon n'a pas de cité autour). |
| **Palais impérial** | le joueur est sur la plateforme du palais ou à partir du **milieu du grand escalier** | un thème unique, **en boucle**, en fondu enchaîné avec celui de la cité (4 s). Passe devant la cité. Sans le fichier du morceau, la cité continue. |
| **Cité impériale** | le joueur est dans la zone de la cité | un thème unique, **en boucle**, qui passe devant tout. La musique de Minecraft est coupée. |
| **Arène** | le joueur est dans une arène PvP | le morceau de l'arène, en boucle. Passe devant la cité (ordre réel du code : mini-jeu, arène, cité). |
| **Domaine impérial** | le joueur est autour de la cité, à moins de `citeExclusion` blocs (300) de son bord | un thème unique, **en boucle** (voir « Le Domaine impérial »). La musique de Minecraft est coupée, en fondu. Sans le fichier du morceau, cette source ne gagne jamais. |
| **Colonie** | le joueur est dans la zone d'une colonie (la sienne ou celle d'un autre) | un morceau de la pool « colonie », tiré au hasard, **jamais le même deux fois de suite**, avec une pause de 15 à 45 s entre deux morceaux. La musique de Minecraft est coupée. |
| **Survie** | partout ailleurs | la musique de Minecraft, dans laquelle on mêle les 6 morceaux du mode créatif (environ un morceau sur quatre). |

Le curseur « Musique » des options règle tout : tout est joué dans la catégorie MUSIC du moteur de sons. Les fondus durent 2 s à l'entrée, 3 s à la sortie, sauf autour du Domaine impérial (tableau dans sa section, code dans `music/Passage`).

Quand on quitte une zone, la musique de Minecraft ne revient qu'après 10 s de silence : le morceau de la zone finit de s'éteindre, et un silence vaut mieux qu'un enchaînement brutal.

Une source qui n'a aucun morceau ne gagne jamais : un monde dont la cité n'a pas encore de thème joue la pool colonie, puis la survie.

## Comment une pool est faite

Une pool n'est **listée nulle part**. C'est l'ensemble des événements de sons du mod nommés `music.<pool>.<morceau>` dans un `sounds.json` du namespace `interregne` :

| Pool | Préfixe | Rôle |
|---|---|---|
| `cite` | `music.cite.` | le thème de la cité (un seul : le premier par ordre alphabétique) |
| `domaine` | `music.domaine.` | le thème du Domaine impérial (un seul, même règle) |
| `palais` | `music.palais.` | le thème du palais impérial (un seul, même règle) |
| `donjon_1`, `donjon_2`, `donjon_3` | `music.donjon_N.` | le thème de chaque donjon (un seul, même règle) |
| `colonie` | `music.colonie.` | les morceaux des colonies |
| `creatif` | `music.creatif.` | les morceaux du mode créatif mêlés à la survie |
| `minijeu` | `music.minijeu.` | un morceau par mini-jeu, nommé comme le jeu le demande (`stand_de_tir`) ; si ce nom manque, le premier de la pool ; pool vide : partie en silence, un seul avertissement par partie dans le journal |
| `arene` | `music.arene.` | les arènes PvP : un morceau par arène, en boucle |

Il y a deux `sounds.json` qui se fusionnent :

- celui du mod (`mod/src/main/resources/assets/interregne/sounds.json`) : les **placeholders** (morceaux de Minecraft) et les 6 morceaux créatifs ;
- celui du **pack de musiques** (`launcher/pack/interregne/musiques/assets/interregne/sounds.json`) : les vrais morceaux, ajoutés par `publishMusique`.

**Règle des placeholders** : un morceau dont le nom commence par `placeholder_` sort de sa pool dès que la pool a un vrai morceau. Remplacer un placeholder, c'est donc seulement ajouter le vrai morceau : le placeholder se tait tout seul (on peut le supprimer du `sounds.json` du mod plus tard, par propreté).

## Ajouter un morceau

1. **Préparer le fichier** (voir « Format » plus bas) : un `.ogg` Vorbis stéréo.
2. Depuis `mod/`, en Git Bash, avec `gh auth login` fait une fois :

   ```
   ./gradlew publishMusique -Pfichier="C:/chemin/village_de_kakariko.ogg" -Ppool=cite -Pnom=village_kakariko
   ```

   - `-Ppool` : `cite`, `colonie`, `creatif`, `minijeu` ou `arene`. Un morceau d'arène a en plus besoin de ses points de boucle : `syncEnv`, puis `python tools/boucles_musique.py`, et commiter `music_loops.json`.
   - `-Pnom` : minuscules, chiffres et `_`. Ne jamais commencer par `placeholder_`.
   - `-Pvolume=0.8` (optionnel) : si le morceau est plus fort que les autres et qu'on ne veut pas le retoucher.
3. La commande envoie le `.ogg` dans la release GitHub **`env-musiques`**, écrit `launcher/pack/interregne/musiques/assets/interregne/sounds/music/<pool>/<nom>.ogg.pw.toml` (URL + empreinte SHA-256), ajoute l'entrée `music.<pool>.<nom>` au `sounds.json` du pack et écrit la **durée** du morceau (voir « Durées des morceaux ») dans `mod/src/main/resources/data/interregne/musiques/durees.json`.
4. Commiter `launcher/pack/interregne/musiques/` et `durees.json`, puis lancer `launcher/scripts/refresh-index.ps1` (l'index du launcher liste les fichiers du pack) et commiter l'index.
5. Les autres reçoivent le morceau avec `./gradlew syncEnv`, les joueurs avec le launcher.

**Pour essayer un morceau tout de suite sans rien publier** : déposer le `.ogg` dans `run/client/interregne/musiques/assets/interregne/sounds/music/<pool>/` et ajouter l'entrée dans le `sounds.json` voisin, à la main :

```json
"music.cite.village_kakariko": { "sounds": [ { "name": "interregne:music/cite/village_kakariko", "stream": true } ] }
```

**Attention** : `syncEnv`, donc chaque `runClient`, remet le `sounds.json` de `launcher/pack/interregne/musiques/` par-dessus cette retouche. Pour que l'essai survive, mettre l'entrée dans celui de `launcher/pack` : un événement dont le fichier manque n'est pas compté comme une piste (`ClientMusic.pool`), Minecraft écrit seulement un avertissement au chargement.

`./gradlew checkEnv` signale ensuite ce morceau comme « local, non partagé » tant qu'il n'est pas publié.

**Retirer un morceau** : supprimer son `.ogg.pw.toml` et son entrée du `sounds.json` du pack (et de `durees.json`), puis `refresh-index.ps1`.

### Durées des morceaux

Le serveur n'a jamais les `.ogg` (pack côté client), mais un mini-jeu règle sa partie sur la longueur de son morceau. La durée est donc lue **dans le fichier, à sa publication**, et livrée dans le mod : `mod/src/main/resources/data/interregne/musiques/durees.json`, une entrée par piste, `{ "minijeu/stand_de_tir": { "echantillons": 2761248, "frequence": 44100 } }` (fréquence dans l'en-tête Vorbis, nombre d'échantillons = granule de la dernière page Ogg). Le jeu le relit sur le classpath (`music/MusiqueDurees.ticks(piste)`, en ticks arrondis), côté serveur comme client et en JUnit.

- `publishMusique` écrit l'entrée du morceau publié.
- `./gradlew musiqueDurees` (après `syncEnv`) réécrit les entrées de **toutes** les pistes du pack depuis le cache : à lancer si un morceau a changé sans passer par `publishMusique`.
- `./gradlew checkEnv` : **PROBLÈME** si une piste de la pool `minijeu` n'a pas d'entrée, ou si une entrée ne correspond pas au fichier synchronisé ; **AVERTISSEMENT** pour une piste d'une autre pool sans entrée. La commande à lancer est dans le message.

## Où sont les fichiers (et pourquoi)

Un morceau pèse plusieurs Mo. Dans le jar du mod, il gonflerait chaque publication du launcher ; dans git, il alourdirait le dépôt pour toujours. Chemin retenu :

```
fichier .ogg ──publishMusique──> release GitHub « env-musiques » (hors git)
                                        │ URL + SHA-256
launcher/pack/interregne/musiques/  <───┘  (git : pack.mcmeta, sounds.json, un .ogg.pw.toml par morceau)
        │                                   │
        │ packwiz (launcher)                │ ./gradlew syncEnv
        ▼                                   ▼
<dossier du jeu>/interregne/musiques/   run/client/interregne/musiques/
        │
        └─ le mod (MusicPack) l'active tout seul, en haut de la pile, sans passer par l'écran des packs de ressources
```

C'est le même principe que les mods (`launcher/pack/mods/*.pw.toml` + `env/mods.txt`) et les mondes de test (release `env-saves`). Aucun chemin propre à une machine, tout se reconstruit depuis un clone. Pas de dossier `interregne/musiques/` : le mod joue les placeholders.

## Format attendu

- **`.ogg` Vorbis** (Minecraft ne lit ni le MP3, ni le WAV, ni l'Opus).
- **Stéréo**, 44,1 kHz. La musique est jouée « dans la tête » du joueur, sans effet de distance.
- **Volume normalisé** entre morceaux (environ -18 LUFS, un peu au-dessus de la musique de Minecraft qui est discrète ; à ajuster à l'oreille, puis `-Pvolume` pour les cas isolés).
- **Pas de silence** au début ni à la fin. Pas de fondu dans le fichier : le mod fait les fondus.
- **Le thème de la cité est en boucle** : il doit se raccorder sur lui-même (la fin enchaîne sur le début sans à-coup). Prévoir 2 à 4 minutes.

Conversion type avec ffmpeg (coupe les silences aux deux bouts, normalise, encode) :

```
ffmpeg -i source.mp3 -af "silenceremove=start_periods=1:start_threshold=-50dB,areverse,silenceremove=start_periods=1:start_threshold=-50dB,areverse,loudnorm=I=-18:TP=-1.5:LRA=11" -ac 2 -ar 44100 -c:a libvorbis -q:a 5 village_kakariko.ogg
```

## Les pools aujourd'hui

| Pool | Morceau | Statut | Fichier joué |
|---|---|---|---|
| `cite` | `music.cite.commons_classic` | **définitif** (2 min 03 s) | `interregne:music/cite/commons_classic` : « Wizard City – Commons Classic », Wizard101 OST (Ambiance 101 sur YouTube, `6QJC0l-W-FU`). Début et fin à faible volume (≈ -33 / -38 dB de moyenne contre le reste du morceau) : la boucle peut avoir un creux audible, à écouter en jeu. |
| `arene` | `music.arene.megalomaniac` | **définitif** (4 min 12 s) | « Megalomaniac », KMFDM (recherche YouTube « KMFDM Megalomaniac »), 128 BPM |
| `arene` | `music.arene.spider_eggs` | **définitif** (4 min 53 s) | « Spider Eggs », KMFDM, bande-son du jeu Spider-Man 2 (2004), 128 BPM, avec une respiration vers la 2ᵉ minute (YouTube `aohC_oMtuh0`) |
| `arene` | `music.arene.karacho` | **définitif** (2 min 37 s) | « Karacho », KMFDM, même jeu, 124 BPM (YouTube `MvDdUxQVUk0`) |
| `arene` | `music.arene.starjunk_lx_777` | **définitif** (2 min 39 s) | Starjunk 95, « LX-777 (Lunar Data) », 170 BPM (YouTube `u6BKXEuXIvU`) |
| `arene` | `music.arene.starjunk_grimestar` | **définitif** (2 min 40 s) | Portes. Starjunk 95, « Grimestar », 140 BPM (YouTube `_xyrVkPCr_w`) |
| `arene` | `music.arene.starjunk_groove_district` | **définitif** (2 min 59 s) | Abysses. Starjunk 95, « Groove District », 125 BPM (YouTube `9EKUSdfVhyU`) |
| `arene` | `music.arene.blizzard_kalopsia` | **définitif** (3 min 47 s) | Croissant de glace. The Blizzard, « Kalopsia », 135 BPM (YouTube `FU644-9zVjM`) |
| `domaine` | `music.domaine.hogwarts_day` | choisi par Duncan le 2026-12-20, **local, non publié** (48 s par tour) | « Hogwarts Day », bande-son PC de Harry Potter et la Chambre des secrets (YouTube `Zrz8y0JrYJ8`), 120 BPM |
| `donjon_1` | `music.donjon_1.deku_tree` | choisi par Duncan le 2026-12-21, **local, non publié** (2 min 43 s) | « Inside the Deku Tree », Zelda : Ocarina of Time Remake (YouTube `Nu2aqjhpz9w`) |
| `donjon_2` | `music.donjon_2.great_bay_temple` | idem (3 min 12 s) | « Great Bay Temple », Zelda : Majora's Mask (YouTube `aFCXpJvgbP0`) |
| `donjon_3` | `music.donjon_3.city_in_the_sky` | idem (2 min 55 s) | « City in the Sky », Zelda : Twilight Princess (YouTube `WOgjv7dFOF0`) |
| `palais` | `music.palais.daggerfall_palace` | idem (1 min 33 s) | « Palace », Daggerfall (HQ Remake) (YouTube `8JWiTUCnmj4`) |
| `creatif` | `music.creatif.aria_math`, `biome_fest`, `blind_spots`, `dreiton`, `haunt_muskie`, `taswell` | définitif | `minecraft:music/game/creative/*` (les 6 morceaux propres au mode créatif) |
| `minijeu` | `music.minijeu.stand_de_tir` | définitif (choisi par Duncan, 62 s, publié en release `env-musiques`) | `interregne:music/minijeu/stand_de_tir` (pack de musiques) |

La pool `colonie` est vide exprès (abandonnée) : les anciens morceaux Minecraft provisoires ont été retirés du `sounds.json` du mod.

## Boucles des morceaux d'arène

Un morceau d'arène joue son intro **une seule fois**, puis tourne sans fin entre deux points calés sur des mesures entières, avec un fondu enchaîné de 50 ms à puissance constante. L'outro et le fondu final ne sont jamais joués. **Les fichiers `.ogg` ne sont ni modifiés ni republiés** : la boucle se fait à la lecture.

| Quoi | Où |
|---|---|
| Points de chaque morceau (`sha256`, `sampleRate`, `frames`, `loopStart`, `loopEnd`, `crossfade` en échantillons, `bpm`, `bars`) | `assets/interregne/music_loops.json` |
| Mesure du tempo, choix des points, contrôle du raccord | `mod/tools/boucles_musique.py` |
| Lecture | `client/music/LoopedPcm` (les échantillons), `LoopedAudioStream` (le flux), `ZoneMusicInstance.getStream` |

```
python tools/boucles_musique.py              # depuis mod/ : choisit les points, écrit music_loops.json
python tools/boucles_musique.py --verifier   # recontrôle les points écrits, code 1 si un morceau échoue
```

Les deux écrivent, hors git, 5 s avant et 5 s après chaque jonction, telles qu'on les entend, dans `.claude/oneshot/arenes-retours-3/boucles/` (`--extraits` pour un autre dossier). numpy et soundfile suffisent.

**Comment les points sont choisis** : le tempo vient du peigne de l'enveloppe d'attaques, la grille est recalée sur les attaques, et le temps fort est la phase sur 4 où le morceau change le plus. Parmi les paires de barres séparées d'un nombre de mesures multiple de 4 (au moins la moitié du morceau sans intro ni outro, 32 mesures au minimum), celles dont les 4 mesures avant et après se ressemblent le plus sont calées à l'échantillon sur la forme d'onde ; celle qui se raccorde le mieux l'emporte.

**Ce que le contrôle exige**, avec des seuils pris sur le morceau lui-même : saut d'échantillon aux coutures sous le 99e centile des sauts du morceau ; écart d'énergie (200 ms de part et d'autre) entre le 5e et le 95e centile de ses barres ordinaires ; écart de spectre sous leur 75e centile ; longueur de boucle égale à un nombre entier de mesures à 10 ms près. Si un morceau échoue, on change de paire, jamais de seuil.

**Si le fichier change** (nouvelle publication) : le `sha256` ne correspond plus, le jeu l'écrit en avertissement et rejoue le morceau entier depuis le début comme avant. Relancer le script. Le test `MusicLoopsTest` échoue tant que les points ne suivent pas la fiche `.ogg.pw.toml`.

**Au journal du client** : « Musique « music.arene.x » en boucle : … » à l'ouverture, puis « raccord passé, retour au début de boucle » à chaque tour. Un client de test caché est muet et le moteur n'ouvre alors aucun son : `ZoneMusicInstance` ouvre lui-même le flux, une fois par morceau, et le lit jusqu'après le raccord.

Le thème de la cité n'a pas de points : il reprend au début comme avant.

## Le Domaine impérial

**Où** : `zone/DetecteurZone` dit, tick après tick, si un joueur est dans la cité, le Domaine impérial, le Vaste Monde, ou dans une dimension sans cité (`ZoneImperiale`). Logique pure, une instance par usage ; la musique a la sienne, les futurs panneaux d'entrée auront la leur (ou liront `ClientMusic.zoneImperiale()`).

| Limite | Pour entrer | Pour sortir |
|---|---|---|
| Cité | au bord, tout de suite | 8 blocs au-delà, pendant 1 s |
| Domaine ↔ Vaste Monde | à 300 blocs de la cité, pendant 2 s | à 324 blocs, pendant 2 s |
| Connexion, téléportation (plus de 16 blocs en un tick), autre dimension | tout de suite | tout de suite |

**Fondus** (`music/Passage`) :

| Passage | Fondu |
|---|---|
| Cité ↔ Domaine | enchaîné, 4 s, à puissance constante (sinus / cosinus). Seule exception à « jamais deux pistes à la fois ». Il ne part que lorsque le nouveau morceau est décodé ; demi-tour en route : les deux volumes repartent en sens inverse, sans saut. |
| Vaste Monde → Domaine | 6 s ; la musique de Minecraft s'efface au même rythme (`client/music/VanillaFade`) |
| Domaine → Vaste Monde | 8 s, puis la musique de Minecraft a le droit de revenir 10 s après la sortie, comme ailleurs |
| vers un mini-jeu | 1 s, comme depuis la cité |

**Reprise** (`music/Reprise`) : les thèmes de la cité et du Domaine reprennent là où ils en étaient si on y revient en moins de 2 minutes (aller-retour, mini-jeu, mort, changement de dimension, rechargement des ressources, curseur Musique à zéro puis remonté) ; après, du début. Déconnexion : oublié.

**Boucle** (`mod/tools/musique_domaine.py`) : le morceau fait 24 mesures, puis un accord final qui s'éteint. La boucle remplace cet accord par le premier temps du début ; la dernière note de flûte, encore tenue à cet endroit, garde sa résonance (synthétique, 1,6 s) par-dessus. Ce raccord est écrit dans le fichier : un tour propre, puis les premières mesures du tour suivant ; le saut du jeu (`LoopedPcm`, points dans `music_loops.json`) se fait deux mesures plus loin, entre deux passages identiques. Le tour dure 47,989 s : 11 ms de moins que 24 mesures, parce que le début attaque un peu plus tard sur la grille.

```
python tools/musique_domaine.py preparer source.wav <sortie.ogg>   # fabrique le .ogg et écrit ses points
python tools/musique_domaine.py verifier <sortie.ogg>              # mesure trois tours : clic, trou, volume, timbre, rythme
```

Refabriquer le `.ogg` change son empreinte : les points doivent être ceux de ce fichier-là.

**Pour publier ce morceau** (décision de Duncan) : ajouter `domaine` à la liste des pools de `publishMusique` dans `mod/env.gradle`, puis la commande habituelle avec `-Ppool=domaine -Pnom=hogwarts_day`, sur le `.ogg` installé en local, sans le refabriquer.

## Les donjons et le palais impérial

Quatre thèmes de zone, choisis par Duncan le 2026-12-21, installés **en local seulement** : les `.ogg` ne sont ni dans git ni dans le jar, leurs entrées sont dans le `sounds.json` du pack de musiques et leurs points de boucle dans `music_loops.json` (empreinte du fichier). **Publication en attente du go de Duncan** : pour chaque morceau, ajouter sa pool (`donjon_1`, `donjon_2`, `donjon_3`, `palais`) à la liste de `publishMusique` dans `mod/env.gradle`, puis la commande habituelle sur le `.ogg` installé, sans le refabriquer (son empreinte est celle des points).

**Quel donjon est lequel** (portails de l'église, `cite/eglise/PortalDefs`) : le 1 = Temple des Mille Racines (grappin), le 2 = Sanctuaire des Marées (cape lestée), le 3 = Archipel des Nuées (paravoile).

**Détection d'un donjon** : un donjon est une dimension à lui, celle où mène son portail (`cite_portails.json`, dimension non vanilla), ou à défaut une dimension nommée `interregne:donjon_1` à `donjon_3` (`music/DonjonMusique`). Le serveur le dit au joueur à chaque changement (`DonjonPresencePayload`, vérifié chaque seconde dans `MusicSync`) ; le client le lit par `ClientMusic.donjon()` (0 hors d'un donjon). Tant qu'un portail n'a pas de destination dédiée, sa musique ne joue pas.

**Détection du palais** (réutilisable, pour le panneau d'entrée) : `CityZone.palace()` est un polygone, posé par la génération de la cité (`CiteGenerator.palace`) : le contour de la plateforme (`plateforme_du_palais`) avec la moitié haute du grand escalier greffée dessus (`CityZone.STAIR_SHARE` = 0,5, soit z −77 depuis la fontaine ; l'escalier fait z −130 à −24). Un monde dont la zone a été posée avant n'a pas de palais : générer la cité de nouveau (ou la zone se recrée à la prochaine génération). `zone/DetecteurPalais`, logique pure, une instance par usage, dit tick après tick si le joueur est dedans : entrée tout de suite, sortie 4 blocs au-delà du bord pendant 1 s, connexion et téléportation tout de suite. La musique a la sienne ; le panneau de zone du palais fait `new DetecteurPalais().update(cityZone, dimension, x, z)` avec `ClientMusic.cityZone()`, ou lit simplement `ClientMusic.dansLePalais()`.

**Les boucles** (`mod/tools/musique_zone.py`) : coupe le silence aux deux bouts, amène le morceau à −17,8 LUFS (comme le thème de la cité), encode en Vorbis, écrit les points.

```
python tools/musique_zone.py preparer source.wav sortie.ogg --piste music.donjon_2.great_bay_temple [--sans-tempo]
python tools/musique_zone.py verifier sortie.ogg --piste music.donjon_2.great_bay_temple [--extrait jonction.wav]
```

| Morceau | Boucle | Raccord |
|---|---|---|
| Great Bay Temple | 44,2 → 175,1 s, 108 mesures à 198 BPM, fondu de 50 ms | points de `boucles_musique.py`, contrôlés (saut, énergie, spectre, longueur) |
| City in the Sky | 56,5 → 150,2 s, 72 mesures à 184 BPM, fondu de 50 ms | idem |
| Inside the Deku Tree | morceau entier (1,5 → 160,6 s), fondu enchaîné de 1,5 s | sans pulsation franche (aucune paire de mesures ne passe le contrôle) : la fin du morceau passe sous ses premières mesures |
| Palace | morceau entier (1,5 → 93,0 s), fondu enchaîné de 1,5 s | idem |

Pour les deux morceaux sans tempo, `musique_zone.py` cherche la fin de boucle la plus tardive où le fondu ne creuse pas de plus de 3 dB par rapport aux mêmes mesures jouées seules : la dernière note tenue, pas sa queue qui s'éteint, passe sous le début. `verifier` contrôle aussi, sur trois tours : saut d'échantillon au raccord sous le 99,9e centile du morceau, aucune fenêtre de 100 ms sous −60 dB près du raccord, pas de silence en tête.

**Commande** : `/musique forcer palais|donjon1|donjon2|donjon3` joue le thème sans aller le chercher.

**Sonde** : `musicprobe/request.properties` avec `parcours=zones` (UiShot `world=Cite_test_80`, `screen=none`, client caché) : pose dans le client la zone de la cité telle que la génération la pose maintenant (palais compris), puis visite la cité, le bas de l'escalier (z −70, encore la cité), son milieu (z −80), la plateforme, les trois donjons (annoncés comme le fait le serveur), la sortie des donjons et le retour vers la cité. Chaque étape écrit dans `trace.tsv` une ligne `# RÉSULTAT OK|ÉCHEC` : source attendue et obtenue, piste jouée par le moteur, niveau du fondu. Mesuré le 2026-12-21 : les 9 étapes OK, et le journal du client confirme les quatre boucles (points lus, fondus de 50 ms ou 1,5 s).

## La zone de la cité impériale

- **Règle de Duncan (2026-12-12)** : en venant de la campagne, le thème **commence aux 3/4 du pont de la porte sud**, en fondu d'entrée ; il **s'éteint en fondu de sortie quand on sort de la cité**. Toujours des fondus, jamais une coupure (`Fade` : 2 s pour monter, 3 s pour descendre, par pas réguliers ; aucune attente avant le départ du thème, `CITY_FIRST = 0`).
- **Forme** (`CityZone`) : l'enceinte (l'hexagone du plan) + 6 blocs de marge, ses tours (+ 6), la barbacane (élément `porte_principale_et_barbacane_pont`, x −20..20, z 138..246 depuis la fontaine) et le pont (`pont_de_la_porte`, x −8..8, z 246..330, 84 blocs) **depuis la barbacane jusqu'aux 3/4 côté campagne : z 267**. Sur toute la hauteur, dans une dimension. Les autres entrées de l'enceinte (portes latérales ouest et est, poternes sud-ouest et sud-est) n'ont pas de pont : le thème y démarre à 6 blocs du mur, dans le passage, jamais dans les champs à côté (l'ancien carré autour des murs les prenait jusqu'à 60 blocs dehors).
- **Hystérésis** : une fois dedans, il faut dépasser le bord de 8 blocs pour être « dehors » (sur le pont : z 275, encore sur le pont) : franchir la ligne ne fait pas jouer et couper le thème en boucle.
- **Données** : dans l'état de l'Empire (`Empire.cityZone`), sauvegardé avec le monde. Envoyée au client à la connexion et à chaque changement (`CityZonePayload`) : la musique est locale à chaque joueur, c'est le client qui regarde s'il est dedans.
- **Définition** : la génération de la cité impériale (`/interregne cite generer <couche> <x> <y> <z>`, quelle que soit la couche, `tout` compris) pose la zone toute seule, d'après le plan (`CiteGenerator.musicZone`). Un monde sauvé avec l'ancienne zone carrée n'a plus de zone : on régénère la cité. Pour une cité construite à la main : debout au centre, `/interregne musique cite definir <rayon>` (un carré) ; `retirer` ; `info`. Opérateurs (permission 2).

## Les mini-jeux

Un mini-jeu de la cité (le stand de tir) dit lui-même quand sa musique commence et s'arrête : `MiniJeuMusique.start(joueur, "stand_de_tir")` au départ de la partie, `MiniJeuMusique.stop(joueur)` à toute fin (score, abandon, mort). Le serveur envoie `MiniJeuMusicPayload` au joueur et retient qui joue quoi (`MiniJeuMusique.playing`, pour les tests) ; il ne joue rien. Le client joue le morceau **une fois, sans boucle** : une fois fini, il n'est pas relancé tant que le serveur n'annonce pas une nouvelle partie (drapeau `miniJeuJoue` de `ClientMusic`, journal « Musique de mini-jeu … : démarrage » puis « … finie après N ticks, pas de relance »). La partie dure exactement le morceau : `ArcheryGame.duree()` = `MusiqueDurees.ticks("minijeu/stand_de_tir")` − la préparation (voir `mod/docs/cite-imperiale-stand-de-tir.md`). Le client oublie le mini-jeu à la déconnexion (`ClientMusic.onLogout`), le serveur aussi (`PlayerLoggedOutEvent`) : une partie coupée par une déconnexion ou un serveur tombé n'emporte jamais sa musique dans le monde suivant.

**Passage de relais (Duncan, 2026-12-12)** : deux pistes du mod ne jouent jamais en même temps. Quand un mini-jeu démarre dans la cité, le thème s'efface en fondu d'1 s (`Voice.YIELD_TICKS`) ; la piste du jeu démarre avec la partie (pour rester calée sur sa durée) mais reste à volume 0 tant que le thème n'est pas éteint, puis entre en fondu (2 s) : on perd environ la première seconde du morceau, pendant la préparation de la partie. À la fin de la partie, si le joueur est toujours dans la cité, le thème revient en fondu d'entrée (après le fondu de sortie de la piste du jeu, si la partie a été coupée avant la fin du morceau) ; s'il est sorti pendant la partie, rien ne revient. Entrer ou sortir de la zone pendant la partie ne change rien : le mini-jeu passe devant la cité. Même règle pour tout changement de source (colonie, mini-jeu, arène ; entre la cité et son Domaine, c'est un fondu enchaîné) : la nouvelle piste attend, muette, que l'ancienne soit éteinte. Logique pure dans `Voice` (`MusicPriorityTest`).

## La zone d'une colonie

La zone de la colonie telle que MineColonies la connaît (celle qui déclenche déjà le panneau d'entrée, `ColonyEntry`). Le serveur envoie au client chaque entrée et chaque sortie (`ColonyPresencePayload`, `MusicSync`) ; il ne joue rien. Pas de bloc à poser. Si l'idée d'une « enceinte » revient, elle se greffera sur la même pool.

## Tests

- **JUnit** : `CiteGeneratorMusicZoneTest` (sur le vrai plan : hors zone jusqu'aux 3/4 du pont, dedans ensuite jusqu'à la fontaine, sortie 8 blocs plus au sud, chaque autre porte de l'enceinte dedans à 5 blocs du mur et dehors à 7), `FadeTest` (montée en 40 ticks, descente en 60, jamais plus d'un pas par tick), et dans `mod/src/test/java/fr/kodistan/interregne/music/` : priorités mini-jeu > cité > colonie > survie, morceau d'un mini-jeu (le sien, sinon le premier de la pool, sinon silence), zone carrée et hystérésis, pause avant le retour de la musique de Minecraft, source sans morceau qui ne gagne jamais, pool lue depuis les noms d'événements, règle des placeholders, tirage sans répétition immédiate, courbe du fondu, envoi des deux paquets.
- **Boucles** (`mod/src/test/java/fr/kodistan/interregne/client/music/`) : échantillons exacts de part et d'autre de la jonction, gains du fondu, plusieurs tours ; chaque piste d'arène publiée a des points pour son `sha256` ; là où `syncEnv` a posé les fichiers, ils sont décodés par le décodeur du jeu et lus jusqu'après le raccord.
- **Commande de debug client** :
  - `/musique` : source active, zone de la cité (et distance au bord), colonie, mini-jeu en cours (et son morceau), pool, piste en cours (ou délai avant la prochaine), état de la musique de Minecraft, curseur Musique ;
  - `/musique pistes` : toutes les pools, placeholders marqués ;
  - `/musique forcer cite|domaine|colonie|survie|auto` : fait comme si on était dans une zone, pour entendre une pool sans aller la chercher (jusqu'à `auto` ou la déconnexion).

- **Sonde en jeu** (`client/dev/MusicProbe`, client de dev seulement) : dans un monde qui a une cité générée (UiShot `world=Cite_test_80`, `screen=none`), un fichier vide `musicprobe/request.properties` dans le dossier du client lui fait traverser le pont depuis la rive sud jusque dans la barbacane, au pas (4,3 blocs/s, en spectateur pour passer les chaînes et les bordures), attendre, ressortir, puis jouer une partie entière au stand de tir dans la cité ; le curseur Musique est mis à 1 le temps de l essai (un moteur à 0 saute les pistes) puis remis ; à chaque tick, `musicprobe/trace.tsv` note la position (depuis la fontaine), dedans/dehors, la source et, pour chaque piste de zone, son niveau de fondu et le volume passé au moteur de son. Le gain de l'écouteur (volume général) reste à 0,0001, soit −80 dB, pendant tout le lancement (rien n'est écrit dans `options.txt`) : un client caché reste muet. Pas 0 : à 0, le moteur de Minecraft refuse de démarrer tout nouveau son (« master volume was zero »), et rien ne jouerait. Le client se ferme seul après `musicprobe/done.txt`.

  Avec `parcours=domaine` dans `request.properties`, autre trajet, au galop : cité → Domaine → cité → demi-tour en plein fondu → Domaine → huit passages sur la limite → Vaste Monde (une musique de Minecraft y est lancée) → Domaine, puis téléportations, mort, Nether, pause, curseur Musique à zéro, rechargement des ressources. La trace a en plus la zone, l'étape, le niveau de la musique de Minecraft la position de chaque piste en ticks, le curseur Musique et la pause. `etape=rechargement` en plus ne joue que le dernier cas. Mesuré le 2026-12-20 : tout est conforme sauf le **rechargement des ressources**, après lequel le thème n'est pas revenu avant la fin de la sonde (cause non trouvée, à rejouer avec `etape=rechargement`). Pendant la sonde, un client caché joue la catégorie Musique à −80 dB (`ArrierePlan.muet`).

### À vérifier en jeu (non testable sans client)

1. **Hors colonie** : la musique de Minecraft joue ; au bout d'un moment, un morceau créatif sort (`/musique` annonce « la prochaine sera … creatif »).
2. **Dans une colonie** : en passant la frontière, la musique de Minecraft s'arrête, puis un morceau de la pool colonie démarre en fondu 2 à 6 s après. Un autre suit après une pause, jamais le même deux fois de suite.
3. **Dans la cité** : aux 3/4 du pont sud en venant de la rive, fondu vers le thème, qui boucle sans trou audible ; il passe devant la pool colonie si la cité est aussi dans une colonie.
4. **Retour** : en sortant, le thème s'éteint en 3 s, 10 s de silence, puis la musique de Minecraft revient.

Aussi : curseur Musique à 0 (silence complet, pas de crash), changement de dimension, déconnexion/reconnexion dans la cité.

## Limites connues

- La musique de Minecraft s'efface en fondu quand une zone prend la main (son volume est baissé sur son canal), mais ne revient pas en fondu : son morceau suivant commence à plein volume, après le silence.
- Le mélange créatif ne s'applique pas au mode créatif en vol (Minecraft y joue déjà ces morceaux), ni au Nether, à l'End, sous l'eau ou dans la Deep Dark, dont l'ambiance fait partie du lieu.
- La part des morceaux créatifs (un sur quatre) est la constante `CREATIVE_SHARE` de `ClientMusic`.
- Un mini-jeu compte sa partie en **ticks serveur**, le morceau se joue en **temps réel** : sur un serveur en retard (TPS < 20), la partie dure plus longtemps que le morceau et finit en silence (à 18 TPS, environ 7 s pour le stand de tir), puisque le morceau ne boucle plus. Caler la partie sur l'horloge murale est une question ouverte pour Duncan.
- Si le `sounds.json` du pack référence un fichier absent, Minecraft ne le dit qu'une fois dans le journal (« Unable to play unknown soundEvent ») et le mod passe au morceau suivant.
