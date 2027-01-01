# -*- coding: utf-8 -*-
"""Le portail de la cite a les donjons des sources : un donjon change ici sans relancer mod/tools/donjons_datapack.py laisserait l'ancien aux joueurs.
Lancer : python -m unittest atelier/tests/test_donjons_portail.py (une minute : il reconstruit les deux donjons)."""
import gzip
import sys
import tempfile
import unittest
from pathlib import Path
from unittest import mock

RACINE = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(RACINE / "mod" / "tools"))
import donjons_datapack


def contenus(data):
    """{chemin: contenu}, sans ce qui change a chaque ecriture (la compression des gabarits) ou d'un PC a l'autre (les fins de ligne)."""
    return {f.relative_to(data).as_posix(): gzip.decompress(f.read_bytes()) if f.suffix == ".nbt" else f.read_bytes().replace(b"\r\n", b"\n")
            for dossier in ("atelier", "donjon", "interregne/tags/function") for f in (data / dossier).rglob("*") if f.is_file()}


class TestPortail(unittest.TestCase):
    def test_le_portail_a_les_donjons_des_sources(self):
        with tempfile.TemporaryDirectory(prefix="portail-") as t, mock.patch.object(donjons_datapack, "SORTIE", Path(t)):
            donjons_datapack.main()
            refaits = contenus(Path(t))
        portail = {nom: c for nom, c in contenus(RACINE / "mod/src/main/resources/data").items() if nom.startswith(("atelier/", "donjon/")) or nom in refaits}
        vieux = sorted(nom for nom in refaits.keys() | portail.keys() if refaits.get(nom) != portail.get(nom))
        self.assertEqual([], vieux, "le portail n'a pas ces fichiers a jour : lancer python mod/tools/donjons_datapack.py et commiter")


if __name__ == "__main__":
    unittest.main()
