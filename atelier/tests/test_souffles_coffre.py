# [claude-build] Le coffre de la Tour des Souffles (Luca, 16/12 : « revoie l'esthetique des coffres, via blockbench modelise des coffres
# dans la DA de chaque donjon puis implemente le ») : modele Blockbench anime, ses textures, et plus aucun coffre de Minecraft dans la Tour.
import json
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from test_souffles import BLOCS, F  # noqa: E402

RACINE = Path(__file__).resolve().parents[2]
MODELE = RACINE / "atelier/modeles/souffles/coffre_souffles.bbmodel"
ASSETS = RACINE / "atelier/donjon/arene/src/main/resources/assets/donjon"
JAVA = RACINE / "atelier/donjon/arene/src/main/java/fr/atelier/grappin"
COFFRE = "donjon:coffre_souffles"


class TestTrouvaille(unittest.TestCase):
    """Donjon 4.38.0 (Luca, 16/12 : « une animation de l'ouverture du coffre et de l'obtention de l'objet comme dans les jeux Zelda ») : le mod la
    joue seul a l'ouverture d'un coffre qui contient un objet du tag donjon:trouvailles, puis marque le coffre (NeoForgeData.trouvee)."""

    def test_les_trois_objets_de_progression_sortent_de_nos_coffres(self):
        for cle in ("donjon:cle_etain", "donjon:cle_nid"):
            self.assertTrue([n for n, t in F.items() if f" {COFFRE}[" in t and f'id:"{cle}"' in t], cle)
        self.assertIn("with donjon:paravoile", F["souffles_paravoile_coffre"])
        self.assertTrue([n for n, t in F.items() if f"{COFFRE} run function atelier:souffles_paravoile_coffre" in t])

    def test_la_paravoile_regarnie_rejoue_la_trouvaille_pour_le_joueur_suivant(self):
        t = F["souffles_paravoile_coffre"]
        efface, garnit = t.find("data remove block"), t.find("item replace block")
        self.assertIn("NeoForgeData.trouvee", t)
        self.assertTrue(0 <= efface < garnit, t)

    def test_rien_n_attend_l_ouverture_du_coffre(self):
        """Le contenu ne passe au joueur qu'a la fin de la scene, sans stat open_chest ni menu : la Tour ne doit reagir qu'a l'objet recu."""
        for n, t in F.items():
            for motif in ("open_chest", "minecraft.custom", "open=true]", "if items block"):
                self.assertNotIn(motif, t, n)


class TestButin(unittest.TestCase):
    """Donjon 4.40.0 (Luca, 18/12 : « il faut que à chaque passage ce soit bien aléatoire ») : un coffre vide marque NeoForgeData{butin:"tour"}
    donne a chaque joueur un objet Wizard RPG tire par le mod (roue facon case opening) ; « scoreboard players add tour butin 1 » regarnit."""
    MARQUE = '{NeoForgeData:{butin:"tour"}}'
    PARAVOILE = (-45, 67, 0)                                            # le coffre du Nid, gabarit : il garde la trouvaille

    @staticmethod
    def monde(p):
        return f"{p[0]} {p[1] + 190} {p[2]}"

    def test_l_objectif_existe_au_chargement_et_chaque_remise_a_zero_regarnit(self):
        self.assertIn("scoreboard objectives add butin dummy", F["souffles_charger"])
        self.assertIn("scoreboard players add tour butin 1", F["souffles_reset"])

    def test_les_six_coffres_des_structures_sont_marques_des_que_leur_chunk_est_charge(self):
        vides = [p for p, b in BLOCS.items() if b[0] == COFFRE and p != self.PARAVOILE]
        self.assertEqual(len(vides), 6, vides)
        for p in vides:
            q = self.monde(p)
            self.assertIn(f"execute if loaded {q} if block {q} {COFFRE} unless data block {q} NeoForgeData.butin "
                          f"run data merge block {q} {self.MARQUE}", F["souffles_tick"], p)

    def test_les_coffres_de_victoire_apparaissent_marques(self):
        for nom, n in (("souffles_coffres_aire", 3), ("souffles_coffres_couronne", 6)):
            poses = [l for l in F[nom].splitlines() if l.startswith("setblock ") and COFFRE in l]
            self.assertEqual(len(poses), n, nom)
            for l in poses:
                self.assertTrue(l.endswith(self.MARQUE), l)

    def test_jamais_sur_un_coffre_d_objet_ni_de_table_de_butin(self):
        q = self.monde(self.PARAVOILE)
        for n, t in F.items():
            for l in t.splitlines():
                if "butin" in l and "NeoForgeData" in l:
                    self.assertNotIn(q, l, n)
                    self.assertNotIn("cle_", l, n)
            self.assertNotIn("LootTable", t, n)


class TestCoffreDeLaTour(unittest.TestCase):
    def test_plus_un_coffre_de_minecraft_dans_la_tour(self):
        self.assertFalse([p for p, b in BLOCS.items() if b[0] == "minecraft:chest"][:8])
        self.assertFalse([n for n, t in F.items() if "minecraft:chest" in t])
        poses = [p for p, b in BLOCS.items() if b[0] == COFFRE]
        self.assertGreaterEqual(len(poses), 7)
        for p in poses:
            etat = dict(BLOCS[p][1])
            self.assertEqual(etat.get("open"), "false", p)
            self.assertIn(etat.get("facing"), ("north", "south", "east", "west"), p)
            self.assertIn(etat.get("waterlogged"), ("true", "false"), p)
        apparus = [n for n, t in F.items() if f"setblock " in t and f" {COFFRE}[" in t]
        self.assertGreaterEqual(len(apparus), 4, apparus)

    def test_le_coffre_est_modele_dans_blockbench_et_s_ouvre(self):
        m = json.loads(MODELE.read_text(encoding="utf-8"))
        self.assertEqual(m["meta"]["model_format"], "modded_entity")
        os_ = {g["name"] for g in m["groups"]} if "groups" in m else set()

        def noms(o):
            for x in o:
                if isinstance(x, dict):
                    yield x["name"]
                    yield from noms(x.get("children", []))
        os_ |= set(noms(m["outliner"]))
        for nom in ("racine", "caisse", "couvercle", "fermoir"):
            self.assertIn(nom, os_)
        self.assertEqual({a["name"] for a in m["animations"]}, {"ouvrir", "fermer"})
        self.assertGreaterEqual(len(m["elements"]), 12)                       # pas une boite : colonnettes, ailes, fermoir, couvercle bombe
        self.assertTrue(m["textures"][0]["source"].startswith("data:image/png;base64,"))

    def test_ses_textures_existent(self):
        for f in ("textures/entity/coffre_souffles.png", "textures/block/souffles/coffre_souffles_objet.png", "textures/block/souffles/coffre_souffles.png"):
            self.assertTrue((ASSETS / f).is_file(), f)

    def test_les_classes_java_sont_celles_du_bbmodel(self):
        """Retouche dans Blockbench sans relancer bbmodel_vers_java.py : le jeu dessinerait l'ancien coffre."""
        with tempfile.TemporaryDirectory() as d:
            subprocess.run([sys.executable, str(RACINE / "atelier/scripts/bbmodel_vers_java.py"), str(MODELE), d, "--nom", "CoffreSouffles"],
                           check=True, capture_output=True)
            for k in ("Geometrie", "Animations", "Squelette"):
                genere = (Path(d) / f"CoffreSouffles{k}.java").read_text(encoding="utf-8")
                self.assertEqual(genere, (JAVA / f"CoffreSouffles{k}.java").read_text(encoding="utf-8"), k)


if __name__ == "__main__":
    unittest.main()
