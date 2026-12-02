# Chantier 6 — Mode construction (vue du dessus)

Statut au 2026-12-02 : **bâtiments, camp de départ, chemins tracés à la main et murailles sont sur le mode construction** (voir « Suite » en bas). Seule la partie « Ce que fait Structurize » ci-dessous décrit encore l'état avant le chantier.
Décision de Duncan : la fenêtre Structurize `WindowExtendedBuildTool` est **remplacée complètement**, sans repli.
Contexte et découpage (a/b/c) : point 6 de [plan-semaine-retours-playtest-ariuk.md](plan-semaine-retours-playtest-ariuk.md).

## Pourquoi (état des lieux)

La fenêtre Structurize est modale : on ne peut plus se déplacer tant qu'elle est ouverte. Le fantôme se déplace par boutons-flèches, bloc par bloc, et la caméra reste celle du joueur. Pour se repositionner, il faut quitter avec Échap, marcher, rouvrir la baguette et recaler.

## Ce que fait Structurize (lu dans le code décompilé, jars `structurize-1.0.793` et `minecolonies-1.1.1041`)

- **Fantôme** : dessiné par `WorldRenderContext.renderBlueprints()` pour *chaque* entrée de `RenderingCache.getBlueprintsToRender()`, sans condition de fenêtre ou d'item. Notre état peut donc écrire dans `RenderingCache.getOrCreateBlueprintPreviewData("blueprint")` (`setBlueprint`, `setPos`, `rotate`, `mirror`) et le fantôme s'affiche. Pas d'API de teinte.
- **Pièges de `BlueprintPreviewData`** : `setGroundOffset` plante si `pos` est null ; `getBlueprint()` renvoie null tant que `pos` est null ; `setPos` ne réapplique pas l'offset de sol. `Blueprint.setRotationMirror` modifie l'objet lui-même : charger un blueprint à part pour la pose (pas celui des vignettes du catalogue).
- **Message de pose** : `new BuildToolPlacementMessage(type, handlerId, pack, subPath, pos, rotationMirror).sendToServer()`. `type` ∈ {Complete, Pretty, Survival}. En survie, handler `"minecolonies"`. `subPath` = `StructurePacks.getStructurePack(pack).getSubPath(bp.getFilePath().resolve(bp.getFileName()+".blueprint"))`.
- **Le pack doit exister côté serveur** sous le même nom, sinon le blueprint arrive en `clientPack` et MineColonies refuse toute hutte (`buildingmissing`).
- **Validations serveur** (`SurvivalHandler`) : permission, hôtel de ville assez loin des colonies, emprise entièrement dans la colonie, `canPlaceAt`. Les refus ne remontent au client **que par chat + son** : aucun paquet de retour, l'écran ne saura pas si la pose a réussi.
- **Offset de sol** : `off = groundAnchorOffset(bp, style) - 1` ; position de départ = bloc au-dessus de la surface visée ; à reproduire par `pos = surface.above(1 + off)`.
- **Rotation** : `RotationMirror` (enum), le message envoie `rm.ordinal()`, rotation autour de l'ancre.
- **Fantôme des voisins au niveau max** : exige `RenderingCache.hasBlueprint("blueprint")` **et la baguette en main principale** (`ctx.mainHandItem == buildTool`). Il fonctionnera donc dans notre mode tant que le mode est lancé par le clic droit de la baguette et que la clé `"blueprint"` est utilisée.
- **Entrées** : `ItemBuildTool.use/useOn` → méthode privée statique `openBuildToolWindow`. Autres créateurs de la fenêtre : `WindowSuggestBuildTool` (pose d'une hutte à la main), `CatalogueScreen.place()`, `UiScenarios`. Le scan tool et le shape tool sont des items et fenêtres séparés.

## Architecture proposée (à valider)

Ordre de réalisation :

1. **`client/camera/AerialCamera`** : composant extrait du principe de `WallPlanner` (focus, yaw, pitch, distance, matrices capturées à `AFTER_SKY`, rayon souris). Troisième branche dans `CameraMixin`. Visée par `level.clip(ClipContext)` pour obtenir bloc **et** face. Intègre le correctif du point 9 (hauteur lissée, altitude minimale). `WallPlanner` pourra migrer dessus ensuite.
2. **`client/build/PlacementState`** : bâtiment choisi (`Ref`, pack, sous-chemin), style de sol, rotation. **Seul écrivain** de `RenderingCache["blueprint"]` ; `setPos` seulement quand le bloc visé change.
3. **`client/build/PlacementSender`** : envoie `PlacementModePayload(buildNow)` puis `BuildToolPlacementMessage(Survival, "minecolonies", …)`. `Survival` aussi en créatif (`SurvivalHandlerMixin` force déjà le comportement créatif sur la hutte).
4. **`client/build/BuildModeScreen`** : `Screen` sans pause, souris libre. Clic gauche = poser, R / Maj+R = tourner, M = miroir, ZQSD + molette = caméra, Échap = sortir et nettoyer. Petit bandeau : bascule « Construire maintenant », accès au catalogue.
5. **`mixin/client/ItemBuildToolMixin`** : `@Inject` en tête de `openBuildToolWindow`, annulable, ouvre notre mode. Plus une redirection dans `WindowSuggestBuildTool`. Ne pas intercepter le constructeur de `WindowExtendedBuildTool` globalement.
6. **`client/build/PlacementCheck`** : validité côté client et boîte verte/rouge (colonie, chevauchement, unicité, distance). Puis suppression des mixins morts.

**Disparaissent** : `WindowExtendedBuildToolMixin`, `WindowExtendedBuildToolPackMixin`, `WindowExtendedBuildToolAccessor`, `BuildCatalogue`, `SharedPackOrigin`.
**À adapter** : `BuildToolMode` (le bouton part, l'état `buildNow` passe au nouveau mode), `CatalogueScreen` (rendre `Ref` + blueprint au mode, au lieu de rouvrir la fenêtre), `UiScenarios`.
**À garder** : `TownHallPlacementMixin`, `PlacementModePayload`, `BuildNow`, `SurvivalHandlerMixin`, `PlacementOverlap`, `UniqueHuts`, `ColonyBlueprintRendererMixin`, `NearPreviewRefresh`, `AbstractBlockHutMixin`. `AbstractBlueprintManipulationWindowAccessor` ne garde que `groundstyle` et `confirmClicked` : le camp de départ (clé `"supplies"`) passe par le mode, la fenêtre MineColonies restant cachée pour ses vérifications.

## Risques

- Pack inconnu du serveur → hutte refusée. `StructurePacks.getSelectedPack()` peut être null au premier lancement : prévoir l'équivalent de l'écran de choix de style.
- Pas de retour de succès : choisir entre quitter le mode après l'envoi et y rester.
- Nettoyage : `RenderingCache.removeBlueprint("blueprint")` à la sortie et à la déconnexion, sinon fantôme résiduel.
- Chunks : le client ne charge que ceux autour du joueur → borner la portée de la caméra.
- Shoulder Surfing modifie aussi la caméra : `CameraMixin` écrit en fin de `setup`, à vérifier en jeu.
- Ne jamais laisser l'ancienne fenêtre et notre mode écrire tous deux dans `"blueprint"`.

## À tester en jeu

Pose survie et créatif, avec « Construire maintenant » activé et désactivé ; rotations et miroir (l'orientation finale doit correspondre au fantôme) ; enfouissement selon le tag `groundlevel` ; hôtel de ville (fondation immédiate, refus « trop près ») ; hors colonie, chevauchement, hutte unique ; Relais commercial du pack partagé ; fantôme des voisins au niveau max ; sortie et déconnexion sans fantôme résiduel ; scan tool, shape tool et camp de départ intacts ; Shoulder Surfing actif.

## Questions ouvertes pour Duncan

1. Après une pose, on **reste dans le mode** (pour enchaîner) ou on en sort ?
2. Première version : bâtiments seuls ; routes tracées à la main (6c) et camp de départ ensuite ?
3. Validité visuelle (boîte verte/rouge) dès la première version, ou en second temps ?

## Suite (2026-12-02) : camp, chemins, murailles

- **Camp et navire de départ** : `BuildMode.openSupplies` reprend la fenêtre `WindowSupplies` que MineColonies ouvre (jamais affichée). Elle charge le plan (clé `"supplies"`), vérifie le terrain (`canCampBePlaced`, `canShipBePlaced`) et envoie l'ordre (`SuppliesHandler` côté serveur, qui retire l'objet de l'inventaire) ; le mode ne remplace que les commandes : caméra aérienne, fantôme à la souris, rotation, miroir, « Changer de style ». Un refus vient en chat et les blocs fautifs sont surlignés par MineColonies ; un succès efface le plan, ce qui ferme le mode. Le navire vise la surface de l'eau (`AerialCamera.pick(..., water)`). Hauteur d'ancre : `getGroundAnchorOffsetFromGroundLevels` comme la fenêtre, sans son « -1 » (le mode pose à `surface.above(ancre)`).
- **Chemins tracés à la main** : `client/build/PathTool` (points, aperçu, prix) et `routes/HandPath` (la ligne et l'analyse, communes au client et au serveur). Le serveur (`routes/HandPaths`) refait toute l'analyse sur les points reçus, refuse hors colonie, bâtiment ou bloc posé, eau, marche de plus d'un bloc, terrain non chargé ; il prend le prix (`pathCostPerBlock` par bloc de ligne, trésor puis bourse) et lance un chantier `RouteSite` (`PathWork`, trois blocs de large, arbres naturels abattus). Ce n'est **pas** une route du registre (`RouteRegistry`) : pas de niveaux, pas de bonus de vitesse, pas de décor. Entrée : la carte « Tracer un chemin » en tête des Aménagements du catalogue, ou la touche P dans le mode.
- **Murailles** : `WallPlanner` n'a plus sa copie de la caméra, il utilise `AerialCamera` ; la correction de hauteur du point 9 vaut donc aussi pour elles. La caméra de l'attente d'assaut (`AssaultCamera`) reste un composant à part.
- **Défauts de la première PR** : le rayon de visée traverse feuilles et troncs d'arbres naturels ; une hutte posée à la main puis « utiliser la baguette » ouvre le mode avec cette hutte déjà posée à l'endroit du bloc.

Vérifié : `./gradlew build` (JUnit `HandPathTest`) et `runGameTestServer` (`HandPathTests` : herbe en chemin, fleur dégagée, rien hors de la colonie). **Pas vérifié en jeu** : toute l'interface, la caméra des murailles, la visée à travers les arbres, le camp et le navire de bout en bout, le paquet des chemins avec une vraie colonie (paiement, permissions), le point d'entrée dans le catalogue.
