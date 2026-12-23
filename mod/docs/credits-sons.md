# Crédits des sons des troupes (légionnaire, archère)

Les voix des deux troupes viennent de banques libres téléchargées sur OpenGameArt (2026-11-18), découpées en
sons séparés, passées en mono et converties en Ogg Vorbis (script jetable, pas dans le dépôt). Elles remplacent les
répliques génériques de pilleur de MineColonies (« who wants to fight » et les cris de douleur / de mort).
Les fichiers utilisés sont sous `mod/src/main/resources/assets/interregne/sounds/troops/`, listés dans `sounds.json`.

| Usage | Source | Auteur | Licence |
|---|---|---|---|
| Légionnaire : blessure (`hurt1-5`), cris d'attaque (`attack1-5`) | [Male Grunt/Yelling sounds](https://opengameart.org/content/male-gruntyelling-sounds) | megaboots | CC0 (double licence OGA-BY 3.0 / CC0, on prend CC0) |
| Légionnaire : mort (`death1-5`) | [grunts of male death and pain](https://opengameart.org/content/grunts-male-death-and-pain) | Pompei2 | CC0 |
| Archère : mort (`death1-4`) | [Female screams](https://opengameart.org/content/female-screams) : les 4 fichiers CC0 de l'archive (tcrocker68 x2, pushkin, Archeos, via freesound.org) | OmeroIvey (compilation) | CC0 |
| Archère : blessure (`hurt1-6`), effort de tir (`shoot1-5`) | [Female Gruntwork - 1](https://opengameart.org/content/female-gruntwork-1) | Snabisch | **CC BY-SA 4.0** : attribution obligatoire, et toute adaptation de ces sons reste en CC BY-SA 4.0 |

Seules les voix d'archère `hurt` et `shoot` ne sont pas CC0. Si la licence pose problème, les remplacer par des
sons CC0 (ou retirer `archer.hurt` / `archer.shoot` de `sounds.json`).

## Sons de la montée de niveau (RPG)

`sounds/rpg/montee_niveau.ogg` (fanfare, environ 4 s) et `sounds/rpg/badge.ogg` (carillon, moins d'une seconde) sont
de la synthèse maison : `mod/tools/gen_sons_niveau.py` les génère avec numpy (souffle, impact grave, cloches, nappe,
repris du WebAudio de `mod/docs/maquette-montee-niveau.html`), puis ffmpeg les encode en Ogg Vorbis. Aucune source
externe, aucune licence à créditer. Les icônes 9x9 de `textures/gui/rpg/` viennent de `mod/tools/gen_icones_niveau.py`.

## Arène (mode PvP)

Les bruitages de l'arène sont les événements `interregne:arene.*` de `sounds.json`. Duncan les a choisis à l'oreille :
ceux du tableau jouent un fichier à nous, les autres un son de Minecraft (détail : `arenes-retours-3/sons.md`). La page
Mixkit indiquée est la catégorie où le son est listé (parfois en page 2 ou 3) ; le numéro est celui du fichier. Les
fichiers ont été raccourcis, avec fondus.

Pour remplacer un son, une commande par fichier téléchargé, depuis la racine du dépôt (ffmpeg, numpy et soundfile
requis) :

```
python mod/tools/son_arene.py <événement> <fichier téléchargé> --source <page>
    [--debut <s>] [--duree <s>] [--volume <0-1>] [--nom <nom_du_ogg>] [--ajouter]
python -I mod/tools/controle_sons.py
```

Le script convertit en Ogg mono normalisé dans `mod/src/main/resources/assets/interregne/sounds/arene/`, réécrit
l'entrée de `sounds.json` (le son vanilla d'attente disparaît ; `--ajouter` garde les fichiers déjà posés comme variantes
tirées au hasard) et ajoute la ligne au tableau ci-dessous. Il ne télécharge rien. Aucun code à changer.

| Événement : fichier | Page source | Taille |
|---|---|---|
| `arene.batte.homerun` : `arene/batte_homerun.ogg` | https://www.youtube.com/watch?v=9i4T6nRPC1Q (Sadoc Munoz) | 20.1 ko |
| `arene.ko.fusee` : `arene/ko_fusee.ogg` | https://mixkit.co/free-sound-effects/swoosh/ (« Catapult fire whoosh », n° 1344) | 26.8 ko |
| `arene.ko.explosion` : `arene/ko_explosion.ogg` | https://mixkit.co/free-sound-effects/boom/ (« Short explosion », n° 1694) | 9.5 ko |
| `arene.serie.recompense` : `arene/serie_recompense.ogg` | https://mixkit.co/free-sound-effects/alerts/ (« Unlock new item game notification », n° 254) | 18.2 ko |
| `arene.prime` : `arene/pieces.ogg` | https://mixkit.co/free-sound-effects/slot-machine/ (« Magical coin win », n° 1936) | 24.2 ko |
| `arene.influence.gain` : `arene/carillon.ogg` | https://mixkit.co/free-sound-effects/win/ (« Winning chimes », n° 2015) | 20.8 ko |
| `arene.evenement.preavis` : `arene/evenement_preavis.ogg` | https://mixkit.co/free-sound-effects/cinematic/ (« Cinematic church bell hit », n° 619) | 27.5 ko |
| `arene.frenesie` : `arene/frenesie.ogg` | https://mixkit.co/free-sound-effects/roar/ (« Big monster roar », n° 1970) | 34.4 ko |
| `arene.socle.legendaire` : `arene/socle_legendaire.ogg` | https://mixkit.co/free-sound-effects/magic/ (« Choir magic shine », n° 658) | 48.3 ko |
| `arene.socle.dore` : `arene/cloche_fee.ogg` | https://mixkit.co/free-sound-effects/magic/ (« Fairy bell bless », n° 864) | 35.9 ko |
| `arene.coeur` : `arene/coeur.ogg` | https://mixkit.co/free-sound-effects/magic/ (« Fairy glitter », n° 867) | 20.3 ko |
| `arene.ramassage.dore` : `arene/pieces.ogg` | https://mixkit.co/free-sound-effects/slot-machine/ (« Magical coin win », n° 1936) | 24.2 ko |
| `arene.hate` : `arene/charge.ogg` | https://mixkit.co/free-sound-effects/video-game/ (« Player Boost Recharging », n° 2040) | 17.0 ko |
| `arene.bond` : `arene/bond.ogg` | https://mixkit.co/free-sound-effects/video-game/ (« Quick jump arcade game », n° 239) | 5.2 ko |
| `arene.bouclier.absorbe` : `arene/bouclier_absorbe.ogg` | https://mixkit.co/free-sound-effects/hit/ (« Hammer bounce in the forge », n° 836) | 11.9 ko |
| `arene.bouclier.brise` : `arene/bouclier_brise.ogg` | https://mixkit.co/free-sound-effects/break/ (« Glass break with hammer thud », n° 759) | 12.2 ko |
| `arene.objet.totem` : `arene/objet_totem.ogg` | https://mixkit.co/free-sound-effects/spell/ (« Medium healing spell », n° 880) | 30.1 ko |
| `arene.coffre.fissure` : `arene/coffre_fissure.ogg` | https://mixkit.co/free-sound-effects/rock/ (« Stones and rocks falling », n° 400) | 20.3 ko |
| `arene.coffre.sortie` : `arene/coffre_sortie.ogg` | https://mixkit.co/free-sound-effects/fire/ (« Fire explosion », n° 1343) | 28.3 ko |
| `arene.roue.recompense` : `arene/roue_recompense.ogg` | https://mixkit.co/free-sound-effects/coin/ (« Achievement completed », n° 2068) | 19.0 ko |
| `arene.objectif.conteste` : `arene/objectif_conteste.ogg` | https://mixkit.co/free-sound-effects/alarm/ (« Facility alarm », n° 908) | 21.4 ko |
| `arene.zone.repousse` : `arene/zone_repousse.ogg` | https://mixkit.co/free-sound-effects/sci-fi/ (« Synthetic sci fi wobble », n° 278) | 11.5 ko |
| `arene.batte.charge` : `arene/charge.ogg` | https://mixkit.co/free-sound-effects/video-game/ (« Player Boost Recharging », n° 2040) | 17.0 ko |
| `arene.jungle.benediction` : `arene/cloche_fee.ogg` | https://mixkit.co/free-sound-effects/magic/ (« Fairy bell bless », n° 864) | 35.9 ko |
| `arene.glace.feu` : `arene/glace_feu.ogg` | https://mixkit.co/free-sound-effects/fire/ (« Fast ignition fire », n° 1349) | 35.1 ko |
| `arene.glace.feu_souffle` : `arene/glace_feu_souffle.ogg` | https://mixkit.co/free-sound-effects/fire/ (« Big fire flame burning », n° 1331) | 43.0 ko |
| `arene.portes.brouillage` : `arene/portes_brouillage.ogg` | https://mixkit.co/free-sound-effects/cinematic/ (« Glitch sci fi rewind transition », n° 1093) | 35.0 ko |
| `arene.portes.doree_gain` : `arene/carillon.ogg` | https://mixkit.co/free-sound-effects/win/ (« Winning chimes », n° 2015) | 20.8 ko |
| `arene.feu.lame` : `arene/feu_lame.ogg` | https://mixkit.co/free-sound-effects/swoosh/ (« Big fire magic swoosh », n° 1327) | 18.0 ko |
| `arene.abysses.capture` : `arene/abysses_capture.ogg` | https://mixkit.co/free-sound-effects/water/ (« Healing water spell with deep hit », n° 877) | 36.2 ko |
| `arene.coeur_or` : `arene/coeur_or.ogg` | https://mixkit.co/free-sound-effects/magic/ (« Magic notification ring », n° 2344) | 30.5 ko |
| `arene.largage.annonce` : `arene/largage_annonce.ogg` | https://mixkit.co/free-sound-effects/flying/ (« Aircraft flyby », n° 3170) | 40.6 ko |
| `arene.roue.verrou` : `arene/roue_verrou.ogg` | https://mixkit.co/free-sound-effects/arcade/ (« Video game lock », n° 2851) | 14.5 ko |

## Annonceuse de l'arène (privée, jamais dans le dépôt)

Les voix de l'annonceuse viennent des enregistrements de Duncan (`atelier/arenePVP/sorted/`, ignoré par git). Elles ne
sont ni commitées ni distribuées : `./gradlew annonceusePrivee` en fait un pack de ressources local
(`interregne/annonceuse/` du client de dev et de l'instance du launcher où l'on joue). Tout marche sans ce pack.
