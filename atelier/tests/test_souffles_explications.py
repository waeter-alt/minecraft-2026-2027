# [claude-build]
"""Les explications de la Tour des Souffles : Luca (2/12) veut que le joueur sache toujours pourquoi il fait ce qu'il fait. Chaque etape a un
objectif qui dit le but ET la raison ; chaque lieu a un titre et un sous-titre (jamais de ligne dans le chat, demande de Luca le 2/12) ; les cles
disent ce qu'elles ouvrent.
Aucun texte ne donne la solution d'une enigme ni ne parle de points cardinaux.
    cd atelier/tests && ../../../../minecraft-2026-2027/test-local/venv/Scripts/python.exe -m unittest test_souffles_explications
"""
import re
import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent.parent / "scripts"))
sys.path.insert(0, str(Path(__file__).resolve().parent))
import souffles_explications as ex  # noqa: E402
from test_souffles import F, lignes  # noqa: E402

CARDINAUX = r"\b(nord|sud|ouest|gauche|droite)\b|l'est\b"
SOLUTIONS = r"\b(tourbillon|lest[ée]?|d[ée]flecteur|bouton [abcd]|[abcd], [abcd])\b"


class TestObjectifs(unittest.TestCase):
    def test_chaque_objectif_dit_le_but_et_la_raison(self):
        self.assertGreaterEqual(len(ex.ETAPES), 17)
        for i, texte in enumerate(ex.ETAPES):
            self.assertIn(" : ", texte, (i, texte))                                   # « but : raison »
            self.assertGreaterEqual(len(texte), 30, (i, texte))
            self.assertLessEqual(len(texte), 95, (i, texte))                          # tient dans la barre d'action
            self.assertFalse(re.search(CARDINAUX, texte.lower()), texte)
            self.assertFalse(re.search(SOLUTIONS, texte.lower()), texte)

    def test_ils_sont_ceux_que_le_jeu_affiche_dans_l_ordre(self):
        affiches = re.findall(r'title @a\[tag=!cine\] actionbar \{"text":"([^"]+)"', F["souffles_objectif"])
        self.assertEqual(affiches, list(ex.ETAPES))


class TestLieux(unittest.TestCase):
    def test_chaque_lieu_a_un_titre_et_un_sous_titre(self):
        for cle, (titre, sous_titre) in ex.LIEUX.items():
            self.assertLessEqual(len(titre), 40, cle)
            self.assertLessEqual(len(sous_titre), 70, cle)
            for texte in (titre, sous_titre):
                self.assertNotIn('"', texte, cle)                                     # il va dans du JSON
                self.assertFalse(re.search(CARDINAUX, texte.lower()), (cle, texte))
                self.assertFalse(re.search(SOLUTIONS, texte.lower()), (cle, texte))

    def test_chaque_lieu_a_sa_fonction_qui_titre_et_sous_titre_sans_rien_ecrire_dans_le_chat(self):
        for cle in ex.LIEUX:
            corps = lignes(f"souffles_expl_{cle}")
            self.assertEqual(len(corps), 3, (cle, corps))
            self.assertEqual(corps[0], "title @a times 10 70 20", cle)
            self.assertTrue(corps[1].startswith("title @a subtitle {"), cle)           # le sous-titre d'abord : il s'affiche avec le titre
            self.assertTrue(corps[2].startswith("title @a title {"), cle)
            self.assertIn(ex.LIEUX[cle][0], corps[2])
            self.assertIn(ex.LIEUX[cle][1], corps[1])

    def test_le_chat_reste_vide_pendant_le_parcours(self):
        # Luca (2/12) : les lignes de « journal » s'empilaient dans le chat a chaque lieu. Seuls restent les messages de pose (le monde se
        # construit, la Tour est prete) et le conseil de la cape, une seule fois a l'arrivee.
        AUTORISES = {"souffles_preparer", "souffles_pose_fin", "souffles_kit"}
        self.assertEqual([n for n, t in F.items() if "Journal de la Tour" in t], [])
        dans_le_chat = [n for n, t in F.items() if n not in AUTORISES and re.search(r"(^|run )(tellraw|say|msg|tell) ", t, re.M)]
        self.assertEqual(dans_le_chat, [])

    def test_les_lieux_de_l_etage_courant_sont_annonces_au_bon_moment(self):
        appels = {
            "souffles_puits_atteint": "puits", "souffles_reussite": "soufflets", "souffles_grille": "escalier",
            "souffles_galerie_atteinte": "galerie", "souffles_salle5_atteinte": "salle5", "souffles_chambre_atteinte": "chambre",
            "souffles_rotors_reussi": "cle_etain", "souffles_porte_etain": "porte_etain", "souffles_citerne_atteinte": "citerne",
            "souffles_carillon_atteint": "carillon", "souffles_carillon_reussi": "cle_nid", "souffles_porte_nid": "porte_nid",
            "souffles_aire_atteinte": "aire", "souffles_seraphin_mort": "seraphin_vaincu", "souffles_sanctuaire_atteint": "sanctuaire",
            "souffles_couronne_atteinte": "couronne",
            "souffles_paravoile_prise": "paravoile", "souffles_envol_atteint": "envol",
        }
        for fonction, cle in appels.items():
            self.assertIn(f"function atelier:souffles_expl_{cle}", lignes(fonction), fonction)

    def test_a_la_prise_de_la_paravoile_on_apprend_a_la_porter_au_dos(self):
        # Luca (4/12) la gardait dans la barre d'objets : elle se ferme des qu'on prend le grappin. La case s'affiche « Back » en jeu
        # (Accessories n'a pas de francais) ; le conseil n'est vrai que si la case du dos l'accepte.
        sous_titre = ex.LIEUX["paravoile"][1]
        for mot in ("au dos", "Back", "Espace"):
            self.assertIn(mot, sous_titre)
        self.assertLessEqual(len(sous_titre), 60)                       # plus long, le sous-titre deborde de l'ecran
        case = Path(__file__).resolve().parent.parent / "donjon/arene/src/main/resources/data/accessories/tags/item/back.json"
        self.assertIn("donjon:paravoile", case.read_text(encoding="utf-8"))

    def test_le_parvis_est_explique_pendant_sa_cinematique(self):
        self.assertIn("function atelier:souffles_expl_parvis", F["souffles_cine_parvis"])

    def test_aucun_lieu_oublie_dans_le_texte_en_jeu(self):
        for cle in ex.LIEUX:
            self.assertIn(f"souffles_expl_{cle}", F)


class TestLesCles(unittest.TestCase):
    def test_chaque_cle_dit_dans_son_infobulle_ce_qu_elle_ouvre(self):
        etain = lignes("souffles_coffre")[0]
        self.assertIn('id:"donjon:cle_etain",count:1,components:{"minecraft:lore":', etain)
        self.assertIn("Ouvre la porte d'étain de la salle des soufflets", etain)
        nid = lignes("souffles_coffre_nid")[0]
        self.assertIn('id:"donjon:cle_nid",count:1,components:{"minecraft:lore":', nid)
        self.assertIn("Ouvre la porte du Nid, au Carillon", nid)


if __name__ == "__main__":
    unittest.main()
