# Le bonus de soin unique : les cœurs (critère 7)

**Personne n'a joué.** Conception : `docs/oneshot/arenes-retours-3-conception.md`, §7.

## Règles codées

| Cœur | Effet |
|---|---|
| Rouge | 6 points de vie (3 cœurs), faim à 20, saturation +8 (plafond 20), Régénération I 3 s, Vitesse I 4 s, recharges en cours réduites de moitié |
| Doré | 12 points de vie (6 cœurs), absorption 2 cœurs 10 s, Vitesse II 4 s, recharges remises à zéro ; ne touche pas à la faim |

Aucun cœur ne donne d'objet. Les deux sont **toujours ramassés**, même vie et faim pleines. Faisceau rouge pour l'un, jaune (`#FFE650`) pour l'autre.

| Où | Contenu |
|---|---|
| Petit socle | cœur 75 % (dont doré `arena.hearts.goldPercentSmall`, 8), objet 25 % |
| Gros socle | cœur 60 % (dont doré `arena.hearts.goldPercentLarge`, 25), objet 40 % |
| Socles de bonus | inchangés |
| Frénésie, socles `fixe` de cristal | cœur rouge |
| Mort d'un combattant | un cœur rouge au sol pendant `lifeShardSeconds` ; pas ramassable en zone sûre |

Les types de socle des fichiers d'arène (`cristal_petit`, `cristal_gros`) gardent leur nom : seul leur contenu change.

## Ce qui a disparu

Le pain (8 kits, kit de secours, démo du guichet), la ration, les deux cristaux de recharge (objets, ramassage au sol, `/arene dev donner cristal_*`), l'éclat de vie (modèle et objet), les réglages `boostCooldownSmall`, `boostCooldownLarge` et `lifeShardHealth` (l'effet Boost est revenu sur les cœurs le 2026-12-15, en constantes), les restes vides de munitions.

Restent sans emploi, dans des fichiers qui ne sont pas à cette tâche : les clés de langue `pedestal.vie_*`, `ration`, `boost_*`, `family.vie` / `faim` / `boost`, `item.interregne.arena_crystal_*`, `item.interregne.arena_life_shard` ; les sons `arene.cristal` et `arene.eclat` ; les sources `art/arene/{cristal_petit,cristal_gros,eclat_vie,ration}.bbmodel`.

## Modèles

`art/arene/coeur.bbmodel` et `coeur_or.bbmodel`, faits dans Blockbench (MCP, 5.2.4) : le cœur de la barre de vie (9 x 9 pixels) en volume, un liseré sombre et la chair en relief ; le doré a en plus trois étincelles. Objets d'affichage `arena_heart` et `arena_heart_gold` (jamais donnés à un joueur), textures 16 x 16, pleine luminosité.

Le cœur d'un mort reste tourné vers le joueur et se balance seulement (±30°), avec un contour lumineux rouge : en rotation complète, vu de profil, il se lisait comme une capsule, donc comme un cristal de plus. Sur les socles, le cœur tourne comme tous les contenus.

## Commandes

`/essai coeur`, `/essai coeur_or`. Les mots `vie`, `vie_grande`, `ration`, `boost`, `boost_grand` sont retirés. `/arene dev socle <pos> coeur|coeur_or` pour en poser un à regarder.

## Preuves

- JUnit `ArenaPedestalDrawTest` (tirages, part du doré, couleurs) et `ArenaKitTest` (aucun pain).
- GameTests `ArenaPickupTests` (PV 4 à 10 et faim 20 ; doré PV 4 à 16 et absorption ; vitesse et recharges ; socle pris à plein) et `ArenaCommonTests` (cœur d'un mort).
- Captures : `tools/captures-arenes/retours3-coeurs-portes.txt` (RouteShot) et UiShot `arene-coeur`.

L'animation des orbes et le flash de ramassage sont à `ramassage.md` (critère 10).
