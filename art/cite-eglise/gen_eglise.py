"""Génère les blocs de l'église et de la salle des portails (textures, modèles Java Block, sources .bbmodel, blockstates, loot, traductions).

Usage : python art/cite-eglise/gen_eglise.py
Les blocs sont décrits ici ; les cubes et les helpers de texture viennent du kit (art/cite-kit). Relancer le script est idempotent.
Les fichiers générés (assets/interregne/blockstates|models|textures, data/interregne/loot_table/blocks) ne se retouchent pas à la main :
on modifie ce fichier, ou on ouvre le .bbmodel de art/cite-eglise/bbmodel/ dans Blockbench pour l'apparence puis on le ré-exporte.
"""
import json
import math
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(HERE, "..", "cite-kit"))
import gen_kit  # noqa: E402  (réutilise le format .bbmodel / modèle Java Block du kit)
import kit_textures as kt  # noqa: E402
from kit_models import C  # noqa: E402

ROOT = os.path.abspath(os.path.join(HERE, "..", ".."))
RES = os.path.join(ROOT, "mod", "src", "main", "resources")
ASSETS = os.path.join(RES, "assets", "interregne")
DATA = os.path.join(RES, "data", "interregne")
BB = os.path.join(HERE, "bbmodel")
MOD_ID = "interregne"
TAB_TITLE = "Église et portails"

hexc, new, rect, px, shade = kt.hexc, kt.new, kt.rect, kt.px, kt.shade


# --- textures ------------------------------------------------------------------------
def portail(dark, mid, bright, frame):
    """Voile d'énergie qui tourne : les bandes sont des sinus entiers en 16 px, donc le motif se raccorde d'un bloc à l'autre."""
    im = new()
    t = 2 * math.pi * frame / 8
    for y in range(16):
        for x in range(16):
            a = math.sin(2 * math.pi * (x + y) / 16 + t) + math.sin(2 * math.pi * (2 * x - y) / 16 - 2 * t)
            b = math.sin(2 * math.pi * (x - 2 * y) / 16 + t)
            v = (a + b) / 3.0
            if v > 0.45:
                col = bright
            elif v > -0.1:
                col = mid
            else:
                col = dark
            im.putpixel((x, y), (col[0], col[1], col[2], 235 if v > 0.45 else 190 if v > -0.1 else 150))
    for k in range(5):
        sx = (frame * 5 + k * 7) % 16
        sy = (k * 11 + frame * 3) % 16
        px(im, sx, sy, (255, 255, 255, 255))
    return im


def portail_frames(dark, mid, bright):
    return [portail(dark, mid, bright, f) for f in range(8)]


def pierre_runique():
    im = kt.pierre_bricks(kt.STONE_D, kt.STONE, shade(kt.STONE_D, 0.8), kt.IRON_D)
    glow, glow_l = hexc('4fd8e8'), hexc('b8f4ff')
    for y in range(3, 13):
        px(im, 7, y, glow); px(im, 8, y, glow)
    for k in range(4):
        px(im, 5 + k, 3 + k, glow); px(im, 10 - k, 3 + k, glow)
        px(im, 5 + k, 12 - k, glow); px(im, 10 - k, 12 - k, glow)
    px(im, 7, 7, glow_l); px(im, 8, 8, glow_l); px(im, 7, 3, glow_l); px(im, 8, 12, glow_l)
    return im


def vitrail(tone_a, tone_b, edge):
    """Verre au plomb en losanges de deux tons : le plomb est opaque, le verre laisse passer la lumière."""
    lead = (0x2c, 0x2e, 0x34, 255)
    im = new()
    for y in range(16):
        for x in range(16):
            u, v = (x + y), (x - y + 16)
            if x in (0, 15) or y in (0, 15) or u % 8 == 0 or v % 8 == 0:
                im.putpixel((x, y), lead)
                continue
            cell = (u // 8 + v // 8) % 2
            col = tone_a if cell == 0 else tone_b
            if (x * 3 + y * 5) % 13 == 0:
                col = edge
            im.putpixel((x, y), (col[0], col[1], col[2], 225))
    return im


def cadran():
    im = new(kt.STONE)
    gold, gold_l, gold_d = kt.GOLD, kt.GOLD_L, kt.GOLD_D
    ink = hexc('2a1e18')
    cx = cy = 7.5
    for y in range(16):
        for x in range(16):
            d = math.hypot(x - cx, y - cy)
            if d <= 7.6:
                im.putpixel((x, y), gold_d if d > 6.4 else gold_l if d > 5.9 else kt.CREAM_L)
            elif (x + y) % 5 == 0:
                im.putpixel((x, y), kt.STONE_D)
    for (mx, my) in ((7, 2), (8, 2), (7, 13), (8, 13), (2, 7), (2, 8), (13, 7), (13, 8)):
        px(im, mx, my, ink)
    for (mx, my) in ((11, 3), (12, 4), (4, 3), (3, 4), (3, 11), (4, 12), (12, 11), (11, 12)):
        px(im, mx, my, shade(ink, 1.6))
    # 10 h 10 : l'aiguille des heures vers 10 h, celle des minutes vers 2 h
    for k in range(4):
        px(im, 7 - k, 7 - k, ink)
    for k in range(6):
        px(im, 8 + k // 2, 7 - k, ink)
    px(im, 7, 7, gold); px(im, 8, 8, gold); px(im, 7, 8, gold); px(im, 8, 7, gold)
    return im


def tableau():
    im = new(hexc('b89258'))
    dark = kt.DWOOD
    rect(im, 0, 0, 16, 1, dark); rect(im, 0, 15, 16, 1, dark); rect(im, 0, 0, 1, 16, dark); rect(im, 15, 0, 1, 16, dark)
    for (x, y) in ((3, 3), (7, 5), (11, 9), (5, 11)):
        px(im, x, y, hexc('a07840'))
    notes = [(2, 2, 5, 6, kt.CREAM_L), (8, 2, 6, 4, hexc('f0e2b0')), (2, 9, 5, 5, hexc('ead8a4')), (9, 8, 5, 6, kt.CREAM_L)]
    for (x, y, w_, h_, col) in notes:
        rect(im, x, y, w_, h_, col)
        for r in range(1, h_ - 1, 2):
            rect(im, x + 1, y + r, w_ - 2, 1, hexc('8c7a52'))
        px(im, x + w_ // 2, y, kt.RED_L)
    return im


def parchemin():
    im = new(kt.CREAM_L)
    for r in range(2, 14, 3):
        rect(im, 2, r, 12, 1, hexc('8c7a52'))
    rect(im, 0, 0, 16, 1, hexc('c8b888')); rect(im, 0, 15, 16, 1, hexc('c8b888'))
    return im


def all_textures():
    t = {}
    t['eglise_portail_arene'] = portail_frames(hexc('8c2418'), hexc('e8742c'), hexc('ffd870'))
    t['eglise_portail_donjon'] = portail_frames(hexc('2c1c5c'), hexc('7a46d0'), hexc('8cf0e8'))
    t['eglise_pierre_runique'] = pierre_runique()
    t['eglise_vitrail_bleu'] = vitrail(hexc('2850c0'), hexc('4c86e4'), hexc('a8d0ff'))
    t['eglise_vitrail_rouge'] = vitrail(hexc('b82424'), hexc('e0603c'), hexc('ffb090'))
    t['eglise_vitrail_or'] = vitrail(hexc('d8a020'), hexc('f4d860'), hexc('fff4b0'))
    t['eglise_vitrail_vert'] = vitrail(hexc('2c8c44'), hexc('5cc064'), hexc('b4f4b0'))
    t['eglise_vitrail_violet'] = vitrail(hexc('7a38b8'), hexc('a468e0'), hexc('dcb8ff'))
    t['eglise_cadran'] = cadran()
    t['eglise_tableau'] = tableau()
    t['eglise_parchemin'] = parchemin()
    return t


TEXTURES = all_textures()
gen_kit.TEXTURES.update(TEXTURES)

# --- blocs ---------------------------------------------------------------------------
BLOCKS = []


def add(id, nom, kind, cubes, **kw):
    b = dict(id=id, name=nom, kind=kind, role="", orient="non", cubes=cubes, tex=None, base=None, light=0, sound="stone", hardness=2.0, hitbox=None,
             cutout=False, render="solid")
    b.update(kw)
    BLOCKS.append(b)


def plane(tex):
    return [C((0, 0, 7), (16, 16, 9), tex)]


add("portail_surface", "Surface de portail", "portail", plane("eglise_portail_arene"), light=11, hardness=-1, render="translucent",
    hitbox=[(0, 0, 7, 16, 16, 9)])
add("pierre_runique", "Pierre runique", "full", [C((0, 0, 0), (16, 16, 16), "eglise_pierre_runique")], light=6, hardness=3.0)
for key, nom in (("bleu", "bleu"), ("rouge", "rouge"), ("or", "doré"), ("vert", "vert"), ("violet", "violet")):
    add("vitrail_" + key, "Vitrail " + nom, "full", [C((0, 0, 0), (16, 16, 16), "eglise_vitrail_" + key)], light=7, hardness=0.8, sound="glass", render="translucent")
add("cadran_horloge", "Cadran d'horloge", "facing",
    [C((0, 0, 12), (16, 16, 16), "kit_pierre_claire", faces={"north": ("eglise_cadran", None)})], light=3, hardness=2.0,
    hitbox=[(0, 0, 12, 16, 16, 16)])
add("tableau_groupes", "Tableau des groupes", "facing",
    [C((0, 0, 13), (16, 16, 16), "kit_bois_sombre", faces={"north": ("eglise_tableau", None)}),
     C((2, 9, 12.4), (7, 14, 13), "eglise_parchemin", hit=False), C((9, 3, 12.4), (14, 8, 13), "eglise_parchemin", hit=False),
     C((0, 15, 11), (16, 16, 16), "kit_bois_sombre")],
    light=0, hardness=1.5, sound="wood", hitbox=[(0, 0, 11, 16, 16, 16)])

# Modèles refaits dans Blockbench (art/cite-kit/blockbench-scripts/build4.js, sources dans art/cite-kit/bbmodel) : ce script ne les écrit plus
BLOCKBENCH = {"cadran_horloge", "tableau_groupes"}

YROT = {"north": 0, "east": 90, "south": 180, "west": 270}


def blockstate(b):
    mid = lambda n: f"{MOD_ID}:block/{n}"
    if b["kind"] == "portail":
        v = {}
        for axis, y in (("x", 0), ("z", 90)):
            for i in range(10):
                model = mid("portail_arene" if i < 7 else "portail_donjon")
                v[f"axis={axis},portail={i}"] = {"model": model} if y == 0 else {"model": model, "y": y}
        return {"variants": v}
    if b["kind"] == "facing":
        return {"variants": {f"facing={d}": ({"model": mid(b["id"])} if y == 0 else {"model": mid(b["id"]), "y": y}) for d, y in YROT.items()}}
    return {"variants": {"": {"model": mid(b["id"])}}}


def models(b):
    out = {}
    if b["kind"] == "portail":
        for name, tex in (("portail_arene", "eglise_portail_arene"), ("portail_donjon", "eglise_portail_donjon")):
            m = gen_kit.model_json(dict(b, cubes=plane(tex)))
            m["render_type"] = "minecraft:translucent"
            out[name] = m
        return out
    m = gen_kit.model_json(b)
    if b["render"] == "translucent":
        m["render_type"] = "minecraft:translucent"
    out[b["id"]] = m
    return out


def loot(b):
    if b["hardness"] < 0:
        return None
    return {"type": "minecraft:block", "pools": [{"rolls": 1, "bonus_rolls": 0, "conditions": [{"condition": "minecraft:survives_explosion"}],
                                                  "entries": [{"type": "minecraft:item", "name": f"{MOD_ID}:{b['id']}"}]}]}


def write_all():
    base = os.path.join(ASSETS, "textures", "block")
    os.makedirs(base, exist_ok=True)
    from PIL import Image
    for name, img in TEXTURES.items():
        path = os.path.join(base, name + ".png")
        if isinstance(img, list):
            sheet = Image.new("RGBA", (16, 16 * len(img)), (0, 0, 0, 0))
            for i, f in enumerate(img):
                sheet.paste(f, (0, 16 * i))
            sheet.save(path)
            gen_kit.wj(path + ".mcmeta", {"animation": {"frametime": 3, "interpolate": True}})
        else:
            img.save(path)
    entries = []
    for b in BLOCKS:
        bid = b["id"]
        gen_kit.wj(os.path.join(ASSETS, "blockstates", bid + ".json"), blockstate(b))
        ms = {} if bid in BLOCKBENCH else models(b)
        for n, m in ms.items():
            gen_kit.wj(os.path.join(ASSETS, "models", "block", n + ".json"), m)
        item_model = "portail_arene" if bid == "portail_surface" else bid
        gen_kit.wj(os.path.join(ASSETS, "models", "item", bid + ".json"), {"parent": f"{MOD_ID}:block/{item_model}"})
        if bid not in BLOCKBENCH:
            gen_kit.wj(os.path.join(BB, bid + ".bbmodel"), gen_kit.bbmodel(b))
        lt = loot(b)
        if lt:
            gen_kit.wj(os.path.join(DATA, "loot_table", "blocks", bid + ".json"), lt)
        entries.append(bid)
    write_lang()
    print(len(BLOCKS), "blocs,", len(TEXTURES), "textures")


def write_lang():
    p = os.path.join(ASSETS, "lang", "fr_fr.json")
    raw = open(p, encoding="utf-8", newline="").read()
    keys = {f"block.{MOD_ID}.{b['id']}": b["name"] for b in BLOCKS}
    keys["itemGroup.interregne.cite_eglise"] = TAB_TITLE
    lines = raw.split("\r\n")
    kept = [l for l in lines if not any(l.lstrip().startswith(f'"{k}"') for k in keys)]
    anchor = next(i for i, l in enumerate(kept) if l.lstrip().startswith('"itemGroup.interregne.cite_kit"'))
    new_lines = [f'  {json.dumps(k)}: {json.dumps(v, ensure_ascii=False)},' for k, v in keys.items()]
    kept[anchor + 1:anchor + 1] = new_lines
    out = "\r\n".join(kept)
    json.loads(out)
    with open(p, "w", encoding="utf-8", newline="") as f:
        f.write(out)


if __name__ == "__main__":
    write_all()
