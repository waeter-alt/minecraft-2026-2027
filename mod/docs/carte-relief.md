# La carte du royaume

Une seule carte dans le jeu, `client/commerce/KingdomMapScreen` : le terrain en relief dessiné par le mod Diorama, et par-dessus ce que nous dessinons (villes, frontières, cité, routes, caravanes, écurie, bâtiments et habitants de sa ville). Pas de mini-carte, pas de radar, pas de repères personnels.

## Trois accès, le même écran

| Accès | Ce qu'il ouvre |
|---|---|
| Touche M (`MapKey`) | tout le royaume |
| Hôtel de ville › Carte (`ColonyHubScreen.openMap`) | la carte centrée sur la ville |
| Relais commercial | tout le royaume |

Débloquée au niveau 2 de l'hôtel de ville (`BuildingUnlocks.MAPS_LEVEL`), sauf pour un joueur sans ville, qui l'a toujours. Le niveau 2 l'annonce : bandeau et étape « Ouvre la carte » dans le tuto (`Parcours.CARTE`, validée par chaque joueur, rien ne l'attend) ; hors du tuto, `MapKey.annoncer` montre le même bandeau avec la touche.

## Le fond : Diorama

- `client/carte/Relief` est la seule porte : il rend `null` quand Diorama ne dessine pas (absent, autre dimension, première image dans un monde, panne) et la carte garde alors son parchemin à plat. `VueDiorama` est la seule classe qui cite `dev.diorama.api`.
- Le terrain est celui que **ce joueur** a exploré : Diorama est côté client seulement.
- Vue inclinée fixe, nord en haut. `Relief.Vue` donne trois nombres (pixels par bloc vers l'est, vers le sud, vers le haut) ; tout ce qu'on pose dessus passe par `sx` / `sy(hauteur, z)`.

## Les lignes et leurs hauteurs

`commerce/MapTraces` (serveur) prépare routes, frontières et mur de la cité, `MapTracesPayload` les envoie seulement quand elles ont changé (une version que le client redonne à chaque demande).
- Une route est coupée dans ses tunnels.
- La hauteur d'une frontière est lue dans les chunks **déjà chargés** et gardée dans la sauvegarde (`interregne_carte_hauteurs`). La carte ne charge jamais un chunk. Un point jamais vu prend la hauteur du précédent.

## Ce qui est fermé

- `DioramaReglages` réécrit `<jeu>/diorama/config.json` avant que Diorama le lise, à chaque démarrage : mini-carte, radar, repères, page web et dessin de toute la sauvegarde coupés, qualité « Fast ». C'est ainsi que les réglages arrivent chez les joueurs et dans le client de test ; rien à mettre dans `env/config` ni dans le pack.
- `DioramaFerme` annule tout écran et toute couche de Diorama. `ReglesTouches.RETIREES` retire ses touches de la liste. Trois mixins coupent ses commandes et ses avis dans le chat.
- `commerce/SansRadar` : le serveur dit « fair play » à chaque connexion, ce que Diorama respecte même chez un joueur qui aurait modifié ses fichiers. **Ne jamais envoyer « no minimap »** (§n§o§m§i§n§i§m§a§p) : Diorama couperait aussi le fond de notre carte.

## À chaque montée de version de Diorama

1. `launcher/pack/mods/diorama-map.pw.toml` et les deux lignes de `mod/build.gradle` (même identifiant Modrinth), puis `launcher/scripts/refresh-index.ps1`.
2. `./gradlew test --tests "*Diorama*"` : textes sans traduction (`assets/diorama/lang/fr_fr.json`), réglages renommés.
3. Ouvrir la carte, et chercher `[Carte]` dans le log.

## Mesurer

`tools/carte_banc.sh` : la carte fermée, ouverte et à l'ouverture, avec et sans Diorama. Premier essai (2026-12-30) : rien de mesurable carte fermée, −7 % carte ouverte, +1,4 Go de mémoire ; à 3 Go de mémoire la première ouverture fige 0,6 s, à 4 Go elle est normale.
