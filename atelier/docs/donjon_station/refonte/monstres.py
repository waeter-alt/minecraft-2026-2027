"""Les nouveaux monstres proposés pour la refonte du Donjon de la Station : modèles Blockbench d'entité (« modded_entity », box UV).

    python monstres.py       (demande Pillow)
Écrit modeles/monstres/<id>.bbmodel (texture incluse) et modeles/monstres/<id>.png. Les aperçus : rendu.apercu_entite().
Les cubes sont rangés par os (tete, corps, bras_g...) pour que les animations se fassent ensuite dans Blockbench, comme pour
le Scaphandrier rouillé (atelier/modeles/station/scaphandrier.bbmodel). Pose de repos, face avant vers le nord (z négatif).
Rien n'est écrit dans le mod.
"""
import base64
import io
import json
import math
import random
import sys
import uuid
from pathlib import Path

from PIL import Image

sys.dont_write_bytecode = True
ICI = Path(__file__).resolve().parent
MODELES = ICI / "modeles" / "monstres"
GRAINE = uuid.UUID("70022026-1210-4c1e-9a11-00000000b0b0")

# id, nom, milieu (terre, eau, les_deux), zones (clés de vues.ZONES), ce qu'il remplace, son combat, choix (None ou le choix ouvert)
MONSTRES = [
    {"id": "baigneur_noye", "nom": "Baigneur noyé", "milieu": "terre", "zones": ["hall"],
     "remplace": "les 6 zombies et les 2 squelettes de l'embuscade du bassin de 50 m",
     "combat": "Un ancien nageur au bonnet et aux lunettes, la peau gonflée d'eau. Ils surgissent à plusieurs du fond du bassin vide "
               "quand on y descend, marchent lourdement, frappent et agrippent (le joueur est ralenti un instant).",
     "choix": None},
    {"id": "anguille", "nom": "Anguille des conduites", "milieu": "eau", "zones": ["a"],
     "remplace": "une partie des gardiens de la salle des lits",
     "combat": "Elle attend dans les conduites et les filtres, en jaillit quand on nage devant, mord puis se replie. "
               "On la voit venir à ses yeux jaunes au fond du tuyau.",
     "choix": None},
    {"id": "crabe_rouille", "nom": "Crabe de rouille", "milieu": "terre", "zones": ["b"],
     "remplace": "les 3 blazes de la halle haute",
     "combat": "Un crabe couvert de rouille et de vert-de-gris, gros comme un chien. Il court de côté sur les passerelles, "
               "pince fort et pousse vers les trous. Dur de face, fragile sur le dos.",
     "choix": None},                                                            # choisi par Luca le 10/12, plutôt que l'esprit de vapeur
]

# les monstres de Minecraft gardés, zone par zone (pour le dossier)
MINECRAFT = {
    "cuve": "aucun aujourd'hui ; proposé : deux ou trois noyés à trident dans la Cuve pleine",
    "a": "gardiens et noyés dans la salle des lits et la salle de la Pompe A",
    "b": "noyés dans la salle des chaudières",
    "c": "noyés et gardiens en vagues aux étages 1 et 3 ; le Scaphandrier rouillé (déjà dans le mod) au deuxième étage",
    "cheminee": "aucun",
    "reservoir": "le Léviathan (inchangé)",
}


def palette(couleurs, graine):
    a = random.Random(graine)
    return lambda: a.choice(couleurs)


class Entite:
    """Un modèle d'entité : des os (groupes) et des cubes en box UV, peints sur une texture commune."""

    def __init__(self, nom, taille=64):
        self.nom, self.taille, self.os, self.cubes = nom, taille, {}, []

    def groupe(self, nom, origine, parent=None):
        self.os[nom] = {"origine": list(origine), "parent": parent, "enfants": []}
        return self

    def cube(self, nom, os, de, a, couleurs, details=None, axe=None, angle=0, origine=None):
        """`couleurs` : la palette de la peau du cube ; `details(img, face, x0, y0, l, h)` peint par-dessus une face."""
        assert all(de[i] < a[i] for i in range(3)), (self.nom, nom)
        rot = [0, 0, 0]
        if axe:
            rot["xyz".index(axe)] = angle
        self.cubes.append({"nom": nom, "os": os, "de": list(de), "a": list(a), "couleurs": couleurs, "details": details, "rot": rot,
                           "orig": list(origine) if origine else list(self.os[os]["origine"])})
        return self

    def _placer(self):
        """Range les patrons des cubes sur la texture, en étagères."""
        x = y = haut = 0
        for c in self.cubes:
            w, h, d = (math.ceil(c["a"][i] - c["de"][i]) for i in range(3))
            lw, lh = 2 * d + 2 * w, d + h
            if x + lw > self.taille:
                x, y, haut = 0, y + haut, 0
            c["uv"], c["taille"] = (x, y), (w, h, d)
            x, haut = x + lw, max(haut, lh)
        if y + haut > self.taille:
            self.taille *= 2
            return self._placer()

    def ecrire(self, graine):
        self._placer()
        img = Image.new("RGBA", (self.taille, self.taille), (0, 0, 0, 0))
        elements = []
        for i, c in enumerate(self.cubes):
            (u, v), (w, h, d) = c["uv"], c["taille"]
            tirer = palette(c["couleurs"], hash((graine, i)) & 0xFFFF)
            for py in range(v, v + d + h):
                for px in range(u, u + 2 * d + 2 * w):
                    img.putpixel((px, py), tirer() + (255,))
            faces = {"north": [u + d, v + d, u + d + w, v + d + h], "east": [u, v + d, u + d, v + d + h],
                     "south": [u + 2 * d + w, v + d, u + 2 * d + 2 * w, v + d + h], "west": [u + d + w, v + d, u + 2 * d + w, v + d + h],
                     "up": [u + d + w, v + d, u + d, v], "down": [u + d + 2 * w, v, u + d + w, v + d]}
            if c["details"]:
                for face, r in faces.items():
                    x0, y0 = min(r[0], r[2]), min(r[1], r[3])
                    c["details"](img, face, x0, y0, abs(r[2] - r[0]), abs(r[3] - r[1]))
            uid = str(uuid.uuid5(GRAINE, f"{self.nom}/{i}/{c['nom']}"))
            c["uuid"] = uid
            elements.append({"name": c["nom"], "box_uv": True, "rescale": False, "locked": False, "from": c["de"], "to": c["a"],
                             "autouv": 0, "color": i % 8, "origin": c["orig"], "rotation": c["rot"], "uv_offset": [u, v], "type": "cube",
                             "faces": {f: {"uv": r, "texture": 0} for f, r in faces.items()}, "uuid": uid})

        def noeud(nom):
            o = self.os[nom]
            enfants = [noeud(n) for n, p in self.os.items() if p["parent"] == nom] + [c["uuid"] for c in self.cubes if c["os"] == nom]
            return {"name": nom, "origin": o["origine"], "color": 0, "uuid": str(uuid.uuid5(GRAINE, f"{self.nom}/os/{nom}")), "export": True,
                    "isOpen": True, "locked": False, "visibility": True, "autouv": 0, "children": enfants}

        b = io.BytesIO()
        img.save(b, "PNG")
        MODELES.mkdir(parents=True, exist_ok=True)
        img.save(MODELES / f"{self.nom}.png")
        modele = {"meta": {"format_version": "4.10", "model_format": "modded_entity", "box_uv": True}, "name": self.nom,
                  "model_identifier": self.nom, "modded_entity_version": "1.17", "modded_entity_flip_y": True, "visible_box": [1, 1, 0],
                  "resolution": {"width": self.taille, "height": self.taille}, "elements": elements,
                  "outliner": [noeud(n) for n, o in self.os.items() if o["parent"] is None],
                  "textures": [{"path": "", "name": f"{self.nom}.png", "folder": "entity", "namespace": "donjon", "id": "0",
                                "width": self.taille, "height": self.taille, "uv_width": self.taille, "uv_height": self.taille,
                                "particle": False, "render_mode": "default", "visible": True, "internal": True, "saved": True,
                                "uuid": str(uuid.uuid5(GRAINE, f"{self.nom}/tex")),
                                "source": "data:image/png;base64," + base64.b64encode(b.getvalue()).decode()}],
                  "animations": []}
        (MODELES / f"{self.nom}.bbmodel").write_text(json.dumps(modele, indent=1), encoding="utf-8")


def yeux(couleur, hauteur=0.35, ecart=0.25, taille=1):
    """Deux yeux sur la face avant (nord)."""
    def peindre(img, face, x0, y0, l, h):
        if face != "north":
            return
        for cx in (x0 + int(l * ecart), x0 + l - 1 - int(l * ecart)):
            for dx in range(taille):
                for dy in range(taille):
                    img.putpixel((min(cx + dx, x0 + l - 1), y0 + int(h * hauteur) + dy), couleur + (255,))
    return peindre


PEAU_NOYEE = [(150, 172, 150), (138, 160, 140), (164, 184, 162), (120, 140, 124)]
MAILLOT = [(24, 70, 150), (30, 84, 170), (20, 60, 130)]
BONNET = [(200, 40, 40), (214, 56, 50), (180, 32, 34)]
ROUILLE = [(150, 78, 42), (168, 92, 50), (128, 64, 36), (96, 52, 32), (80, 140, 120)]
ANGUILLE = [(70, 82, 40), (84, 96, 48), (58, 68, 34)]
VENTRE = [(196, 184, 110), (210, 198, 124)]
VAPEUR = [(232, 236, 240), (214, 220, 226), (244, 246, 248), (196, 204, 212)]


def baigneur_noye():
    e = Entite("baigneur_noye")
    e.groupe("corps", (0, 24, 0)).groupe("tete", (0, 24, 0), "corps")
    e.groupe("bras_g", (5, 22, 0), "corps").groupe("bras_d", (-5, 22, 0), "corps")
    e.groupe("jambe_g", (1.9, 12, 0)).groupe("jambe_d", (-1.9, 12, 0))
    e.cube("tete", "tete", (-4, 24, -4), (4, 32, 4), PEAU_NOYEE, yeux((30, 40, 40), 0.45, 0.2, 2))
    e.cube("bonnet", "tete", (-4.5, 29, -4.5), (4.5, 33, 4.5), BONNET)
    e.cube("lunettes", "tete", (-4, 27, -4.6), (4, 29, -4), [(20, 24, 30), (40, 120, 140)])
    e.cube("torse", "corps", (-4, 12, -2), (4, 24, 2), PEAU_NOYEE)
    e.cube("maillot", "corps", (-4.3, 12, -2.3), (4.3, 17, 2.3), MAILLOT)
    e.cube("ventre", "corps", (-3, 17, -3.5), (3, 22, -2), PEAU_NOYEE)
    for nom, x in (("bras_g", 4), ("bras_d", -8)):
        e.cube(nom, nom, (x, 12, -2), (x + 4, 24, 2), PEAU_NOYEE, axe="x", angle=-45, origine=(x + 2, 22, 0))
    for nom, x in (("jambe_g", -0.1), ("jambe_d", -3.9)):
        e.cube(nom, nom, (x, 0, -2), (x + 4, 12, 2), PEAU_NOYEE)
    return e


def anguille():
    e = Entite("anguille")
    e.groupe("tete", (0, 4, -12)).groupe("corps", (0, 4, 0))
    e.cube("tete", "tete", (-2.5, 1.5, -18), (2.5, 6.5, -11), ANGUILLE, yeux((240, 220, 60), 0.3, 0.15, 1))
    e.cube("machoire", "tete", (-2, 0.5, -17.5), (2, 1.5, -12), VENTRE)
    largeurs = (4.5, 4, 3.6, 3, 2.4, 1.8)
    z = -11
    for k, l in enumerate(largeurs):
        e.cube(f"anneau_{k}", "corps", (-l / 2, 4 - l / 2, z), (l / 2, 4 + l / 2, z + 6), ANGUILLE)
        e.cube(f"ventre_{k}", "corps", (-l / 2 + 0.3, 4 - l / 2 - 0.4, z), (l / 2 - 0.3, 4 - l / 2, z + 6), VENTRE)
        z += 6
    e.cube("nageoire", "corps", (-0.3, 6.2, -8), (0.3, 7.6, 24), [(40, 52, 26), (52, 64, 32)])
    return e


def crabe_rouille():
    e = Entite("crabe_rouille")
    e.groupe("corps", (0, 6, 0))
    for c in ("pince_g", "pince_d"):
        e.groupe(c, ((7 if c == "pince_g" else -7), 6, -5), "corps")
    e.cube("carapace", "corps", (-7, 4, -5), (7, 10, 6), ROUILLE)
    e.cube("dos", "corps", (-5, 10, -3), (5, 12, 4), ROUILLE)
    for k, x in enumerate((-2.5, 1.5)):
        e.cube(f"oeil_{k}", "corps", (x, 10, -5.5), (x + 1, 13, -4.5), [(30, 30, 30)], yeux((250, 200, 60), 0.05, 0.0, 1))
    for nom, x0 in (("pince_g", 6), ("pince_d", -12)):
        e.cube(f"{nom}_bras", nom, (x0, 5, -9), (x0 + 6, 8, -4), ROUILLE)
        e.cube(f"{nom}_doigt_haut", nom, (x0, 8, -14), (x0 + 6, 10, -8), ROUILLE)
        e.cube(f"{nom}_doigt_bas", nom, (x0 + 1, 4, -13), (x0 + 5, 6, -8), ROUILLE)
    for k, z in enumerate((-2, 1.5, 4.5)):
        for cote, x0, ang in (("g", 7, 45), ("d", -14, -45)):
            e.cube(f"patte_{cote}{k}", "corps", (x0, 2, z), (x0 + 7, 4, z + 1.5), ROUILLE, axe="z", angle=ang,
                   origine=(7 if cote == "g" else -7, 4, z))
    return e


def esprit_vapeur():
    e = Entite("esprit_vapeur")
    e.groupe("corps", (0, 14, 0)).groupe("tete", (0, 22, 0), "corps")
    e.groupe("bras_g", (6, 20, 0), "corps").groupe("bras_d", (-6, 20, 0), "corps")
    e.cube("tete", "tete", (-4, 22, -4), (4, 30, 4), VAPEUR, yeux((255, 150, 40), 0.45, 0.2, 2))
    e.cube("volute_tete", "tete", (-3, 29, -2), (3, 32, 3), VAPEUR)
    e.cube("torse", "corps", (-5, 12, -3), (5, 22, 3), VAPEUR)
    e.cube("nuage_torse", "corps", (-6, 15, -4), (6, 20, 4), VAPEUR)
    e.cube("queue_1", "corps", (-4, 6, -2.5), (4, 12, 2.5), VAPEUR)
    e.cube("queue_2", "corps", (-2.5, 1, -1.5), (2.5, 6, 1.5), VAPEUR)
    for nom, x in (("bras_g", 5), ("bras_d", -9)):
        e.cube(nom, nom, (x, 12, -2), (x + 4, 21, 2), VAPEUR, axe="x", angle=-22.5)
        e.cube(f"{nom}_main", nom, (x - 0.5, 10, -3.5), (x + 4.5, 13, 1), VAPEUR, axe="x", angle=-22.5)
    return e


FABRIQUES = {"baigneur_noye": baigneur_noye, "anguille": anguille, "crabe_rouille": crabe_rouille, "esprit_vapeur": esprit_vapeur}


def ecrire():
    for k, m in enumerate(MONSTRES):
        FABRIQUES[m["id"]]().ecrire(k)


if __name__ == "__main__":
    ecrire()
    print(f"{len(MONSTRES)} monstres écrits dans {MODELES}")
