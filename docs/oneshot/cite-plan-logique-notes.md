# Notes du chantier A : plan logique (pour T6 et pour L8)

## T2 : `plan-circulation.json` (L1)

État : `python mod/tools/cite_imperiale/check_plan_logique.py --variante toutes` sort 0.
- Variantes `rigole` et `suppression` : 0 erreur, 6 avertissements (contrôle 10), 33 lignes « À valider par Duncan ».
- Variante `actuel` : le témoin échoue bien au contrôle 3 (`axe_sud` et `croix_des_echoppes` sur le Canal sud).
- `plan.json` et les autres annexes ne sont pas modifiés. L1 n'est pas ajouté à `plan.json › annexes`.
- Aucune règle du contrôleur n'a été assouplie. Le contrôleur et ses tests ne sont pas modifiés ; les 33 tests passent.
- `check_concepts.py` tire ses ids de L1 (catégories `boutique` et `service`) : il passe, 16 ids, 0 erreur. Pour cela :
  - `palais_imperial` n'a plus de catégorie. C'est un élément réservé, hors du hub, sans fiche concept. Une première version le rangeait en `service`.
  - `rangee_grand_rue_ouest` n'a plus de catégorie non plus : son vendeur est inconnu, et on ne lui invente pas de métier (§5.5, question 4). Elle est hors du hub et ne pèse pas sur le contrôle 8.
  - `etals_du_marche` est ajouté en `service`. C'est un arc : les contrôles 4 et 5 ne s'y appliquent pas, et il ne compte pas au contrôle 8.

Les ponts sont calculés pour chaque croisement d'un chemin avec l'eau d'une variante (rigole ou fond actuel). Ils sont déclarés une fois, pour toutes les variantes : en variante `suppression`, les dalles sur la rigole ne franchissent rien.

### Écarts à la proposition de la conception (§5.1, §5.3)

- **Rigole en x = 7,5**, pas en x = 8 : elle occupe les cases 6 à 8, juste derrière la chaussée (x -6…5). Avec x = 8, les bâtiments de l'est seraient à 5 blocs de l'axe, et la traverse ou la diagonale, plus proches, deviendraient « le chemin le plus proche » au contrôle 5. La rigole va de z 42 à z 134 : elle naît à la croix des échoppes, pas dans la fontaine.
- **`anneau_fontaine` est un fer à cheval, pas un anneau.** Dans `plan.json`, l'arc `etals_du_marche` (r 144…149 autour de (0, -140)) traverse la place de la fontaine, au sud du centre (z 4…9 en x = 0). Le générateur (`place/Marche.java`, `FOUNTAIN_CLEAR = 19`) n'y pose pas d'étal, mais le JSON ne le dit pas : un anneau autour de la fontaine coupait l'arc et tombait au contrôle 6. Le chemin passe donc au sud de l'arc, entre les étals et les quatre grands bâtiments, et rejoint le croissant à ses deux pointes, en (±82, -16). Taverne et banque ouvrent dessus (façade nord).
- **HdV et casino** ouvrent à l'ouest et à l'est sur deux parvis dégagés (`parvis_hdv`, `parvis_casino`), tournés vers le début de l'axe sud. C'est une rotation de 90° : contrôle 10.
- **Bâtiments déplacés sur l'axe sud** :
  - à l'ouest, façade est, porte en x = -7 : forge, apothicaire, écuries ;
  - à l'est, façade ouest, porte en x = 9, allée et pont-dalle sur la rigole : stand de tir, bijouterie, bazar.

  La conception mettait les mêmes quatre boutiques au centre (forge, apothicaire, bazar, bijouterie) ; seule la répartition par côté a été choisie ici.
- **Le stand de tir garde son emprise de 45 × 20**, façade sur le petit côté (20) vers l'axe : la structure est à reprendre en B (contrôle 10).
- **Tour du mage déplacée** de 8 blocs vers l'ouest (cercle (114, 88)), pour toucher la diagonale SE qu'elle doit regarder. **Atelier d'armes** décalé de 2 blocs vers l'est, porte à l'est, avec une allée vers la diagonale.
- **L'enchanteur** ouvre à l'ouest sur une nouvelle `rue_des_jardins`, de la diagonale SE au jardin à la française.
- **Îlot sud-ouest** (anciens bazar, bijouterie, forge) : il devient résidentiel. Les maisons à colombages SE et SO y partent (`hors_centre`), desservies par `rue_des_ruelles` et `allee_puits_des_voeux`. Les trois ruelles restent en place.
- **Colonies A et B** : bloc à l'est derrière les boutiques (38…63, 83…120), avec `allee_colonies`, qui finit à la cour au linge (déplacée). C'est la question 3 : leur destination est une proposition.
  - **Elles restent dans le centre-ville.** Le hub couvre au moins la bande de la conception §5.3 (x -40…40, z 30…138) : bord est en x 40,5 de z 79 à 138,5. Une première version rognait le hub à x 36,5 et z 125 pour les en exclure, ce qui était faux. Elles ne sont donc plus dans `hors_centre`, pas plus que la cour au linge (un coin de vie, admis dans le hub).
  - Le contrôle 8 compte 10 boutiques et services sur 12 (83 %, seuil 80 %). Les deux parcelles sont à plus de 30 blocs de l'axe, derrière le stand de tir, la bijouterie et le bazar. Les sortir vraiment du centre demande une autre destination : question 3.
- **Route SO et Route SE** étaient isolées (contrôle 1 de `--avant`). Dans `plan.json`, elles commencent en (∓125, 112), à 2 blocs à l'intérieur de l'axe du rempart, **sans porte dessinée** : toute liaison doit donc franchir la muraille à cet endroit.
  - Une première version longeait le rempart dans son épaisseur (55 cases de muraille pour la diagonale SO, 80 pour `liaison_route_se`) : impraticable. Elle est remplacée.
  - `diagonale_so` passe entre les maisons à colombages (ouest) et le rempart, à 8 blocs au moins de son axe, par (-100, 107) et (-118, 108), puis rejoint (-125, 112). Il reste 17 cases sur la muraille, celles du franchissement.
  - `liaison_route_se` part de la diagonale SE en (94, 75), contourne par le nord la tour du mage (z 75) et par l'est l'arbre du mage (x 129), puis rejoint (125, 112). Il reste 8 cases sur la muraille. Entre l'arbre du mage (z ≤ 110) et le rempart, il n'y avait pas la place d'un chemin.
  - `diagonale_se` s'arrête à l'allée de l'atelier d'armes, en (102, 104), au lieu de finir contre le rempart en (104, 114).
  - **Ces deux franchissements exigent une poterne dans le rempart**, aux deux départs de route. C'est une décision sur les remparts, réservée à Duncan. Le contrôle 7 les liste dans « À valider ».
- **Quartiers 26/27** : le contrôle 4 de groupe exige un chemin de rang 2 ou 3 à ≤ 1 bloc de chaque zone. Les terrasses y78 et y86 n'en avaient pas. Quatre `acces_quartier_*` partent des rues du Croissant vers les portes, et chaque zone reçoit un point `porte`, sans déplacement. Tout cela est dans « À valider par Duncan ».

### Règles qui passent, mais au prix d'une entorse à signaler

1. **Bassin haut et haut de l'escalier.** Le cercle `[0, -140, 12]` empiète sur la dernière marche des deux volées : 3 cases chacune, déjà vues par `--avant`. Il occupe aussi tout le passage entre la terrasse et l'avenue. Entre les parterres d'honneur (x ≤ -11 et x ≥ 11 sous z -147) et le bassin, il ne reste qu'une colonne libre.
   - Les deux bras du palais passent donc **sur le rebord du bassin**, par des ponts déclarés (`pont_bras_palais_*`, `pont_volee_*`). Ces ponts franchissent aussi le Canal du palais.
   - La vraie correction est un bassin plus petit ou une avenue raccourcie. Les deux touchent la zone palais : c'est la question 7 de la conception. Rien n'est modifié ici.
2. **Maisons à colombages déplacées : surface changée.** Le groupe SE passe de 1 320 à 500 blocs², soit environ 60 % de maisons en moins. Le groupe SO passe de 291 à 400 blocs². Le générateur remplit le polygone : il y aura moins de maisons SE. À trancher avec la question 3.
3. **Hauteurs `y` des emprises déplacées** : elles sont reprises de leurs voisins (72 à 80). Elles ne sont pas confrontées à `CiteTerrain`. Les écuries (y 72) jouxtent l'apothicaire (y 77) : c'est à vérifier en B.
4. **Accès aux quartiers 26/27** : ce sont des chemins dans les parcelles de Duncan, exigés par le contrôle 4. S'il ne veut pas qu'on y trace quoi que ce soit, le contrôle de groupe doit les ignorer (décision pour T6, avec lui).

### Pour T6 : limites ou bugs possibles du contrôleur (non modifié)

- **Une ruelle ne peut pas être `decor`.** `ctrl8_centre` refuse `decor` pour un kind `batiment`, sauf `is_coin`, qui ne vaut que pour le kind `parcelle`. Or `ruelle_enchanteur`, `ruelle_bazar` et `ruelle_bijouterie` (structure `sud_ruelle`) sont des passages pavés, pas des bâtiments (`sud/Ruelle.java`).
  - Elles restent donc sans catégorie, comptées comme `batiment`.
  - Elles ont reçu une porte, et `ruelle_bijouterie` une allée : c'est artificiel.
  - Piste : admettre `decor` pour un kind `batiment` dont la structure est un passage, ou les déclarer comme places.
- **L'arc `etals_du_marche` est vu comme continu.** Le générateur laisse un passage de 3 blocs tous les 8 blocs et vide la fontaine (r < 19). Aucun chemin ne peut traverser le marché, même par un passage réel.
- **Un pont n'est soumis à aucun contrôle d'extrémité (contrôle 2).** Rien n'empêche donc un « pont » de servir d'allée. Ce n'est pas exploité ici : les ponts ne couvrent que l'eau, plus 1,5 bloc de part et d'autre.
- **Contrôle 10** : le message dit « largeur de façade X → Y » en gardant l'emprise d'origine, même quand `deplace` la tourne. Il reste juste pour les six cas actuels, puisqu'aucune emprise n'a été tournée.
