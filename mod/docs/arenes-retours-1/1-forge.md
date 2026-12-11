# Retour 1 : la Forge du Feu donne la Forge ardente

Fiche : point 1. Conception : `conception.md`, §D.1 et §J. Personne n'a encore joué à ce qui est décrit ici : c'est à valider en jeu.

## Ce qui est fait

Prendre la Forge donne au camp présent, pour 25 s (`FeuGimmick.MOLTEN_SECONDS`), la Lame en fusion, qui n'a pas changé, **et** la *Forge ardente* :

- **Aucun dégât de feu** : lave, feu, « en feu », bloc de magma et tout ce qui porte le tag `IS_FIRE` sont annulés (règle `FeuGimmick.cancelsForgeFire`, inscrite par `FeuParts`). Le feu est éteint à chaque tick.
- **Pas de rebond** : la lave ne projette plus le joueur de la Forge.
- **On marche sur la lave** (mixin `ArenaLavaWalkMixin`, sur `LivingEntity#canStandOnFluid`) : rivières, fosses et lac montant de l'Éruption se traversent à pied.
- **Les bombes de l'Éruption** ne blessent plus et n'enflamment plus le joueur de la Forge, mais leur impact le **pousse toujours** (`FeuGimmick.impact`).
- **Visuel** : une aura de braises (`small_flame` et `lava`, envoyées en `forced` à tous les joueurs de l'arène, en plus des flammes de la Lame) ; chez le joueur lui-même, des braises orange autour des jambes, visibles à la première personne (`FeuFx.embers`). Sous les pieds, la lave fume (`large_smoke` et `campfire_signal_smoke` toutes les 4 ticks, petit grésillement toutes les 16).
- **Son** à la prise : `arene.feu.forge_ardente`, en plus du souffle et de l'enclume.
- **HUD** : la Forge ardente entre dans la liste des bonus (fournisseur `FeuGimmick.fillHud`, type `forge_ardente`, avec son temps restant), poussée au début et à la fin.
- **Fin annoncée** : à 3 s de la fin, la barre d'action passe au rouge (« La forge refroidit : 3 s »), avec un son de cloche grave et un sifflement. À la fin, le rebond reprend : un joueur resté sur la lave est rejeté vers la rive au lieu de couler.

## Comment ça marche

- L'effet `interregne:forge_ardente` (`FeuParts.FORGE_ARDENTE`, icône `textures/mob_effect/forge_ardente.png`, 18×18) ne fait rien par lui-même. Il sert de **drapeau partagé** entre le client et le serveur, puisque les effets sont envoyés au joueur qui les porte, et c'est lui que lit le mixin. Le client (prédiction du mouvement) et le serveur (contrôle du mouvement) voient donc la même chose.
- La durée de l'effet est **toujours le temps restant de la Lame**, jamais 25 s fixes : sinon le mixin ferait encore marcher sur la lave un joueur que la règle d'annulation ne protège plus. L'effet est remis chaque seconde pour le temps restant (après une réapparition ou un seau de lait, par exemple), et il est retiré explicitement à la fin de la Forge, à la mort, à la sortie de l'arène, à l'ouverture et à la fermeture.
- On lit l'effet par son holder de registre (`FeuParts.forgeArdente()`), pas par le `DeferredHolder` : ce dernier n'a pas le même hachage que la clé que le client range dans sa table d'effets, et la recherche échouerait côté client.

## Limites connues

- **La marche ne vaut que sur la lave source** : le moteur ne donne une surface qu'à un bloc de lave de niveau 0 sans lave au-dessus. Les cascades (lave qui coule) avalent toujours le joueur, mais l'immunité tient : il ne brûle pas et ne rebondit pas.
- Comme la surface d'une lave source n'a qu'un demi-bloc de haut, on marche « dans » la lave jusqu'aux chevilles : c'est ce qui fait fumer les pieds.
- **Icône du HUD** : `ArenaHudLayer.bonusEffect` (fichier hors de cette tâche) ne connaît pas encore le type `forge_ardente`, qui s'affiche donc avec l'icône par défaut (Chance). Il faut y ajouter `case "forge_ardente" -> FeuParts.forgeArdente();`.
- **Textes** : les clés `interregne.arena.feu.forge_cools` (« La forge refroidit ») et `effect.interregne.forge_ardente` (« Forge ardente », pour l'inventaire) ne sont pas encore dans `fr_fr.json` / `en_us.json` (T11). Le message de la barre d'action a un texte de repli en français ; le nom de l'effet dans l'inventaire s'affiche brut tant que la clé manque.

## Preuves

GameTests (`ArenaFeuTests`) :

- `theForgeMakesItsCampImmuneToLava` : joueur de la Forge dans un bassin de lave pendant 60 ticks, brûlé à chaque tick par la lave, le feu et « en feu » : aucun PV perdu, pas en feu, jamais projeté, et `canStandOnFluid(lave)` vrai (faux pour l'eau). La Forge refroidie : plus d'effet, plus de marche sur la lave, et le même joueur est projeté et blessé par le rebond.
- `aBombPushesButSparesTheForgeCamp` : une bombe tombe entre deux joueurs. Celui de la Forge est poussé (vitesse horizontale supérieure à 0,3), sans blessure ni feu ; l'autre est blessé.
- `theForgeArdenteGoesWithTheForge` : une Forge courte (30 ticks) ; l'effet ne dure jamais plus que la Forge et il est retiré par le gimmick quand elle finit.
- `theForgeGivesTheMoltenBladeAndTheChimneyLifts` (existant) vérifie en plus que l'effet est posé à la prise et retiré à la sortie.

Pas prouvé ici : la marche sur la lave **en mouvement réel** (un joueur de test n'est pas animé). Cela reste à voir en jeu, ou dans la passe RouteShot `feu-forge-ardente` (joueur debout sur la lave), écrite par T11.
