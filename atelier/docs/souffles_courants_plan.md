# Filets de vent : plan de construction (10/12)

Fiche : `souffles_courants_conception.md` (approuvée : « Oui, construis »). Mod `donjon` (`atelier/donjon/arene`), 4.25.0 → 4.26.0,
NeoForge 21.1.216 figé. Tests : `./gradlew test` (JUnit), `./gradlew runGameTestServer`, en Git Bash depuis `atelier/donjon/arene`.

## Contraintes

- Toute particule du courant passe par `niveau.addAlwaysVisibleParticle(<type>, true, ...)` (test `CourantAirParticulesTest` : sinon le
  réglage « Particules : minimales » les efface, et le courant ne se voit plus du tout).
- La poussée, le son et les manches à air ne changent pas.
- Aucun texte nouveau à l'écran.

## Tâche 1 : le calcul (`FiletVentCalcul`, pur Java, testé d'abord)

`FiletVentCalcul` (classe finale, méthodes statiques, sans Minecraft) ; test `FiletVentCalculTest` :
- `chance(int force)` : probabilité qu'un appel d'`animateTick` lance un filet ; 1/3, 1/2, 1 pour les forces 1, 2, 3 (croissante).
- `vitesse(int force)` : 0,15 + 0,1 × force blocs par tick (croissante).
- `longueur(int force)` : 1,2 + 0,3 × force blocs.
- `opacite(float age, int vie)` : 0 à la naissance, au plus 0,55, monte sur les 20 premiers %, descend sur les 40 derniers, 0 à la fin.
- `ecart(float age, float phase)` : décalage de côté (ondulation), |écart| ≤ 0,12 bloc.

## Tâche 2 : les particules, leurs images et leur apparition

- `Grappin` : registre `PARTICULES` (`Registries.PARTICLE_TYPE`), `FILET_VENT` et `POUSSIERE_VENT` = `SimpleParticleType(true)`, inscrit
  sur le bus du mod.
- `FiletVent` (client) : `TextureSheetParticle` translucide, sans gravité ni frottement. Le quad est couché le long de la vitesse :
  il s'étend sur la longueur dans le sens du courant et s'ouvre vers la caméra. Les deux faces sont émises, parce qu'on peut le
  regarder de n'importe quel côté. Couleur blanc bleuté ; lumière au moins 12, pour qu'un filet se voie dans une salle sombre.
  L'opacité et l'écart viennent de `FiletVentCalcul`.
- `PoussiereVent` (client) : petit grain qui fait face à la caméra, beige ou gris, plus lent que les filets (0,6 × la vitesse), avec un
  léger tremblement.
- `GrappinClient` : `RegisterParticleProvidersEvent` → `registerSpriteSet` pour les deux.
- `assets/donjon/particles/{filet_vent,poussiere_vent}.json` et `textures/particle/*.png`, produits par
  `atelier/scripts/textures_vent.py` (PIL). Test `ParticulesVentTest` : chaque texture citée existe et a la bonne taille ; un filet
  est transparent sur ses bords.
- `CourantAir.animateTick` : le filtre « une colonne sur cinq » disparaît.
  - Un filet naît avec la probabilité `chance(force)`, n'importe où dans le bloc, avec la vitesse `vitesse(force)` dans le sens du courant.
  - À l'entrée du courant (le voisin d'amont n'est pas un courant), un ou deux grains de poussière naissent, une fois sur trois.

## Tâche 3 : jar et essais

- `mod_version=4.26.0` ; `./gradlew build` ; jar copié dans `atelier/exports/donjon-4.26.0.jar`.
- Tous les tests JUnit et les GameTests passent.
- Essai en jeu dans « Test vents » et captures, **sur l'accord de Luca** avant toute fenêtre. Installation chez lui sur son
  « installe » ; le pack seulement avec l'accord de Duncan.

## Journal

- 10/12 : plan écrit.
- 10/12 : construit (donjon 4.26.0). JUnit tous verts (dont `FiletVentCalculTest`, `ParticulesVentTest`), GameTests 39/39. Écart au
  plan : une file de blocs sur deux émet (en damier), et non toutes. Un grand courant de travers (environ 8 000 blocs) aurait sinon
  montré plusieurs centaines de filets autour du joueur. À juger en jeu, comme le reste. Pas encore vu en jeu.
