# Musiques : cité impériale, colonies, survie élargie

Ce document dit comment la musique du jeu est branchée, comment ajouter un morceau, et ce qui reste à vérifier en jeu. Le code est dans `mod/src/main/java/fr/kodistan/interregne/music/` (logique pure et serveur) et `client/music/` (lecture).

> **État (2026-12-02)** : la mécanique est complète et testée par JUnit. Thème de la cité publié. La pool **colonie est abandonnée** (décision de Duncan) : plus aucun morceau dedans, donc une colonie joue la musique de Minecraft comme partout ailleurs. La pool **arène** a un morceau par arène (`TrackPools.ARENA_TRACKS`), joué en boucle tant qu'on est dans l'arène : Ténèbres = megalomaniac, Piège = spider_eggs, Feu = karacho, Jungle = starjunk_lx_777, Abysses = starjunk_groove_district, Portes = starjunk_grimestar, Croissant = blizzard_kalopsia. **La lecture réelle n'a pas été vérifiée en jeu** (voir la liste à la fin).

## Qui décide de la musique

De la plus forte à la plus faible :

| Source | Quand | Ce qui joue |
|---|---|---|
| **Cité impériale** | le joueur est dans la zone de la cité | un thème unique, **en boucle**, qui passe devant tout. La musique de Minecraft est coupée. |
| **Colonie** | le joueur est dans la zone d'une colonie (la sienne ou celle d'un autre) | un morceau de la pool « colonie », tiré au hasard, **jamais le même deux fois de suite**, avec une pause de 15 à 45 s entre deux morceaux. La musique de Minecraft est coupée. |
| **Survie** | partout ailleurs | la musique de Minecraft, dans laquelle on mêle les 6 morceaux du mode créatif (environ un morceau sur quatre). |

Le curseur « Musique » des options règle tout : tout est joué dans la catégorie MUSIC du moteur de sons. Les fondus durent 2 s à l'entrée, 3 s à la sortie.

Quand on quitte une zone, la musique de Minecraft ne revient qu'après 10 s de silence : le morceau de la zone finit de s'éteindre, et un silence vaut mieux qu'un enchaînement brutal.

Une source qui n'a aucun morceau ne gagne jamais : un monde dont la cité n'a pas encore de thème joue la pool colonie, puis la survie.

## Comment une pool est faite

Une pool n'est **listée nulle part**. C'est l'ensemble des événements de sons du mod nommés `music.<pool>.<morceau>` dans un `sounds.json` du namespace `interregne` :

| Pool | Préfixe | Rôle |
|---|---|---|
| `cite` | `music.cite.` | le thème de la cité (un seul : le premier par ordre alphabétique) |
| `colonie` | `music.colonie.` | les morceaux des colonies |
| `creatif` | `music.creatif.` | les morceaux du mode créatif mêlés à la survie |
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

   - `-Ppool` : `cite`, `colonie` ou `creatif`.
   - `-Pnom` : minuscules, chiffres et `_`. Ne jamais commencer par `placeholder_`.
   - `-Pvolume=0.8` (optionnel) : si le morceau est plus fort que les autres et qu'on ne veut pas le retoucher.
3. La commande envoie le `.ogg` dans la release GitHub **`env-musiques`**, écrit `launcher/pack/interregne/musiques/assets/interregne/sounds/music/<pool>/<nom>.ogg.pw.toml` (URL + empreinte SHA-256) et ajoute l'entrée `music.<pool>.<nom>` au `sounds.json` du pack.
4. Commiter `launcher/pack/interregne/musiques/`, puis lancer `launcher/scripts/refresh-index.ps1` (l'index du launcher liste les fichiers du pack) et commiter l'index.
5. Les autres reçoivent le morceau avec `./gradlew syncEnv`, les joueurs avec le launcher.

**Pour essayer un morceau tout de suite sans rien publier** : déposer le `.ogg` dans `run/client/interregne/musiques/assets/interregne/sounds/music/<pool>/` et ajouter l'entrée dans le `sounds.json` voisin, à la main :

```json
"music.cite.village_kakariko": { "sounds": [ { "name": "interregne:music/cite/village_kakariko", "stream": true } ] }
```

`./gradlew checkEnv` signale ensuite ce morceau comme « local, non partagé » tant qu'il n'est pas publié.

**Retirer un morceau** : supprimer son `.ogg.pw.toml` et son entrée du `sounds.json` du pack, puis `refresh-index.ps1`.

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
| `arene` | `music.arene.megalomaniac` | **définitif** (4 min 12 s) | « Megalomaniac », KMFDM (recherche YouTube « KMFDM Megalomaniac »), 129 BPM |
| `arene` | `music.arene.spider_eggs` | **définitif** (4 min 53 s) | « Spider Eggs », KMFDM, bande-son du jeu Spider-Man 2 (2004), 129 BPM, avec une respiration vers la 2ᵉ minute (YouTube `aohC_oMtuh0`) |
| `arene` | `music.arene.karacho` | **définitif** (2 min 37 s) | « Karacho », KMFDM, même jeu, 123 BPM (YouTube `MvDdUxQVUk0`) |
| `arene` | `music.arene.starjunk_lx_777` | **définitif** (2 min 39 s) | Starjunk 95, « LX-777 (Lunar Data) », 112 BPM (YouTube `u6BKXEuXIvU`) |
| `arene` | `music.arene.starjunk_grimestar` | **définitif** (2 min 40 s) | Portes. Starjunk 95, « Grimestar » (YouTube `_xyrVkPCr_w`) |
| `arene` | `music.arene.starjunk_groove_district` | **définitif** (2 min 59 s) | Abysses. Starjunk 95, « Groove District » (YouTube `9EKUSdfVhyU`) |
| `arene` | `music.arene.blizzard_kalopsia` | **définitif** (3 min 47 s) | Croissant de glace. The Blizzard, « Kalopsia » (YouTube `FU644-9zVjM`) |
| `creatif` | `music.creatif.aria_math`, `biome_fest`, `blind_spots`, `dreiton`, `haunt_muskie`, `taswell` | définitif | `minecraft:music/game/creative/*` (les 6 morceaux propres au mode créatif) |

La pool `colonie` est vide exprès (abandonnée) : les anciens morceaux Minecraft provisoires ont été retirés du `sounds.json` du mod.

## La zone de la cité impériale

- **Forme** : un carré centré sur un point, de demi-côté `rayon`, sur toute la hauteur, dans une dimension. Un carré parce que la citadelle est un carré (`/interregne citadelle generer`).
- **Marge** : le thème démarre 6 blocs avant les murs. Une fois dedans, il faut dépasser le bord de 8 blocs pour être « dehors » : franchir la ligne ne fait pas jouer et couper le thème en boucle.
- **Données** : dans l'état de l'Empire (`Empire.cityZone`), sauvegardé avec le monde. Envoyée au client à la connexion et à chaque changement (`CityZonePayload`) : la musique est locale à chaque joueur, c'est le client qui regarde s'il est dedans.
- **Définition** : `/interregne citadelle generer` pose la zone toute seule (demi-taille + 6). Pour une cité construite à la main : debout au centre, `/interregne musique cite definir <rayon>` ; `retirer` ; `info`. Opérateurs (permission 2).

## La zone d'une colonie

La zone de la colonie telle que MineColonies la connaît (celle qui déclenche déjà le panneau d'entrée, `ColonyEntry`). Le serveur envoie au client chaque entrée et chaque sortie (`ColonyPresencePayload`, `MusicSync`) ; il ne joue rien. Pas de bloc à poser. Si l'idée d'une « enceinte » revient, elle se greffera sur la même pool.

## Tests

- **JUnit** (`mod/src/test/java/fr/kodistan/interregne/music/`) : priorités cité > colonie > survie, zone carrée et hystérésis, pause avant le retour de la musique de Minecraft, source sans morceau qui ne gagne jamais, pool lue depuis les noms d'événements, règle des placeholders, tirage sans répétition immédiate, courbe du fondu, envoi des deux paquets.
- **Commande de debug client** :
  - `/musique` : source active, zone de la cité (et distance au bord), colonie, pool, piste en cours (ou délai avant la prochaine), état de la musique de Minecraft, curseur Musique ;
  - `/musique pistes` : toutes les pools, placeholders marqués ;
  - `/musique forcer cite|colonie|survie|auto` : fait comme si on était dans une zone, pour entendre une pool sans aller la chercher (jusqu'à `auto` ou la déconnexion).

### À vérifier en jeu (non testable sans client)

1. **Hors colonie** : la musique de Minecraft joue ; au bout d'un moment, un morceau créatif sort (`/musique` annonce « la prochaine sera … creatif »).
2. **Dans une colonie** : en passant la frontière, la musique de Minecraft s'arrête, puis un morceau de la pool colonie démarre en fondu 2 à 6 s après. Un autre suit après une pause, jamais le même deux fois de suite.
3. **Dans la cité** : fondu vers le thème, qui boucle sans trou audible ; il passe devant la pool colonie si la cité est aussi dans une colonie.
4. **Retour** : en sortant, le thème s'éteint en 3 s, 10 s de silence, puis la musique de Minecraft revient.

Aussi : curseur Musique à 0 (silence complet, pas de crash), changement de dimension, déconnexion/reconnexion dans la cité.

## Limites connues

- La musique de Minecraft **n'a pas de fondu sortant** : en entrant dans une zone, le morceau en cours est coupé net, et c'est le morceau de la zone qui entre en fondu. Un vrai fondu croisé demanderait de remplacer le gestionnaire de musique de Minecraft (mixin), ce qu'on évite.
- Le mélange créatif ne s'applique pas au mode créatif en vol (Minecraft y joue déjà ces morceaux), ni au Nether, à l'End, sous l'eau ou dans la Deep Dark, dont l'ambiance fait partie du lieu.
- La part des morceaux créatifs (un sur quatre) est la constante `CREATIVE_SHARE` de `ClientMusic`.
- Si le `sounds.json` du pack référence un fichier absent, Minecraft ne le dit qu'une fois dans le journal (« Unable to play unknown soundEvent ») et le mod passe au morceau suivant.
