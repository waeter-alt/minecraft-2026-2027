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

Les événements `interregne:arene.*` sont en tête de `sounds.json` (foule, socles, cristal, Hâte, Bond, Rage, Bouclier,
batte, renforts, largage). **Aujourd'hui, tous pointent vers des sons de Minecraft** (`"type": "event"`) : aucun fichier
n'a encore été téléchargé. Les sons de foule, de batte et le « HOME RUN » viendront de banques libres (OpenGameArt,
freesound), mais chaque téléchargement attend l'accord de Duncan sur la liste (titre, lien, taille).

Pour remplacer un son, une commande par fichier téléchargé, depuis la racine du dépôt (ffmpeg requis) :

```
python mod/tools/son_arene.py <événement> <fichier téléchargé> --source <page> --auteur <nom> --licence <licence>
    [--debut <s>] [--duree <s>] [--nom <nom_du_ogg>] [--ajouter]
```

Le script convertit en Ogg mono dans `mod/src/main/resources/assets/interregne/sounds/arene/`, réécrit l'entrée de
`sounds.json` (le son vanilla d'attente disparaît ; `--ajouter` garde les fichiers déjà posés comme variantes tirées au
hasard) et ajoute la ligne au tableau ci-dessous. Il ne télécharge rien. Aucun code à changer.

| Usage | Source | Auteur | Licence |
|---|---|---|---|
| `arene.batte.homerun` : `arene/batte_homerun.ogg` | https://www.youtube.com/watch?v=9i4T6nRPC1Q | Sadoc Munoz (YouTube) | non précisée |

### Candidats proposés (2026-12-03), rien de téléchargé

Liste repérée par recherche, à valider par Duncan avant tout téléchargement. La licence et la taille sont à
confirmer sur la page au moment du téléchargement : la recherche n'en donne qu'un aperçu.

| Usage visé | Candidat | Auteur | Licence annoncée | Remarque |
|---|---|---|---|---|
| Foule (`arene.foule.kill`, `arene.foule.grand`) | [Crowd Shouting/Speaking Ambience](https://opengameart.org/content/crowd-shoutingspeaking-ambience) | StarNinjas | CC0 | foule qui crie, plutôt rugueuse |
| Foule, variante | [Free Crowd Cheering Sounds](https://opengameart.org/content/free-crowd-cheering-sounds) | Gregor Quendel | CC BY 4.0 (attribution) | vraies acclamations, fortes / douces / rythmées |
| Coup de batte (`arene.batte.impact`) | [RPG Sound Effect Pack](https://opengameart.org/content/rpg-sound-effect-pack), fichier `baseballbat.ogg` | Delta12 Studio | CC0 | le seul vrai son de batte trouvé |
| Coup de batte, variantes | [Thwack Sounds](https://opengameart.org/content/thwack-sounds) | AntumDeluge | CC0 | impacts secs |
| « HOME RUN » (`arene.batte.homerun`) | [Announcer Voice Pack (Sports, Female)](https://opengameart.org/content/announcer-voice-pack-sports-female) | WinterWalrus | à confirmer | couvre le baseball ; la présence d'un « home run » n'est pas vérifiée |

Si aucun « home run » libre ne convient, l'autre piste est une prise de voix de Duncan, déposée comme l'annonceuse.

**Ce qui bloque (2026-12-03)** : OpenGameArt refuse la lecture automatique de ces pages (HTTP 403). Ni la taille, ni la
liste exacte des fichiers des archives, ni la licence n'ont donc pu être confirmées par un agent, et aucun téléchargement
n'a été fait sans l'accord de Duncan. Une fois la liste validée et les fichiers récupérés, il reste une commande par son :

```
python mod/tools/son_arene.py arene.foule.kill   <clameur courte>  --duree 2 --source <page> --auteur <nom> --licence <licence>
python mod/tools/son_arene.py arene.foule.grand  <acclamations>    --duree 5 --source <page> --auteur <nom> --licence <licence>
python mod/tools/son_arene.py arene.batte.impact <baseballbat.ogg>           --source https://opengameart.org/content/rpg-sound-effect-pack --auteur "Delta12 Studio" --licence CC0
python mod/tools/son_arene.py arene.batte.homerun <voix « home run »>        --source <page> --auteur <nom> --licence <licence>
```

Les autres événements `arene.*` (socles, cristal, Rage, Bouclier, renforts, largage) gardent leurs sons vanilla : la
fiche du chantier ne demande des banques libres que pour la foule, la batte et le « HOME RUN ».

## Annonceuse de l'arène (privée, jamais dans le dépôt)

Les voix de l'annonceuse viennent des enregistrements de Duncan (`atelier/arenePVP/sorted/`, ignoré par git). Elles ne
sont ni commitées ni distribuées : `./gradlew annonceusePrivee` en fait un pack de ressources local
(`interregne/annonceuse/` du client de dev et de l'instance du launcher où l'on joue). Tout marche sans ce pack.
