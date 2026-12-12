# Retours 1, point 10 : socles 50/50, 5 objets d'arène, 3 effets

Tâche T9 du chantier `arenes-retours-1` (conception : `conception.md`, §D.10). Personne n'a encore joué avec : tout reste à valider en jeu par Duncan.

## Ce qui est fait

### Le tirage des socles
- Les socles `cristal_petit`, `cristal_gros` et `bonus_petit` tirent leur contenu **à chaque réapparition** (`ArenaPickups.draw`, fonction pure) : une fois sur deux (`arena.pickups.itemShare`, 0,5) un objet ou un effet, tiré à poids égaux parmi 10 ; sinon des munitions (le cristal de leur taille ; un petit cristal pour un `bonus_petit`).
- Les 10 contenus : `objet:grenade`, `objet:fumigene`, `objet:fiole_foudre`, `objet:perle_saut`, `objet:totem`, et les effets `invisibilite`, `vampirisme`, `peau_de_fer`, `hate`, `bond`.
- `bonus_gros` (Rage, Bouclier) et le socle doré ne changent pas.
- La **Frénésie** (`refillCrystals`) remplit toujours avec des munitions, jamais avec un objet.
- Faisceau : un objet ou un effet tiré brille « rare » (bleu), avec le son de ramassage « rare » ; les munitions gardent la rareté de leur type.
- Un objet se range dans une case libre de la barre, puis du sac, **jamais en `barre:7`** (le grappin). Sac plein : l'objet reste sur le socle.

### Socle fixe
- `"fixe": true` sur un socle du JSON d'arène : jamais tiré, il garde le comportement d'avant (son cristal ; Hâte ou Bond pour un petit bonus).
- **Écart avec la conception** : `ArenaDefinition` n'était pas dans les fichiers de cette tâche. Le champ est donc lu par un second lecteur des fichiers d'arène, `ArenaPickups.FixedReader`, inscrit à côté d'`Arenas` (même dossier `arene/`, même `/reload`). Les GameTests marquent leurs socles avec `ArenaPickups.fixForTest`. À ranger plus tard dans `ArenaDefinition.Pedestal` si on y touche.

### Les objets (`ArenaItemParts`, onglet créatif « Arène »)
| Contenu | Objet (id) | Effet |
|---|---|---|
| `objet:grenade` | `interregne:arena_grenade` | se lance ; explose à l'impact ou après 2 s, puissance 2,5, aucun bloc cassé ; le camp du lanceur est épargné (garde « même colonie »), **le lanceur aussi** (règle `addCancel`), la poussée reste ; kill crédité au lanceur |
| `objet:fumigene` | `interregne:arena_smoke_bomb` | se lance ; nuage de 8 s, rayon 4 (`ArenaSmokeCloud`, jamais sauvé), grosse fumée de feu de camp vue de loin ; Cécité 2 s, renouvelée chaque seconde, aux ennemis du lanceur dedans |
| `objet:fiole_foudre` | `interregne:arena_lightning_flask` | se lance ; éclair visuel (ni feu ni bloc), 7 dégâts et recul aux ennemis à 2,5 blocs, crédités au lanceur |
| `objet:perle_saut` | `interregne:arena_jump_pearl` | se lance ; 16 blocs au plus ; téléporte le lanceur au point d'impact, sans dégâts ni chute. Rien ne se passe si le lanceur est mort, sorti ou dans une autre arène, ou si l'arrivée est hors de la boîte, sous `mortSous` ou dans une zone sûre |
| `objet:totem` | `interregne:arena_last_chance_totem` | à garder sur soi ; au premier coup mortel il est consommé, le joueur reste à 1 cœur (2 PV), sans effets néfastes, sans kill pour personne. Mort par chute sous l'arène, presse (`interregne:arene_presse`), lave ou trappe : renvoyé à un point d'apparition (celui que choisirait une mort d'arène). Animation : `displayItemActivation` avec **notre** objet, jamais le totem vanilla |

- Tous les objets lancés : clic droit, recharge 1 s, refusés en zone sûre (règle existante), retirés à la fermeture de l'arène avec les nuages.
- Explosions dans une arène (`ArenaWorldGuard`) : elles ne touchent plus que les joueurs et les créatures vivantes, jamais un cadre, un tableau, un porte-armure ou un objet au sol.
- `/arene dev socle <pos> <contenu>` pose un socle d'affichage (rien à ramasser) pour une capture.

### Les effets (`ArenaBonuses`)
- `invisibilite` : Invisibilité vanilla, 8 s (`arena.bonuses.invisibilitySeconds`). L'armure reste visible (voulu, lisible). Pas d'aura de bonus pendant l'invisibilité.
- `vampirisme` : effet à nous `interregne:vampirisme` (icône `textures/mob_effect/vampirisme.png`), 15 s ; chaque coup porté rend 30 % des dégâts réellement faits (`vampirismShare`).
- `peau_de_fer` : Résistance II (−40 %), 12 s (`ironSkinSeconds`).
- Mêmes règles de retrait que Hâte et Bond (fin, mort d'arène, sortie).

## Preuves
- JUnit `ArenaPickupDrawTest` : 1 000 tirages par type, graine fixe, part 440..560, chacun des 10 au moins 25 fois ; part 0 et 1 ; gros bonus ; lecture du champ `fixe`.
- GameTests `ArenaPickupTests` : `pedestalsDrawHalfItemsOnAThousandDraws`, `frenzyRefillsWithAmmoOnly`, `aFixedPedestalNeverDraws` ; les anciens tests à `CRYSTAL_SMALL` passent par des socles fixes.
- GameTests `ArenaItemTests` (12) : grenade (verre intact et kill, lanceur épargné mais poussé, décor-entités intacts), fumigène, fiole de foudre, perle (et zone sûre), perle d'un lanceur mort, totem (une fois, puis mort), totem sous une presse, vampirisme, peau de fer, sac plein et case du grappin.
- UiShot `arene-objets` (+ `arene-objet-<id>` pour chaque infobulle).

## Corrigé après relecture
- **Icônes des 3 effets dans la pile du HUD** : `ArenaHudLayer` délègue maintenant à `ItemClientParts.bonusEffect(type)`, comme le socle : invisibilité, vampirisme et peau de fer ont leur propre icône au lieu du trèfle (le changement est entré dans le commit 637ed052 de la jauge, qui a repris le fichier entier).
- **UiShot `arene-objets` sans chevauchement** : les comptes à rebours de la pile tournaient pendant la mesure, et une seconde qui changeait entre deux images donnait « 12 » sur « 11 » (5 lignes `!`). `PickupShots` renvoie le même état à chaque cible, avec des durées multiples de 20 ticks : 18 captures aux 3 tailles, 0 ligne `!`.

## Ce qui n'est pas fait ou pas prouvé
- **Modèles** : les 5 objets n'ont pas encore de modèle ni de texture (tâche T10, Blockbench) ; en attendant ils s'affichent en cube manquant. Ids à modéliser : `arena_grenade`, `arena_smoke_bomb`, `arena_lightning_flask`, `arena_jump_pearl`, `arena_last_chance_totem`.
- **Textes** : noms et infobulles en `translatableWithFallback` (français) ; clés à écrire par T11 : `item.interregne.arena_*`, `item.interregne.arena_*.infobulle.1|2`, `effect.interregne.vampirisme`, `itemGroup.interregne.arene`, `interregne.arena.bonus.invisibilite|vampirisme|peau_de_fer`.
- La sensation de la grenade (puissance 2,5 : un coup à bout portant tue presque), la lisibilité du fumigène et l'équilibre du totem : à régler en jeu.
