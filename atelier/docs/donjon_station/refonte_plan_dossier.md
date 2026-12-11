# Refonte de la Station, étape 0 : le dossier de conception — plan de travail

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** produire « Donjon de la Station - refonte - dossier de conception.pdf ». Luca y voit, zone par zone, le décor actuel et le nouveau, les images des nouveaux blocs et des nouveaux monstres, la scène de chaque cinématique, et la liste de ce qui disparaît. Il le corrige avant que quoi que ce soit soit construit dans le jeu.

**Architecture:** même chaîne que le dossier de la Tour des Souffles (`atelier/docs/donjon_3/tour_des_souffles/`) : des scripts Python sans jeu écrivent les `.bbmodel` et les textures, les rendent en aperçus PNG, dessinent les vues de l'état actuel à partir des structures `.nbt`, puis `build_dossier.py` assemble un HTML imprimé en PDF par Edge ou Chrome. **Rien n'est écrit dans le mod ni dans un monde.**

**Tech Stack:** Python 3.14 du venv `D:\PROJET\Minecraft\Minecraft_build\.venv\Scripts\python.exe` (a `nbtlib` et Pillow ; le Python du système n'a ni l'un ni l'autre, et pytest n'est pas installé : les tests sont en `unittest`). Edge pour le PDF. Blockbench pour retoucher les modèles ensuite.

**Spec:** `atelier/docs/donjon_station/refonte_decor_conception.md` (validé par Luca le 10/12).

**Où :** worktree `D:\PROJET\Minecraft\Worktrees Minecraft\wt-station-decor`, branche `feature/station-decor`. Dossier de sortie : `atelier/docs/donjon_station/refonte/`. Tests : `atelier/tests/test_station_refonte.py`. Commande de test (depuis la racine du worktree) :
`"D:/PROJET/Minecraft/Minecraft_build/.venv/Scripts/python.exe" -m unittest atelier.tests.test_station_refonte -v`

## Global Constraints

- On garde le chemin et les énigmes. Le volume des salles ne change pas : ni hauteurs, ni emprises, ni ouvertures. Seuls les matériaux et l'habillage changent, toujours hors des passages, échelles, ancrages et trous de nage.
- Aucun texte qui explique dans les scènes : ni `title`, ni `subtitle`, ni `actionbar`. Aucun panneau, aucun point cardinal (ni « nord », « sud », « est », « ouest » dans ce que le joueur voit).
- Plus aucun zombie ni squelette. Noyés et gardiens là où ils ont du sens. 2 ou 3 nouveaux monstres à nous : le dossier en montre 4 pistes (baigneur noyé, anguille des tuyaux, crabe de rouille, esprit de vapeur) et Luca choisit entre le crabe et l'esprit. Le Scaphandrier rouillé et le Léviathan restent.
- La scène de l'étape en cours se rejoue à qui reste bloqué 3 minutes.
- Le dossier ne touche ni au mod (`atelier/donjon/arene/`) ni à `mod/env/mods.txt`, ni à un monde. Pas de commit sans que Luca le demande : les étapes « Commit » de ce plan se font seulement s'il a dit oui. Sinon, on les saute et on garde les fichiers non commités dans le worktree.
- Textures en 16 × 16 par bloc (comme celles du donjon 3). Repère Minecraft : l'avant d'un bloc regarde le nord (z = 0).
- Tout le texte du dossier en français simple. Chaque proposition est marquée `Proposé`, chaque chose acquise `Décidé` (étiquettes `P` et `D` du dossier du donjon 3).

## Review Focus

1. **Un bloc de décor qui gêne le passage** : le dossier doit dire, pour chaque nouveau bloc, s'il a une collision pleine, partielle ou aucune. Un bloc à collision ne se pose jamais sur un passage. Test : `test_chaque_bloc_dit_sa_collision` (tâche 2).
2. **Un texte qui reste** : la liste des retraits doit couvrir tous les `title`, `subtitle`, `actionbar`, `bossbar` et panneaux du générateur actuel, sinon Luca croit qu'ils partent alors qu'ils resteront. Test : `test_retraits_couvrent_tous_les_textes_du_generateur` (tâche 4).
3. **Une étape sans scène** : chaque étape qui ouvre quelque chose ou envoie ailleurs a sa scène, sans quoi le joueur se perd sans texte. Test : `test_chaque_etape_a_sa_scene` (tâche 4).
4. **Un monstre de terre mis dans l'eau, ou l'inverse** : chaque zone indique si elle est sèche ou noyée, et chaque monstre où il vit. Test : `test_monstre_va_avec_le_milieu` (tâche 3).
5. **Des aperçus vides ou tout noirs** : un `.bbmodel` mal formé se rend en image vide. Test : `test_apercu_non_vide` (tâches 2 et 3).

---

### Task 1 : les vues de l'état actuel

**Files:**
- Create: `atelier/docs/donjon_station/refonte/vues.py`
- Test: `atelier/tests/test_station_refonte.py` (créé ici)

**Interfaces:**
- Consumes: `suspendu_outils.lire_structure(chemin) -> {(x, y, z): (nom, props)}` (`atelier/scripts/`), les structures `atelier/exports/station_{hall,cuve,a,b,c,cheminee,reservoir}.nbt`.
- Produces: `ZONES: dict[str, dict]` (clé = `hall`, `cuve`, `a`, `b`, `c`, `cheminee`, `reservoir` ; valeurs `{"nbt": nom de fichier, "titre": str, "milieu": "sec" | "noye" | "mixte", "coupes": [y, ...]}`) ; `couleur(nom_bloc: str) -> tuple[int, int, int]` ; `plan_coupe(blocs: dict, y: int, echelle: int = 3) -> PIL.Image` (vue de dessus : pour chaque colonne (x, z), le premier bloc non-air au niveau `y` ou en dessous, assombri selon la profondeur) ; `main()` écrit `refonte/vues/actuel_<zone>_y<y>.png`.

- [ ] **Step 1 : tests en échec**

```python
class TestVues(unittest.TestCase):
    def test_couleur_stable_et_connue(self):
        self.assertEqual(vues.couleur("minecraft:white_concrete"), vues.couleur("minecraft:white_concrete"))
        self.assertNotEqual(vues.couleur("minecraft:water"), vues.couleur("minecraft:white_concrete"))
    def test_plan_coupe_prend_le_bloc_le_plus_haut_sous_la_coupe(self):
        blocs = {(0, 0, 0): ("minecraft:stone", ()), (0, 5, 0): ("minecraft:water", ()), (0, 9, 0): ("minecraft:glass", ())}
        img = vues.plan_coupe(blocs, y=6, echelle=1)
        self.assertEqual(img.size, (1, 1))
        self.assertEqual(img.getpixel((0, 0))[:3], vues.couleur("minecraft:water"))
    def test_zones_existent(self):
        for z in vues.ZONES.values():
            self.assertTrue((RACINE / "atelier/exports" / z["nbt"]).exists())
```

- [ ] **Step 2 :** lancer la commande de test → échec (`ModuleNotFoundError: vues`).
- [ ] **Step 3 :** écrire `vues.py`. La table des couleurs couvre les blocs fréquents de la Station (béton, quartz, cuivre et ses états oxydés, eau, verre, Create). Pour un bloc inconnu, une couleur tirée du hash du nom. Les niveaux de coupe se lisent dans les constantes du générateur (`station_acte1.SOL`, niveaux de la Cuve 76, 58, 42). On ne choisit pas de chiffres à la main.
- [ ] **Step 4 :** tests verts, puis `python vues.py` : une image par zone et par coupe. Les ouvrir et vérifier qu'on reconnaît le bassin de 50 m, la Cuve ronde et la salle des lits.
- [ ] **Step 5 :** commit (si Luca l'a demandé) : « Station refonte : vues de l'état actuel pour le dossier ».

### Task 2 : les nouveaux blocs (modèles, textures, aperçus)

**Files:**
- Create: `atelier/docs/donjon_station/refonte/blocs.py`, `refonte/rendu.py` (copie de `atelier/docs/donjon_3/tour_des_souffles/rendu.py`, adaptée aux chemins de ce dossier)
- Test: `atelier/tests/test_station_refonte.py`

**Interfaces:**
- Produces: `CATALOGUE: list[dict]`. Chaque entrée : `{"id": str, "nom": str, "zones": [clés de ZONES], "etats": [str], "collision": "pleine" | "partielle" | "aucune", "role": str (une phrase : ce qu'il raconte du lieu)}`. `blocs.py` écrit `refonte/modeles/<id>[_<etat>].bbmodel` (textures incluses, format « Java Block ») et `refonte/modeles/textures/*.png`. `rendu.apercus()` écrit `refonte/apercus/<id>.png`.

Les blocs proposés (le dossier les montre tous, Luca garde ou retire) :

| id | Zones | Idée |
|---|---|---|
| `plongeoir` | hall | planche de plongeoir et son pied, bord arrondi |
| `ligne_eau` | hall | ligne de nage à flotteurs (à poser en rangée) |
| `echelle_bassin` | hall | échelle de piscine en inox, rampes courbes |
| `bouee` | hall, cuve | bouée rouge et blanche accrochée au mur |
| `transat` | hall | chaise longue (deux moitiés) |
| `chrono_mural` | hall | grande horloge de bassin à aiguille (sans chiffres lisibles) |
| `grille_bonde` | hall, cuve | grille d'évacuation au sol (collision : aucune, on marche dessus) |
| `cabine` | hall (vestiaire) | porte de cabine de change, demi-hauteur |
| `conduite` | cuve, a, b, c | grosse conduite en fonte : droit, coude, jonction (états) |
| `bride` | cuve, a, b, c | collier boulonné qui se pose sur une conduite |
| `filtre_sable` | a | cuve de filtration vitrée (couches visibles) |
| `armoire_elec` | b, c, cheminee | armoire électrique, voyants |
| `caillebotis` | b, c, cheminee | sol de passerelle en grille métallique |
| `lampe_cage` | toutes | lampe de service grillagée (allumée / éteinte) |
| `hublot` | b, c, reservoir | hublot rond riveté |
| `rotor_turbine` | c, cheminee | rotor à pales (décor, au repos / en marche) |
| `tartre` | c, cheminee | croûte de calcaire (remplace le bloc vanilla actuel du tartre, même collision) |

Ne pas recréer les blocs qui existent déjà (`banc`, `cadran`, `casier`, `chaudiere`, `douche`, `lavabo`, `echelle_station`, `planche_station`, `plaque_station`, `pompe_station`, `valve_station`, `vanne_station`, `levier_station`, `carreaux_bassin`, `margelle_blanche`, `garde_corps`) : le dossier dit seulement où ils sont réemployés.

- [ ] **Step 1 : tests en échec**

```python
class TestBlocs(unittest.TestCase):
    def test_chaque_bloc_dit_sa_collision(self):
        for b in blocs.CATALOGUE:
            self.assertIn(b["collision"], ("pleine", "partielle", "aucune"), b["id"])
    def test_ids_nouveaux(self):
        existants = {p.stem for p in (RACINE / "atelier/donjon/arene/src/main/resources/assets/donjon/blockstates").glob("*.json")}
        for b in blocs.CATALOGUE:
            self.assertNotIn(b["id"], existants)
    def test_chaque_etat_a_son_modele(self):
        blocs.ecrire()
        for b in blocs.CATALOGUE:
            for e in b["etats"] or [""]:
                self.assertTrue((blocs.MODELES / (b["id"] + (f"_{e}" if e else "") + ".bbmodel")).exists())
    def test_apercu_non_vide(self):
        rendu.apercus()
        for b in blocs.CATALOGUE:
            img = Image.open(blocs.ICI / "apercus" / f"{b['id']}.png")
            self.assertGreater(len(set(img.getdata())), 8, b["id"])  # plus que le fond et quelques teintes
```

- [ ] **Step 2 :** lancer → échec.
- [ ] **Step 3 :** écrire `blocs.py` sur le modèle de `tour_des_souffles/blocs.py` (fonctions `textures()`, une fonction par bloc qui rend le modèle, `ecrire()` qui écrit tout). Graine fixe pour le bruit des textures, pour que deux passages donnent le même fichier. Palette : carrelage blanc et bleu, inox, fonte noire, cuivre et vert-de-gris, béton sale.
- [ ] **Step 4 :** tests verts. Ouvrir `refonte/apercus/` : chaque bloc se reconnaît sans légende. Sinon, retoucher le modèle.
- [ ] **Step 5 :** commit (si demandé) : « Station refonte : les nouveaux blocs proposés (modèles et aperçus) ».

### Task 3 : les nouveaux monstres (modèles et aperçus)

**Files:**
- Create: `atelier/docs/donjon_station/refonte/monstres.py`
- Modify: `refonte/rendu.py` (lecture des `.bbmodel` d'entité : `box_uv: true`, os de `outliner`, format `modded_entity`, comme `atelier/modeles/station/scaphandrier.bbmodel`)
- Test: `atelier/tests/test_station_refonte.py`

**Interfaces:**
- Consumes: `vues.ZONES[...]["milieu"]`.
- Produces: `MONSTRES: list[dict]`. Chaque entrée : `{"id": str, "nom": str, "milieu": "terre" | "eau" | "les_deux", "zones": [clés], "remplace": str, "combat": str (2 ou 3 phrases), "choix": str | None}`. `choix` vaut `"b_halle_haute"` pour le crabe et l'esprit : Luca n'en garde qu'un. `monstres.py` écrit `refonte/modeles/monstres/<id>.bbmodel` (format `modded_entity`, `box_uv`, texture 64 × 64). `rendu.apercu_entite(chemin) -> PIL.Image`.

| id | Milieu | Zones | Remplace |
|---|---|---|---|
| `baigneur_noye` | les_deux | hall | les 3 zombies et le squelette de l'embuscade |
| `anguille` | eau | a | une partie des gardiens de la salle des lits |
| `crabe_rouille` | terre | b (halle haute) | les 3 blazes (choix) |
| `esprit_vapeur` | terre | b (halle haute) | les 3 blazes (choix) |

Pour les autres salles, la table du dossier dit quels monstres Minecraft y vont : noyés à trident et gardiens dans l'eau. Elle dit aussi ce que devient le Gardien du rotor du secteur C. Proposition : un gardien ancien, gardé tel quel, parce qu'il est déjà un monstre d'eau qui a du sens.

- [ ] **Step 1 : tests en échec**

```python
class TestMonstres(unittest.TestCase):
    def test_monstre_va_avec_le_milieu(self):
        for m in monstres.MONSTRES:
            for z in m["zones"]:
                if m["milieu"] == "terre":
                    self.assertIn(vues.ZONES[z]["milieu"], ("sec", "mixte"), m["id"])
                if m["milieu"] == "eau":
                    self.assertIn(vues.ZONES[z]["milieu"], ("noye", "mixte"), m["id"])
    def test_plus_de_zombie_ni_squelette(self):
        texte = " ".join(m["remplace"] for m in monstres.MONSTRES)
        self.assertIn("zombies", texte); self.assertIn("blazes", texte)
    def test_apercu_non_vide(self):
        monstres.ecrire()
        for m in monstres.MONSTRES:
            img = rendu.apercu_entite(monstres.MODELES / f"{m['id']}.bbmodel")
            self.assertGreater(len(set(img.getdata())), 8, m["id"])
```

- [ ] **Step 2 :** lancer → échec.
- [ ] **Step 3 :** écrire `monstres.py` (cubes nommés par os : `tete`, `corps`, `bras_g`… pour que les animations se fassent ensuite dans Blockbench), puis la lecture `box_uv` dans `rendu.py`. Vérifier le rendu sur `atelier/modeles/station/scaphandrier.bbmodel` avant les nouveaux modèles.
- [ ] **Step 4 :** tests verts. Les aperçus se lisent : un baigneur, une anguille, un crabe, un nuage de vapeur à forme vaguement humaine.
- [ ] **Step 5 :** commit (si demandé) : « Station refonte : les nouveaux monstres proposés ».

### Task 4 : scènes et retraits

**Files:**
- Create: `atelier/docs/donjon_station/refonte/scenes.py`
- Test: `atelier/tests/test_station_refonte.py`

**Interfaces:**
- Consumes: les générateurs actuels (`atelier/scripts/donjon_station.py`, `station_logique.py`) en texte, lus sans les exécuter.
- Produces:
  - `ETAPES: list[str]`, dans l'ordre : `depart` (les 3 volants), `volant_1`, `volant_2`, `volant_3`, `cape`, `mise_en_eau`, `bouches`, `pompe_1`, `pompe_2`, `pompe_3` (vanne D), `poste`, `bonde`, `leviathan`, `sortie`. Le dossier n'en ajoute pas d'autre sans le dire.
  - `SCENES: dict[str, dict]` (clé = étape) : `{"declencheur": str, "camera": str (le trajet en mots), "montre": str, "comprendre": str (ce que le joueur doit en tirer, une phrase), "existe": bool (la scène actuelle est gardée et retouchée, ou elle est nouvelle)}`.
  - `inventaire_textes() -> list[dict]` : chaque `title`, `subtitle`, `actionbar`, `bossbar` et panneau trouvé dans le générateur, `{"fichier", "ligne", "texte", "remplace_par": clé de SCENES}`.
  - `RETRAITS: list[str]` : les textes et les monstres qui disparaissent, en mots, pour le dossier.

- [ ] **Step 1 : tests en échec**

```python
class TestScenes(unittest.TestCase):
    def test_chaque_etape_a_sa_scene(self):
        self.assertEqual(set(scenes.SCENES), set(scenes.ETAPES))
    def test_retraits_couvrent_tous_les_textes_du_generateur(self):
        inv = scenes.inventaire_textes()
        self.assertGreater(len(inv), 20)  # 29 lignes title/actionbar/bossbar/tellraw dans station_logique.py, 22 dans donjon_station.py, avec les panneaux
        for t in inv:
            self.assertIn(t["remplace_par"], scenes.SCENES, t)
    def test_aucune_scene_ne_parle_de_points_cardinaux(self):
        for s in scenes.SCENES.values():
            for mot in ("nord", "sud", " est ", "ouest"):
                self.assertNotIn(mot, (s["montre"] + s["comprendre"]).lower())
```

- [ ] **Step 2 :** lancer → échec.
- [ ] **Step 3 :** écrire `scenes.py`. `inventaire_textes` lit les fichiers avec des regex (`title @a`, `actionbar`, `bossbar`, `panneau(`, `panneau_debout(`). Chaque texte trouvé est rattaché à l'étape dont il remplace le guidage, par une table écrite à la main dans le fichier. La scène `depart` est nouvelle : en entrant dans le Hall, la caméra passe par les trois volants. Les trajets de caméra se décrivent par rapport aux lieux (« de la Coursive vers la bouche qui vient de s'ouvrir »), jamais par une direction.
- [ ] **Step 4 :** tests verts.
- [ ] **Step 5 :** commit (si demandé) : « Station refonte : scènes et inventaire des textes retirés ».

### Task 5 : le dossier PDF

**Files:**
- Create: `atelier/docs/donjon_station/refonte/build_dossier.py`, `refonte/LISEZMOI.md`
- Output: `atelier/docs/donjon_station/refonte/Donjon de la Station - refonte - dossier de conception.pdf`

**Interfaces:**
- Consumes: `vues.ZONES`, `vues.main()`, `blocs.CATALOGUE`, `monstres.MONSTRES`, `scenes.ETAPES`, `scenes.SCENES`, `scenes.inventaire_textes()`, `scenes.RETRAITS`, les images de `refonte/vues/` et `refonte/apercus/`.
- Produces: le PDF ; `build_dossier.py [chemin.pdf]`, même interface que celui du donjon 3 (`chrome()`, CSS, `fig()`, `table()`, `ul()`, étiquettes `D`/`P`).

Plan du dossier :
1. **Ce qui change et ce qui reste** (1 page) : chemin gardé, décor, monstres, scènes, textes retirés.
2. **Zone par zone** (Hall et Vestiaire, Cuve et Drain, A, B, C, Cheminée et Poste, Réservoir et Exutoire). Pour chacune : la vue actuelle, le nouveau décor en mots (matériaux, ce qu'on y pose, l'ambiance), les nouveaux blocs qui y vont (vignettes), les monstres, et le milieu (sec, noyé ou les deux).
3. **Catalogue des nouveaux blocs** : aperçu, nom, états, collision, rôle. Puis les blocs existants réemployés.
4. **Les monstres** : aperçu, milieu, zones, combat, ce qu'ils remplacent. Le choix crabe / esprit est marqué `Ouvert`.
5. **Les scènes** : un tableau par étape (déclencheur, trajet de la caméra, ce qu'elle montre, ce qu'on comprend), plus la règle de la rediffusion après 3 minutes.
6. **Ce qui disparaît** : `RETRAITS`, puis l'inventaire des textes en annexe (fichier, texte, scène qui le remplace).
7. **La suite** : les étapes 1 à 6 de la spec, et la règle du jar à accorder avec la conversation du donjon 1.

- [ ] **Step 1 :** écrire `build_dossier.py`. Il appelle `vues.main()`, `blocs.ecrire()`, `rendu.apercus()` et `monstres.ecrire()` seulement si leurs sorties manquent (pour ne pas écraser une retouche faite dans Blockbench), puis il imprime le PDF.
- [ ] **Step 2 :** lancer `"D:/PROJET/Minecraft/Minecraft_build/.venv/Scripts/python.exe" atelier/docs/donjon_station/refonte/build_dossier.py`. Le PDF existe et fait plus de 10 pages.
- [ ] **Step 3 :** lire le PDF page par page (outil Read, `pages`). Les images s'affichent, aucun tableau n'est coupé, et aucun texte anglais ou technique (`title`, `actionbar`, chemins de fichiers) n'apparaît hors de l'annexe.
- [ ] **Step 4 :** toute la suite de tests est verte, `test_station` compris (rien d'autre n'a bougé) : `... -m unittest atelier.tests.test_station_refonte atelier.tests.test_station`.
- [ ] **Step 5 :** `LISEZMOI.md` : les commandes, et quel fichier refait quoi, sur le modèle de celui du donjon 3.
- [ ] **Step 6 :** commit (si demandé) : « Station refonte : dossier de conception (PDF) ».

### Task 6 : remise à Luca

- [ ] Lui donner le chemin du PDF et la liste des choix qu'il doit faire : crabe ou esprit de vapeur, quels blocs garder, et les scènes s'il veut les changer.
- [ ] Mettre à jour la note de mémoire du donjon 2 avec l'état du worktree et du dossier.
- [ ] Ensuite seulement : un plan par zone (étapes 1 à 6), d'après le dossier validé.
