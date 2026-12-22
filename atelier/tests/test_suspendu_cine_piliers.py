# [claude-build] Tests de atelier/scripts/suspendu_cine_piliers.py : les cinematiques des piliers (leviers 1 et 3, cle du levier 5) cadrent le pilier en entier ;
# celle de la cle n'affiche plus de texte.
import re
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "scripts"))
import suspendu_cine as cine  # noqa: E402
import suspendu_cine_piliers as cp  # noqa: E402

TP = re.compile(r"^execute if score #t cine matches (\d+) run tp @e\[type=minecraft:armor_stand,tag=cine_cam\] (\S+) (\S+) (\S+) (\S+) (\S+)$")


def scene(nom, duree, evenements):
    lignes = [f"# [claude-build] Cinematique « {nom} »."]
    lignes += [f"execute if score #t cine matches {t} run tp @e[type=minecraft:armor_stand,tag=cine_cam] 1.000 2.000 3.000 10.000 2.000" for t in range(1, duree + 1)]
    return "\n".join(lignes + evenements) + "\n"


def debut(i):
    return ("scoreboard players set #id cine %d\n" % i
            + 'summon minecraft:armor_stand 1.000 2.000 3.000 {Invisible:1b,Marker:1b,NoGravity:1b,Silent:1b,Invulnerable:1b,Tags:["cine_cam"],Rotation:[10.000f,2.000f]}\n'
            + "execute positioned 27 -17 100 as @a[distance=..45,gamemode=!spectator] at @s run function atelier:suspendu_cine_joueur\n")


EV_LEVIER = ['execute if score #t cine matches 12 run fill 89 -61 -30 91 -61 -30 minecraft:stone_bricks',
             'execute if score #t cine matches 56 run function atelier:suspendu_ss2_l1_a1']
EV_CLE = ['execute if score #t cine matches 2 run title @a[tag=cine] actionbar {"text":"…","color":"gray"}',
          'execute if score #t cine matches 30 run function atelier:suspendu_ss2_l5_a1',
          'execute if score #t cine matches 150 run function atelier:suspendu_ss2_cle_coffre']
COFFRE = ('setblock 153 -17 100 minecraft:chest[facing=north]{Items:[{Slot:13b,id:"donjon:cle_rouge",count:1}]}\n'
          'execute positioned 153 -17 100 run title @a[distance=..64] title {"text":"Un coffre est apparu au fond de la salle","color":"gold"}\n')
TEXTES = ("title ", "tellraw", "actionbar", "say ")


class TestPiliers(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.pack = Path(self.tmp.name)
        self.d = self.pack / "data/atelier/function"
        self.d.mkdir(parents=True)
        fichiers = {"suspendu_cine_levier1": scene("levier1", 110, EV_LEVIER), "suspendu_cine_levier3": scene("levier3", 110, EV_LEVIER),
                    "suspendu_cine_cle": scene("cle", 210, EV_CLE), "suspendu_cine_debut_levier1": debut(61),
                    "suspendu_cine_debut_levier3": debut(63), "suspendu_cine_debut_cle": debut(60),
                    "suspendu_ss2_cle_coffre": COFFRE, "suspendu_reset": "say reset\n"}
        for nom, t in fichiers.items():
            (self.d / f"{nom}.mcfunction").write_text(t, encoding="utf-8")
        sys.argv = ["x", str(self.pack)]
        cp.main()

    def tearDown(self):
        self.tmp.cleanup()

    def lire(self, nom):
        return (self.d / f"{nom}.mcfunction").read_text(encoding="utf-8")

    def images(self, nom):
        return [tuple(map(float, m.groups()[1:])) for m in (TP.match(l) for l in self.lire(nom).splitlines()) if m]

    def test_meme_nombre_d_images_et_evenements_gardes(self):
        for nom, duree in (("suspendu_cine_levier1", 110), ("suspendu_cine_levier3", 110), ("suspendu_cine_cle", 210)):
            self.assertEqual(duree, len(self.images(nom)), nom)
        for nom in ("suspendu_cine_levier1", "suspendu_cine_levier3"):
            for ev in EV_LEVIER:
                self.assertIn(ev, self.lire(nom))
        self.assertIn(EV_CLE[1], self.lire("suspendu_cine_cle"))
        self.assertIn(EV_CLE[2], self.lire("suspendu_cine_cle"))

    def test_pilier_des_leviers_vu_en_entier(self):
        for k, nom in ((1, "suspendu_cine_levier1"), (3, "suspendu_cine_levier3")):
            cx, cz, _ = cp.LEVIERS[k]
            for x, y, z, yaw, pitch in self.images(nom):
                for py in (cp.HAUT, cp.BAS):                    # le haut et le pied du pilier restent dans l'image (champ vertical de 70 degres)
                    _, p = cine.angles((x, y, z), (cx, py, cz))
                    self.assertLess(abs(p - pitch), 33, (nom, py))

    def test_la_camera_ne_tourne_pas_pendant_les_leviers(self):
        for nom in ("suspendu_cine_levier1", "suspendu_cine_levier3"):
            ims = self.images(nom)
            self.assertLess(max(i[3] for i in ims) - min(i[3] for i in ims), 0.01)
            self.assertLess(max(i[4] for i in ims) - min(i[4] for i in ims), 0.01)

    def test_debut_pose_la_camera_sur_la_premiere_image(self):
        for nom in ("levier1", "levier3", "cle"):
            x, y, z, yaw, pitch = self.images(f"suspendu_cine_{nom}")[0]
            self.assertIn(f"summon minecraft:armor_stand {x:.3f} {y:.3f} {z:.3f} ", self.lire(f"suspendu_cine_debut_{nom}"))
            self.assertIn(f"Rotation:[{yaw:.3f}f,{pitch:.3f}f]", self.lire(f"suspendu_cine_debut_{nom}"))

    def test_cle_sans_texte(self):
        for nom in ("suspendu_cine_cle", "suspendu_ss2_cle_coffre"):
            for mot in TEXTES:
                self.assertNotIn(mot, self.lire(nom), nom)
        self.assertIn('id:"donjon:cle_rouge"', self.lire("suspendu_ss2_cle_coffre"))

    def test_cle_regard_jamais_au_nord_pile(self):
        self.assertTrue(all(-178 < i[3] < -150 for i in self.images("suspendu_cine_cle")))   # yaw loin de +-180 : pas de saut d'angle

    def test_relancer_ne_change_rien(self):
        avant = {f.name: f.read_bytes() for f in self.d.iterdir()}
        cp.main()
        self.assertEqual(avant, {f.name: f.read_bytes() for f in self.d.iterdir()})


if __name__ == "__main__":
    unittest.main()
