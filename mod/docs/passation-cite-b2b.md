# Passation : cité impériale, B2a et B2b (2026-12-09)

> **Document historique, à ne pas suivre comme consigne.** Il décrit l'état du projet à sa date. Les règles en vigueur sont dans `CLAUDE.md` (dont la fusion des PR, déléguée à Claude) ; l'état réel se lit dans git.

Deux chantiers autonomes lancés pendant ton absence, l'un après l'autre :
- **B2a « urbanisme et vie de la cité »**, branche `feature/cite-b2a` (sa passation détaillée : [`passation-cite-b2a.md`](passation-cite-b2a.md)) ;
- **B2b « des boutiques qui disent ce qu'elles sont »**, branche `feature/cite-b2b` du worktree `.claude/worktrees/cite-b2b`, tirée de la fin de B2a (`f8a98f94`). Elle contient donc tout B2a.

**Rien n'est poussé, aucune PR n'est ouverte. Rien n'a été testé en jeu par un humain.** Les preuves sont le contrôleur du plan, les tests (JUnit, GameTests) et des captures prises par des robots (RouteShot et PlayDriver) sur des copies jetables du monde `Cite_b2b`. Le détail technique et les preuves datées sont au §13 de [`cite-imperiale-plan-logique.md`](cite-imperiale-plan-logique.md).

> **Mise à jour du 2026-12-11 (chantier « cité, retouches n° 1 »)** : le cadran nord a ses aiguilles, les bâtiments et les terrasses des tours sont éclairés, et le monde `Cite_test_80` publié est encore celui de la cité 80 % (2026-12-07). Détail au §6 bis. Le bâtiment des caisses s'appelle désormais **« Entrepôts de la Couronne »** (choix de Duncan, 2026-12-10), nom repris dans les textes du jeu, la config et les docs.

**Les tests sont au vert** (contrôle du tour 2, 07:03Z → 07:16Z) : 552 JUnit dans 79 classes, 0 échec, 0 ignoré ; 129 GameTests, tous passés ; le contrôleur à 0 erreur. Les rouges laissés à l'intégration ont été corrigés à la source juste après (§5), et le contrôle du tour 1 a amené cinq retouches de plus (§5 bis) : les aiguilles tournaient à l'envers, Solas est déclaré, une passe d'éclairage est écrite, des preuves sont refaites.

## 1. Ce qui a changé en B2b

- **Les 15 concepts sont construits** : banque en temple (pièce d'or géante au fronton), Hôtel des Ventes en halle ouverte (bourse géante tenue par des chaînes), casino à panneau « Kirri's Casino » cadré d'or et ampoules qui clignotent (en code, deux phases), taverne à l'entrée en tonneau et chope géante en potence, église (rosace, cadrans géants et aiguilles qui tournent, ardoise), tour du mage (chapeau, cristaux flottants), enchanteur (livre géant sur la façade, devanture au-dessus de la porte), atelier d'armes (trophée d'armes), forge (enclume et marteau géants, entrée ouverte), apothicaire (fiole géante sur le toit), écuries (tête de cheval et fer géants, porte charretière seule), stand de tir (arc géant, toit vert, fanions), bijouterie (gemme taillée géante), bazar (tentes rayées, sac à dos géant), étals de la fontaine.
- **Plus aucun portail ni double entrée** devant la vraie porte : `sud/Portail.java` est supprimé. Chaque bâtiment déclare dans le plan son entrée de parcelle (`porte`) et sa vraie porte (`porte_batiment`), ou une entrée ouverte (`entree_ouverte` : Hôtel des Ventes, forge). Le seul portail gardé est celui de la cour d'honneur du palais (question 3). Ses battants sont maintenant posés en deux vraies paires.
- **Portes** : la reproduction a montré que les portes simples étaient déjà dans le bon sens ; ce qui paraissait « à l'envers », ce sont les **charnières des doubles portes** (au milieu au lieu des bords, captures 03 et 04). Les doubles portes passent par `Brush.doubleDoor`. Un contrôle sur toute la cité (`doorsOpenInward`) et un GameTest de calibration (`PortesTests`) le vérifient.
- **Enseignes** : chaque devanture est au-dessus ou à côté de sa porte, sur la façade de l'allée (`CiteSignsTest` sur la ville entière).
- **Auvents** : un modèle incliné et un modèle droit par couleur, combinés (incliné contre le mur, droit devant).
- **Robinets** : un bec sans vasque (`fontaine_bec_seul`) au-dessus de l'eau (fontaine, canal de l'escalier, palais) ; la version à vasque reste ailleurs.
- **Horloge** : le décor de la cathédrale est retiré ; un cadran géant par face et un bloc d'aiguilles (`horloge_clocher`) qui suit l'heure du jeu. Les aiguilles tournent dans le sens horaire depuis `12a7b5ed` (avant, elles montraient le reflet de l'heure : 5 h à 7 h, 9 h à 15 h, sur le clocher comme sur le lanternon de l'Hôtel des Ventes).
- **Bannières** : bannière impériale en tissu qui ondule au-dessus de l'arche du palais ; grandes bannières murales (2 de large) sur les murs qui ont la place.
- **Nouveaux blocs** : 90 objets dans l'onglet « Cité impériale » (palettes des boutiques, auvents, portes, vitre plombée, rambarde, lanterne, haie, 19 pièces géantes, vantaux, blocs animés), faits dans Blockbench (`art/cite-kit/`).

## 2. Où entrer

- **`Cite_test_80` publié (`mod/env/saves.json`) est toujours celui de la cité 80 % (`376666eb`, 2026-12-07)** : il ne contient ni B2a, ni B2b, ni B2c. Il sera régénéré sur le code final puis publié à la fin du chantier « retouches n° 1 » (§6 bis). Historique : le monde a été régénéré avec tout B2a, B2b et les correctifs du §5 (2026-12-09 à 04:18Z), mais seulement dans `mod/run/client/saves/` du worktree, sans publication (`publishSave` envoie le monde sur une release du dépôt, qui est public ; je ne l'ai pas fait sans ton accord, question 15). Pour le refaire ailleurs : depuis `mod/` du worktree, client fermé, `./gradlew syncEnv`, puis `bash tools/cite_test_world.sh Cite_test_80` (environ 3 minutes).
- **Les commandes** : le monde sort d'un serveur dédié, son `level.dat` a `allowCommands` à 0. En solo, les `/tp` de la visite sont refusés tant qu'on n'a pas ouvert le monde au LAN avec « Commandes : oui » (question 16).
- `./gradlew runClient -PquickPlay="Cite_test_80"` l'ouvre directement. On apparaît en créatif devant la porte sud, à midi fixe.
- Coordonnées : la fontaine est en `3000 0` ; un point (x, z) du plan est en jeu en `3000 + x`, z.

## 3. Le trajet de la visite

### B2a (détail dans `passation-cite-b2a.md` §3)
1. **Sortie sud** depuis le pont (`/tp @s 3000 -34 240 180 0`), puis le revers côté ville (`3000 -33 128`, regard sud).
2. **Une tour de flanc** du mur ouest et la **tour d'angle nord-ouest** : monter au deck.
3. **Porte de ville du V ouest** depuis la place (`2930 -26 -30`) et ses seuils.
4. **Place** : les 8 étals et leurs marchands, le crieur, l'auberge (plats MineColonies, nuitée).
5. **Rue des terrasses** (`2905 -22 -60`) : les parcelles libres pour les huttes.
6. **Salle des portails** sous l'église (`2966 -28 -89`) : l'arène du jour et les 3 donjons.
7. **Un banc** : s'asseoir, se relever.

### B2b
8. **Les quatre services de la place**, depuis l'anneau de la fontaine : banque (`/tp @s 3078 -21 -10 0 0`), Hôtel des Ventes (`3044 -23 3 0 0`), casino (`2954 -23 -5 0 0`), taverne (`2921 -21 -10 0 0`). Pour chacun : l'emblème se lit-il de loin, l'enseigne est-elle au-dessus de la porte, la porte s'ouvre-t-elle vers l'intérieur (ouvrir et fermer la double porte de la banque).
9. **Les doubles entrées de tes captures 02 à 04** : stand de tir (`/tp @s 3000 -26 66.5 -90 0`), écuries (`3002 -29 111.5 90 0`), casino (point 8). Plus aucun bloc avec une porte devant l'entrée.
10. **L'axe sud** (forge, apothicaire, écuries à l'ouest ; stand de tir, bijouterie, bazar à l'est), en marchant de `3000 -26 50` vers le sud. La forge et l'Hôtel des Ventes n'ont pas de porte : c'est une entrée ouverte (question 11).
11. **Le sud-est** : enchanteur (`3085 -22 40.5 -90 0`, ta capture 05 : la devanture est maintenant au-dessus de la porte), tour du mage (`3095 -26 88 -90 0`), atelier d'armes (`3105 -26 103.5 90 0`).
12. **L'église et l'horloge** : depuis le parvis (`2968 -18 -30 180 -20`), `/time set 1000` puis `/time set 9000` : les aiguilles changent de place. La taille du cadran est à juger (question 4).
13. **Les auvents du parvis** (fleuriste et primeurs, ta capture 07) : `2977.6 -18 -43 170 0`.
14. **Les becs du canal** du grand escalier (capture 13) : `3002 -22 -47.6 20 15`.
15. **Le palais** : la bannière en tissu au-dessus de l'arche (`2999.5 13 -179 180 0`), et les grandes bannières de la salle (`2997.5 9 -229.5 90 -7`).
16. **La nuit** (`/time set midnight`) : le clignotement du casino, la rosace de l'église, le livre de l'enchanteur, sous Solas. `syncEnv` l'installe maintenant dans `run/client/shaderpacks/` (`cc77f06c`), mais le client de test démarre shaders coupés (`enableShaders=false` dans `mod/env/config/iris.properties`) : l'activer dans Options > Vidéo > Packs de shaders.
17. **L'onglet créatif « Cité impériale »** : poser une pièce géante (elle refuse de se poser sans la place), casser une de ses tuiles (toute la pièce part), poser une porte du kit.

## 4. Les images

Dans `mod/docs/img/cite-b2b/` (JPG, 960 px de large, planches 720) ; les poses et ce que chacune prouve sont dans `mod/docs/oneshot/cite-b2b-poses.txt`.
- `vues/` : pour chacun des 15 concepts, `<concept>_face30` (à 30 blocs de l'entrée, depuis la rue regardée), `_pres` (porte et enseigne), `_dos`, et `_nuit` (minuit, **sans shader**). Plus les vues particulières : `capture07_*`, `capture13_*`, `auvent_*_place`, `palais_porte_*`, `palais_banniere_ondule_a`/`_b`, `bannieres_*`, `horloge_*_1000` et `_9000`, `porte_banque_fermee_rue`. Les `face30` mal cadrées, la capture 13 (qui regardait le canal à l'envers), les auvents et les bannières ont été refaites au lot E (`f6830c00`, §5 bis).
- **Attention, les `horloge_*` de `vues/` sont fausses** : prises avant `12a7b5ed`, elles montrent 5 h à 7 h et 9 h à 15 h. Les bonnes sont `c3_horloge_pres_1000.png` (7 h) et `c3_horloge_pres_9000.png` (15 h), prises au contrôle du tour 2 (07:45Z) dans `mod/run/client/routeshot/out_ctl3/` du worktree. Elles ne sont pas encore copiées dans `vues/` (question 18).
- **Sous Solas** : 36 captures (`solas_<concept>_jour` et `_nuit` pour les 15 concepts, étals compris, plus `solas_casino_pres_nuit`, `solas_enchanteur_pres_nuit`, `solas_eglise_rosace_parvis_nuit` et 3 vues de chauffe), prises de 05:16Z à 05:36Z sur une copie jetable de `Cite_test_80`, Iris actif. Elles sont en PNG dans `mod/run/client/routeshot/out_solas/` du worktree, hors git ; les poses sont dans `run/client/routeshot/shots_solas.txt`.
- `vues/*_t11` : les mêmes points de vue, repris après les correctifs du §5, sur une copie jetable du `Cite_test_80` régénéré à 04:18Z (forge, casino, stand de tir, écuries, église, portail du palais, deux portes de rempart).
- `coupes/` : `<concept>_coupe`, sur une copie jetable dont on a retiré la moitié de chaque bâtiment, vue prise dans la moitié vidée face à l'intérieur ; `porte_banque_ouverte_*`.
- `playdriver/` : `casino_nuit_t0`, `_t10`, `_t20` (horloge du serveur gelée, `/tick step 10` entre deux images), la porte de la banque fermée puis ouverte à la main, les planches `planche_<bloc>` (le bloc en main, posé, et son objet au sol devant), `planche_geants_ensemble`, et l'onglet créatif. Les planches sont refaites (`b5784c7a`) : plus de chat qui en cachait la moitié, bourse et chope géantes posées, rosace et cadran au-dessus du sol, et 22 planches ajoutées (auvents inclinés bleu, rouge et vert, devanture de l'Hôtel des Ventes, angles d'escalier, dalles hautes).

## 5. Ce qui était rouge, et ce qui a changé pour le corriger

L'intégration avait laissé 25 JUnit et 1 GameTest en rouge. Ils sont tous corrigés, sans garde (détail au §13.5 du plan logique). Voici ce que tu verras de différent en jeu :

- **Forge** : la console au-dessus de la baie est moins profonde (2 rangs au lieu de 4) et monte au niveau de l'égout du toit. L'enclume dépasse d'un rang vers la rue, et le marteau dépasse de l'enclume. Avant, depuis l'entrée, on ne voyait que le dessous de la console. Images : `vues/forge_*_t11`, `forge_sous_console_t11`.
- **Casino** : le dais doré a 3 rangs au lieu de 4, pour que le nom géant se voie depuis l'entrée. Le néon cyan éclaire enfin. Images : `vues/casino_*_t11`, `casino_sous_dais_t11`.
- **Stand de tir** : les deux poteaux montent jusqu'à la flèche de l'arc géant, qui repose dessus. Le second poteau est avancé d'un bloc. Avant, l'arc flottait. Images : `vues/stand_tir_*_t11`.
- **Écuries** : la tête de cheval est décalée de 2 blocs et son encolure repose sur le faîtage. Avant, elle flottait à côté du pignon. Images : `vues/ecuries_*_t11`.
- **Cathédrale** : plus de grande bannière devant le vitrail de l'abside (celle du milieu, derrière l'autel). Le test voit maintenant la rosace depuis le parvis : c'est le test qui ne reconnaissait pas le parvis comme une rue, l'église n'a pas changé. Images : `vues/eglise_face30_t11`, `eglise_rosace_parvis_t11`.
- **Palais** : les 4 battants du portail de la cour d'honneur forment deux vraies paires, charnières aux bords. Même correction pour la porte de fer du trésor. Images : `vues/palais_porte_*_t11`.
- **Remparts** : sur un mur en biais, une entrée d'escalier avait deux portes l'une derrière l'autre (courtine ouest, `2944 -15 -88`). Il n'en reste qu'une. Au nord-ouest (`2950 1 -270`), le vestibule perçait le chemin de ronde et la porte donnait sur le ciel des deux côtés : il est maintenant couvert. Images : `vues/courtine_*_porte_t11`.
- **Coins sombres** : rien de changé à ce stade, voir §5 bis.
- **Captures** : quelques vues « face à 30 blocs » de l'intégration étaient mal cadrées ; elles sont refaites au §5 bis. Les vues « dos » n'ont pas été reprises.

## 5 bis. Après le contrôle du tour 1 (2026-12-09, 05:15Z → 07:45Z)

- **Aiguilles** (`12a7b5ed`) : elles tournaient à rebours (7 h affichait 5 h, 15 h affichait 9 h). Le signe de rotation du rendu est inversé ; `AiguillesTest.theTwoCaptureHours` fixe les deux heures de contrôle. Vérifié à l'image : `c3_horloge_pres_1000` montre 7 h, `c3_horloge_pres_9000` 15 h (§4). La face nord du clocher n'avait pas d'aiguilles à ce moment-là : elle les a depuis `72fff093` (voir §6 bis).
- **Solas** (`cc77f06c`) : `launcher/pack/shaderpacks/solas-shader.pw.toml` déclare Solas V3.9 (même fichier que celui que tu as essayé, hash SHA-512 identique, Modrinth `IsqhVpb8`). `syncEnv` l'installe ; il n'est pas activé par défaut dans le client de test. 36 captures ont été prises sous Solas (§4).
- **Éclairage** (`c4f70633`) : `Bati.eclairer` calcule la lumière de bloc sur le canevas et pose des lanternes jusqu'à ce qu'aucune case couverte où un monstre tient ne reste à 0 ; `Bati.releverObscurite` en donne le relevé. Le code compile (build du contrôle du tour 2). Il n'était pas branché à ce commit ; il l'est depuis `a7dc97a4` (`CiteRegistry.Job.build`, voir §6 bis).
- **Preuves refaites** (`f6830c00`, lot E) : les `face30` recalculées avec une ligne de vue dégagée vers toute la façade (plus de caméra dans un mur, un toit ou un arbre), la capture 13 tournée vers le nord comme la tienne, des vues rapprochées des auvents, des becs sans vasque et des grandes bannières, deux vues de la bannière en tissu à quelques secondes d'écart, et les coupes des étals et de l'Hôtel des Ventes.
- **Planches** (`b5784c7a`) : voir §4.

## 6. Questions pour Duncan

1. **Q13 et Q14** : l'église est couverte en **ardoise** et les portes de l'atelier d'armes et de l'apothicaire sont **centrées** (vitrine des deux côtés). C'est ce qu'écrivaient le plan et les concepts, mais tu ne l'as jamais dit toi-même. Chacun se change en une ligne.
2. **L'apparence de chaque boutique**, sur les captures `vues/` : à toi de trancher, boutique par boutique.
3. **Portail du palais** : le portail à 4 battants de la cour d'honneur est gardé (palais hors périmètre) et exempté du contrôle des doubles entrées. Doit-il devenir une arche ouverte ? Ses charnières sont maintenant justes (§5).
4. **Taille du cadran** de la cathédrale (environ 11 blocs) : à juger sur `c3_horloge_pres_*` (§4 : les `vues/horloge_*` ont l'ancien sens des aiguilles, mais le cadran y a la même taille). La face nord a maintenant ses aiguilles, son cadran étant monté au beffroi (§6 bis).
5. **Shader** : Solas est déclaré dans `launcher/pack/shaderpacks/` (`cc77f06c`) et 36 captures ont été prises sous lui (§4). Le client de test démarre pourtant shaders coupés. Faut-il activer Solas par défaut dans `mod/env/config/iris.properties` ? Les captures sous Solas doivent-elles aussi entrer dans `img/cite-b2b/` ?
6. **Bannières du palais** : agrandies là où la place le permet ; les autres restent petites (liste dans `build/cite-shots/bannieres-petites.txt` après un build). Celles des remparts sont devenues des bannières moyennes en tissu (§6 bis).
7. **Blocs vanilla hors des 15 concepts** (remparts, palais, maisons) : listés, pas remplacés. Un chantier pour eux ?
8. **Arches des Entrepôts de la Couronne** : construites selon le concept 14, alors que B2a demandait s'il fallait les garder.
9. **Particules de la banque** (Q9) : couleur toujours non choisie, donc aucune particule.
10. **Grandes portes** : la baie a la taille du concept, mais seul un guichet de deux battants s'ouvre ; le reste est un vantail fixe. Ça te va, ou des baies entièrement ouvrantes ?
11. **Entrées ouvertes** : l'Hôtel des Ventes (arche) et la forge (baie) n'ont pas de porte du tout.
12. **Porte latérale des écuries** : supprimée, le concept ne prévoit qu'une porte charretière.
13. **Distant Horizons** : s'il est retenu, les aiguilles et la bannière en tissu (rendues par block entity) n'apparaîtront pas au loin.
14. **Écarts aux concepts** imposés par la construction : voir les captures ; aucun n'a été tranché à ta place.
15. **Publier `Cite_test_80`** : `./gradlew publishSave -Psave="Cite_test_80"` depuis `mod/` du worktree, puis commit de `mod/env/saves.json`. `gh` est connecté ; il ne manque que ton accord.
16. **Commandes dans les mondes de test de la cité** : faut-il que `tools/cite_test_world.sh` mette `allowCommands` à 1 dans le `level.dat` (le monde servirait directement en solo, avec `/tp`) ?
17. **Retouches faites pour mettre les tests au vert** (§5) : la console de la forge, le dais du casino, les poteaux de l'arc, la place de la tête de cheval, une bannière de la cathédrale et deux escaliers de rempart. Ce sont des écarts aux concepts, imposés par la construction : à juger sur les images `_t11`.
18. **Images d'horloge** : les `vues/horloge_*` commitées montrent l'ancien sens des aiguilles. Les remplacer par les `c3_horloge_pres_*` du contrôle du tour 2 (§4) n'a pas été fait dans ce tour.

## 6 bis. Reliquats repris le 2026-12-11 (chantier « cité, retouches n° 1 »)

- **Cadran nord** (`72fff093`, 2026-12-09) : le toit de la nef montait contre la face nord jusqu'à son faîtage et cachait le cadran et la case de ses aiguilles. Le cadran nord est remonté dans l'étage du beffroi (centre à 38 blocs au-dessus du sol de la tour, au lieu de 30) : les quatre faces ont leurs aiguilles. `EgliseBuildTest` exige maintenant 4 blocs d'aiguilles, un par face, et rien de plein devant eux ni dans le plan où elles tournent (l'aiguille des minutes du nord touche la dalle du faîtage à six heures, c'est voulu).
- **Éclairage des bâtiments** (`a7dc97a4`, 2026-12-09) : `Bati.eclairer` est branché sur chaque bâtiment dans `CiteRegistry.Job.build`. `CiteEclairageTest` vérifie qu'aucune case couverte où un monstre tient ne reste à lumière 0.
- **Terrasses des tours** : les jardins des tours d'angle et du bastion nord, et les belvédères de certaines tours de flanc, reçoivent des lampadaires (`murailles/Terrasses.java`) jusqu'à ce qu'aucune case où un monstre tient ne reste à lumière 0 (environ 390 avant). `CiteEclairageTest.noDarkCellOnTheTowersTerraces` le vérifie.
- **Chat des terrasses** : il était posé dans la tourelle, dans son plancher. Il est maintenant sur le sol de la terrasse, à ciel ouvert (`CiteSpawnsClearTest.theRampartsAnimalsStandOnSolidGround`).
- **Bannières des remparts** : les petites bannières (deux ou trois empilées) sont des bannières en tissu de taille moyenne (2 de large, 4 de haut), le même modèle que la grande du palais, réduit par son rendu (`BanniereTissuBlock.TAILLE`). `RempartsBannieresTest` vérifie qu'il n'en reste aucune petite et que chacune a un mur derrière et la place devant.
- **Étals de la fontaine** : trois caisses du métier sur chaque comptoir, plus de tonneau vanilla vide au milieu (`MarcheEtalsTest`).
- **Borne murée** (`2794 -13 -165`) : corrigée. `CiteBornesTest` en trouvait deux, toutes deux posées par les quais du canal du palais (`Rues`) dans la maçonnerie des remparts : dans la tour d'angle nord-ouest (plan -206 -165, celle du rapport B2a) et dans le cœur du mur du palais est (plan 169 -160). `Rues.canal` ne pose plus de borne sur une tour ou un pan de rempart (ni à un bloc et demi autour) ; le test est réactivé.
- **Monde** : `Cite_test_80` sera régénéré sur le code final et publié en fin de chantier ; jusque-là, la version publiée est celle du 2026-12-07.

## 7. Et après

- B2c (interfaces des boutiques, raretés, jetons) part de `feature/cite-b2b`.
- Les tests sont au vert. Avant la PR, il reste les questions du §6, et le test en jeu par un humain.
