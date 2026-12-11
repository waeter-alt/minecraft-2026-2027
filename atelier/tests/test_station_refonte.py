# [claude-build]
"""Le dossier de la refonte du Donjon de la Station (atelier/docs/donjon_station/refonte/) : vues de l'état actuel, nouveaux blocs, monstres, scènes et retraits.
Lancer avec le Python du venv qui a nbtlib et Pillow : python -m unittest atelier.tests.test_station_refonte -v"""
import sys
import unittest
from pathlib import Path

RACINE = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(RACINE / "atelier" / "scripts"))
sys.path.insert(0, str(RACINE / "atelier" / "docs" / "donjon_station" / "refonte"))
import vues  # noqa: E402


class TestVues(unittest.TestCase):
    def test_couleur_stable_et_connue(self):
        self.assertEqual(vues.couleur("minecraft:white_concrete"), vues.couleur("minecraft:white_concrete"))
        self.assertNotEqual(vues.couleur("minecraft:water"), vues.couleur("minecraft:white_concrete"))

    def test_plan_coupe_prend_le_bloc_le_plus_haut_sous_la_coupe(self):
        blocs = {(0, 0, 0): ("minecraft:stone", ()), (0, 5, 0): ("minecraft:glass", ()), (0, 9, 0): ("minecraft:white_concrete", ())}
        img = vues.plan_coupe(blocs, y=6, echelle=1)
        self.assertEqual(img.size, (1, 1))
        self.assertEqual(img.getpixel((0, 0))[:3], vues.couleur("minecraft:glass"))

    def test_l_eau_laisse_voir_le_fond(self):
        seule = {(0, 5, 0): ("minecraft:water", ())}
        self.assertEqual(vues.plan_coupe(seule, y=6, echelle=1).getpixel((0, 0))[:3], vues.couleur("minecraft:water"))
        fond = {(0, 3, 0): ("minecraft:white_concrete", ()), (0, 4, 0): ("minecraft:water", ()), (0, 5, 0): ("minecraft:water", ())}
        px = vues.plan_coupe(fond, y=6, echelle=1).getpixel((0, 0))[:3]
        self.assertNotEqual(px, vues.couleur("minecraft:water"))
        self.assertGreater(px[0], vues.couleur("minecraft:water")[0])   # le blanc du fond se voit à travers

    def test_zones_couvrent_tout_le_donjon(self):
        self.assertEqual(set(vues.ZONES), {"hall", "cuve", "a", "b", "c", "cheminee", "reservoir"})
        for z in vues.ZONES.values():
            self.assertTrue((RACINE / "atelier/exports" / z["nbt"]).exists(), z["nbt"])
            self.assertIn(z["milieu"], ("sec", "noye", "mixte"))

    def test_coupes_tombent_sur_des_sols(self):
        blocs = vues.blocs_zone("hall")
        self.assertIn(86, vues.coupes(blocs))  # le sol du Hall est en 84 : coupe à 2 au-dessus


class TestBlocs(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        import blocs
        import rendu
        cls.blocs, cls.rendu = blocs, rendu
        blocs.ecrire()

    def test_chaque_bloc_dit_sa_collision(self):
        for b in self.blocs.CATALOGUE:
            self.assertIn(b["collision"], ("pleine", "partielle", "aucune"), b["id"])

    def test_ids_nouveaux(self):
        existants = {p.stem for p in (RACINE / "atelier/donjon/arene/src/main/resources/assets/donjon/blockstates").glob("*.json")}
        import importlib.util
        spec = importlib.util.spec_from_file_location("piscine_blocs", RACINE / "atelier/scripts/piscine_blocs.py")
        piscine = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(piscine)
        existants -= set(piscine.BLOCS)                 # deja passes dans le mod par la zone 1 : ce sont bien les notres
        for b in self.blocs.CATALOGUE:
            self.assertNotIn(b["id"], existants)

    def test_zones_connues(self):
        for b in self.blocs.CATALOGUE:
            self.assertTrue(b["zones"] and set(b["zones"]) <= set(vues.ZONES), b["id"])

    def test_chaque_etat_a_son_modele(self):
        for b in self.blocs.CATALOGUE:
            for e in b["etats"] or [""]:
                self.assertTrue((self.blocs.MODELES / (b["id"] + (f"_{e}" if e else "") + ".bbmodel")).exists(), (b["id"], e))

    def test_apercu_non_vide(self):
        from PIL import Image
        self.rendu.apercus()
        for b in self.blocs.CATALOGUE:
            img = Image.open(self.blocs.ICI / "apercus" / f"{b['id']}.png")
            self.assertGreater(len(set(img.getdata())), 8, b["id"])


class TestMonstres(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        import monstres
        import rendu
        cls.monstres, cls.rendu = monstres, rendu
        monstres.ecrire()

    def test_monstre_va_avec_le_milieu(self):
        for m in self.monstres.MONSTRES:
            for z in m["zones"]:
                if m["milieu"] == "terre":
                    self.assertIn(vues.ZONES[z]["milieu"], ("sec", "mixte"), m["id"])
                if m["milieu"] == "eau":
                    self.assertIn(vues.ZONES[z]["milieu"], ("noye", "mixte"), m["id"])

    def test_plus_de_zombie_ni_squelette(self):
        texte = " ".join(m["remplace"] for m in self.monstres.MONSTRES)
        self.assertIn("zombies", texte)
        self.assertIn("blazes", texte)

    def test_le_crabe_choisi_pour_la_halle_haute(self):
        ids = [m["id"] for m in self.monstres.MONSTRES]
        self.assertIn("crabe_rouille", ids)
        self.assertNotIn("esprit_vapeur", ids)                       # Luca a choisi le crabe le 10/12
        self.assertFalse(any(m["choix"] for m in self.monstres.MONSTRES))

    def test_apercu_scaphandrier_existant(self):
        img = self.rendu.apercu_entite(RACINE / "atelier/modeles/station/scaphandrier.bbmodel")
        self.assertGreater(len(set(img.getdata())), 8)

    def test_apercu_non_vide(self):
        for m in self.monstres.MONSTRES:
            img = self.rendu.apercu_entite(self.monstres.MODELES / f"{m['id']}.bbmodel")
            self.assertGreater(len(set(img.getdata())), 8, m["id"])


class TestScenes(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        import scenes
        cls.scenes = scenes

    def test_chaque_etape_a_sa_scene(self):
        self.assertEqual(set(self.scenes.SCENES), set(self.scenes.ETAPES))
        for s in self.scenes.SCENES.values():
            for champ in ("declencheur", "camera", "montre", "comprendre"):
                self.assertTrue(s[champ].strip(), champ)

    def test_retraits_couvrent_tous_les_textes_du_generateur(self):
        inv = self.scenes.inventaire_textes()
        self.assertGreaterEqual(len(inv), 3)                 # la refonte faite (taches 5 a 9), il ne reste que les textes gardes : chrono, remise a zero, pose
        self.assertFalse([t for t in inv if t["remplace_par"] is not None], inv)
        for t in inv:
            if t["remplace_par"] is None:
                self.assertTrue(t["garde"], t)          # un texte gardé dit pourquoi
            else:
                self.assertIn(t["remplace_par"], self.scenes.SCENES, t)

    def test_panneaux_comptes(self):
        self.assertEqual(sum(1 for t in self.scenes.inventaire_textes() if t["fichier"] == "panneau"), 0)      # les 3 reperes HAUT, MEDIAN, BAS : retires (tache 5 des zones 2 a 6)

    def test_aucune_scene_ne_parle_de_points_cardinaux(self):
        for s in self.scenes.SCENES.values():
            texte = " " + (s["camera"] + " " + s["montre"] + " " + s["comprendre"]).lower() + " "
            for mot in (" nord", " sud", " est ", " ouest", "-est", "-ouest"):
                self.assertNotIn(mot, texte)


if __name__ == "__main__":
    unittest.main()
