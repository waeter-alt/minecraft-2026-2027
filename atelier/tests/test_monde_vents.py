# [claude-build]
"""Le monde d'essai des courants d'air : ses commandes de pose et le monde pret a copier (sans lancer le jeu)."""
import json
import re
import sys
import tempfile
import unittest
import zipfile
from pathlib import Path

import nbtlib

sys.path.insert(0, str(Path(__file__).resolve().parent.parent / "scripts"))
import monde_test_vents as vents  # noqa: E402

FILL = re.compile(r"^fill (-?\d+) (-?\d+) (-?\d+) (-?\d+) (-?\d+) (-?\d+) (\S+)")
ETAT = re.compile(r"^(?:donjon:)?(\w+)\[(.*)\]$")


def zones(bloc):
    """[(bornes (x0, y0, z0, x1, y1, z1), proprietes)] des commandes qui posent ce bloc du mod."""
    trouve = []
    for commande in vents.commandes():
        m = FILL.match(commande)
        if m:
            e = ETAT.match(m.group(7))
            if e and e.group(1) == bloc:
                proprietes = dict(p.split("=") for p in e.group(2).split(","))
                trouve.append((tuple(int(v) for v in m.groups()[:6]), proprietes))
    return trouve


class TestMondeVents(unittest.TestCase):
    def test_droite_et_gauche_se_lisent_face_a_la_bouche(self):
        attendu = {("droite", "north"): "west", ("gauche", "north"): "east", ("droite", "south"): "east", ("gauche", "south"): "west",
                   ("droite", "east"): "north", ("gauche", "east"): "south", ("droite", "west"): "south", ("gauche", "west"): "north"}
        for (bouche, facade), sens in attendu.items():
            self.assertEqual(vents.sens_pousse(bouche, facade), sens, (bouche, facade))

    def test_une_montee_d_au_plus_24_blocs_au_dessus_de_ses_grilles(self):
        (g,), colonnes = zones("bouche_ascendante"), [z for z in zones("courant_air") if z[1]["facing"] == "up"]
        self.assertEqual(len(colonnes), 1)
        c = colonnes[0][0]
        self.assertEqual((c[0], c[2], c[3], c[5]), (g[0][0], g[0][2], g[0][3], g[0][5]))      # meme emprise au sol
        self.assertEqual(c[1], g[0][4] + 1)                                                    # juste au-dessus
        self.assertLessEqual(c[4] - g[0][1] + 1, 24)

    def test_un_rabattant_sous_ses_hottes(self):
        (h,), courants = zones("bouche_descendante"), [z for z in zones("courant_air") if z[1]["facing"] == "down"]
        self.assertEqual(len(courants), 1)
        c = courants[0][0]
        self.assertEqual((c[0], c[2], c[3], c[5]), (h[0][0], h[0][2], h[0][3], h[0][5]))
        self.assertEqual(c[4], h[0][1] - 1)

    def test_deux_courants_de_travers_dans_le_sens_de_leurs_bouches(self):
        cotes = [z for z in zones("courant_air") if z[1]["facing"] not in ("up", "down")]
        self.assertEqual(len(cotes), 2)
        for bouche in ("droite", "gauche"):
            (b,) = zones(f"bouche_{bouche}")
            sens = vents.sens_pousse(bouche, b[1]["facing"])
            milieu = (b[0][0] + b[0][3]) / 2
            (c,) = [z for z in cotes if z[0][0] <= milieu <= z[0][3]]
            self.assertEqual(c[1]["facing"], sens, bouche)
            self.assertEqual(b[1]["facing"], "north")                                          # tournee vers le depart (+z devant le joueur)
            self.assertLess(c[0][5], b[0][2])                                                  # le courant est devant sa facade

    def test_les_etats_demandes_existent_dans_le_mod(self):
        """Une propriete inconnue fait rejeter la fonction entiere au chargement du monde, sans rien dire en jeu."""
        declarees = {"courant_air": {"facing", "force"}, "bouche_ascendante": {"actif", "force"}, "bouche_descendante": {"actif", "force"},
                     "bouche_droite": {"facing", "actif", "force"}, "bouche_gauche": {"facing", "actif", "force"}}
        for bloc, proprietes in declarees.items():
            poses = zones(bloc)
            self.assertTrue(poses, bloc)
            for _, demandees in poses:
                self.assertLessEqual(set(demandees), proprietes, bloc)

    def test_aucun_remplissage_trop_grand(self):
        for commande in vents.commandes():
            m = FILL.match(commande)
            if m:
                x0, y0, z0, x1, y1, z1 = (int(v) for v in m.groups()[:6])
                self.assertLessEqual((abs(x1 - x0) + 1) * (abs(y1 - y0) + 1) * (abs(z1 - z0) + 1), 32768, commande)

    def test_la_paravoile_est_donnee_en_main_gauche(self):
        """Dans la case de depart, un autre mod peut deja avoir pose un outil : la paravoile ne serait pas en main."""
        self.assertIn("item replace entity @s weapon.offhand with donjon:paravoile", vents.KIT)

    def test_aucun_point_cardinal_dans_les_messages(self):
        for commande in vents.commandes() + vents.KIT:
            if commande.startswith(("tellraw", "title")):
                self.assertIsNone(re.search(r"\b(nord|sud|est-ouest|ouest|à l'est|au nord|au sud)\b", commande, re.IGNORECASE), commande)

    def test_le_zip_contient_tout_le_monde_pret_a_copier(self):
        with tempfile.TemporaryDirectory() as d:
            cible = vents.fabriquer_zip(Path(d))
            with zipfile.ZipFile(cible) as z:
                noms = set(z.namelist())
                racine = f"{vents.NOM}/datapacks/atelier/data"
                for f in ("vents_pose", "vents_kit", "charger_vents"):
                    self.assertIn(f"{racine}/atelier/function/{f}.mcfunction", noms)
                self.assertIn(f"{vents.NOM}/datapacks/atelier/pack.mcmeta", noms)
                self.assertEqual(json.loads(z.read(f"{racine}/minecraft/tags/function/tick.json"))["values"], ["atelier:vents_tick"])
                z.extract(f"{vents.NOM}/level.dat", d)
            data = nbtlib.load(Path(d) / vents.NOM / "level.dat")["Data"]
            self.assertEqual(int(data["GameType"]), 2)                                         # aventure : pas de vol creatif au double saut
            self.assertEqual(str(data["GameRules"]["spawnRadius"]), "0")

    def test_un_monde_deja_la_n_est_jamais_touche(self):
        with tempfile.TemporaryDirectory() as d:
            self.assertTrue(vents.installer(Path(d)))
            fonction = Path(d) / vents.NOM / "datapacks/atelier/data/atelier/function/vents_pose.mcfunction"
            fonction.write_text("# retouche a la main\n", encoding="utf-8")
            self.assertFalse(vents.installer(Path(d)))
            self.assertEqual(fonction.read_text(encoding="utf-8"), "# retouche a la main\n")


if __name__ == "__main__":
    unittest.main()
