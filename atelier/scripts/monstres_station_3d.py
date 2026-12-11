# [claude-build]
"""monstres_station_3d.py - fait des modeles du dossier (atelier/docs/donjon_station/refonte/modeles/monstres/) les modeles animes de
l'anguille des conduites et du crabe de rouille, dans atelier/modeles/station/ (la source ensuite, retouchable dans Blockbench) :
un os « racine », des os par partie qui bouge, et les animations (Blockbench) que bbmodel_vers_java.py traduit pour le mod.
Comme le baigneur noye. A ne relancer que pour repartir du dossier (ecrase les retouches Blockbench).
  python atelier/scripts/monstres_station_3d.py"""
import base64
import copy
import io
import json
import math
import uuid
from pathlib import Path

from PIL import Image

RACINE = Path(__file__).resolve().parents[2]
DOSSIER = RACINE / "atelier/docs/donjon_station/refonte/modeles/monstres"
SORTIE = RACINE / "atelier/modeles/station"
TEXTURES = RACINE / "atelier/donjon/arene/src/main/resources/assets/donjon/textures/entity"
GRAINE = uuid.UUID("6b1d8a52-3c1e-4f0a-9d7e-5a0c2b9e7f11")


def uid(*parts):
    return str(uuid.uuid5(GRAINE, "/".join(str(p) for p in parts)))


def groupe(nom, origine, enfants, modele):
    return {"name": nom, "origin": list(origine), "rotation": [0, 0, 0], "color": 0, "uuid": uid(modele, "os", nom), "export": True,
            "isOpen": True, "locked": False, "visibility": True, "autouv": 0, "children": enfants}


def image_cle(t, rot=None, pos=None):
    return t, rot, pos


def animation(modele, nom, duree, boucle, os_cles, os_uuid):
    """os_cles : {os: [(t, (rx, ry, rz))]} -> animation Blockbench (rotations en degres, interpolation lisse)."""
    animateurs = {}
    for os_, cles in os_cles.items():
        kf = [{"channel": "rotation", "data_points": [{"x": str(round(r[0], 3)), "y": str(round(r[1], 3)), "z": str(round(r[2], 3))}],
               "uuid": uid(modele, nom, os_, i), "time": round(t, 4), "color": -1, "interpolation": "catmullrom"} for i, (t, r) in enumerate(cles)]
        animateurs[os_uuid[os_]] = {"name": os_, "type": "bone", "keyframes": kf}
    return {"uuid": uid(modele, "anim", nom), "name": nom, "loop": "loop" if boucle else "once", "override": False, "length": duree,
            "snapping": 20, "selected": False, "anim_time_update": "", "blend_weight": "", "start_delay": "", "loop_delay": "", "animators": animateurs}


def onde(n, amplitude, phase, axe=1, pas=8, duree=1.0):
    """n cles d'une sinusoide sur une periode, decalee de `phase` (radians), sur l'axe donne."""
    cles = []
    for i in range(pas + 1):
        t = duree * i / pas
        v = amplitude * math.sin(2 * math.pi * i / pas - phase)
        r = [0.0, 0.0, 0.0]
        r[axe] = v
        cles.append((t, tuple(r)))
    return cles


def charger(nom):
    d = json.loads((DOSSIER / f"{nom}.bbmodel").read_text(encoding="utf-8"))
    return d, {e["name"]: e for e in d["elements"]}


def ecrire(d, nom, os_uuid_de):
    d["outliner"] = os_uuid_de
    (SORTIE / f"{nom}.bbmodel").write_text(json.dumps(d, indent=1), encoding="utf-8")


def peindre(d, zone, couleur):
    """Peint une zone de la texture integree (et la copie dans le mod)."""
    t = d["textures"][0]
    img = Image.open(io.BytesIO(base64.b64decode(t["source"].split(",", 1)[1]))).convert("RGBA")
    x0, y0, x1, y1 = zone
    for x in range(x0, x1):
        for y in range(y0, y1):
            img.putpixel((x, y), couleur)
    b = io.BytesIO()
    img.save(b, format="PNG")
    t["source"] = "data:image/png;base64," + base64.b64encode(b.getvalue()).decode()
    return img


def anguille():
    d, el = charger("anguille")
    m = "anguille"
    # la nageoire d'un seul tenant est coupee par anneau, pour onduler avec lui
    nag = el.pop("nageoire")
    d["elements"] = [e for e in d["elements"] if e["name"] != "nageoire"]
    for i in range(6):
        a = el[f"anneau_{i}"]
        z0 = max(nag["from"][2], a["from"][2])
        n = copy.deepcopy(nag)
        n.update(name=f"nageoire_{i}", uuid=uid(m, "el", f"nageoire_{i}"), **{"from": [-0.3, a["to"][1] - 0.2, z0], "to": [0.3, a["to"][1] + 1.2 - i * 0.15, a["to"][2]]})
        d["elements"].append(n)
        el[n["name"]] = n
    # les yeux jaunes, qu'on voit au fond du tuyau (lueur : rendus en pleine lumiere)
    for cote, x in (("g", 1.6), ("d", -2.6)):
        o = copy.deepcopy(el["tete"])
        o.update(name=f"lueur_oeil_{cote}", uuid=uid(m, "el", "oeil", cote), uv_offset=[120, 124], **{"from": [x, 4.5, -17.2], "to": [x + 1, 5.5, -16.2]})
        d["elements"].append(o)
        el[o["name"]] = o
    img = peindre(d, (120, 124, 124, 126), (235, 205, 40, 255))
    img.save(TEXTURES / "anguille.png")
    u = {n: e["uuid"] for n, e in el.items()}
    # une chaine d'os : chaque anneau porte le suivant, l'ondulation s'additionne vers la queue
    seg = None
    for i in range(5, 0, -1):
        enfants = [u[f"anneau_{i}"], u[f"ventre_{i}"], u[f"nageoire_{i}"]] + ([seg] if seg else [])
        seg = groupe(f"seg{i}", (0, 4, el[f"anneau_{i}"]["from"][2]), enfants, m)
    machoire = groupe("machoire", (0, 1.5, -12), [u["machoire"]], m)
    tete = groupe("tete", (0, 4, -11), [u["tete"], u["lueur_oeil_g"], u["lueur_oeil_d"], machoire], m)
    corps = groupe("corps", (0, 4, -11), [u["anneau_0"], u["ventre_0"], u["nageoire_0"], tete, seg], m)
    racine = groupe("racine", (0, 0, 0), [corps], m)
    os_uuid = {}

    def noter(g):
        os_uuid[g["name"]] = g["uuid"]
        for c in g["children"]:
            if isinstance(c, dict):
                noter(c)
    noter(racine)
    nager = {f"seg{i}": onde(i, 9 + i * 2, i * math.pi / 3) for i in range(1, 6)}
    nager["tete"] = onde(0, 6, -math.pi / 3)
    guetter = {f"seg{i}": onde(i, 3 + i, i * math.pi / 3, duree=2.0) for i in range(1, 6)}
    guetter["machoire"] = [(0, (0, 0, 0)), (1.0, (-8, 0, 0)), (2.0, (0, 0, 0))]
    mordre = {"machoire": [(0, (0, 0, 0)), (0.12, (-38, 0, 0)), (0.24, (4, 0, 0)), (0.4, (0, 0, 0))],
              "tete": [(0, (0, 0, 0)), (0.12, (-12, 0, 0)), (0.24, (6, 0, 0)), (0.4, (0, 0, 0))]}
    d["animations"] = [animation(m, "nager", 1.0, True, nager, os_uuid), animation(m, "mordre", 0.4, False, mordre, os_uuid),
                       animation(m, "guetter", 2.0, True, guetter, os_uuid)]
    ecrire(d, m, [racine])


def crabe():
    d, el = charger("crabe_rouille")
    m = "crabe_rouille"
    img = Image.open(io.BytesIO(base64.b64decode(d["textures"][0]["source"].split(",", 1)[1])))
    img.save(TEXTURES / "crabe_rouille.png")
    u = {n: e["uuid"] for n, e in el.items()}
    pinces = []
    for c, x in (("g", 9), ("d", -9)):
        doigt = groupe(f"pince_{c}_doigt", (x, 8, -8), [u[f"pince_{c}_doigt_haut"]], m)
        pinces.append(groupe(f"pince_{c}", (x - (2 if c == "g" else -2), 6, -5), [u[f"pince_{c}_bras"], u[f"pince_{c}_doigt_bas"], doigt], m))
    pattes = [groupe(f"patte_{c}{i}", (7 if c == "g" else -7, 3, el[f"patte_{c}{i}"]["from"][2] + 0.75), [u[f"patte_{c}{i}"]], m)
              for c in "gd" for i in range(3)]
    corps = groupe("corps", (0, 6, 0), [u["carapace"], u["dos"], u["oeil_0"], u["oeil_1"], *pinces], m)
    racine = groupe("racine", (0, 0, 0), [corps, *pattes], m)
    os_uuid = {}

    def noter(g):
        os_uuid[g["name"]] = g["uuid"]
        for c in g["children"]:
            if isinstance(c, dict):
                noter(c)
    noter(racine)
    marcher = {}
    for c in "gd":
        for i in range(3):
            sens = 1 if (i + (c == "d")) % 2 == 0 else -1
            marcher[f"patte_{c}{i}"] = [(t, (0, 0, sens * v)) for t, v in ((0, 0), (0.15, 18), (0.3, 0), (0.45, -18), (0.6, 0))]
    marcher["corps"] = [(t, (0, 0, v)) for t, v in ((0, 0), (0.15, 3), (0.3, 0), (0.45, -3), (0.6, 0))]
    pincer = {f"pince_{c}_doigt": [(0, (0, 0, 0)), (0.15, (28, 0, 0)), (0.3, (-6, 0, 0)), (0.5, (0, 0, 0))] for c in "gd"}
    pincer.update({f"pince_{c}": [(0, (0, 0, 0)), (0.15, (-10, s * 15, 0)), (0.3, (8, -s * 10, 0)), (0.5, (0, 0, 0))] for c, s in (("g", 1), ("d", -1))})
    repos = {f"pince_{c}_doigt": [(0, (0, 0, 0)), (1.0, (10, 0, 0)), (2.0, (0, 0, 0))] for c in "gd"}
    repos["corps"] = [(0, (0, 0, 0)), (1.0, (2, 0, 0)), (2.0, (0, 0, 0))]
    d["animations"] = [animation(m, "marcher", 0.6, True, marcher, os_uuid), animation(m, "pincer", 0.5, False, pincer, os_uuid),
                       animation(m, "repos", 2.0, True, repos, os_uuid)]
    ecrire(d, m, [racine])


if __name__ == "__main__":
    anguille()
    crabe()
    print("ecrit", SORTIE / "anguille.bbmodel", SORTIE / "crabe_rouille.bbmodel")
