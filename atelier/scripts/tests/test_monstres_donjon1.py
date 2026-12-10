# [claude-build] Tests des modeles Blockbench des monstres du Donjon Suspendu (sentinelle de racines, archer d'ecorce).
import json
import sys
import unittest
from pathlib import Path

RACINE = Path(__file__).resolve().parents[3]
sys.path.insert(0, str(RACINE / "atelier/scripts"))
from bbmodel_vers_java import normaliser  # noqa: E402

DOSSIER = RACINE / "atelier/modeles/donjon"
OS_HUMAIN = {"racine": None, "corps": "racine", "tete": "corps", "bras_g": "corps", "bras_d": "corps",
             "jambe_g": "racine", "jambe_d": "racine"}


def charger(nom):
    return normaliser(json.loads((DOSSIER / f"{nom}.bbmodel").read_text(encoding="utf-8")))


def arbre(m):
    os, cubes = {}, {e["uuid"]: e for e in m["elements"]}
    contenu = {}

    def visiter(g, parent):
        os[g["name"]] = parent
        contenu[g["name"]] = []
        for c in g["children"]:
            if isinstance(c, dict):
                visiter(c, g["name"])
            else:
                contenu[g["name"]].append(cubes[c]["name"])
    for g in m["outliner"]:
        visiter(g, None)
    return os, contenu


class Base:
    NOM = ""
    ANIMS = ()
    OS_EN_PLUS = {}

    @classmethod
    def setUpClass(cls):
        cls.m = charger(cls.NOM)
        cls.os, cls.contenu = arbre(cls.m)

    def test_os(self):
        self.assertEqual(dict(OS_HUMAIN, **self.OS_EN_PLUS), self.os)

    def test_yeux_ambre(self):
        yeux = [n for n in self.contenu["tete"] if n.startswith("lueur_")]
        self.assertEqual(2, len(yeux))

    def test_animations(self):
        self.assertEqual(set(self.ANIMS), {a["name"] for a in self.m["animations"]})
        marcher = next(a for a in self.m["animations"] if a["name"] == "marcher")
        self.assertEqual("loop", marcher["loop"])

    def test_taille_humaine(self):
        for e in self.m["elements"]:
            if e["name"].startswith("arc") or e["name"].startswith("corde"):
                continue                                                   # l'arc depasse de la main
            for k in (0, 2):
                self.assertGreaterEqual(e["from"][k], -8, e["name"])
                self.assertLessEqual(e["to"][k], 8, e["name"])
            self.assertGreaterEqual(e["from"][1], 0, e["name"])
            self.assertLessEqual(e["to"][1], 32, e["name"])


class TestSentinelle(Base, unittest.TestCase):
    NOM = "sentinelle_racines"
    ANIMS = ("marcher", "frapper")


class TestArcher(Base, unittest.TestCase):
    NOM = "archer_ecorce"
    ANIMS = ("marcher", "tirer")
    OS_EN_PLUS = {"arc": "bras_g"}


if __name__ == "__main__":
    unittest.main()
