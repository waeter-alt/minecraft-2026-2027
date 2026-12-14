# Bruitages non vanilla (retours 3, critère 4)

**Pas fait : aucun bruitage n'a été téléchargé.** **95 clés `arene.*` jouent toujours un son de Minecraft**, dont
`arene.bouclier.brise`, sur le son provisoire `block.beacon.deactivate`.

Deux essais le 2026-12-14, arrêtés tous les deux sur un refus du site, sans contournement :

- `kenney.nl` : « 403 Forbidden » sur les huit pages de packs.
- `opengameart.org` (autorisé ensuite, avec `mixkit.co`) : son `robots.txt` interdit tout le site (`Disallow: /`) aux
  agents `Claude-Code`, `Claude-User`, `ClaudeBot` et `anthropic-ai`. Aucune page ni aucun fichier n'a été demandé
  au-delà du `robots.txt`, et pas sous un autre nom. La consigne étant d'arrêter les téléchargements au premier refus,
  rien n'a été pris sur Mixkit non plus, alors que son `robots.txt` n'interdit rien aux agents (seul `CCBot` l'est).

## Ce qui est prêt

| Outil | Rôle |
|---|---|
| `mod/tools/son_arene.py` | installe un fichier : mono, Ogg Vorbis, crête à -1,5 dBFS (volume perçu au-delà de 3 s), `sounds.json`, tableau de `../credits-sons.md` |
| `mod/tools/controle_sons.py` | bornes des fichiers et liste des clés encore vanilla ; **sort aujourd'hui en code 1** (95 clés) |
| `ArenaSoundsReplacedTest` | chaque clé dans exactement une liste, chaque fichier nommé présent ; le test « plus aucune clé vanilla » est **désactivé** (`@Disabled`), à réactiver une fois les sons posés |
| UiShot `arene-sons` | demande chaque clé au gestionnaire de sons du client et liste les introuvables |

Liste « matière » (19 clés, restent vanilla) : `rage.pas`, `piege.{trappe,marteaux,flechettes,ressort,gaz}`,
`presse.{monte,frappe}`, `renforts.{plante,atterrit,fumee}`, `feu.lave`, `batte.impact`,
`objet.{grenade,grenade_grave,grenade_queue,fumigene,foudre,perle}`. Tout le reste est à remplacer.

## Reprendre

1. Au choix de Duncan :
   - autoriser Mixkit seul (`https://mixkit.co/free-sound-effects/`), qui accepte l'accès automatique d'après son
     `robots.txt` ; son catalogue couvre-t-il les 95 clés ? Non vérifié ;
   - ou télécharger lui-même les packs depuis son navigateur, dans un dossier neuf hors du dépôt. Packs Kenney visés
     (`https://kenney.nl/assets/<nom>`, contenu non vérifié) : `interface-sounds`, `impact-sounds`, `digital-audio`,
     `rpg-audio`, `sci-fi-sounds`, `casino-audio`, `music-jingles`.
2. Une commande par clé : `python mod/tools/son_arene.py arene.<clé> <fichier> --source <page>` (`--nom` pour qu'un
   même fichier serve à plusieurs clés, `--volume` pour les sons répétés : touche, tictac, `roue.tic`).
3. `python -I mod/tools/controle_sons.py` jusqu'à « OK », retirer le `@Disabled`, capturer `arene-sons`.

## Hauteurs de lecture

Toutes les hauteurs des sons de l'arène à remplacer tiennent dans 0,8 à 1,25, pour ne pas déformer un fichier :
`arene.prime` (prime posée : 0,8 et 0,9), dernier `arene.zone.tictac` (1,25), seconde corne de `arene.frenesie` (1,25),
`arene.serie.recompense` et `arene.influence.gain` (montée plafonnée à 1,25). Les grenades, sons de matière, gardent
les leurs.
