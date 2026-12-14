# Bruitages non vanilla (retours 3, critère 4)

**Fait en partie (2026-12-14) : 58 des 96 clés à remplacer jouent un bruitage à nous** (dont le « HOME RUN », déjà là).
**38 restent sur un son de Minecraft**, listées plus bas. **Personne n'a encore écouté aucun de ces sons** : ils ont été
choisis sur leur titre, leur durée et leur niveau mesuré.

Sources essayées, sans contournement à chaque refus :

- `kenney.nl` : « 403 Forbidden » sur les pages de packs.
- `opengameart.org` : son `robots.txt` interdit tout le site aux agents `Claude-Code`, `Claude-User` et `anthropic-ai`.
- `mixkit.co` : source des 55 fichiers posés, pour 57 clés. Son serveur de fichiers a répondu « 403 Forbidden » au fichier n° 2155 ; les
  téléchargements se sont arrêtés là. Les sons repérés au-delà ne sont pas obtenus.

## Outils

| Outil | Rôle |
|---|---|
| `mod/tools/son_arene.py` | installe un fichier : mono, Ogg Vorbis, crête à -1,5 dBFS (volume perçu au-delà de 3 s), `sounds.json`, tableau de `../credits-sons.md` |
| `mod/tools/controle_sons.py` | bornes des fichiers et liste des clés encore vanilla ; **sort en code 1 tant qu'il en reste** |
| `ArenaSoundsReplacedTest` | chaque clé dans exactement une liste, chaque fichier nommé présent ; les clés encore vanilla sont exactement celles de sa liste `AWAITED`, qui ne fait que se vider |
| UiShot `arene-sons` | demande chaque clé au gestionnaire de sons du client et liste les introuvables |

Liste « matière » (19 clés, restent vanilla) : `rage.pas`, `piege.{trappe,marteaux,flechettes,ressort,gaz}`,
`presse.{monte,frappe}`, `renforts.{plante,atterrit,fumee}`, `feu.lave`, `batte.impact`,
`objet.{grenade,grenade_grave,grenade_queue,fumigene,foudre,perle}`.

Deux fichiers servent à deux clés : `tonnerre.ogg` (foudre de la surtension et orage de la Jungle) et `enclume.ogg`
(prise de la Forge et coup d'enclume).

## Page d'écoute (choix de Duncan)

`.claude/oneshot/arenes-retours-3/ecoute/index.html` dans le worktree `arenes-retours-3-af9a75` (hors git) : il écoute,
coche et recopie le texte. Les numéros sont ceux de Mixkit ; `ecoute/sons/<numéro>.ogg` est déjà découpé et normalisé,
donc posable tel quel avec `son_arene.py`. La correspondance action ↔ clé est dans la page (`data-keys`). Les sons de
matière (grenade, foudre, coup de batte, pas du géant) ne se posent qu'avec son choix.

`arene.cristal` et `arene.eclat` ne sont plus joués par aucun code : inutile de leur chercher un son.

## Finir

1. Télécharger depuis un navigateur, dans un dossier neuf hors du dépôt, les sons de la liste ci-dessous
   (`https://mixkit.co/free-sound-effects/<catégorie>/`, parfois en page 2 ou 3), ou d'autres au choix.
2. Une commande par clé : `python mod/tools/son_arene.py arene.<clé> <fichier> --source <page> --duree <s>`
   (`--debut` si le début est mou, `--nom` pour qu'un même fichier serve à plusieurs clés, `--volume` pour les sons
   répétés). L'outil ne fait pas de fondu : couper un son long sur une fin douce, ou faire le fondu avant.
3. Retirer la clé de la liste `AWAITED` d'`ArenaSoundsReplacedTest`, puis `python -I mod/tools/controle_sons.py`.

## Les 38 clés restantes

### Mouvements et bonus actifs (4)

| Clé `arene.` | Son Mixkit repéré | Catégorie | Garder |
|---|---|---|---|
| `tremplin` | aucun (le seul saut obtenu dure 0,09 s) | | |
| `bond` | Video game spin jump, n° 2648 | `jump` | 1,0 s |
| `hate` | Sci fi power up, n° 3160 | `sci-fi` | 1,5 s |
| `rage.pop` | Long pop, n° 2358 | `alerts` | 0,8 s |

### Socles, cœurs et ramassages (7)

| Clé `arene.` | Son Mixkit repéré | Catégorie | Garder |
|---|---|---|---|
| `socle.courant` | Item chirp, n° 3212 | `technology` | 0,6 s |
| `socle.dore` | Magic glitter shot, n° 2353 | `cinematic` | 3,5 s |
| `cristal` | Crystal chime, n° 3108 | `sci-fi` | 1,5 s |
| `coeur` | Video game health recharge, n° 2837 | `video-game` | 1,2 s |
| `eclat` | Magic sparkle touch, n° 3083 | `sparkle` | 1,2 s |
| `ramassage.objet` | Collect material, n° 3209 | `click` | 0,9 s |
| `ramassage.relique` | Video game magic item unlock, n° 2349 | `magic` | 2,2 s |

### Combat et K.O. (5)

| Clé `arene.` | Son Mixkit repéré | Catégorie | Garder |
|---|---|---|---|
| `kill` | Electronic retro block hit, n° 2185 | `hit` | 0,7 s |
| `bouclier.absorbe` | Hitting metal armor, n° 2775 | `hit` | 0,8 s |
| `ko.coup` | Impact of a strong punch, n° 2155 | `hit` | 0,8 s |
| `ko.fusee` | Fast whistle firework, n° 3103 | `fireworks` | 2,0 s |
| `ko.eclat` | Fireworks bang in sky, n° 2989 | `fireworks` | 2,5 s |

### Annonces, largage, coffre, roue (6)

| Clé `arene.` | Son Mixkit repéré | Catégorie | Garder |
|---|---|---|---|
| `objectif.conteste` | Double beep tone alert, n° 2868 | `tones` | 0,8 s |
| `frenesie` | Warfare horn, n° 2289 | `cinematic` | 4,0 s |
| `largage.annonce` | Clear announce tones, n° 2861 | `tones` | 3,0 s |
| `largage.ouvre` | Open special box, n° 3190 | `sci-fi` | 2,0 s |
| `coffre.fissure` | Collapsing structure, n° 2958 | `break` | 3,0 s |
| `roue.verrou` | Gear metallic lock sound, n° 2858 | `lock` | 0,8 s |

### Le Piège (électricité) (6)

| Clé `arene.` | Son Mixkit repéré | Catégorie | Garder |
|---|---|---|---|
| `piege.arc` | Electricity lightning blast, n° 2601 | `lightning` | 1,5 s |
| `piege.transfert` | Sci fi warp slide, n° 3113 | `sci-fi` | 1,5 s |
| `noyau.surcharge` | Electronics power up, n° 2602 | `technology` | 4,5 s |
| `piege.surtension_preavis` | Electric charge hum, n° 3201 | `swell` | 2,0 s |
| `piege.surtension_debut` | Heavy electric shockwave impact, n° 2599 | `electricity` | 4,0 s |
| `piege.surtension_fin` | Spaceship engines slow down, n° 2737 | `sci-fi` | 3,0 s |

### Le Feu (volcan) (4)

| Clé `arene.` | Son Mixkit repéré | Catégorie | Garder |
|---|---|---|---|
| `feu.eruption` | Erupting volcano, n° 2441 | `volcano` | 7,0 s |
| `feu.grondement` | Inside a volcano, n° 2438 | `volcano` | 6,0 s |
| `feu.fin_eruption` | Lava entering water, n° 2446 | `volcano` | 2,0 s |
| `feu.forge_tiedit` | Volcano lava hiss, n° 2447 | `volcano` | 1,2 s |

### Ténèbres (4)

| Clé `arene.` | Son Mixkit repéré | Catégorie | Garder |
|---|---|---|---|
| `tenebres.panne` | Futuristic electronic engine fail, n° 2941 | `glitch` | 4,0 s |
| `tenebres.preavis` | Electricity buzz, n° 2593 | `electricity` | 1,8 s |
| `tenebres.vacille` | Small electric glitch, n° 2595 | `glitch` | 0,6 s |
| `tenebres.retour` | Machine activation short, n° 3180 | `sci-fi` | 1,8 s |

### Abysses (2)

| Clé `arene.` | Son Mixkit repéré | Catégorie | Garder |
|---|---|---|---|
| `abysses.maelstrom` | Storm vortex, n° 2410 | `storm` | 6,5 s |
| `abysses.maelstrom_grondement` | Bass rumble hum, n° 2297 | `transition` | 5,0 s |

## Hauteurs de lecture

Les sons à remplacer sont tous joués entre 0,8 et 1,25, pour ne pas déformer un fichier : `arene.prime` (prime posée :
0,8 et 0,9), dernier `arene.zone.tictac` (1,25), seconde corne de `arene.frenesie` (1,25), `arene.serie.recompense` et
`arene.influence.gain` (montée plafonnée à 1,25). Les grenades, sons de matière, gardent les leurs.
