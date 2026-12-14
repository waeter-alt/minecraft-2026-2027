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

## Arène (mode PvP)

Les bruitages de l'arène sont les événements `interregne:arene.*` de `sounds.json`. Une partie pointe encore vers des
sons de Minecraft (liste et reprise : `arenes-retours-3/sons.md`). La page Mixkit indiquée est la catégorie où le son
est listé (parfois en page 2 ou 3) ; le numéro est celui du fichier. Les fichiers ont été raccourcis, avec fondus.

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
| `arene.zone.repousse` : `arene/zone_repousse.ogg` | https://mixkit.co/free-sound-effects/sci-fi/ (« Synthetic sci fi wobble », n° 278) | 11.5 ko |
| `arene.zone.ejection` : `arene/zone_ejection.ogg` | https://mixkit.co/free-sound-effects/transition/ (« Vacuum swoosh transition », n° 1465) | 19.5 ko |
| `arene.zone.tictac` : `arene/zone_tictac.ogg` | https://mixkit.co/free-sound-effects/clock/ (« Clock ticker single », n° 1061) | 5.4 ko |
| `arene.batte.tictac` : `arene/batte_tictac.ogg` | https://mixkit.co/free-sound-effects/clock/ (« Tick tock clock close up », n° 1059) | 5.0 ko |
| `arene.batte.charge` : `arene/batte_charge.ogg` | https://mixkit.co/free-sound-effects/video-game/ (« Player Boost Recharging », n° 2040) | 17.0 ko |
| `arene.roue.tic` : `arene/roue_tic.ogg` | https://mixkit.co/free-sound-effects/click/ (« Interface click », n° 1126) | 5.7 ko |
| `arene.roue.recompense` : `arene/roue_recompense.ogg` | https://mixkit.co/free-sound-effects/slot-machine/ (« Payout award », n° 1934) | 31.6 ko |
| `arene.objectif.capture` : `arene/objectif_capture.ogg` | https://mixkit.co/free-sound-effects/horn/ (« Successful horns fanfare », n° 722) | 28.5 ko |
| `arene.prime` : `arene/prime.ogg` | https://mixkit.co/free-sound-effects/bell/ (« Achievement bell », n° 600) | 11.1 ko |
| `arene.serie.recompense` : `arene/serie_recompense.ogg` | https://mixkit.co/free-sound-effects/video-game/ (« Game experience level increased », n° 2062) | 24.4 ko |
| `arene.touche` : `arene/touche.ogg` | https://mixkit.co/free-sound-effects/hit/ (« Small hit in a game », n° 2072) | 5.7 ko |
| `arene.evenement.preavis` : `arene/evenement_preavis.ogg` | https://mixkit.co/free-sound-effects/cinematic/ (« Cinematic church bell hit », n° 619) | 27.5 ko |
| `arene.foule.kill` : `arene/foule_kill.ogg` | https://mixkit.co/free-sound-effects/crowd/ (« Male crowd cheering short », n° 459) | 32.9 ko |
| `arene.foule.grand` : `arene/foule_grand.ogg` | https://mixkit.co/free-sound-effects/crowd/ (« Huge crowd cheering victory », n° 462) | 53.0 ko |
| `arene.socle.rare` : `arene/socle_rare.ogg` | https://mixkit.co/free-sound-effects/video-game/ (« Winning an extra bonus », n° 2060) | 18.4 ko |
| `arene.socle.epique` : `arene/socle_epique.ogg` | https://mixkit.co/free-sound-effects/alerts/ (« Unlock new item game notification », n° 254) | 18.2 ko |
| `arene.socle.legendaire` : `arene/socle_legendaire.ogg` | https://mixkit.co/free-sound-effects/coin/ (« Achievement completed », n° 2068) | 19.0 ko |
| `arene.coeur_or` : `arene/coeur_or.ogg` | https://mixkit.co/free-sound-effects/win/ (« Ethereal fairy win sound », n° 2019) | 27.5 ko |
| `arene.ramassage.bonus` : `arene/ramassage_bonus.ogg` | https://mixkit.co/free-sound-effects/alerts/ (« Bonus earned in video game », n° 2058) | 13.2 ko |
| `arene.ramassage.grand_bonus` : `arene/ramassage_grand_bonus.ogg` | https://mixkit.co/free-sound-effects/slot-machine/ (« Melodic bonus collect », n° 1938) | 18.0 ko |
| `arene.ramassage.dore` : `arene/ramassage_dore.ogg` | https://mixkit.co/free-sound-effects/slot-machine/ (« Magical coin win », n° 1936) | 24.2 ko |
| `arene.rage.debut` : `arene/rage_debut.ogg` | https://mixkit.co/free-sound-effects/roar/ (« Big monster roar », n° 1970) | 34.4 ko |
| `arene.bouclier.brise` : `arene/bouclier_brise.ogg` | https://mixkit.co/free-sound-effects/break/ (« Glass break with hammer thud », n° 759) | 12.2 ko |
| `arene.objet.totem` : `arene/objet_totem.ogg` | https://mixkit.co/free-sound-effects/spell/ (« Medium healing spell », n° 880) | 30.1 ko |
| `arene.influence.gain` : `arene/influence_gain.ogg` | https://mixkit.co/free-sound-effects/magic/ (« Fairy glitter », n° 867) | 20.3 ko |
| `arene.largage.descente` : `arene/largage_descente.ogg` | https://mixkit.co/free-sound-effects/swoosh/ (« Swoosh wind passing », n° 1167) | 28.9 ko |
| `arene.coffre.sortie` : `arene/coffre_sortie.ogg` | https://mixkit.co/free-sound-effects/rock/ (« Stones and rocks falling », n° 400) | 20.3 ko |
| `arene.ko.explosion` : `arene/ko_explosion.ogg` | https://mixkit.co/free-sound-effects/boom/ (« Short explosion », n° 1694) | 9.5 ko |
| `arene.ko.scintillement` : `arene/ko_scintillement.ogg` | https://mixkit.co/free-sound-effects/sparkle/ (« Fairy magic sparkle », n° 871) | 12.5 ko |
| `arene.piege.signal` : `arene/piege_signal.ogg` | https://mixkit.co/free-sound-effects/sci-fi/ (« Sci Fi bleep alarm », n° 909) | 11.1 ko |
| `arene.piege.alarme` : `arene/piege_alarme.ogg` | https://mixkit.co/free-sound-effects/alarm/ (« Facility alarm », n° 908) | 21.4 ko |
| `arene.piege.pret` : `arene/piege_pret.ogg` | https://mixkit.co/free-sound-effects/sci-fi/ (« Sci Fi confirmation », n° 914) | 12.0 ko |
| `arene.piege.surtension_foudre` : `arene/tonnerre.ogg` | https://mixkit.co/free-sound-effects/impact/ (« Fast thunder impact », n° 1279) | 34.9 ko |
| `arene.glace.blizzard` : `arene/glace_blizzard.ogg` | https://mixkit.co/free-sound-effects/wind/ (« Blizzard cold winds », n° 1153) | 62.4 ko |
| `arene.glace.feu` : `arene/glace_feu.ogg` | https://mixkit.co/free-sound-effects/fire/ (« Fast ignition fire », n° 1349) | 35.1 ko |
| `arene.glace.feu_souffle` : `arene/glace_feu_souffle.ogg` | https://mixkit.co/free-sound-effects/fire/ (« Big fire flame burning », n° 1331) | 43.0 ko |
| `arene.jungle.benediction` : `arene/jungle_benediction.ogg` | https://mixkit.co/free-sound-effects/magic/ (« Fairy bell bless », n° 864) | 35.9 ko |
| `arene.portes.passage` : `arene/portes_passage.ogg` | https://mixkit.co/free-sound-effects/magic/ (« Fairy teleport », n° 868) | 24.2 ko |
| `arene.portes.brouillage` : `arene/portes_brouillage.ogg` | https://mixkit.co/free-sound-effects/cinematic/ (« Glitch sci fi rewind transition », n° 1093) | 35.0 ko |
| `arene.portes.doree` : `arene/portes_doree.ogg` | https://mixkit.co/free-sound-effects/magic/ (« Choir magic shine », n° 658) | 48.3 ko |
| `arene.portes.doree_gain` : `arene/portes_doree_gain.ogg` | https://mixkit.co/free-sound-effects/win/ (« Winning chimes », n° 2015) | 20.8 ko |
| `arene.feu.forge_ardente` : `arene/feu_forge_ardente.ogg` | https://mixkit.co/free-sound-effects/fire/ (« Big fire spell burning », n° 1332) | 34.2 ko |
| `arene.feu.cheminee_entree` : `arene/feu_cheminee_entree.ogg` | https://mixkit.co/free-sound-effects/swoosh/ (« Short fire whoosh », n° 1345) | 15.4 ko |
| `arene.feu.cheminee_sortie` : `arene/feu_cheminee_sortie.ogg` | https://mixkit.co/free-sound-effects/swoosh/ (« Catapult fire whoosh », n° 1344) | 26.8 ko |
| `arene.feu.bombe_depart` : `arene/feu_bombe_depart.ogg` | https://mixkit.co/free-sound-effects/fire/ (« Fireball spell », n° 1347) | 21.6 ko |
| `arene.feu.bombe_impact` : `arene/feu_bombe_impact.ogg` | https://mixkit.co/free-sound-effects/fire/ (« Fire explosion », n° 1343) | 28.3 ko |
| `arene.feu.forge_prise` : `arene/enclume.ogg` | https://mixkit.co/free-sound-effects/hit/ (« Hammer bounce in the forge », n° 836) | 11.9 ko |
| `arene.feu.lame` : `arene/feu_lame.ogg` | https://mixkit.co/free-sound-effects/swoosh/ (« Big fire magic swoosh », n° 1327) | 18.0 ko |
| `arene.feu.lame_fin` : `arene/feu_lame_fin.ogg` | https://mixkit.co/free-sound-effects/swoosh/ (« Steam swoosh », n° 1458) | 14.8 ko |
| `arene.feu.forge_cloche` : `arene/feu_forge_cloche.ogg` | https://mixkit.co/free-sound-effects/clock/ (« Classic clock gong », n° 1066) | 39.5 ko |
| `arene.tenebres.bruit` : `arene/tenebres_bruit.ogg` | https://mixkit.co/free-sound-effects/heartbeat/ (« Human single heart beat », n° 490) | 7.6 ko |
| `arene.tenebres.sanctuaire` : `arene/tenebres_sanctuaire.ogg` | https://mixkit.co/free-sound-effects/monster/ (« Creature long screech », n° 307) | 28.0 ko |
| `arene.tenebres.flamme` : `arene/tenebres_flamme.ogg` | https://mixkit.co/free-sound-effects/fire/ (« Wizard fire woosh », n° 1326) | 8.0 ko |
| `arene.abysses.pulsation` : `arene/abysses_pulsation.ogg` | https://mixkit.co/free-sound-effects/cinematic/ (« Deep heartbeat impact », n° 498) | 15.9 ko |
| `arene.abysses.capture` : `arene/abysses_capture.ogg` | https://mixkit.co/free-sound-effects/water/ (« Healing water spell with deep hit », n° 877) | 36.2 ko |
| `arene.jungle.orage` : `arene/tonnerre.ogg` | https://mixkit.co/free-sound-effects/impact/ (« Fast thunder impact », n° 1279) | 34.9 ko |
| `arene.feu.lame_enclume` : `arene/enclume.ogg` | https://mixkit.co/free-sound-effects/hit/ (« Hammer bounce in the forge », n° 836) | 11.9 ko |

## Annonceuse de l'arène (privée, jamais dans le dépôt)

Les voix de l'annonceuse viennent des enregistrements de Duncan (`atelier/arenePVP/sorted/`, ignoré par git). Elles ne
sont ni commitées ni distribuées : `./gradlew annonceusePrivee` en fait un pack de ressources local
(`interregne/annonceuse/` du client de dev et de l'instance du launcher où l'on joue). Tout marche sans ce pack.
