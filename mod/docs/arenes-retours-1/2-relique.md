# Jungle : la Bénédiction du Fromager (retours 1, point 2)

## Ce qui change en jeu

Le porteur de la Relique du Fromager n'est plus puni. Il garde sa paravoile, et l'Orage ne le vise plus en priorité : l'éclair frappe le plus haut, porteur ou non. Tant qu'il porte la relique, il a la **Bénédiction du Fromager** :

| Bonus | Valeur | Comment |
|---|---|---|
| Vitesse | +25 % | modificateur `interregne:arene_relique_vitesse` (multiplie la base) |
| Saut | environ +1 bloc (1,25 → 2,2) | `interregne:arene_relique_saut`, force de saut +0,16 |
| Chute amortie | +4 blocs sans dégâts | `interregne:arene_relique_chute`, pour ne jamais se blesser avec ses propres sauts |
| Paravoile sans jauge | plané infini | la jauge (les dégâts de l'objet) est remise à 0 à chaque tick, pour toutes ses paravoiles (mains, sac, dos) |
| Régénération I | un demi-cœur toutes les 2,5 s | effet discret (sans particules), rechargé quand il lui reste moins d'une demi-seconde |
| Grappin sans recharge | | la recharge de l'objet `gimmick.grappin` (défaut `donjon:grappin`) est retirée dès qu'elle apparaît |
| Coups qui repoussent plus fort | recul ×1,5 | réglage `arena.jungle.blessingKnockback` |

À la prise : un carillon (`arene.jungle.benediction`) et « Bénédiction du Fromager » en or au-dessus de la barre d'objets, pour le porteur seul. Il reste visible de partout : aura dorée et flèche de bord d'écran, comme avant. L'Influence ne change pas (toujours à chaque tenue de 30 s).

Le porteur frappé par l'Orage **garde sa paravoile ouverte et sa jauge**. Il lâche la relique, comme avant (règle de l'Orage, inchangée), et perd donc la bénédiction au tick suivant. Les autres joueurs frappés gardent l'étourdissement de 3 s.

## Code

- `JungleGimmick` :
  - `target` ne prend plus de porteur : `CARRIER_PRIORITY` et sa branche ont disparu. L'éclair vise le plus haut (à hauteur égale, le plus petit UUID, comme avant).
  - Le porteur béni est exclu de l'étourdissement à trois endroits : pas d'entrée dans `stunned` ni d'appel à `holdShut` quand l'éclair le frappe, et la liste des paravoiles bloquées saute les joueurs bénis. Un joueur encore étourdi qui ramasse la relique sort de `stunned` et de `held` sans `release` : la bénédiction remet sa jauge à 0.
  - `bless` / `unbless` dans `tick` : chaque tick, un ancien porteur (lâché, mort, sorti) perd tout ; le porteur courant est remis à jour. `onClose` retire la bénédiction à tous. La mort et la sortie retirent aussi les modificateurs `arene_*` (`ArenaSessions.removeArenaModifiers`).
  - Nouveau champ `gimmick.grappin` validé comme `gimmick.paravoile`.
- `JungleParts` : écouteur `LivingKnockBackEvent`. L'auteur du coup est lu sur `getLastHurtByMob()` avec la garde `getLastHurtByMobTimestamp() == tickCount`, **et non sur `getLastDamageSource()`** comme prévu dans la conception : dans `LivingEntity#hurt`, la source n'est enregistrée qu'**après** le recul, elle serait donc celle du coup précédent. Le dernier attaquant, lui, est posé avant.
- `JungleFx` : le paquet `jungle/benediction` (envoyé au seul porteur à la prise) joue le carillon et affiche le mot.

### Écart avec la conception

La Régénération devait être « réappliquée chaque seconde, 3 s ». Mais la Régénération I soigne quand le temps qui lui reste est un multiple de 50 ticks. Remise à 60 ticks chaque seconde, elle passe par 50 à chaque fois : un soin par seconde, le rythme de la Régénération II. Elle est donc donnée pour 210 ticks et rechargée sous 10 ticks. Le cycle dure alors 200 ticks, avec 4 soins, soit le vrai rythme de la Régénération I. Après une mort, elle revient dès le tick suivant.

## Preuves

GameTests (`ArenaJungleTests`) :
- `theRelicCarrierIsBlessedNotPunished` remplace `theRelicCarrierCannotGlideAndIsStruckFirst`. Paravoile de remplacement `minecraft:elytra`, grappin de remplacement `minecraft:ender_pearl` (le mod `donjon` n'est pas chargé en GameTest). Le test vérifie : jauge remise à 0 pendant 40 ticks malgré les dégâts injectés, présence des 3 modificateurs, Régénération active, recharge du grappin retirée. Avec un rival plus haut, c'est le rival que l'éclair vise. Puis le porteur frappé (rival protégé) garde sa paravoile ouverte et sa jauge à 0, et lâche la relique. Le tick suivant, il n'a plus ni bonus ni Régénération.
- `theBlessedCarrierHitsHarder` : même coup (`playerAttack`, 1 dégât) sur une victime au repos ; le recul horizontal donné par le porteur est au moins 1,4 fois celui du témoin.

Non prouvé ici : la réaction du vrai mod `donjon` (paravoile et grappin réels). C'est à voir en jeu.

Capture : RouteShot `jungle-benediction` (porteur en plané), posée par T11.
