# RPG : sorts sur les armes, XP de colonie, écran de montée de niveau

Chantier `rpg-sorts-xp-1` (branche `feature/rpg-sorts-xp`). Trois lots, un document chacun :

| Lot | Ce qu'il fait | Document | Mod requis |
|---|---|---|---|
| 1. Sorts sur les armes | baguettes et bâtons liés à la Table de Liaison, payés en Couronnes, sans livre | [rpg-liaison.md](rpg-liaison.md) | Spell Engine |
| 2. XP de colonie | l'arbre de compétences (touche K) gagne de l'XP par l'hôtel de ville, les bâtiments, les routes, le relais et les sièges | [rpg-xp.md](rpg-xp.md) | Pufferfish's Skills |
| 3. Montée de niveau | annonce façon MMORPG quand un arbre monte de niveau (barre, impact doré, bannière, badge, son) | [rpg-niveau.md](rpg-niveau.md) | Pufferfish's Skills |

Les tests (GameTests, cibles UiShot `liaison*` et `niveau*`) : `outils-de-test.md`, section « RPG ».

## Socle commun

- **Mods facultatifs.** Spell Engine et Pufferfish's Skills sont dans le pack, mais le JUnit et le dossier GameTest de base chargent le mod sans eux. Ils sont donc déclarés `optional` dans `neoforge.mods.toml` et compilés en `compileOnly` (maven Modrinth, mêmes versions que le pack : Spell Engine 1.10.9, Puffish Skills 0.19.2).
- **Point d'entrée unique : `rpg/RpgCompat`.** Appelé par `InterregneMod`, il branche chaque lot seulement si son mod est chargé (`ModList`), et `client/rpg/RpgClientCompat` côté client. Chaque lot remplit ses propres méthodes `register` : `ArmesLiees`, `LiaisonServeur`, `SansLivresDeSort` (lot 1), `XpColonieEvents` (lot 2), `MonteeNiveauServeur`, `RpgSons` (lot 3) ; côté client `TableLiaisonClient` et `MonteeNiveauClient`.
- **Règle d'or.** Une classe qui nomme un type de Spell Engine ou de Puffish n'est jamais chargée sans le mod : pas de `@EventBusSubscriber` statique, enregistrement depuis `RpgCompat` seulement. La logique pure (prix, emplacements, montants, mise en page) vit dans des classes sans aucun de ces types, testées en JUnit.
- **Mixins Spell Engine** : config à part `interregne.spellengine.mixins.json`, facultative (`required: false`), avec le plugin `mixin/spellengine/SpellEngineMixinPlugin` qui ne les applique que si `spell_engine` est chargé. La config principale `interregne.mixins.json` ne cible jamais Spell Engine.
- **Réglages** (config serveur, synchronisée au client) :
  - `[rpg] spellBindingCosts = "80,200,500,1200"` : prix de liaison en Couronnes par rang de sort (rangs 0-1, 2, 3, 4) ;
  - `[rpg.xpColonie]` : `hotelDeVilleParNiveau = 250`, `batimentParNiveau = 30`, `route = 200`, `relais = 200`, `siege = 400`.
- **GameTests** : les mods RPG et leurs dépendances sont posés dans `run/gametest/mods` par `syncEnv` (lignes `gametest` de `env/mods.txt`).

## Livré

Les trois lots sont codés et prouvés par build, JUnit, GameTests (Spell Engine et Puffish réels dans `run/gametest/mods`) et captures UiShot. **Rien n'a encore été joué par un humain** : le son, le rythme de l'animation, les clics, le survol et le défilement ne se voient pas sur des captures figées.

### Ce qui marche

| Lot | Ce qui marche | Preuve |
|---|---|---|
| 1. Sorts sur les armes | Baguettes, bâtons et armes de mêlée (voleur, guerrier, paladin) liables à la Table de Liaison sans livre ni parchemin, emplacements selon la qualité, prix en Couronnes débité de l'inventaire selon le rang du sort ; niveaux et lapis retirés du coût ; plus aucun livre ni parchemin créé à la table ou trouvé dans un butin, toujours dans l'onglet créatif ; plus de sort gratuit porté en Curios ; écran de la table refait avec le prix dans le bouton « Lier » | JUnit `ArmesLieesTest`, `CoutLiaisonTest` ; GameTests `LiaisonTests` (offres, emplacements, paiement d'un joueur en survie, refus à 10 couronnes, emplacements pleins, créatif gratuit, livres, parchemins), `LiaisonMeleeTests` (voleur, guerrier, paladin, emplacements, limite, Curios) ; UiShot `liaison*` |
| 2. XP de colonie | L'arbre K gagne de l'XP quand l'hôtel de ville monte, quand un bâtiment est construit ou amélioré, quand un relais ou une route commerciale neuve est terminé, et pour chaque présent du camp qui gagne un siège ; rien pour le créatif, les réparations, les démolitions | JUnit `XpColonieTest` ; GameTests `XpColonieTests` (vrai événement MineColonies et vrai Puffish, montant et destinataires de chaque source) |
| 3. Montée de niveau | Annonce de la maquette en couche HUD : barre qui se remplit, impact doré, bannière « NIVEAU SUPÉRIEUR », plaque « +N points │ [K] », badge à pastille à droite de la barre d'action, une seule ligne de chat ; jamais bloquante, en attente tant qu'un écran est ouvert ; plusieurs niveaux ou deux arbres d'un coup = une seule annonce « +N » ; sons `.ogg` faits maison | JUnit `MonteesEnAttenteTest`, `MonteeNiveauLayoutTest` ; GameTests `MonteeNiveauTests` ; UiShot `niveau*` |

Détail et code : `rpg-liaison.md`, `rpg-xp.md`, `rpg-niveau.md`.

### Montants retenus

Tous réglables dans la config serveur (`serverconfig/interregne-server.toml` du monde).

**Emplacements de sorts liables** (en plus du sort propre à l'arme) : baguette novice 1, baguette d'école 2, bâton 3, Netherite ou Cristal (rang 3 et plus) 4.

**Prix d'une liaison** (`[rpg] spellBindingCosts`), selon le rang du sort :

| Rang du sort | Prix | Pourquoi |
|---|---|---|
| 0 et 1 | 80 | à peu près une baguette novice chez le mage de la cité (70) |
| 2 | 200 | la moitié d'une baguette d'école (420) |
| 3 | 500 | un peu moins qu'un bâton d'école (650) |
| 4 | 1 200 | entre un bâton de cristal (1 500) et une banque régionale niveau 2 (1 000) |

Environ ×2,5 par rang. Un bâton d'école rempli (rangs 2, 3 et 4) revient à 1 900 couronnes, trois fois le prix du bâton : les sorts sont le vrai investissement du mage. Délier est gratuit et ne rembourse rien ; il n'y a plus de parchemins ; le créatif ne paie rien.

**XP de colonie** (`[rpg.xpColonie]`), donnée aux deux arbres (classe et arme), comme l'XP de combat :

| Source | Montant | Repère |
|---|---|---|
| Hôtel de ville atteint le niveau N (N ≥ 2) | 250 × N | environ un niveau d'arbre entier à ce moment de la partie |
| Bâtiment construit ou amélioré au niveau N | 30 × N | 6 à 30 zombies (un zombie ≈ 5,5 XP) |
| Relais commercial construit | 200 | à la place des 30 du bâtiment, jamais en plus |
| Route commerciale neuve terminée | 200 | à chaque colonie reliée |
| Siège gagné, attaque ou défense | 400 | environ un niveau d'arbre en début de partie |

**Remise à zéro** : bouton « Rembourser les points investis » sur l'arbre (K), gratuit, les deux arbres d'un coup (`RemiseAZero`). L'Orbe d'oubli de Skill Tree n'est plus vendu ni fabricable.

Un niveau d'arbre coûte 153 XP au niveau 1, 409 au niveau 3, 800 au niveau 5. Farmer reste permis (pas d'anti-farm).

**Qui reçoit** : pour une action de colonie, les membres de la colonie connectés à ce moment (tout rang sauf hostile et neutre), une seule fois par joueur ; les absents n'ont rien. Pour un siège, les présents du camp gagnant (même dimension, à moins de 192 blocs de l'hôtel de ville défenseur ; le commandant compte toujours), seulement à une vraie victoire.

### Ce que Duncan doit tester en jeu

Monde prêt : `RPG_sorts_xp` (fabrication et parcours de 10 minutes : `rpg-monde-test.md`). Le joueur y arrive **en survie** devant la table : en créatif, la liaison et les constructions sont gratuites et ne donnent aucune XP.

1. **Liaison** : poser une arme de chaque coffre (1, 2, 3 et 4 emplacements), lier jusqu'à « Plus de place », vérifier que la bourse baisse du prix affiché. Avec seulement 200 couronnes : boutons gris, « 200/500 » en rouge, infobulle « Il te manque… ». Délier (deux clics), relier : ça recoûte.
2. **Arme à choix** : `staff_wizard` sur la table demande d'abord le choix du sort (clic droit en main).
3. **Barre de sorts en jeu** : une arme à 4 ou 5 sorts en main, à l'échelle GUI 4 : la barre tient à l'écran, sans toucher les cœurs ni la barre d'action ; regarder aussi quand le chat est ouvert.
4. **XP de colonie** : améliorer l'hôtel de ville, puis la hutte indiquée dans `done.txt` du scénario : l'annonce de montée de niveau arrive (une seule pour les deux arbres), puis le badge ; K ouvre l'arbre, dépenser les points fait disparaître le badge avec son petit son.
5. **Montée de niveau** : le rythme, le son calé sur l'impact, une montée pendant qu'un écran est ouvert (l'annonce attend sa fermeture), F1 qui la masque.
6. **À plusieurs** (pas dans le monde solo) : route commerciale ou relais entre deux colonies, et un siège gagné, pour voir qui reçoit l'XP.

### Pièges connus

- **Créatif** : aucune liaison payée et aucune XP de colonie. Repasser en survie avant de tester.
- **Chantier gratuit et redémarrage** : un chantier lancé en créatif est marqué « gratuit » en mémoire ; si le serveur redémarre en plein chantier, la marque est perdue et ce chantier donnera l'XP.
- **Ligne de chat de Puffish** : la règle `puffish_skills:announceNewPoints` est remise à `false` à chaque démarrage du serveur, pour qu'il n'y ait qu'une ligne de chat par montée.
- **Livres de sorts** : toujours dans l'onglet créatif de Spell Engine, mais la table refuse d'en créer ; un livre vanilla posé affiche « La table ne crée plus de livres de sorts ».
- **Mods facultatifs** : sans Spell Engine ou sans Puffish, le lot correspondant ne se branche pas (pas de plantage) : une table sans prix ou une colonie qui ne donne aucune XP font d'abord penser à un mod absent du client ou du serveur.
