"""Les rotors de la chambre des rotors deviennent des moulinets a vent (Luca, 12/12 : « on comprend pas que c'est des moulins a vent,
remplace les par ce que je t'envoie », une photo de moulinet d'enfant : huit petales aux couleurs de l'arc-en-ciel sur un baton de bois).
Le bloc ne dessine que le baton et la tete d'epingle ; l'helice est un modele a part que le rendu du mod fait tourner (RotorVentRendu).
Le moulinet entier (`rotor_vent`) ne sert qu'a l'objet en main."""
import colorsys
import json
import math
import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent.parent / "scripts"))
import souffles_blocs as sb  # noqa: E402

RESSOURCES = Path(__file__).resolve().parent.parent / "donjon/arene/src/main/resources/assets/donjon"
MODELES = sb.modeles()
HELICE = MODELES["rotor_vent_helice"]


def teinte(nom_texture):
    img = sb.textures()[nom_texture]
    r, g, b, _ = [sum(c[i] for c in img.getdata()) / 256 for i in range(4)]
    return colorsys.rgb_to_hsv(r / 255, g / 255, b / 255)


def direction(cube):
    """L'angle (degres, de +x vers +y) du centre d'un cube vu depuis le moyeu, apres sa rotation autour de z."""
    cx, cy = [(cube["de"][i] + cube["a"][i]) / 2 - sb.MOYEU[i] for i in (0, 1)]
    t = math.radians(cube["rot"][2])
    x, y = cx * math.cos(t) - cy * math.sin(t), cx * math.sin(t) + cy * math.cos(t)
    return math.degrees(math.atan2(y, x)) % 360


class TestModeles(unittest.TestCase):
    def test_un_moulinet_a_l_arret_un_en_marche_une_helice_et_l_objet_plus_d_images_a_et_b(self):
        for nom in ("rotor_vent_arret", "rotor_vent_marche", "rotor_vent_helice", "rotor_vent"):
            self.assertIn(nom, MODELES)
        self.assertNotIn("rotor_vent_a", MODELES)
        self.assertNotIn("rotor_vent_b", MODELES)

    def test_huit_petales_tous_les_45_degres_dans_l_ordre_de_l_arc_en_ciel(self):
        petales = {}
        for c in HELICE.cubes:
            self.assertTrue(c["nom"].startswith("petale"), c["nom"])
            self.assertEqual(c["orig"], list(sb.MOYEU), c["nom"])                       # tout tourne autour du moyeu
            self.assertIn(c["rot"], ([0, 0, 0], [0, 0, 45]), c["nom"])
            petales.setdefault(c["nom"].split("_")[0], []).append(c)
        self.assertEqual(len(petales), 8)
        angles, couleurs = [], []
        for nom_, cubes in sorted(petales.items()):
            textures = {t for c in cubes for t, _ in c["faces"].values()}
            self.assertEqual(len(textures), 1, nom_)                                     # un petale = une couleur
            couleurs.append(textures.pop())
            angles.append(direction(max(cubes, key=lambda c: (c["a"][0] - c["de"][0]) * (c["a"][1] - c["de"][1]))))
        self.assertEqual(len(set(couleurs)), 8)
        ordre = sorted(range(8), key=lambda i: angles[i])
        for k, i in enumerate(ordre):
            self.assertAlmostEqual(angles[i], angles[ordre[0]] + 45 * k, delta=12)
        teintes = [teinte(couleurs[i])[0] for i in ordre]
        sauts = sum(1 for k in range(8) if teintes[(k + 1) % 8] < teintes[k])
        self.assertEqual(sauts, 1, teintes)                                             # la teinte fait un seul tour : l'arc-en-ciel
        for t in couleurs:
            self.assertGreater(teinte(t)[1], 0.45, t)                                    # des couleurs franches, comme la photo

    def test_les_petales_s_enroulent_tous_dans_le_meme_sens(self):
        # chaque petale a son bout rabattu d'un meme cote : c'est ce qui fait lire un moulinet, et le sens ou il tourne
        bouts = {}
        for c in HELICE.cubes:
            if c["nom"].endswith("_bout"):
                bouts[c["nom"]] = c
        self.assertEqual(len(bouts), 8)
        for nom_, bout in bouts.items():
            corps = next(c for c in HELICE.cubes if c["nom"] == nom_.replace("_bout", "_corps"))
            ecart = (direction(bout) - direction(corps) + 180) % 360 - 180
            self.assertGreater(ecart, 4, nom_)

    def test_l_helice_est_fine_devant_le_baton_et_deborde_du_bloc_comme_un_vrai_moulinet(self):
        baton = next(c for c in MODELES["rotor_vent_arret"].cubes if c["nom"] == "baton")
        for c in HELICE.cubes:
            self.assertLessEqual(c["a"][2] - c["de"][2], 1.0, c["nom"])
            self.assertLessEqual(c["a"][2], baton["de"][2], c["nom"])
        rayon = max(math.dist(sb.MOYEU[:2], p) for c in HELICE.cubes for p in ((c["de"][0], c["de"][1]), (c["a"][0], c["a"][1])))
        self.assertGreater(rayon, 8)
        self.assertLess(rayon, 13)

    def test_le_bloc_n_a_que_le_baton_et_la_tete_d_epingle_qui_s_allume_en_marche(self):
        for etat in ("arret", "marche"):
            m = MODELES[f"rotor_vent_{etat}"]
            self.assertFalse([c["nom"] for c in m.cubes if c["nom"].startswith("petale")], etat)
            tete = next(c for c in m.cubes if c["nom"] == "tete")
            textures = {t for t, _ in tete["faces"].values()}
            self.assertEqual(textures, {"lum_vent"} if etat == "marche" else {"bois"}, etat)
            self.assertLessEqual(tete["de"][2], sb.MOYEU[2] - 1.0)                       # la tete passe devant l'helice
        objet = MODELES["rotor_vent"]
        self.assertEqual(len([c for c in objet.cubes if c["nom"].startswith("petale")]), len(HELICE.cubes))


class TestRessourcesDuMod(unittest.TestCase):
    def test_l_etat_du_bloc_ne_regarde_plus_la_phase(self):
        etats = json.loads((RESSOURCES / "blockstates/rotor_vent.json").read_text(encoding="utf-8"))["variants"]
        self.assertEqual(len(etats), 8)
        for cle, v in etats.items():
            self.assertNotIn("phase", cle)
            tourne = "tourne=true" in cle
            self.assertEqual(v["model"], f"donjon:block/souffles/rotor_vent_{'marche' if tourne else 'arret'}", cle)

    def test_les_modeles_du_mod_sont_exportes(self):
        for nom in ("rotor_vent_arret", "rotor_vent_marche", "rotor_vent_helice", "rotor_vent_objet"):
            self.assertTrue((RESSOURCES / f"models/block/souffles/{nom}.json").exists(), nom)
        for nom in ("rotor_vent_a", "rotor_vent_b", "rotor_vent_arret_objet"):
            self.assertFalse((RESSOURCES / f"models/block/souffles/{nom}.json").exists(), nom)
        objet = json.loads((RESSOURCES / "models/item/rotor_vent.json").read_text(encoding="utf-8"))
        self.assertEqual(objet["parent"], "donjon:block/souffles/rotor_vent_objet")       # l'objet en main a son helice


if __name__ == "__main__":
    unittest.main()
