# Bruitages non vanilla (retours 3, critère 4)

**Pas fait : aucun bruitage n'a été téléchargé.** Le 2026-12-14, les huit pages de packs de `kenney.nl`, la source
prévue pour l'essentiel, ont répondu « 403 Forbidden » à un accès automatique. La fiche demande alors de s'arrêter : rien
n'a été contourné et aucun autre site n'a été essayé. **95 clés `arene.*` jouent toujours un son de Minecraft**, et
`arene.bouclier.brise` reste sur le son provisoire `block.beacon.deactivate`.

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

1. Soit Duncan télécharge les packs depuis son navigateur, dans un dossier neuf hors du dépôt, soit il nomme un autre
   site autorisé.
   - Packs Kenney visés (`https://kenney.nl/assets/<nom>`, contenu non vérifié) : `interface-sounds`, `impact-sounds`,
     `digital-audio`, `rpg-audio`, `sci-fi-sounds`, `casino-audio`, `music-jingles`.
   - Tonnerre, vent, tourbillon, foule : Mixkit (`https://mixkit.co/free-sound-effects/`), non essayé.
2. Une commande par clé : `python mod/tools/son_arene.py arene.<clé> <fichier> --source <page>` (`--nom` pour qu'un
   même fichier serve à plusieurs clés, `--volume` pour les sons répétés : touche, tictac, `roue.tic`).
3. `python -I mod/tools/controle_sons.py` jusqu'à « OK », retirer le `@Disabled`, capturer `arene-sons`.

Restent aussi deux hauteurs de lecture hors de 0,8 à 1,25 qui déformeront un fichier : `ArenaBounty` (0,6 et 0,75 sur
`arene.prime`) et `ArenaSafeZones` (1,4 sur le dernier `arene.zone.tictac`).
