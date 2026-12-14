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

Les bruitages de l'arène sont les événements `interregne:arene.*` de `sounds.json`. **Aujourd'hui, seul le « HOME RUN »
a son fichier** : les autres pointent encore vers des sons de Minecraft (état et reprise :
`arenes-retours-3/sons.md`).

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

## Annonceuse de l'arène (privée, jamais dans le dépôt)

Les voix de l'annonceuse viennent des enregistrements de Duncan (`atelier/arenePVP/sorted/`, ignoré par git). Elles ne
sont ni commitées ni distribuées : `./gradlew annonceusePrivee` en fait un pack de ressources local
(`interregne/annonceuse/` du client de dev et de l'instance du launcher où l'on joue). Tout marche sans ce pack.
