# Distant Horizons : voir les royaumes voisins de loin

Choix de Duncan (2026-12-21) : Distant Horizons (DH), intégré au pack, réglé pour un rendu « superbe », avec un monde
dont les LOD sont préchargés. Comparatif d'avant (DH 3.3.3, Voxy via Roxy, SeedGen) : branche `test/lod-dh-vs-voxy`.

## Version

**DH 3.4.1** (`launcher/pack/mods/distanthorizons.pw.toml`, `side = both`) : dernière version pour 1.21.1, elle
accepte tout NeoForge (`[*,)`), donc notre 21.1.268 figé. Serveur et clients doivent avoir la même version majeure.
Dans l'env de dev : `both distanthorizons` dans `mod/env/mods.txt` (client et serveur de test).

Shader : Solas V3.9 a ses programmes DH (`dh_terrain`, `dh_water`, `dh_shadow`) ; Iris 1.8.12 + Sodium 0.6.13 du
pack les charge : le journal du client dit « DH Ready, binding Iris event handlers… DH Iris events bound ». Rien à changer côté shader.

## Réglages (`launcher/pack/config/DistantHorizons.toml`, copie dans `mod/env/config/`)

Fichier écrit par DH 3.4.1 lui-même, cinq valeurs changées :

| Réglage | Usine | Kodistan | Pourquoi |
|---|---|---|---|
| `verticalQuality` | MEDIUM | HIGH | silhouettes des murailles, tours et toits plus justes de loin |
| `horizontalQuality` | MEDIUM | HIGH | la qualité tient plus loin avant de baisser |
| `numberOfThreads` | 8 (calculé sur la machine qui écrit le fichier) | 4 | ne pas imposer 8 fils à un petit processeur |
| `enableAutoUpdater` | true | false | le pack fixe la version ; une mise à jour seule casserait l'accord serveur/client |
| `enableCloudRendering` | true | false | sans shader, les nuages LOD de DH sont de gros pavés blancs au ras de la caméra ; Solas dessine les siens |

Gardés d'usine parce qu'ils sont déjà les meilleurs : distance LOD 256 chunks (4 km), résolution max `BLOCK`,
transition `DOUBLE_PASS` avec les chunks vanilla et fondu tramé, SSAO et anticrénelage, brouillard lointain DH
(sans shader ; avec Solas, c'est le shader qui dessine la brume).

Le fichier n'est pas `preserve` dans le pack : il est remis à chaque mise à jour, comme les réglages de Solas.

## Précharger un monde

DH fabrique ses LOD dans sa propre base (`<monde>/data/DistantHorizons.sqlite`, une par dimension) : les chunks déjà
générés sont seulement lus, le reste est calculé depuis la graine sans écrire de chunk dans `region/`.

```bash
# depuis mod/, monde dans run/client/saves, sous le verrou machine, en arrière-plan
MONDE=<nom> X=<centre x> Z=<centre z> RAYON=<chunks, 32 au moins> \
  bash ~/.claude/skills/oneshot/heavy.sh "dh precharge" -- bash tools/dh_precharge.sh
```

Le script recopie le monde dans `run/server/world`, lance un serveur dédié piloté par rcon, coupe le temps qui passe
(ticks aléatoires, feu, monstres, cycle jour/nuit, chunks de spawn) pendant `/dh pregen`, remet les règles d'origine,
arrête le serveur, puis compare les blocs de chaque chunk avant et après (`tools/dh_verif_regions.py`) : la sortie
est en erreur si un seul chunk existant a changé. Résultat dans `run/client/saves/<MONDE>_dh`, journal dans
`run/dh-precharge/`.

Une zone effacée ou refaite dans un monde fini garde son ancienne image au loin. `tools/cite_monde/remettre_origine.py`
retire ses tuiles (`lod-vider`), puis reprend (`lod-greffer`) celles d'un préchargement fait sur une copie jetable avec
`SANS_VERIF=1` (sans la comparaison, environ 10 min) : les autres tuiles ne changent pas.

En jeu, la même chose à la main : `/dh pregen start minecraft:overworld <x> <z> <rayon>`, `/dh pregen status`.

## Monde de playtest préchargé (2026-12-21)

`Couronne_vacante`, centre fontaine (56, 1968), **rayon 256 chunks** (4 096 blocs : la distance LOD de DH vue depuis la
cité, et tout l'anneau de colonisation, 2 500 à 3 000 blocs, avec de la marge). 263 000 chunks en 35 minutes
(630 chunks/s dans la zone déjà générée, 100 à 150 au-delà), base LOD de **1,1 Go** (`data/DistantHorizons.sqlite`).
Vérification : 27 197 chunks existants avant et après, **0 neuf, 0 disparu, 0 bloc changé** (la cité retouchée par
Duncan est intacte). Le temps de préchargement, la taille et la vitesse dépendent de la machine.

## Mesures (`tools/dh_mesure.sh`)

ShaderBench, client caché, RTX 4070 Ti Super, 1080p, distance vanilla 12, monde préchargé, 5 vues (`tools/shaderbench/dh/`).
Images par seconde = 1000 / max(temps GPU médian, temps CPU moyen), avec Solas (réglages Kodistan) :

| Vue | sans DH | DH qualité HIGH (retenu) | DH qualité MEDIUM |
|---|---|---|---|
| cité, jour | 268 | 155 | 158 |
| cité, nuit | 294 | 117 | 126 |
| ville à 1 km, jour | 366 | 174 | 230 |
| ville à 1 km, nuit | 335 | 165 | 219 |
| vue haute, couchant | 392 | 168 | 236 |

DH coûte environ +2 à +3,5 ms de GPU et +2 à +5 ms de CPU par image (les chiffres CPU bougent de ±1 ms d'une passe à
l'autre). HIGH coûte ~1,3 ms de GPU de plus que MEDIUM, mais garde les tours et les flèches de la cité à 1 km ; MEDIUM
en perd une partie. Le pire cas reste au-dessus de 115 i/s sur cette carte. Pas mesuré sur une petite machine.

ShaderBench force maintenant la vue en première personne : avec la caméra à l'épaule (Shoulder Surfing), la tête
translucide du spectateur apparaissait au milieu de chaque vue.
