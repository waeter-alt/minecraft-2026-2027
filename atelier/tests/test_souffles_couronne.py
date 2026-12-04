# [claude-build]
"""La Tour des Souffles, version 6a (la Porte des Trois Pennes, l'escalier du ciel, la Couronne, le combat du Seraphin, le Grand Saut et le
lac) : la forme, la montee a pied, le saut rejoue jusqu'a l'eau, les raccords des garde-corps, puis la logique du datapack, sans lancer le jeu.
    cd atelier/tests && ../../../../minecraft-2026-2027/test-local/venv/Scripts/python.exe -m unittest test_souffles_couronne
"""
import json
import math
import re
import sys
import tempfile
import unittest
from collections import deque
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent.parent / "scripts"))
sys.path.insert(0, str(Path(__file__).resolve().parent))
import donjon_souffles as ds  # noqa: E402
import monde_atelier  # noqa: E402
import souffles_couronne as sc  # noqa: E402
import souffles_explications as ex  # noqa: E402
import souffles_vol as sv  # noqa: E402
import verif_souffles as verif  # noqa: E402
from suspendu_outils import AIR  # noqa: E402
from test_souffles import BLOCS, INFOS, PARTS, images, lignes, nom  # noqa: E402

VIDES = ("minecraft:air", "minecraft:light")
CX, CZ = 0, 58                                              # le centre de la Couronne
PORTE = [(-16, y, z) for y in range(85, 89) for z in range(-12, -9)]
OUVERTE = {p: b for p, b in BLOCS.items() if p not in set(PORTE)}
# les blocs pleins auxquels le jeu raccorde un garde-corps (constate a la pose) ; les dalles, le vide et les colonnes fines n'en sont pas
PLEINS = {"donjon:pierre_blonde", "minecraft:smooth_quartz", "minecraft:quartz_block", "minecraft:quartz_pillar", "minecraft:stone", "minecraft:tuff",
          "minecraft:andesite", "minecraft:mossy_cobblestone", "minecraft:moss_block", "minecraft:grass_block", "donjon:dalle_lumineuse",
          "donjon:carreaux_bassin", "donjon:enduit_ciel", "minecraft:waxed_copper_block", "minecraft:waxed_chiseled_copper",
          "minecraft:black_concrete", "minecraft:oak_log", "minecraft:oak_wood", "minecraft:stripped_oak_log"}


def couronne():
    return PARTS["souffles_couronne"]


def libre(c, blocs=BLOCS):
    return blocs.get(c, AIR)[0] in VIDES


def dur(c, blocs=BLOCS):
    return c in blocs and blocs[c][0].split(":", 1)[1] not in sv.TRAVERSABLES


def disque(x, z):
    return (x - CX) ** 2 + (z - CZ) ** 2 <= 22.4 ** 2


def bassin(x, z):
    return (x - CX) ** 2 + (z - CZ) ** 2 <= 7.4 ** 2


class TestPorte(unittest.TestCase):
    def test_la_porte_reste_scellee_et_le_passage_est_pret_derriere(self):
        self.assertTrue(all(nom(p).startswith("minecraft:waxed") for p in PORTE))
        for x in range(-23, -16):
            for z in range(-12, -9):
                self.assertTrue(dur((x, 84, z)), (x, z))
                for y in range(85, 89):
                    self.assertTrue(libre((x, y, z)), (x, y, z))
                self.assertTrue(dur((x, 89, z)), (x, z))
            for z in (-13, -9):
                for y in range(85, 89):
                    self.assertTrue(dur((x, y, z)), (x, y, z))

    def test_porte_fermee_la_couronne_est_hors_d_atteinte_ouverte_on_y_monte_a_pied(self):
        depart = INFOS["plateformes"]["perron"]["perche"][:3]
        but = (0, 101, 40)
        ferme = verif.atteindre(BLOCS, INFOS, grappin=True, cape=False, depart=depart, evenements=False)
        self.assertNotIn(but, ferme)
        self.assertFalse([c for c in ferme if c[1] >= 95 and c[2] >= 25][:5])
        ouvert = verif.atteindre(OUVERTE, INFOS, grappin=False, cape=False, depart=depart, evenements=False)
        self.assertIn((-25, 101, 28), ouvert)                                       # le haut de l'escalier
        self.assertIn(but, ouvert)


class TestEscalier(unittest.TestCase):
    def test_trente_deux_demi_marches_sans_un_saut(self):
        for k in range(32):
            z, y = -7 + k, 85 + k // 2
            for x in (-26, -25, -24):
                bloc = BLOCS.get((x, y, z))
                self.assertIsNotNone(bloc, (k, x))
                if k % 2 == 0:
                    self.assertEqual((bloc[0], dict(bloc[1])["type"]), ("minecraft:smooth_quartz_slab", "bottom"), (k, x))
                else:
                    self.assertNotIn("slab", bloc[0], (k, x))
                for dy in (1, 2, 3):
                    self.assertTrue(libre((x, y + dy, z)), (k, x, dy))

    def test_de_la_passerelle_on_ne_tombe_pas_sans_sauter(self):
        # a hauteur de pieds, depuis le palier du haut, on ne sort jamais du sol sans franchir un garde-corps
        depart = (-25, 28)
        vus, file_ = {depart}, deque([depart])
        while file_:
            x, z = file_.popleft()
            for n in ((x + 1, z), (x - 1, z), (x, z + 1), (x, z - 1)):
                if n in vus or n[1] < 25 or disque(*n) or nom((n[0], 101, n[1])) == "donjon:garde_corps" or dur((n[0], 101, n[1])):
                    continue
                self.assertTrue(dur((n[0], 100, n[1])), n)
                vus.add(n)
                file_.append(n)
        self.assertIn((0, 35), vus)                                                 # jusqu'au seuil de la Couronne


class TestCouronne(unittest.TestCase):
    def test_le_sol_et_le_bassin(self):
        for x in range(-23, 24):
            for z in range(35, 82):
                if not disque(x, z):
                    continue
                if bassin(x, z):
                    for y in range(95, 101):
                        if (x, y, z) not in ((-4, 95, 58), (4, 95, 58)):
                            self.assertEqual(nom((x, y, z)), "minecraft:water", (x, y, z))
                    self.assertTrue(dur((x, 94, z)), (x, z))
                else:
                    self.assertTrue(dur((x, 100, z)), (x, z))

    def test_aucune_eau_ne_s_echappe(self):
        eaux = {p for p, (n, props) in couronne().items() if n == "minecraft:water" or dict(props).get("waterlogged") == "true"}
        self.assertTrue(eaux)
        fuites = [(p, v) for p in eaux for v in ((p[0] + 1, p[1], p[2]), (p[0] - 1, p[1], p[2]), (p[0], p[1], p[2] + 1), (p[0], p[1], p[2] - 1),
                                                (p[0], p[1] - 1, p[2])) if v not in eaux and not dur(v)]
        self.assertFalse(fuites[:8])

    def test_deux_roues_au_fond_du_bassin_a_l_arret(self):
        for x in (-4, 4):
            bloc = BLOCS[(x, 95, 58)]
            self.assertEqual(bloc[0], "donjon:roue_aubes")
            etat = dict(bloc[1])
            self.assertEqual((etat["lancee"], etat["fixee"], etat["waterlogged"]), ("false", "false", "true"))

    def test_quatre_mats_avec_leur_ancrage(self):
        for dx in (-11, 11):
            for dz in (-11, 11):
                for y in range(101, 113):
                    self.assertEqual(nom((dx, y, CZ + dz)), "minecraft:quartz_pillar", (dx, y, dz))
                self.assertEqual(nom((dx, 113, CZ + dz)), "donjon:ancrage")
                self.assertIn((dx, 113, CZ + dz), [tuple(a) for a in INFOS["ancres"]])

    def test_le_garde_corps_fait_le_tour_sans_jour_sauf_les_deux_ouvertures(self):
        ouvertures = {(x, 36) for x in (-1, 0, 1)} | {(22, z) for z in range(56, 61)}
        depart = (0, 45)
        vus, file_ = {depart}, deque([depart])
        while file_:
            x, z = file_.popleft()
            for n in ((x + 1, z), (x - 1, z), (x, z + 1), (x, z - 1)):
                if n in vus or n in ouvertures or nom((n[0], 101, n[1])) == "donjon:garde_corps" or dur((n[0], 101, n[1])):
                    continue
                self.assertTrue(disque(*n), n)
                vus.add(n)
                file_.append(n)
        for x, z in ouvertures:
            self.assertTrue(disque(x, z), (x, z))
        for x in (-1, 0, 1):
            self.assertTrue(libre((x, 101, 36)))
        for z in range(56, 61):
            self.assertEqual(nom((22, 101, z)), "donjon:garde_corps", z)          # ferme tant que le Seraphin vit
        self.assertEqual(sorted(tuple(p) for p in INFOS["couronne"]["bord_est"]), [(22, 101, z) for z in range(56, 61)])

    def test_les_garde_corps_sont_raccordes_comme_le_jeu_le_fera(self):
        faux = []
        for p, (n, props) in couronne().items():
            if n != "donjon:garde_corps":
                continue
            x, y, z = p
            for cote, dx, dz in (("north", 0, -1), ("south", 0, 1), ("east", 1, 0), ("west", -1, 0)):
                voisin = BLOCS.get((x + dx, y, z + dz), AIR)
                raccorde = voisin[0] in PLEINS or voisin[0] in ("donjon:garde_corps", "minecraft:iron_bars") \
                    or dict(voisin[1]).get("type") == "double"
                if (dict(BLOCS[p][1])[cote] == "true") != raccorde:
                    faux.append((p, cote, voisin[0]))
        self.assertFalse(faux[:8])

    def test_la_couronne_ne_recouvre_rien(self):
        autres = {p for cle, part in PARTS.items() if cle not in ("souffles_couronne", "souffles_retouches") for p, b in part.items() if b != AIR}
        self.assertFalse(sorted(set(couronne()) & autres)[:8])


class TestSaut(unittest.TestCase):
    def _chute(self, z, vitesse, commande):
        """Quitte le bord est : (« eau » ou « sol », pieds)."""
        m = sv.Monde({p: b for p, b in BLOCS.items() if p not in {(22, 101, k) for k in range(56, 61)}}, [])
        p, vx, vy = [23.31, 101.0, z], vitesse, 0.0
        for _ in range(600):
            vx, vy = vx * 0.91 + commande, (vy - 0.08) * 0.98
            p, _, _, sol = sv.bouge(m, p, (vx, vy, 0.0))
            if nom((math.floor(p[0]), math.floor(p[1]), math.floor(p[2]))) == "minecraft:water":
                return "eau", p
            if sol or p[1] < 17:
                return "sol", p
        return "?", p

    def test_qu_on_se_laisse_tomber_ou_qu_on_saute_loin_on_finit_dans_l_eau(self):
        for z in (56.5, 58.5, 60.5):
            for vitesse, commande in ((0.0, 0.0), (0.22, 0.0), (0.22, sv.COMMANDE_EN_L_AIR), (0.5, 0.026)):
                fin, p = self._chute(z, vitesse, commande)
                self.assertEqual(fin, "eau", (z, vitesse, commande, [round(v, 1) for v in p]))

    def test_le_lac_est_au_dessus_du_seuil_de_chute_et_profond(self):
        eaux = [p for p in couronne() if couronne()[p][0] == "minecraft:water" and p[1] < 60]
        self.assertGreater(min(p[1] for p in eaux), INFOS["chute"])
        self.assertEqual(max(p[1] for p in eaux) - min(p[1] for p in eaux), 3)       # quatre blocs d'eau

    def test_deux_cloches_sur_la_rive(self):
        cloches = INFOS["couronne"]["cloches"]
        self.assertEqual(len(cloches), 2)
        for x, y, z in cloches:
            self.assertEqual(nom((x, y, z)), "donjon:bouton_carillon", (x, y, z))
            self.assertTrue(dur((x, y - 1, z)))
            self.assertTrue(libre((x, y + 1, z)))


class TestPlateformes(unittest.TestCase):
    NOUVELLES = ("pied_escalier", "haut_escalier", "couronne", "lac")

    def test_elles_viennent_apres_les_autres(self):
        self.assertEqual(list(INFOS["plateformes"])[-4:], list(self.NOUVELLES))

    def test_chaque_perche_a_un_sol_et_de_la_place(self):
        for cle in self.NOUVELLES:
            x, y, z, _ = INFOS["plateformes"][cle]["perche"]
            c = (math.floor(x), math.floor(y), math.floor(z))
            self.assertTrue(dur((c[0], c[1] - 1, c[2])), cle)
            self.assertTrue(libre(c) and libre((c[0], c[1] + 1, c[2])), cle)


class TestAncien(unittest.TestCase):
    def test_la_nouvelle_piece_est_posee(self):
        self.assertIn("souffles_couronne", ds.STRUCTURES)
        self.assertEqual(sc.CENTRE, (CX, CZ))


# ------------------------------------------------------------------------------------------------ la logique
def monde(p):
    return " ".join(str(v) for v in ds.monde(p))


def rang(cle):
    return list(INFOS["plateformes"]).index(cle) + 1


def indice(nom_, motif):
    """La place de la premiere ligne de la fonction qui contient `motif`."""
    return next(k for k, ligne in enumerate(lignes(nom_)) if motif in ligne)


class TestPorteDesPennes(unittest.TestCase):
    def test_elle_s_ouvre_quand_les_trois_lampes_brillent_et_qu_aucune_scene_ne_joue(self):
        self.assertIn("execute if score #lampes souffles matches 3 if score #porte3 souffles matches 0 if score #t cine matches 0 "
                      "run function atelier:souffles_porte_pennes", lignes("souffles_tick"))
        f = lignes("souffles_porte_pennes")
        self.assertIn("scoreboard players set #porte3 souffles 1", f)
        self.assertIn("execute if score #etape souffles matches ..21 run scoreboard players set #etape souffles 22", f)
        self.assertIn("function atelier:souffles_cine_debut_pennes", f)
        for p in PORTE:
            self.assertIn(f"setblock {monde(p)} minecraft:air", lignes("souffles_porte_pennes_ouvre"))

    def test_on_la_voit_s_ouvrir_d_ou_que_l_on_ait_pris_la_derniere_penne(self):
        ligne = next(l for l in lignes("souffles_cine_debut_pennes") if "distance=.." in l)
        rayon = int(re.search(r"distance=\.\.(\d+)", ligne).group(1))
        centre = tuple(float(v) for v in ligne.split()[2:5])
        for piedestal in (INFOS["aile_a"]["perchoir13"]["piedestal"], INFOS["aile_b"]["corniche"]["piedestal"],
                          INFOS["aile_c"]["tour"]["piedestal"]):
            self.assertLess(math.dist(centre, ds.monde(piedestal)), rayon, piedestal)

    def test_une_scene_interrompue_ne_laisse_pas_la_porte_fermee(self):
        self.assertIn(f"execute if score #porte3 souffles matches 1 if score #t cine matches 0 if block {monde(PORTE[0])} "
                      "minecraft:waxed_copper_block run function atelier:souffles_porte_pennes_ouvre", lignes("souffles_tick"))

    def test_la_remise_a_zero_la_rescelle(self):
        for p in PORTE:
            self.assertIn(f"setblock {monde(p)} {BLOCS[p][0]}", lignes("souffles_reset"))


class TestPlongeon(unittest.TestCase):
    """Le Siege (version 6b) : le Seraphin se tient a sa perche au-dessus du bassin ; un joueur parti d'un mat doit pouvoir le frapper."""

    @staticmethod
    def a_portee(pieds):
        """De ses yeux a la boite du Seraphin (3 x 3 x 3 posee sur la perche) : 3 blocs, l'allonge a l'epee."""
        x, y, z = sc.PERCHE
        oeil = (pieds[0], pieds[1] + 1.62, pieds[2])
        proche = [min(max(oeil[0], x - 1.5), x + 1.5), min(max(oeil[1], y), y + 3), min(max(oeil[2], z - 1.5), z + 1.5)]
        return math.dist(oeil, proche) <= 3.0

    def ticks_a_portee(self, depart):
        monde = sv.Monde(BLOCS, courants=[])
        x, _, z = sc.PERCHE
        lacet = sv.lacet_vers(depart, (x, z))
        _, trace = sv.vol(monde, depart, (0.0, 0.0, 0.0), lambda t, p, monte: (lacet, 0.0, 1))
        return sum(self.a_portee(p) for _, p, _ in trace)

    def test_en_sautant_du_haut_d_un_mat_la_paravoile_l_atteint(self):
        for x, z in sc.MATS:                                # debout sur l'ancrage, au sommet du saut
            self.assertGreaterEqual(self.ticks_a_portee((x + 0.5, sc.Y_ANCRE + 2.2, z + 0.5)), 16, (x, z))

    def test_lache_a_cote_de_l_ancrage_apres_le_grappin_aussi(self):
        for x, z in sc.MATS:                                # pendu a un bloc de l'ancrage, vers le centre
            depart = (x + 0.5 - math.copysign(1, x), sc.Y_ANCRE - 0.5, z + 0.5 - math.copysign(1, z - CZ))
            self.assertGreaterEqual(self.ticks_a_portee(depart), 12, (x, z))

    def test_du_sol_meme_en_sautant_il_est_hors_d_atteinte(self):
        self.assertGreater(sc.PERCHE[1] - (sc.Y1 + 1 + 1.25 + 1.62), 3.0)

    def test_il_est_au_dessus_du_bassin(self):
        self.assertEqual((sc.PERCHE[0], sc.PERCHE[2]), (CX + 0.5, CZ + 0.5))
        self.assertEqual(INFOS["couronne"]["perche"], sc.PERCHE)


class TestCombat(unittest.TestCase):
    def test_la_premiere_entree_fait_venir_le_seraphin_une_seule_fois(self):
        tick = [l for l in lignes("souffles_tick") if l.endswith("run function atelier:souffles_couronne_atteinte")]
        self.assertEqual(len(tick), 1)
        self.assertTrue(tick[0].startswith("execute if score #couronne souffles matches 0 if entity @a["), tick)
        self.assertIn("gamemode=!spectator", tick[0])
        f = lignes("souffles_couronne_atteinte")
        invocations = [l for l in f if l.startswith("summon donjon:seraphin ")]
        self.assertEqual(len(invocations), 1)
        self.assertIn(f"summon donjon:seraphin {monde(sc.APPARITION)} ", invocations[0])
        self.assertIn('Tags:["souffles_seraphin","souffles_mob"]', invocations[0])
        self.assertIn("NoGravity:1b", invocations[0])       # /summon relit ce drapeau : sans lui il tombe au sol (vu au serveur)
        self.assertIn("Perche:[0.5d,301.0d,58.5d]", invocations[0])     # le Siege : ou il monte, en coordonnees du monde
        self.assertIn("execute if score #etape souffles matches ..22 run scoreboard players set #etape souffles 23", f)
        # un reste d'ancien combat part AVANT que le combat soit declare : sa mort ne compte pas comme une victoire
        self.assertLess(indice("souffles_couronne_atteinte", "kill @e[type=donjon:seraphin"),
                        indice("souffles_couronne_atteinte", "scoreboard players set #couronne souffles 1"))
        self.assertLess(indice("souffles_couronne_atteinte", "scoreboard players set #couronne souffles 1"),
                        indice("souffles_couronne_atteinte", "summon donjon:seraphin"))

    def test_sa_mort_ne_compte_que_pendant_le_combat(self):
        f = lignes("souffles_seraphin_mort")
        self.assertEqual(f[0], "execute unless score #couronne souffles matches 1 run return 0")
        self.assertIn("scoreboard players set #couronne souffles 2", f)
        self.assertIn("execute if score #etape souffles matches ..23 run scoreboard players set #etape souffles 24", f)

    def test_le_monde_declare_le_tag_que_le_mod_appelle_a_sa_mort(self):
        with tempfile.TemporaryDirectory() as dossier:
            save = Path(dossier) / "monde"
            exports = Path(dossier) / "exports"
            exports.mkdir()
            chemin = monde_atelier.datapack(save) / "data/donjon/tags/function/seraphin_mort.json"
            chemin.parent.mkdir(parents=True, exist_ok=True)
            chemin.write_text(json.dumps({"values": ["autre:fonction"]}), encoding="utf-8")        # un autre donjon du meme monde
            for _ in range(2):                                                                      # deux poses : pas de doublon
                ds.ecrire(save, PARTS, INFOS, exports)
            self.assertEqual(json.loads(chemin.read_text(encoding="utf-8"))["values"], ["autre:fonction", "atelier:souffles_seraphin_mort"])

    def test_personne_pendant_dix_secondes_et_le_combat_recommence(self):
        self.assertIn("execute if score #couronne souffles matches 1 if score #t cine matches 0 run function atelier:souffles_couronne_tick",
                      lignes("souffles_tick"))
        t = lignes("souffles_couronne_tick")
        self.assertTrue(any(l.startswith("execute if entity @a[") and l.endswith("run scoreboard players set #absent souffles 0") for l in t), t)
        self.assertTrue(any(l.startswith("execute unless entity @a[") and l.endswith("run scoreboard players add #absent souffles 1") for l in t), t)
        self.assertIn("execute if score #absent souffles matches 200.. run function atelier:souffles_couronne_recommence", t)
        self.assertLess(indice("souffles_couronne_recommence", "scoreboard players set #couronne souffles 0"),
                        indice("souffles_couronne_recommence", "kill @e[type=donjon:seraphin"))
        self.assertIn("kill @e[type=donjon:plume]", lignes("souffles_couronne_recommence"))

    def test_il_ne_s_eloigne_pas_de_la_couronne(self):
        centre = monde(INFOS["couronne"]["centre"])
        self.assertTrue(any(l.startswith(f"execute positioned {centre} as @e[type=donjon:seraphin,tag=souffles_seraphin,distance=40..] run tp @s ")
                            for l in lignes("souffles_couronne_tick")))

    def test_le_seraphin_est_un_mini_boss_trois_plongeons_par_moitie_de_sa_vie(self):
        reglages = (Path(__file__).resolve().parents[2] / "mod/env/config/donjon-common.toml").read_text(encoding="utf-8")
        self.assertRegex(reglages, r"(?m)^seraphinPlongeonsParPhase = 3$")     # 6 plongeons en tout ; le boss final viendra plus tard

    def test_la_victoire_ouvre_le_saut_et_pose_six_coffres(self):
        for p in sc.BORD_EST:
            self.assertIn(f"setblock {monde(p)} minecraft:air", lignes("souffles_saut_ouvre"))
        coffres = [l for l in lignes("souffles_coffres_couronne") if l.startswith("setblock ")]
        self.assertEqual(len(coffres), 6)
        for p in sc.COFFRES:
            self.assertIn(f"setblock {monde(p)} minecraft:chest[facing=east]", coffres)
            self.assertTrue(libre(p) and dur((p[0], p[1] - 1, p[2])), p)
        mort = lignes("souffles_seraphin_mort")
        self.assertIn("execute if score #libre cine matches 0 run function atelier:souffles_cine_debut_seraphin", mort)
        for suite in ("saut_ouvre", "coffres_couronne"):
            self.assertIn(f"execute unless score #libre cine matches 0 run function atelier:souffles_{suite}", mort)
        self.assertTrue(any(l.startswith("execute if score #couronne souffles matches 2 if score #t cine matches 0 if block ")
                            and l.endswith("run function atelier:souffles_saut_ouvre") for l in lignes("souffles_tick")))

    def test_la_remise_a_zero_couche_tout(self):
        r = lignes("souffles_reset")
        self.assertIn("kill @e[type=donjon:plume]", r)
        self.assertLess(indice("souffles_reset", "scoreboard players set #couronne souffles 0"),
                        indice("souffles_reset", "kill @e[type=donjon:seraphin,tag=souffles_seraphin]"))
        for c in ("porte3", "couronne", "absent", "lac"):
            self.assertIn(f"scoreboard players set #{c} souffles 0", r)
        for p in sc.COFFRES:
            self.assertIn(f"setblock {monde(p)} minecraft:air", r)
        for p in sc.BORD_EST:
            self.assertIn(f"setblock {monde(p)} donjon:garde_corps[north=true,south=true,east=false,west=false]", r)
            self.assertEqual({k: v for k, v in BLOCS[p][1] if v == "true"}, {"north": "true", "south": "true"}, p)


class TestSautEtLac(unittest.TestCase):
    def test_au_lac_on_apprend_qu_une_cloche_attend(self):
        t = [l for l in lignes("souffles_tick") if l.endswith("run function atelier:souffles_lac_atteint")]
        self.assertEqual(len(t), 1)
        self.assertTrue(t[0].startswith("execute if score #couronne souffles matches 2 if score #lac souffles matches 0 if entity @a["), t)

    def test_la_cloche_ramene_au_parvis_et_delivre_la_tour(self):
        for p in sc.CLOCHES:
            self.assertIn(f"execute if block {monde(p)} donjon:bouton_carillon[powered=true] positioned {monde(p)} "
                          "as @a[distance=..4,gamemode=!spectator] run function atelier:souffles_rappel_lac", lignes("souffles_tick"))
        f = lignes("souffles_rappel_lac")
        x, y, z, lacet = INFOS["arrivee"]
        parvis = " ".join(str(v) for v in ds.monde((x, y, z)))
        self.assertIn(f"execute if score #couronne souffles matches 2 run tp @s {parvis} {lacet} 0", f)
        self.assertTrue(any(l.startswith("execute unless score #couronne souffles matches 2 run tp @s ") for l in f), f)
        self.assertIn("execute if score #couronne souffles matches 2 run function atelier:souffles_delivrance", f)
        self.assertIn("scoreboard players set #etape souffles 25", lignes("souffles_delivrance"))
        # revenu au Parvis (qui n'est pas une plateforme), une chute ne doit pas renvoyer au lac
        self.assertIn("scoreboard players set @s souffles_perche 0", f)
        # le choix est fait avant le premier deplacement : rien ne relit la position de la cloche apres
        self.assertTrue(all("distance=" not in l for l in f), f)


class TestRattrapage(unittest.TestCase):
    def test_sous_l_escalier_et_sous_la_couronne_on_revient(self):
        t = lignes("souffles_tick")
        y = lambda h: ds.monde((0, h - 1, 0))[1] + 64                                                     # noqa: E731
        escalier = (f"execute as @a[scores={{souffles_perche={rang('pied_escalier')}..{rang('haut_escalier')}}},gamemode=!spectator,"
                    f"gamemode=!creative] at @s if entity @s[y=-64,dy={y(82)}] run function atelier:souffles_rattrape")
        couronne_ = (f"execute unless score #couronne souffles matches 2 as @a[scores={{souffles_perche={rang('couronne')}}},"
                     f"gamemode=!spectator,gamemode=!creative] at @s if entity @s[y=-64,dy={y(90)}] run function atelier:souffles_rattrape")
        self.assertIn(escalier, t)
        self.assertIn(couronne_, t)
        retient = next(k for k, l in enumerate(t) if l.endswith(f"scoreboard players set @s souffles_perche {rang('lac')}"))
        self.assertGreater(t.index(escalier), retient)                           # il lit la plateforme qu'on vient de retenir

    def test_pas_de_vol_jusqu_au_faite_du_puits(self):
        toit = [l for l in lignes("souffles_tick") if l.startswith(f"execute as @a[scores={{souffles_perche={rang('pied_escalier')}.."
                                                                   f"{rang('couronne')}}},") and " at @s " not in l]
        self.assertEqual(len(toit), 1, toit)
        coin = ds.monde((-22, 90, -22))
        self.assertIn(f"x={coin[0]},y={coin[1]},z={coin[2]},dx=44,", toit[0])


class TestObjectifsEtReprise(unittest.TestCase):
    def test_les_nouveaux_objectifs(self):
        self.assertEqual(len(ex.ETAPES), 26)
        self.assertIn("s'ouvre", ex.ETAPES[21])
        self.assertIn("Séraphin", ex.ETAPES[23])

    def test_on_reprend_au_bon_endroit(self):
        a = lignes("souffles_arrivee")
        point = lambda cle: " ".join(str(int(v // 1)) for v in ds.monde(INFOS["plateformes"][cle]["perche"][:3]))        # noqa: E731
        self.assertIn(f"execute if score #etape souffles matches 22 run spawnpoint @s {point('perron')} "
                      f"{INFOS['plateformes']['perron']['perche'][3]}", a)
        self.assertIn(f"execute if score #etape souffles matches 23..24 run spawnpoint @s {point('couronne')} "
                      f"{INFOS['plateformes']['couronne']['perche'][3]}", a)


class TestScenes(unittest.TestCase):
    SCENES = ("pennes", "couronne", "seraphin")

    def test_la_camera_ne_tourne_pas_et_ne_traverse_rien(self):
        for s in self.SCENES:
            vues = images(s)
            self.assertGreater(len(vues), 60, s)
            self.assertEqual((len({round(v[3]) for v in vues}), len({round(v[4]) for v in vues})), (1, 1), s)
            self.assertLess(abs(vues[0][3]), 170, s)
            self.assertGreater(vues[0][4], -80, s)
            for x, y, z, _, _ in vues:
                c = (math.floor(x), math.floor(y), math.floor(z))
                self.assertIn(nom(c), ("minecraft:air", "minecraft:light"), (s, c))


if __name__ == "__main__":
    unittest.main()
