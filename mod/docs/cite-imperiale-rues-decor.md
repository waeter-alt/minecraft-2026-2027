# Cité impériale : rues, canaux, places et vie

Chantier « rues-decor » (n° 2 canal, 6, 10 étals, rues et canaux du plan, décor partout). Tout est dessiné par le générateur, depuis le plan, avec les blocs du kit ; rien n'est posé à la main. Pour le code : `cite.rues` (couche `rues`), `cite.place` (fontaine et marché) et `cite.decor` (lampadaires, arbres, coins sans fonction), ces deux derniers en couche `decor`.

## Les rues et les canaux (`cite.rues.Rues`)

- **Rues** : pavés du kit (`pave_cite_a`, `pave_cite_b` mêlés à quelques pierres plus vieilles), une bordure de `dalle_quai` sur le bord, un caniveau de pierres usées au milieu des avenues de 9 blocs et plus. Hors les murs, terre battue et gravier.
- **Marches** : quand une rue monte d'un bloc, la cellule basse reçoit une marche tournée vers le haut. Le chemin se parcourt sans sauter.
- **Places** : pavé de place. La place de la fontaine (cercle) a un anneau de dalles, huit rayons et une bordure ; le croissant (arc) a une promenade le long de son canal, des joints en cercles et en éventail et une bordure.
- **Canaux** : cuvette de pierre, **un niveau d'eau par bief** (entre deux ponts) pour que le canal ne soit jamais profond quand la rue monte. Sur la pente, un petit barrage de pierre caché sous le milieu de chaque pont sépare deux biefs : l'eau ne coule jamais dans le suivant. Quais de `dalle_quai` large de 3,5 blocs de chaque côté (`Rues.QUAY`), bornes tous les 6 blocs, pont de pierre tous les 24 blocs avec garde-corps et lanternes. Là où le sol tombe sous le canal, les bords montent en digue.

## Place du Croissant, fontaine, marché (`cite.place`)

- **Fontaine à étages** (`fontaine_etages`) : bassin à bord festonné, vasque sur pied, petite vasque au-dessus, gemme géante du kit en couronne, douze blocs de haut. Quatre becs de fontaine du kit sous la vasque, huit lumières sous l'eau, lampadaires, bancs et massifs de fleurs autour. L'eau reste dans ses vasques : pas de jets qui couleraient sur le pavage.
- **Marché** (`marche_croissant`) : une rangée d'étals de 5 sur 5 sur le bord extérieur (auvent rayé rouge, bleu, vert à tour de rôle, étal du kit, caisses de pommes, de poissons, de tissus, de légumes, tonneau couché, poteaux, lanterne suspendue), trois blocs de passage entre deux étals avec un lampadaire ou un tonneau fleuri. La rangée s'interrompt autour de la fontaine. Promenade le long du canal (bancs tournés vers l'eau, jardinières, lampadaires), quatre îlots de fleurs avec un arbre et quatre bancs, mâts à bannières, rang de lampadaires.
- **Vie** : un colporteur (vendeur `colporteur`) dans un étal, deux perroquets sur des poutres, trois poules, deux chats, un âne et sa botte de foin.

## Décor réparti (`cite.decor`)

- `lampadaires_rues` : un lampadaire tous les 10 blocs, côtés alternés, le long de toutes les rues dans les murs (deux pierres de poteau et la lanterne de rue du kit, lumière 15).
- `peupliers_canaux` : un peuplier tous les 13 blocs de chaque côté des canaux, jamais près d'un pont, dans une fosse de terre ; sur le « Canal sud » aussi un lampadaire tous les 18 blocs et un banc avec sa jardinière tous les 26.

## Les douze coins sans fonction

Chacun est une parcelle carrée (`kind: "parcelle"`, côté impair) que le terrain met à niveau, avec sa structure. Fichiers : `plan-jardins.json`, `plan-decor.json`, `plan-vie.json`.

| Coin | Structure | Où | Ce qu'on y trouve |
|---|---|---|---|
| Jardin à la française | `jardin_francais` | (73, 37) | quatre parterres bordés de buis, topiaires, bassin rond, portiques fleuris, urnes |
| Verger | `verger` | (17, 74) | neuf pommiers et cerisiers en fleur, épouvantail, ruches, caisses de pommes, foin |
| Bassin aux nénuphars | `bassin_nenuphars` | (25, -42) | étang irrégulier, nénuphars, roseaux, pas japonais, saule pleureur côté est (loin du grand escalier), banc, grenouille |
| Grand arbre à lanternes | `grand_arbre_lanternes` | (-26, -46) | chêne de 18 blocs, couronne penchée à l'ouest (dégage le pied du grand escalier), vingt-six lanternes sur chaînes, bancs, deux chats |
| Tonnelle fleurie ×2 | `tonnelle_fleurie` | (-57, -56) et (57, -55) | allée couverte de feuilles en fleurs, lanternes, lianes, bancs, massifs |
| Belvédère | `belvedere` | (25, -108) | terrasse ronde avec rose des vents, balustrade, pupitre, bancs, bannières, cerisiers |
| Statue de l'Empereur | `statue_empereur` | (-26, -112) | socle à gradins, statue de quartz couronnée d'or, mannequins d'armure du kit, bannières |
| Kiosque à musique | `kiosque_musique` | (-61, 110) | estrade octogonale, toit conique rouge et girouette, pupitres, jukebox, bancs, chat |
| Puits | `puits_place` | (-20, 35) | puits à treuil sous un petit toit, abreuvoir, bancs, tonneaux, pruniers |
| Cour au linge | `cour_linge` | (13, 125) | poulailler, deux étendoirs de linge coloré, tonneaux, quatre poules, chat |
| Pigeonnier | `pigeonnier` | (80, 82) | tour ronde crépie aux nichoirs noirs, toit conique, perchoirs à « pigeons » (perroquets) |

Le jardin à la française, le puits, le belvédère, la statue et le kiosque sont « habillés » (`Coin.lush()`) : masses de fleurs par plaques de 3 × 3, haie basse sur les trois côtés fermés (ouverte au milieu pour un sentier), lampadaire à chaque coin, tonnelle fleurie avec lanterne au-dessus de l'entrée sud.

Six sentiers de 3 blocs (`plan-rues.json`) relient certains coins aux rues. Aucun ne retourne la porte d'un bâtiment : `RuesDecorTest.sentiersDoNotTurnBuildings` le vérifie.

## Vérifier

```bash
./gradlew test --tests "fr.kodistan.interregne.cite.*" --console=plain -q
```

- `RuesDecorTest` : l'eau ne sort jamais de ses cuves (aucune eau à côté ou au-dessus d'un vide), les marches de rue existent, au moins dix coins vivent avec leurs animaux, le marché a son colporteur et ses auvents, les sentiers ne retournent aucun bâtiment.
- `CoinsVueTest` : aucun coin ne touche une muraille (2 blocs de la face minimum) ni n'en recouvre un autre, et chacun a deux points de vue en plein air (dans la ville, hors muraille, sans bâtiment sur la ligne de visée), écrits au format RouteShot dans `mod/build/cite-shots/coins/poses-coins.txt` pour les captures en jeu. Le coin de l'arbre du mage (chantier boutiques, collé au mur sud-est) en est exempté.
- `CiteStructuresTest` (socle) construit chaque coin sur sa vraie parcelle : aucun bloc hors parcelle, rien ne flotte.
- `RuesDecorShotsTest` écrit les vues dans `mod/build/cite-shots/rues-decor/` (`<coin>-dessus.png` et `-iso.png`, `fontaine`, `croissant`, `marche-ouest`, `canal-sud`, `boulevard`). Les blocs du kit n'ont pas de couleur de carte : le test les remplace par un bloc vanille de teinte proche (pavé gris, dalles de quai claires, auvents rouge, bleu, vert, fleurs en laine de leur couleur) pour que les images se lisent.
- **Pas encore vu en jeu** : l'aspect réel des textures, des modèles du kit et des animaux reste à parcourir avec `/interregne cite generer tout … sync` puis la couche `pnj`.

## Ceinture de la cité (`decor.Ceinture`, passe `ceinture_cite`)

Le terrain entre les remparts et la campagne (de 7 à 76 blocs hors du mur) n'est plus une pelouse rase : découpé en cases de 26 blocs, chaque case entièrement en herbe sèche et à peu près plate devient une petite scène (verger clos, enclos de ferme avec ses bêtes et son auvent de foin, pré fleuri avec pique-nique et mât de mai, étang avec ponton, bosquet et feu de camp, calvaire), avec un ou deux figurants. Entre les scènes : sentiers, fleurs, fougères, baies, arbres isolés. Les arbres vanille de la génération ne tombent plus dans cette bande. À l'intérieur, les 5 blocs de pelouse au pied du mur reçoivent des fleurs basses. Les terrasses des huttes des joueurs restent volontairement vides.
