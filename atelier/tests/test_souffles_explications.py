# [claude-build]
"""Ce que la Tour des Souffles dit et montre au joueur. Luca (10/12) : « les joueurs comprennent quoi faire uniquement grace aux
cinematiques ». Plus aucune phrase d'objectif ni de sous-titre : a chaque etape, une cinematique va de la cause a la consequence, et
elle se rejoue toute seule a qui bloque depuis 3 minutes. Restent le nom des lieux (un titre seul), les messages de pose et les infobulles.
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
PUR = re.compile(r"^(execute .* run )?(playsound|particle|stopsound|title) ")   # ce qui ne change rien au monde
EVENEMENT = re.compile(r"^execute if score #t cine matches (\d+) run (.*)$")


def scenes():
    """Les noms des scenes de la Tour (souffles_cine_<nom> avec son souffles_cine_debut_<nom>)."""
    return sorted(n[len("souffles_cine_debut_"):] for n in F if n.startswith("souffles_cine_debut_"))


class TestPlusDeTexteQuiDitQuoiFaire(unittest.TestCase):
    def test_aucune_phrase_d_objectif(self):
        self.assertFalse(hasattr(ex, "ETAPES"))
        self.assertFalse(hasattr(ex, "ETAPES_B"))
        self.assertNotIn("souffles_objectif", F)
        for n, t in F.items():
            self.assertNotIn("souffles_objectif", t, n)
            self.assertNotIn("#parmsg", t, n)
            # la carte du mini-boss (un surnom), et « Saute tout en bas du Puits » a la paravoile : Luca l'a demande le 12/12
            if n not in ("souffles_cine_seraphin_presente", "souffles_paravoile_prise"):
                self.assertNotIn("subtitle", t, n)
        # la barre d'action ne garde que « Tu reviens au... » des cloches de rappel : ou l'on arrive, pas quoi faire
        barre = [(n, l) for n, t in F.items() for l in t.splitlines() if "actionbar" in l]
        self.assertTrue(barre)
        for n, l in barre:
            self.assertRegex(l, r'actionbar \{"text":"Tu reviens ', n)

    def test_chaque_lieu_n_a_plus_qu_un_titre(self):
        for cle, titre in ex.LIEUX.items():
            self.assertIsInstance(titre, str, cle)
            self.assertLessEqual(len(titre), 40, cle)
            self.assertNotIn('"', titre, cle)
            self.assertFalse(re.search(CARDINAUX, titre.lower()), (cle, titre))
            self.assertFalse(re.search(SOLUTIONS, titre.lower()), (cle, titre))
            self.assertEqual(lignes(f"souffles_expl_{cle}"),
                             ["title @a[tag=!cine] times 10 70 20", f'title @a[tag=!cine] title {{"text":"{titre}","color":"gold"}}'], cle)

    def test_aucun_nom_de_salle_pendant_une_cinematique(self):
        # Luca (12/12) : « durant les cinématiques, enlève tous les noms des salles » ; celui qui s'affichait quand la scène commence
        # s'efface aussi (une arrivée annonce son lieu au même tick que sa scène part). La carte du Séraphin n'est pas un nom de salle.
        self.assertIn("title @s clear", lignes("souffles_cine_joueur"))
        noms = [(n, l) for n, t in F.items() for l in t.splitlines() if re.search(r"title @a(\[[^]]*\])? (title|times)", l)]
        self.assertTrue(noms)
        for n, l in noms:
            if n != "souffles_cine_seraphin_presente":
                self.assertIn("title @a[tag=!cine] ", l, n)

    def test_le_chat_reste_vide_pendant_le_parcours(self):
        AUTORISES = {"souffles_preparer", "souffles_pose_fin"}
        dans_le_chat = [n for n, t in F.items() if n not in AUTORISES and re.search(r"(^|run )(tellraw|say|msg|tell) ", t, re.M)]
        self.assertEqual(dans_le_chat, [])

    def test_les_lieux_de_l_etage_courant_sont_annonces_au_bon_moment(self):
        appels = {
            "souffles_puits_atteint": "puits", "souffles_reussite": "soufflets", "souffles_grille": "escalier",
            "souffles_galerie_atteinte": "galerie", "souffles_salle5_atteinte": "salle5", "souffles_chambre_atteinte": "chambre",
            "souffles_rotors_reussi": "cle_etain", "souffles_porte_etain": "porte_etain", "souffles_citerne_atteinte": "citerne",
            "souffles_carillon_atteint": "carillon", "souffles_carillon_reussi": "cle_nid", "souffles_porte_nid": "porte_nid",
            "souffles_aire_atteinte": "aire", "souffles_seraphin_mort": "seraphin_vaincu", "souffles_sanctuaire_atteint": "sanctuaire",
            "souffles_couronne_atteinte": "couronne", "souffles_paravoile_prise": "paravoile", "souffles_envol_atteint": "envol",
        }
        for fonction, cle in appels.items():
            self.assertIn(f"function atelier:souffles_expl_{cle}", lignes(fonction), fonction)

    def test_la_paravoile_s_explique_dans_son_infobulle(self):
        # le sous-titre « Porte-la au dos (case Back), saute, puis Espace » est parti : son infobulle le dit encore
        coffre = "".join(lignes("souffles_paravoile_coffre"))
        for mot in ("Espace", "Au dos", "Back"):
            self.assertIn(mot, coffre)

    def test_aucun_lieu_oublie_dans_le_texte_en_jeu(self):
        for cle in ex.LIEUX:
            self.assertIn(f"souffles_expl_{cle}", F)


class TestUneScenePourChaqueEtape(unittest.TestCase):
    def test_chaque_etape_et_chaque_pas_de_la_fosse_a_sa_scene(self):
        self.assertEqual(sorted(ex.SCENE_ETAPE), list(range(25)))                     # 25 : la Tour est delivree, plus rien a montrer
        # la Fosse elle-meme n'est qu'un couloir : on y comprend seul ou aller (Luca, 10/12) ; ses scenes commencent a la roue cachee
        self.assertEqual(sorted(ex.SCENE_FOSSE), list(range(3, 8)))
        for nom in list(ex.SCENE_ETAPE.values()) + list(ex.SCENE_FOSSE.values()):
            self.assertIn(f"souffles_cine_debut_{nom}", F, nom)
            self.assertIn(f"souffles_cine_rejoue_{nom}", F, nom)

    def test_chaque_scene_nouvelle_est_lancee_par_son_etape(self):
        lancees = {
            "souffles_salle5_atteinte": "anneau", "souffles_chambre_atteinte": "chambre", "souffles_porte_etain": "porte_etain",
            "souffles_carillon_atteint": "fanions", "souffles_porte_nid": "galerie_nid", "souffles_paravoile_prise": "fenetre",
            "souffles_porte_cuivre": "vide_cuivre", "souffles_perchoir13_atteint": "perchoir", "souffles_roc_mort": "grand_saut",
            "souffles_corniche_roue_atteinte": "fosse_roue", "souffles_roue_lancee": "fosse_penne",
        }
        for fonction in ("souffles_fosse_atteinte", "souffles_perchoir_fosse_atteint"):        # le couloir de la Fosse : aucune scene
            self.assertFalse([l for l in lignes(fonction) if "cine" in l], fonction)
        for nom in ("fosse_perchoir", "fosse_corniche"):
            self.assertNotIn(f"souffles_cine_debut_{nom}", F)
        for fonction, nom in lancees.items():
            self.assertIn(f"execute if score #libre cine matches 0 run function atelier:souffles_cine_debut_{nom}", lignes(fonction), fonction)
        # deux plans : la consequence suit la scene de la cause
        for fonction, nom in (("souffles_rotors_reussi", "cle_etain"), ("souffles_carillon_reussi", "porte_nid"), ("souffles_envol_atteint", "ruban")):
            self.assertTrue(any(re.fullmatch(rf"schedule function atelier:souffles_lance_{nom} \d+t", l) for l in lignes(fonction)), fonction)
            self.assertIn(f"execute if score #libre cine matches 0 run function atelier:souffles_cine_debut_{nom}", lignes(f"souffles_lance_{nom}"))

    def test_la_consequence_part_apres_la_fin_de_la_scene_de_la_cause(self):
        # sinon #libre n'est pas encore a 0 quand elle veut partir, et elle ne joue jamais, sans rien dire
        fins = {int(i): int(t) for i, t in re.findall(r"#id cine matches (\d+) if score #t cine matches (\d+)\.\. run function atelier:souffles_cine_fin",
                                                      F["souffles_cine_cadre"])}
        for fonction, cause, nom in (("souffles_rotors_reussi", "rotors", "cle_etain"), ("souffles_carillon_reussi", "carillon", "porte_nid"),
                                     ("souffles_envol_atteint", "envol", "ruban")):
            ident = int(re.search(r"scoreboard players set #id cine (\d+)", F[f"souffles_cine_debut_{cause}"]).group(1))
            delai = int(next(re.fullmatch(rf"schedule function atelier:souffles_lance_{nom} (\d+)t", l).group(1) for l in lignes(fonction)
                             if l.startswith("schedule ")))
            self.assertGreater(delai, fins[ident] + 1, (fonction, delai, fins[ident]))

    def test_les_scenes_nouvelles_ne_changent_rien_au_monde(self):
        anciennes = {"parvis", "puits", "soufflets", "escalier", "galerie", "rotors", "citerne", "carillon", "seraphin", "envol",
                     "penne_a", "penne_b", "penne_c", "pennes", "roc"}
        for nom in set(scenes()) - anciennes:
            for l in lignes(f"souffles_cine_{nom}"):
                m = EVENEMENT.match(l)
                if m and not m.group(2).startswith("tp "):
                    self.assertRegex(m.group(2), PUR, (nom, l))

    def test_chaque_evenement_tombe_avant_la_fin_de_sa_scene(self):
        # une scene raccourcie ne doit pas perdre sa grille ou sa herse en route : le parcours resterait bloque
        for nom in scenes():
            fin = max(int(m.group(1)) for l in lignes(f"souffles_cine_{nom}") if (m := EVENEMENT.match(l)) and m.group(2).startswith("tp "))
            for l in lignes(f"souffles_cine_{nom}"):
                m = EVENEMENT.match(l)
                if m and not m.group(2).startswith("tp "):
                    self.assertLessEqual(int(m.group(1)), fin, (nom, l))


class TestRediffusion(unittest.TestCase):
    def test_en_rediffusion_seuls_les_sons_et_les_particules_jouent(self):
        for nom in scenes():
            for l in lignes(f"souffles_cine_{nom}"):
                m = EVENEMENT.match(l)
                if m and not m.group(2).startswith("tp ") and not PUR.match(m.group(2)):
                    self.assertTrue(m.group(2).startswith("execute if score #rejoue cine matches 0 run "), (nom, l))

    def test_la_rediffusion_emmene_les_invites_et_le_dit_au_moteur(self):
        for nom in scenes():
            debut, rejoue = lignes(f"souffles_cine_debut_{nom}"), lignes(f"souffles_cine_rejoue_{nom}")
            self.assertIn("scoreboard players set #rejoue cine 0", debut, nom)
            self.assertIn("scoreboard players set #rejoue cine 1", rejoue, nom)
            self.assertEqual(rejoue[-1], "execute as @a[tag=cine_invite] at @s run function atelier:souffles_cine_joueur", nom)
            self.assertEqual([l for l in debut if l.startswith("summon ")], [l for l in rejoue if l.startswith("summon ")], nom)
        self.assertIn("scoreboard players set #rejoue cine 0", lignes("souffles_cine_fin"))

    def test_une_vraie_scene_coupe_une_rediffusion(self):
        for n, t in F.items():
            corps = lignes(n) if not n.startswith("souffles_cine") else []
            for i, l in enumerate(corps):
                if l == "scoreboard players operation #libre cine = #t cine":
                    self.assertEqual(corps[i - 1], "execute if score #rejoue cine matches 1 run function atelier:souffles_cine_fin", n)

    def test_le_compteur_de_blocage(self):
        tick = lignes("souffles_tick")
        self.assertIn("execute unless score #etape souffles = #etape_vu souffles run function atelier:souffles_etape_change", tick)
        self.assertIn("execute unless score #progb souffles = #progb_vu souffles run function atelier:souffles_fosse_change", tick)
        self.assertIn("execute if score #t cine matches 0 if score #etape souffles matches ..24 if entity @a[tag=souffles_ici,gamemode=!spectator] "
                      "run scoreboard players add #bloque souffles 1", tick)
        self.assertIn("execute if score #bloque souffles matches 3600.. run function atelier:souffles_rejoue", tick)
        change = lignes("souffles_etape_change")
        for l in ("scoreboard players operation #etape_vu souffles = #etape souffles", "scoreboard players operation #derniere souffles = #etape souffles",
                  "scoreboard players set #bloque souffles 0"):
            self.assertIn(l, change)
        fosse = lignes("souffles_fosse_change")
        self.assertIn("scoreboard players operation #progb_vu souffles = #progb souffles", fosse)
        self.assertIn("execute if score #progb souffles matches 1.. run scoreboard players operation #derniere souffles = #progb souffles", fosse)
        self.assertIn("execute if score #progb souffles matches 1.. run scoreboard players add #derniere souffles 100", fosse)
        self.assertIn("scoreboard players set #bloque souffles 0", fosse)

    def test_qui_est_invite_a_revoir(self):
        r = lignes("souffles_rejoue")
        self.assertEqual(r[0], "scoreboard players set #bloque souffles 0")
        attendu = ["tag @a remove cine_invite", "tag @a[tag=souffles_ici,gamemode=!spectator] add cine_invite",
                   "execute as @a[tag=cine_invite,nbt={OnGround:0b}] at @s unless block ~ ~ ~ minecraft:water run tag @s remove cine_invite",
                   "execute as @a[tag=cine_invite] at @s if entity @e[tag=souffles_mob,distance=..16] run tag @s remove cine_invite",
                   "execute as @a[tag=cine_invite] at @s if entity @e[tag=souffles_seraphin,distance=..48] run tag @s remove cine_invite",
                   "execute as @a[tag=cine_invite] at @s if entity @e[tag=souffles_roc,distance=..48] run tag @s remove cine_invite"]
        self.assertEqual(r[1:1 + len(attendu)], attendu)
        for k, nom in ex.SCENE_ETAPE.items():
            self.assertIn(f"execute if score #derniere souffles matches {k} if entity @a[tag=cine_invite] run function atelier:souffles_cine_rejoue_{nom}", r)
        for k, nom in ex.SCENE_FOSSE.items():
            self.assertIn(f"execute if score #derniere souffles matches {100 + k} if entity @a[tag=cine_invite] "
                          f"run function atelier:souffles_cine_rejoue_{nom}", r)

    def test_la_remise_a_zero_efface_le_compteur(self):
        reset = lignes("souffles_reset")
        for l in ("scoreboard players set #bloque souffles 0", "scoreboard players set #derniere souffles 0"):
            self.assertIn(l, reset)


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
