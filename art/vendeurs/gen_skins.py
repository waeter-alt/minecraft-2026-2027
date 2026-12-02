"""
Les skins des vendeurs de la cité impériale : pixel-art 64 x 64, patron de joueur à bras larges, un fichier par vendeur
(textures/entity/vendeur/<id>.png). Le dessin est ici, en code, pour pouvoir retoucher une couleur ou un accessoire et
tout régénérer :

    python -I -X utf8 art/vendeurs/gen_skins.py

Écrit les PNG dans art/vendeurs/ (sources) et dans mod/src/main/resources/assets/interregne/textures/entity/vendeur/
(ce que le jeu lit), plus une planche d'aperçu art/vendeurs/apercu.png (face et dos, agrandis).

Les personnages sont des archétypes de la même ville : tuniques à col, tabliers, ceintures de cuir, mêmes ombres sur
les plis, mêmes visages (deux yeux, sourcils, bouche) : seuls les couleurs, les coiffes et un accessoire distinguent
chaque vendeur.
"""
import os
import sys

from PIL import Image

ICI = os.path.dirname(os.path.abspath(__file__))
RACINE = os.path.dirname(os.path.dirname(ICI))
JEU = os.path.join(RACINE, "mod", "src", "main", "resources", "assets", "interregne", "textures", "entity", "vendeur")


def rgb(h):
    h = h.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), 255)


def ombre(c, f):
    """Assombrit (f < 1) ou éclaircit (f > 1) une couleur."""
    return (max(0, min(255, int(c[0] * f))), max(0, min(255, int(c[1] * f))), max(0, min(255, int(c[2] * f))), 255)


class Boite:
    """Une boîte du patron : six faces dessinées avec des coordonnées locales, vues de l'extérieur."""

    def __init__(self, img, u, v, w, h, d):
        self.img, self.u, self.v, self.w, self.h, self.d = img, u, v, w, h, d
        self.faces = {
            "haut": (u + d, v, w, d), "bas": (u + d + w, v, w, d),
            "droite": (u, v + d, d, h), "face": (u + d, v + d, w, h),
            "gauche": (u + d + w, v + d, d, h), "dos": (u + 2 * d + w, v + d, w, h),
        }

    def pose(self, face, x, y, c):
        x0, y0, fw, fh = self.faces[face]
        if 0 <= x < fw and 0 <= y < fh and c is not None:
            self.img.putpixel((x0 + x, y0 + y), c)

    def rect(self, face, xa, ya, xb, yb, c):
        for y in range(ya, yb + 1):
            for x in range(xa, xb + 1):
                self.pose(face, x, y, c)

    def tout(self, c):
        for f in self.faces:
            x0, y0, fw, fh = self.faces[f]
            self.rect(f, 0, 0, fw - 1, fh - 1, c)

    def flancs(self, ya, yb, c):
        """Les quatre côtés (pas le dessus ni le dessous), de la ligne ya à yb."""
        for f in ("droite", "face", "gauche", "dos"):
            x0, y0, fw, fh = self.faces[f]
            self.rect(f, 0, ya, fw - 1, yb, c)


class Perso:
    def __init__(self, nom, **spec):
        self.nom = nom
        self.s = spec
        self.img = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
        im = self.img
        self.tete = Boite(im, 0, 0, 8, 8, 8)
        self.chapeau = Boite(im, 32, 0, 8, 8, 8)
        self.corps = Boite(im, 16, 16, 8, 12, 4)
        self.veste = Boite(im, 16, 32, 8, 12, 4)
        self.bras_d = Boite(im, 40, 16, 4, 12, 4)
        self.manche_d = Boite(im, 40, 32, 4, 12, 4)
        self.bras_g = Boite(im, 32, 48, 4, 12, 4)
        self.manche_g = Boite(im, 48, 48, 4, 12, 4)
        self.jambe_d = Boite(im, 0, 16, 4, 12, 4)
        self.pantalon_d = Boite(im, 0, 32, 4, 12, 4)
        self.jambe_g = Boite(im, 16, 48, 4, 12, 4)
        self.pantalon_g = Boite(im, 0, 48, 4, 12, 4)

    # ---------------------------------------------------------------- visage et coiffure
    def visage(self):
        s = self.s
        peau = s["peau"]
        t = self.tete
        t.tout(peau)
        t.rect("bas", 0, 0, 7, 7, ombre(peau, 0.8))
        # joues et nez
        t.pose("face", 3, 4, ombre(peau, 0.92))
        t.pose("face", 4, 4, ombre(peau, 0.92))
        if s.get("joues"):
            for x in (1, 6):
                t.pose("face", x, 5, s["joues"])
        # yeux : blanc puis iris, sourcils de la couleur des cheveux
        iris = s.get("yeux", rgb("#3b5b8c"))
        for x in (1, 5):
            t.pose("face", x, 3, rgb("#f4f4f4"))
            t.pose("face", x + 1, 3, iris)
            t.pose("face", x, 4, ombre(peau, 0.85))
            t.pose("face", x + 1, 4, ombre(peau, 0.85))
        brow = s.get("sourcils", s["cheveux"])
        for x in (1, 2, 5, 6):
            t.pose("face", x, 2, brow)
        # bouche
        t.pose("face", 3, 6, ombre(peau, 0.62))
        t.pose("face", 4, 6, ombre(peau, 0.62))
        # oreilles
        t.pose("droite", 3, 4, ombre(peau, 0.88))
        t.pose("gauche", 0, 4, ombre(peau, 0.88))
        self.cheveux()
        self.barbe()
        self.lunettes()

    def cheveux(self):
        s = self.s
        c = s["cheveux"]
        style = s.get("coiffure", "court")
        t = self.tete
        c2 = ombre(c, 0.8)
        if style == "chauve":
            # couronne de cheveux sur les côtés et la nuque seulement
            for f in ("droite", "gauche", "dos"):
                t.rect(f, 0, 0, t.faces[f][2] - 1, 1 if f != "dos" else 2, ombre(s["peau"], 1.0))
                t.rect(f, 0, 2, t.faces[f][2] - 1, 3, c)
            t.rect("haut", 0, 0, 7, 7, ombre(s["peau"], 1.05))
            for (x, y) in ((1, 1), (3, 2), (6, 2), (5, 5)):
                t.pose("haut", x, y, ombre(s["peau"], 0.95))
            return
        if style == "long":
            t.rect("haut", 0, 0, 7, 7, c)
            t.rect("face", 0, 0, 7, 1, c)
            t.rect("face", 0, 2, 0, 5, c)
            t.rect("face", 7, 2, 7, 5, c)
            for f in ("droite", "gauche", "dos"):
                x0, y0, fw, fh = t.faces[f]
                t.rect(f, 0, 0, fw - 1, 7, c)
            for (x, y) in ((2, 0), (5, 1), (3, 1)):
                t.pose("face", x, y, c2)
            return
        if style == "mi_long":
            t.rect("haut", 0, 0, 7, 7, c)
            t.rect("face", 0, 0, 7, 1, c)
            t.pose("face", 0, 2, c)
            t.pose("face", 7, 2, c)
            for f in ("droite", "gauche", "dos"):
                x0, y0, fw, fh = t.faces[f]
                t.rect(f, 0, 0, fw - 1, 5, c)
            t.pose("face", 3, 1, c2)
            return
        if style == "gomina":
            t.rect("haut", 0, 0, 7, 7, c)
            t.rect("face", 0, 0, 7, 1, c)
            t.rect("face", 0, 2, 0, 3, c)
            t.rect("face", 7, 2, 7, 3, c)
            for f in ("droite", "gauche", "dos"):
                x0, y0, fw, fh = t.faces[f]
                t.rect(f, 0, 0, fw - 1, 3, c)
            for x in range(1, 7):
                t.pose("face", x, 1, ombre(c, 1.5) if x % 2 else c)
            return
        # court (par défaut) et ébouriffé
        t.rect("haut", 0, 0, 7, 7, c)
        t.rect("face", 0, 0, 7, 1, c)
        t.pose("face", 0, 2, c)
        t.pose("face", 7, 2, c)
        for f in ("droite", "gauche", "dos"):
            x0, y0, fw, fh = t.faces[f]
            t.rect(f, 0, 0, fw - 1, 3, c)
        t.rect("dos", 0, 4, 7, 4, c)
        for (x, y) in ((1, 0), (4, 1), (6, 0)):
            t.pose("face", x, y, c2)
        if style == "ebouriffe":
            for (x, y) in ((2, 2), (5, 2)):
                t.pose("face", x, y, c)
            t.pose("haut", 2, 3, ombre(c, 1.25))
            t.pose("haut", 5, 5, ombre(c, 1.25))

    def barbe(self):
        s = self.s
        b = s.get("barbe")
        if not b:
            return
        c, forme = b
        t = self.tete
        c2 = ombre(c, 0.8)
        if forme in ("moustache", "moustache_fine"):
            t.rect("face", 2, 5, 5, 5, c)
            if forme == "moustache":
                t.pose("face", 1, 5, c)
                t.pose("face", 6, 5, c)
                t.pose("face", 1, 6, c)
                t.pose("face", 6, 6, c)
            t.pose("face", 3, 6, ombre(s["peau"], 0.62))
            t.pose("face", 4, 6, ombre(s["peau"], 0.62))
        else:
            # barbe pleine : joues, menton, moustache
            t.rect("face", 0, 4, 0, 7, c)
            t.rect("face", 7, 4, 7, 7, c)
            t.rect("face", 1, 5, 6, 5, c)
            t.rect("face", 1, 7, 6, 7, c)
            t.pose("face", 1, 6, c)
            t.pose("face", 2, 6, c)
            t.pose("face", 5, 6, c)
            t.pose("face", 6, 6, c)
            t.pose("face", 3, 6, ombre(s["peau"], 0.62))
            t.pose("face", 4, 6, ombre(s["peau"], 0.62))
            for f in ("droite", "gauche"):
                x0, y0, fw, fh = t.faces[f]
                t.rect(f, 0, 4, fw - 1, 7, c) if f == "droite" else t.rect(f, 0, 4, fw - 1, 7, c)
            t.rect("bas", 0, 0, 7, 3, c)
            if forme == "longue":
                # la barbe descend sur le torse (dessinée aussi dans la veste)
                t.pose("face", 3, 7, c2)
                t.pose("face", 4, 7, c2)

    def lunettes(self):
        g = self.s.get("lunettes")
        if not g:
            return
        t = self.tete
        kind, color = g
        if kind == "rondes":
            # deux montures : un trait au-dessus et au-dessous de chaque oeil, un pont entre les deux
            for x0 in (1, 5):
                for x in (x0, x0 + 1):
                    t.pose("face", x, 2, color)
                    t.pose("face", x, 5, color)
                t.pose("face", x0 - 1 if x0 == 1 else x0 + 2, 3, color)
                t.pose("face", x0 - 1 if x0 == 1 else x0 + 2, 4, color)
            t.pose("face", 3, 3, color)
            t.pose("face", 4, 3, color)
        elif kind == "monocle":
            # un seul cadre doré autour de l'oeil gauche de l'image, et sa chaîne qui retombe
            for x in (4, 5, 6, 7):
                t.pose("face", x, 2, color)
                t.pose("face", x, 5, color)
            t.pose("face", 4, 3, color)
            t.pose("face", 4, 4, color)
            t.pose("face", 7, 3, color)
            t.pose("face", 7, 4, color)
            t.pose("gauche", 0, 5, color)
            t.pose("gauche", 0, 6, color)

    # ---------------------------------------------------------------- coiffe
    def coiffe(self):
        s = self.s
        h = s.get("coiffe")
        if not h:
            return
        kind, c, c2 = h
        o = self.chapeau
        if kind == "sorcier":
            # chapeau pointu : bonnet bas sur le front, bande dorée, étoile, retombée sur la nuque
            o.rect("haut", 0, 0, 7, 7, c)
            for f in ("droite", "gauche", "dos", "face"):
                x0, y0, fw, fh = o.faces[f]
                o.rect(f, 0, 0, fw - 1, 1, c)
            o.rect("face", 0, 2, 7, 2, c2)
            for f in ("droite", "gauche"):
                o.rect(f, 0, 2, 7, 2, c2)
            o.rect("dos", 0, 2, 7, 2, c2)
            o.pose("face", 3, 1, rgb("#ffe27a"))
            o.pose("face", 4, 0, rgb("#ffe27a"))
            o.pose("face", 2, 0, ombre(c, 1.4))
            o.rect("dos", 1, 3, 6, 4, c)
        elif kind == "capuche":
            o.rect("haut", 0, 0, 7, 7, c)
            for f in ("droite", "gauche"):
                x0, y0, fw, fh = o.faces[f]
                o.rect(f, 0, 0, fw - 1, 7, c)
            o.rect("dos", 0, 0, 7, 7, c)
            o.rect("face", 0, 0, 7, 1, c)
            o.rect("face", 0, 2, 0, 5, c)
            o.rect("face", 7, 2, 7, 5, c)
            for x in range(8):
                o.pose("face", x, 1, ombre(c, 0.8)) if x in (0, 7) else None
            o.rect("face", 1, 1, 6, 1, c2) if c2 else None
        elif kind == "casquette":
            o.rect("haut", 0, 0, 7, 7, c)
            for f in ("droite", "gauche", "dos"):
                x0, y0, fw, fh = o.faces[f]
                o.rect(f, 0, 0, fw - 1, 2, c)
            o.rect("face", 0, 0, 7, 1, c)
            o.rect("face", 0, 2, 7, 2, c2)
            o.rect("bas", 1, 7, 6, 7, c2)
        elif kind == "turban":
            o.rect("haut", 0, 0, 7, 7, c)
            for f in ("droite", "gauche", "dos", "face"):
                x0, y0, fw, fh = o.faces[f]
                o.rect(f, 0, 0, fw - 1, 2, c)
                for x in range(fw):
                    o.pose(f, x, 1 if (x + (0 if f in ("face", "dos") else 1)) % 2 == 0 else 2, c2)
            o.pose("face", 3, 2, rgb("#2fb4a8"))
            o.pose("face", 4, 2, rgb("#2fb4a8"))
            o.pose("face", 3, 3, rgb("#2fb4a8"))
            o.pose("face", 4, 3, rgb("#2fb4a8"))
            o.pose("face", 3, 1, rgb("#ffe27a"))
            o.pose("face", 4, 1, rgb("#ffe27a"))
        elif kind == "tricorne":
            o.rect("haut", 0, 0, 7, 7, c)
            o.rect("haut", 0, 0, 7, 0, c2)
            o.rect("haut", 0, 7, 7, 7, c2)
            for f in ("droite", "gauche", "dos", "face"):
                x0, y0, fw, fh = o.faces[f]
                o.rect(f, 0, 0, fw - 1, 1, c)
                o.rect(f, 0, 2, fw - 1, 2, c2)
            # plume rouge sur le côté
            o.pose("gauche", 1, 0, rgb("#d83a3a"))
            o.pose("gauche", 2, 0, rgb("#d83a3a"))
            o.pose("gauche", 3, 0, rgb("#f26a6a"))
            o.pose("gauche", 2, 1, rgb("#d83a3a"))
            o.pose("face", 0, 3, c2)
            o.pose("face", 7, 3, c2)
        elif kind == "melon":
            # petit haut-de-forme plat des banquiers : calotte sombre, ruban doré
            o.rect("haut", 0, 0, 7, 7, c)
            for f in ("droite", "gauche", "dos", "face"):
                x0, y0, fw, fh = o.faces[f]
                o.rect(f, 0, 0, fw - 1, 1, c)
                o.rect(f, 0, 2, fw - 1, 2, c2)
        elif kind == "large":
            # chapeau de voyageur : calotte et bord qui retombe
            o.rect("haut", 0, 0, 7, 7, c)
            for f in ("droite", "gauche", "dos", "face"):
                x0, y0, fw, fh = o.faces[f]
                o.rect(f, 0, 0, fw - 1, 1, c)
                o.rect(f, 0, 2, fw - 1, 2, c2)
            o.pose("face", 6, 0, rgb("#d83a3a"))
            o.pose("face", 6, 1, rgb("#f0d34a"))
            o.rect("bas", 0, 0, 7, 0, ombre(c, 0.7))

    # ---------------------------------------------------------------- vêtements
    def tenue(self):
        s = self.s
        peau = s["peau"]
        t = s["tunique"]
        t2 = ombre(t, 0.78)
        t3 = ombre(t, 1.18)
        garniture = s.get("garniture", ombre(t, 0.6))
        c = self.corps
        c.tout(t)
        # plis : une colonne plus sombre de chaque côté, un liseré clair au milieu du dos
        for f in ("face", "dos"):
            c.rect(f, 0, 0, 0, 11, t2)
            c.rect(f, 7, 0, 7, 11, t2)
        c.rect("droite", 3, 0, 3, 11, t2)
        c.rect("gauche", 0, 0, 0, 11, t2)
        c.rect("dos", 3, 0, 4, 11, ombre(t, 0.9))
        c.rect("face", 3, 2, 4, 8, ombre(t, 0.93)) if s.get("plastron") is None else None
        # col
        col = s.get("col", ombre(t, 1.3))
        c.rect("face", 2, 0, 5, 0, ombre(peau, 0.95))
        c.rect("face", 3, 1, 4, 1, ombre(peau, 0.9))
        c.pose("face", 2, 0, col)
        c.pose("face", 5, 0, col)
        c.pose("face", 1, 0, col)
        c.pose("face", 6, 0, col)
        c.pose("face", 2, 1, col)
        c.pose("face", 5, 1, col)
        c.rect("dos", 2, 0, 5, 0, col)
        # ceinture
        if s.get("ceinture"):
            b = s["ceinture"]
            c.rect("face", 0, 8, 7, 8, b)
            c.rect("dos", 0, 8, 7, 8, b)
            c.rect("droite", 0, 8, 3, 8, b)
            c.rect("gauche", 0, 8, 3, 8, b)
            boucle = s.get("boucle", rgb("#e3c05a"))
            c.pose("face", 3, 8, boucle)
            c.pose("face", 4, 8, boucle)
            c.pose("face", 3, 9, ombre(boucle, 0.8))
            c.pose("face", 4, 9, ombre(boucle, 0.8))
        # tablier
        if s.get("tablier"):
            a = s["tablier"]
            a2 = ombre(a, 0.85)
            c.rect("face", 1, 3, 6, 11, a)
            c.rect("face", 1, 3, 1, 11, a2)
            c.rect("face", 6, 3, 6, 11, a2)
            c.rect("face", 2, 2, 5, 2, a)
            c.pose("face", 2, 1, a)
            c.pose("face", 5, 1, a)
            for (x, y) in ((2, 6), (5, 7), (3, 10), (4, 5)):
                c.pose("face", x, y, ombre(a, 0.7))
            if s.get("poches"):
                c.rect("face", 2, 8, 5, 9, ombre(a, 0.88))
                c.rect("face", 2, 8, 5, 8, ombre(a, 0.7))
        # galon / bande centrale
        if s.get("bande"):
            b, bw = s["bande"]
            xs = (3, 4) if bw == 2 else (3,)
            for x in xs:
                c.rect("face", x, 1, x, 11, b)
        # broderie / embleme
        if s.get("embleme"):
            s["embleme"](self)
        # ----- bras
        for bras, manche in ((self.bras_d, self.manche_d), (self.bras_g, self.manche_g)):
            bras.tout(t)
            for f in ("face", "dos"):
                bras.rect(f, 0, 0, 0, 11, t2)
            bras.rect("droite", 0, 0, 0, 11, t2)
            roule = s.get("manches_roulees")
            if roule:
                bras.rect("face", 0, 6, 3, 11, peau)
                bras.rect("dos", 0, 6, 3, 11, peau)
                bras.rect("droite", 0, 6, 3, 11, ombre(peau, 0.9))
                bras.rect("gauche", 0, 6, 3, 11, ombre(peau, 0.9))
                bras.rect("bas", 0, 0, 3, 3, peau)
                bras.rect("face", 0, 5, 3, 5, ombre(t, 1.15))
                bras.rect("dos", 0, 5, 3, 5, ombre(t, 1.15))
                bras.rect("droite", 0, 5, 3, 5, ombre(t, 1.15))
                bras.rect("gauche", 0, 5, 3, 5, ombre(t, 1.15))
            else:
                bras.rect("bas", 0, 0, 3, 3, peau if not s.get("gants") else s["gants"])
                bras.rect("face", 0, 10, 3, 11, s.get("poignets", peau if not s.get("gants") else s["gants"]))
                bras.rect("dos", 0, 10, 3, 11, s.get("poignets", peau if not s.get("gants") else s["gants"]))
                bras.rect("droite", 0, 10, 3, 11, s.get("poignets", peau if not s.get("gants") else s["gants"]))
                bras.rect("gauche", 0, 10, 3, 11, s.get("poignets", peau if not s.get("gants") else s["gants"]))
            bras.rect("haut", 0, 0, 3, 3, t3)
            # épaule
            bras.rect("face", 0, 0, 3, 0, ombre(t, 1.12))
        # bagues du joaillier : quelques pixels de gemmes sur la main
        for (g, x, y) in s.get("bagues", ()):
            self.bras_d.pose("face", x, y, g)
            self.bras_g.pose("face", x, y, g)
        # ----- jambes
        p = s["pantalon"]
        p2 = ombre(p, 0.82)
        for jambe in (self.jambe_d, self.jambe_g):
            jambe.tout(p)
            for f in ("face", "dos"):
                jambe.rect(f, 0, 0, 0, 11, p2)
            jambe.rect("droite", 0, 0, 0, 11, p2)
            jambe.rect("bas", 0, 0, 3, 3, ombre(s["bottes"], 0.8))
            bt = s["bottes"]
            jambe.rect("face", 0, 9, 3, 11, bt)
            jambe.rect("dos", 0, 9, 3, 11, bt)
            jambe.rect("droite", 0, 9, 3, 11, bt)
            jambe.rect("gauche", 0, 9, 3, 11, bt)
            jambe.rect("face", 0, 9, 3, 9, ombre(bt, 1.35))
            jambe.rect("dos", 0, 9, 3, 9, ombre(bt, 1.35))
            jambe.rect("droite", 0, 9, 3, 9, ombre(bt, 1.35))
            jambe.rect("gauche", 0, 9, 3, 9, ombre(bt, 1.35))
            jambe.pose("face", 1, 11, ombre(bt, 0.7))
            jambe.pose("face", 2, 11, ombre(bt, 0.7))
        # ----- couches par-dessus
        robe = s.get("robe")
        if robe:
            r = robe
            r2 = ombre(r, 0.8)
            for pant in (self.pantalon_d, self.pantalon_g):
                for f in ("droite", "face", "gauche", "dos"):
                    pant.rect(f, 0, 0, 3, 8, r)
                    pant.rect(f, 0, 0, 0, 8, r2)
                    pant.rect(f, 0, 8, 3, 8, s.get("ourlet", ombre(r, 1.35)))
                pant.rect("haut", 0, 0, 3, 3, r)
            vest = self.veste
            for f in ("droite", "face", "gauche", "dos"):
                x0, y0, fw, fh = vest.faces[f]
                vest.rect(f, 0, 0, fw - 1, 11, None)
            for f in ("droite", "face", "gauche", "dos"):
                x0, y0, fw, fh = vest.faces[f]
                vest.rect(f, 0, 9, fw - 1, 11, r)
                vest.rect(f, 0, 11, fw - 1, 11, s.get("ourlet", ombre(r, 1.35)))
        if s.get("manteau_dos"):
            # sac ou besace sur le dos (couche du torse)
            sac, sac2 = s["manteau_dos"]
            self.veste.rect("dos", 0, 1, 7, 9, sac)
            self.veste.rect("dos", 0, 1, 7, 1, sac2)
            self.veste.rect("dos", 3, 3, 4, 4, sac2)
            self.veste.rect("dos", 0, 9, 7, 9, sac2)
            self.veste.rect("droite", 0, 1, 3, 9, sac)
            self.veste.rect("gauche", 0, 1, 3, 9, sac)
            self.veste.rect("bas", 0, 0, 7, 3, sac2)
            self.veste.rect("haut", 0, 0, 7, 3, sac2)
        if s.get("bandoulière"):
            b, f_ = s["bandoulière"]
            # lanière de cuir en diagonale sur le torse, avec des fioles
            for i in range(10):
                x = 1 + (i * 6) // 9
                self.veste.pose("face", x, 1 + i, b)
                self.veste.pose("face", x + 1, 1 + i, b) if i % 2 == 0 else None
            for i, col in enumerate(f_):
                x = 1 + ((3 + 2 * i) * 6) // 9
                self.veste.pose("face", min(6, x + 1), 4 + 2 * i, col)
                self.veste.pose("face", min(6, x + 1), 5 + 2 * i, ombre(col, 0.8))
        if s.get("chaine"):
            ch = s["chaine"]
            for (x, y) in ((1, 2), (6, 2), (2, 3), (5, 3), (3, 4), (4, 4)):
                self.veste.pose("face", x, y, ch)
            self.veste.pose("face", 3, 5, ch)
            self.veste.pose("face", 4, 5, ch)

    def dessiner(self):
        self.tenue()
        self.visage()
        self.coiffe()
        return self.img


# ============================================================ les vendeurs
CUIR = rgb("#6b4a2b")
OR = rgb("#e3c05a")

PEAU_CLAIRE = rgb("#f0c7a3")
PEAU_HALEE = rgb("#d9a477")
PEAU_BRUNE = rgb("#a86f47")
PEAU_FONCEE = rgb("#7a4a2d")
PEAU_PALE = rgb("#f5d9c2")


def embleme_croissant(p):
    c = p.corps
    jaune = rgb("#f2cb4a")
    for (x, y) in ((2, 4), (3, 3), (4, 3), (5, 4), (2, 5), (2, 6), (3, 7), (4, 7), (5, 6)):
        c.pose("face", x, y, jaune)


def embleme_etoiles(p):
    c = p.corps
    or_ = rgb("#ffe27a")
    for (x, y) in ((2, 3), (5, 5), (3, 8), (4, 2), (1, 6)):
        c.pose("face", x, y, or_)
    for (x, y) in ((2, 2), (1, 3), (3, 3), (2, 4)):
        c.pose("face", x, y, ombre(or_, 0.75))


def embleme_runes(p):
    c = p.corps
    cyan = rgb("#7fe8f2")
    for (x, y) in ((2, 3), (2, 4), (3, 4), (5, 3), (5, 5), (4, 6), (3, 7), (3, 8), (5, 8), (2, 9)):
        c.pose("face", x, y, cyan)
    for x in range(1, 7):
        c.pose("face", x, 11, cyan) if x % 2 else None


def embleme_balance(p):
    c = p.corps
    for (x, y) in ((3, 3), (4, 3), (3, 4), (4, 4), (1, 5), (2, 5), (5, 5), (6, 5), (1, 6), (6, 6), (1, 7), (6, 7)):
        c.pose("face", x, y, OR)


def embleme_enclume(p):
    c = p.corps
    acier = rgb("#9aa3ad")
    for (x, y) in ((2, 5), (3, 5), (4, 5), (5, 5), (3, 6), (4, 6), (3, 7), (4, 7), (2, 8), (3, 8), (4, 8), (5, 8)):
        c.pose("face", x, y, acier)


def embleme_rayures(p):
    c = p.corps
    for y in range(1, 12):
        for x in (1, 3, 5):
            c.pose("face", x, y, rgb("#f6efe0"))


def embleme_vestes(p):
    c = p.corps
    for x in (3, 4):
        c.rect("face", x, 2, x, 7, rgb("#f6efe0"))
    for y in (2, 4, 6):
        c.pose("face", 2, y, OR)
        c.pose("face", 5, y, OR)


def embleme_tabard(p):
    """Tabard à l'impériale : moitié rouge, moitié bleue, croissant jaune au centre (le crieur)."""
    c = p.corps
    rouge, bleu = rgb("#b5322e"), rgb("#2c4a8a")
    for y in range(0, 12):
        for x in range(0, 8):
            c.pose("face", x, y, rouge if x < 4 else bleu)
    for x in (0, 7):
        c.rect("face", x, 0, x, 11, ombre(rouge if x < 4 else bleu, 0.78))
    for y in range(0, 12):
        c.pose("face", 3, y, ombre(rouge, 0.9))
        c.pose("face", 4, y, ombre(bleu, 0.9))
    for (x, y) in ((2, 4), (3, 3), (4, 3), (5, 4), (2, 5), (2, 6), (3, 7), (4, 7), (5, 6)):
        c.pose("face", x, y, rgb("#f2cb4a"))
    c.rect("face", 0, 11, 7, 11, rgb("#f2cb4a"))


VENDEURS = {
    "armurier": dict(
        peau=PEAU_HALEE, cheveux=rgb("#2c211b"), coiffure="court", barbe=(rgb("#2c211b"), "pleine"),
        tunique=rgb("#6c7482"), pantalon=rgb("#3b3b44"), bottes=rgb("#2a1d14"), tablier=rgb("#5b3b22"), poches=True,
        ceinture=rgb("#2a1d14"), manches_roulees=True, gants=None, embleme=None,
        coiffe=None, col=rgb("#8d95a3"),
    ),
    "mage": dict(
        peau=PEAU_PALE, cheveux=rgb("#e8e8ee"), coiffure="long", barbe=(rgb("#e8e8ee"), "longue"), yeux=rgb("#6a4bd1"),
        tunique=rgb("#4a2b86"), pantalon=rgb("#2f1a5a"), bottes=rgb("#2a1a3d"), robe=rgb("#4a2b86"), ourlet=rgb("#e8c35a"),
        ceinture=rgb("#e8c35a"), boucle=rgb("#8fe5ff"), poignets=rgb("#e8c35a"), col=rgb("#7a55c4"),
        embleme=embleme_etoiles, coiffe=("sorcier", rgb("#4a2b86"), rgb("#e8c35a")),
    ),
    "enchanteur": dict(
        peau=PEAU_CLAIRE, cheveux=rgb("#f0f0f0"), coiffure="mi_long", sourcils=rgb("#bdbdc8"), yeux=rgb("#2fb4a8"),
        barbe=(rgb("#f0f0f0"), "moustache_fine"),
        tunique=rgb("#1f5f6b"), pantalon=rgb("#173f47"), bottes=rgb("#2a1d14"), robe=rgb("#1f5f6b"), ourlet=rgb("#7fe8f2"),
        ceinture=rgb("#c9a43f"), boucle=rgb("#7fe8f2"), poignets=rgb("#c9a43f"), col=rgb("#2f8a99"),
        embleme=embleme_runes, coiffe=("capuche", rgb("#1f5f6b"), rgb("#7fe8f2")),
    ),
    "apothicaire": dict(
        peau=PEAU_CLAIRE, joues=rgb("#e69a8a"), cheveux=rgb("#b5532a"), coiffure="ebouriffe", yeux=rgb("#4f8a3a"),
        barbe=(rgb("#b5532a"), "moustache_fine"), lunettes=("rondes", rgb("#c9a43f")),
        tunique=rgb("#8a5a34"), pantalon=rgb("#4a3a2a"), bottes=rgb("#2a1d14"), tablier=rgb("#4f7d3a"), poches=True,
        ceinture=rgb("#2a1d14"), bandoulière=(rgb("#5b3b22"), (rgb("#d8453a"), rgb("#4aa8e8"), rgb("#8fd14f"))),
        manches_roulees=True, coiffe=("casquette", rgb("#6b8f3a"), rgb("#4f7d3a")), col=rgb("#a87445"),
    ),
    "marchand_bazar": dict(
        peau=PEAU_BRUNE, cheveux=rgb("#1a1410"), coiffure="court", barbe=(rgb("#1a1410"), "moustache"), yeux=rgb("#3a2a1a"),
        sourcils=rgb("#1a1410"), tunique=rgb("#d9822b"), pantalon=rgb("#2b6a8c"), bottes=rgb("#5b3b22"),
        ceinture=rgb("#2b6a8c"), boucle=OR, poignets=rgb("#f0d34a"), embleme=embleme_rayures, col=rgb("#f0d34a"),
        coiffe=("turban", rgb("#e8d9b8"), rgb("#c9a43f")), manteau_dos=(rgb("#6b4a2b"), rgb("#8a6238")),
    ),
    "joaillier": dict(
        peau=PEAU_CLAIRE, cheveux=rgb("#15110e"), coiffure="gomina", yeux=rgb("#3a5a3a"), barbe=(rgb("#15110e"), "moustache_fine"),
        lunettes=("monocle", OR),
        tunique=rgb("#6b1f2e"), pantalon=rgb("#1d1a22"), bottes=rgb("#15110e"), ceinture=rgb("#15110e"), boucle=OR,
        poignets=rgb("#f6efe0"), col=rgb("#f6efe0"), embleme=embleme_vestes, chaine=OR,
        bagues=((rgb("#d83a5a"), 0, 11), (rgb("#4aa8e8"), 2, 11), (rgb("#6be08f"), 1, 11)),
        coiffe=("melon", rgb("#15110e"), rgb("#c9a43f")),
    ),
    "aubergiste": dict(
        peau=PEAU_HALEE, joues=rgb("#e08a7a"), cheveux=rgb("#9a5a2a"), coiffure="chauve", barbe=(rgb("#9a5a2a"), "moustache"),
        yeux=rgb("#6b4a2b"), tunique=rgb("#efe6d2"), pantalon=rgb("#5b3b22"), bottes=rgb("#2a1d14"), tablier=rgb("#f6f1e4"),
        poches=True, ceinture=rgb("#5b3b22"), manches_roulees=True, col=rgb("#f6f1e4"), coiffe=None,
    ),
    "banquier": dict(
        peau=PEAU_PALE, cheveux=rgb("#b9b9c4"), coiffure="gomina", sourcils=rgb("#8a8a96"), yeux=rgb("#5a6a8a"),
        barbe=(rgb("#b9b9c4"), "moustache_fine"), lunettes=("rondes", rgb("#c9a43f")),
        tunique=rgb("#1c2740"), pantalon=rgb("#14192b"), bottes=rgb("#0f0f14"), ceinture=rgb("#c9a43f"), boucle=OR,
        poignets=rgb("#f6efe0"), col=rgb("#f6efe0"), embleme=embleme_balance, chaine=OR, bande=(rgb("#c9a43f"), 1),
        coiffe=("melon", rgb("#14192b"), rgb("#c9a43f")),
    ),
    "crieur_marche": dict(
        peau=PEAU_CLAIRE, joues=rgb("#e69a8a"), cheveux=rgb("#c8742a"), coiffure="court", barbe=(rgb("#c8742a"), "pleine"),
        yeux=rgb("#3b5b8c"), tunique=rgb("#b5322e"), pantalon=rgb("#2c4a8a"), bottes=rgb("#2a1d14"), ceinture=rgb("#2a1d14"),
        boucle=OR, poignets=rgb("#f2cb4a"), embleme=embleme_tabard, col=rgb("#f6efe0"),
        coiffe=("tricorne", rgb("#2c4a8a"), rgb("#f2cb4a")),
    ),
    "colporteur": dict(
        peau=PEAU_HALEE, cheveux=rgb("#5b4a3a"), coiffure="ebouriffe", barbe=(rgb("#5b4a3a"), "moustache"), yeux=rgb("#4f6a3a"),
        tunique=rgb("#6b5a3a"), pantalon=rgb("#3b4a3a"), bottes=rgb("#2a1d14"), ceinture=rgb("#2a1d14"), poignets=rgb("#8a7248"),
        col=rgb("#8a7248"), coiffe=("large", rgb("#4f6a3a"), rgb("#3a4f2a")), manteau_dos=(rgb("#8a6238"), rgb("#5b3b22")),
        tablier=None,
    ),
}


def apercu(images):
    """Une planche : chaque vendeur de face et de dos, agrandi 6 fois."""
    echelle = 6
    cellule_w, cellule_h = 20 * echelle, 34 * echelle
    planche = Image.new("RGBA", (cellule_w * len(images), cellule_h), (233, 224, 205, 255))
    for i, (nom, skin) in enumerate(images.items()):
        for face_dos in (0, 1):
            figure = Image.new("RGBA", (10, 32), (0, 0, 0, 0))
            tete = skin.crop((8, 8, 16, 16)) if face_dos == 0 else skin.crop((24, 8, 32, 16))
            chap = skin.crop((40, 8, 48, 16)) if face_dos == 0 else skin.crop((56, 8, 64, 16))
            corps = skin.crop((20, 20, 28, 32)) if face_dos == 0 else skin.crop((32, 20, 40, 32))
            veste = skin.crop((20, 36, 28, 48)) if face_dos == 0 else skin.crop((32, 36, 40, 48))
            bras_d = skin.crop((44, 20, 48, 32)) if face_dos == 0 else skin.crop((52, 20, 56, 32))
            bras_g = skin.crop((36, 52, 40, 64)) if face_dos == 0 else skin.crop((44, 52, 48, 64))
            jambe_d = skin.crop((4, 20, 8, 32)) if face_dos == 0 else skin.crop((12, 20, 16, 32))
            jambe_g = skin.crop((20, 52, 24, 64)) if face_dos == 0 else skin.crop((28, 52, 32, 64))
            pant_d = skin.crop((4, 36, 8, 48)) if face_dos == 0 else skin.crop((12, 36, 16, 48))
            pant_g = skin.crop((4, 52, 8, 64)) if face_dos == 0 else skin.crop((12, 52, 16, 64))
            m_d = skin.crop((44, 36, 48, 48)) if face_dos == 0 else skin.crop((52, 36, 56, 48))
            m_g = skin.crop((52, 52, 56, 64)) if face_dos == 0 else skin.crop((60, 52, 64, 64))
            if face_dos == 0:
                figure.paste(bras_d, (0, 8), bras_d)
                figure.paste(bras_g, (6, 8), bras_g)
                figure.paste(jambe_d, (1, 20), jambe_d)
                figure.paste(jambe_g, (5, 20), jambe_g)
            else:
                figure.paste(bras_g, (0, 8), bras_g)
                figure.paste(bras_d, (6, 8), bras_d)
                figure.paste(jambe_g, (1, 20), jambe_g)
                figure.paste(jambe_d, (5, 20), jambe_d)
            figure.paste(corps, (1, 8), corps)
            figure.paste(tete, (1, 0), tete)
            figure.paste(veste, (1, 8), veste)
            figure.paste(chap, (1, 0), chap)
            figure.paste(pant_d, (1, 20), pant_d)
            figure.paste(pant_g, (5, 20), pant_g)
            figure.paste(m_d, (0, 8), m_d)
            figure.paste(m_g, (6, 8), m_g)
            grand = figure.resize((10 * echelle, 32 * echelle), Image.NEAREST)
            planche.paste(grand, (i * cellule_w + face_dos * 10 * echelle, echelle), grand)
    return planche


def main():
    os.makedirs(JEU, exist_ok=True)
    images = {}
    for nom, spec in VENDEURS.items():
        # `embleme` et `embleme` : le dictionnaire accepte les deux écritures
        if "embleme" in spec and "embleme" not in spec:
            spec["embleme"] = spec.pop("embleme")
        if spec.get("embleme") is None:
            spec.pop("embleme", None)
        perso = Perso(nom, **spec)
        image = perso.dessiner()
        images[nom] = image
        image.save(os.path.join(ICI, nom + ".png"))
        image.save(os.path.join(JEU, nom + ".png"))
        print("écrit", nom)
    apercu(images).save(os.path.join(ICI, "apercu.png"))


if __name__ == "__main__":
    sys.exit(main())
