"""Génère tout le kit de blocs de la cité (textures, modèles Java Block, sources .bbmodel, blockstates, loot tables, traductions, catalogue lu par le mod, doc).

Usage : python art/cite-kit/gen_kit.py [--preview]
Les modèles sont décrits dans kit_models.py ; ce script écrit les fichiers dans mod/src/main/resources et les sources Blockbench dans art/cite-kit/bbmodel/.
Relancer le script est idempotent.
"""
import base64
import io
import json
import math
import os
import sys
import uuid

from PIL import Image

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import kit_textures
from kit_models import BLOCKS, ALL_FACES, JAVA_BLOCKS

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.abspath(os.path.join(HERE, "..", ".."))
RES = os.path.join(ROOT, "mod", "src", "main", "resources")
ASSETS = os.path.join(RES, "assets", "interregne")
DATA = os.path.join(RES, "data", "interregne")
BB = os.path.join(HERE, "bbmodel")
MOD_ID = "interregne"
TAB_TITLE = "Cité impériale"


def w(path, text):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        f.write(text)


def wj(path, obj):
    w(path, json.dumps(obj, indent=2, ensure_ascii=False) + "\n")


def num(v):
    return int(v) if float(v).is_integer() else round(float(v), 3)


# --- textures ---------------------------------------------------------------------
TEXTURES = kit_textures.all_textures()


BB_TEXTURES = {b["tex"] for b in BLOCKS if b["bb"] and b["tex"]} | {b["tex"] + "_miroir" for b in BLOCKS if b["bb"] and b["kind"] == "mirror"}
# Textures de base encore générées par kit_textures.py : les modèles Blockbench les importent telles quelles (kit_or, kit_armure, icônes d'enseignes...)


def write_textures():
    base = os.path.join(ASSETS, "textures", "block")
    os.makedirs(base, exist_ok=True)
    for name, img in TEXTURES.items():
        if name in BB_TEXTURES:
            continue
        path = os.path.join(base, name + ".png")
        if isinstance(img, list):
            sheet = Image.new("RGBA", (16, 16 * len(img)), (0, 0, 0, 0))
            for i, f in enumerate(img):
                sheet.paste(f, (0, 16 * i))
            sheet.save(path)
            wj(path + ".mcmeta", {"animation": {"frametime": 6, "interpolate": True}})
        else:
            img.save(path)


def texture_png_b64(name):
    img = TEXTURES[name]
    if isinstance(img, list):
        sheet = Image.new("RGBA", (16, 16 * len(img)), (0, 0, 0, 0))
        for i, f in enumerate(img):
            sheet.paste(f, (0, 16 * i))
        img = sheet
    buf = io.BytesIO()
    img.save(buf, "PNG")
    return base64.b64encode(buf.getvalue()).decode()


# --- faces / modèles ----------------------------------------------------------------
def auto_uv(face, f, t):
    x1, y1, z1 = f
    x2, y2, z2 = t
    if face == "north": return [16 - x2, 16 - y2, 16 - x1, 16 - y1]
    if face == "south": return [x1, 16 - y2, x2, 16 - y1]
    if face == "east": return [16 - z2, 16 - y2, 16 - z1, 16 - y1]
    if face == "west": return [z1, 16 - y2, z2, 16 - y1]
    if face == "up": return [x1, z1, x2, z2]
    return [x1, 16 - z2, x2, 16 - z1]


def cube_faces(c):
    res = {}
    for face in ALL_FACES:
        tex, uv = c["faces"].get(face, (c["tex"], None))
        res[face] = (tex, [num(v) for v in (uv or auto_uv(face, c["frm"], c["to"]))])
    return res


def model_json(b):
    cubes = b["cubes"]
    textures = {}
    for c in cubes:
        for face in ALL_FACES:
            tex = c["faces"].get(face, (c["tex"], None))[0]
            textures[tex] = f"{MOD_ID}:block/{tex}"
    textures["particle"] = f"{MOD_ID}:block/{cubes[0]['tex']}"
    elements = []
    for c in cubes:
        e = {"from": [num(v) for v in c["frm"]], "to": [num(v) for v in c["to"]]}
        if c["rot"]:
            axis, angle, origin = c["rot"]
            e["rotation"] = {"angle": angle, "axis": axis, "origin": [num(v) for v in origin]}
        e["faces"] = {face: {"uv": uv, "texture": "#" + tex} for face, (tex, uv) in cube_faces(c).items()}
        elements.append(e)
    m = {"parent": "minecraft:block/block", "textures": textures, "elements": elements}
    if b["cutout"]:
        m["render_type"] = "minecraft:cutout"
    return m


def rot_corners(c):
    """Boîte englobante d'un cube, après rotation éventuelle."""
    (x1, y1, z1), (x2, y2, z2) = c["frm"], c["to"]
    if not c["rot"]:
        return [x1, y1, z1, x2, y2, z2]
    axis, angle, origin = c["rot"]
    a = math.radians(angle)
    ox, oy, oz = origin
    pts = []
    for x in (x1, x2):
        for y in (y1, y2):
            for z in (z1, z2):
                dx, dy, dz = x - ox, y - oy, z - oz
                if axis == "x":
                    dy, dz = dy * math.cos(a) - dz * math.sin(a), dy * math.sin(a) + dz * math.cos(a)
                elif axis == "y":
                    dx, dz = dx * math.cos(a) + dz * math.sin(a), -dx * math.sin(a) + dz * math.cos(a)
                else:
                    dx, dy = dx * math.cos(a) - dy * math.sin(a), dx * math.sin(a) + dy * math.cos(a)
                pts.append((ox + dx, oy + dy, oz + dz))
    xs, ys, zs = zip(*pts)
    return [min(xs), min(ys), min(zs), max(xs), max(ys), max(zs)]


def clamp16(v):
    return max(0.0, min(16.0, v))


def hitboxes(b):
    if b["hitbox"]:
        return [[num(clamp16(v)) for v in bx] for bx in b["hitbox"]]
    boxes = []
    for c in b["cubes"]:
        if c["hit"]:
            boxes.append([num(clamp16(v)) for v in rot_corners(c)])
    seen, out = set(), []
    for bx in boxes:
        if tuple(bx) not in seen:
            seen.add(tuple(bx)); out.append(bx)
    return out


# --- .bbmodel (source Blockbench, format Java Block/Item) -------------------------------
def bbmodel(b):
    cubes = b["cubes"]
    tex_names = []
    for c in cubes:
        for face in ALL_FACES:
            t = c["faces"].get(face, (c["tex"], None))[0]
            if t not in tex_names:
                tex_names.append(t)
    elements, outliner = [], []
    for i, c in enumerate(cubes):
        uid = str(uuid.uuid5(uuid.NAMESPACE_URL, f"{b['id']}/{i}"))
        e = {"name": c["name"] or f"cube_{i}", "box_uv": False, "rescale": False, "locked": False, "light_emission": 0,
             "render_order": "default", "allow_mirror_modeling": True,
             "from": [num(v) for v in c["frm"]], "to": [num(v) for v in c["to"]], "autouv": 0, "color": i % 8,
             "origin": [8, 8, 8], "faces": {}, "type": "cube", "uuid": uid}
        if c["rot"]:
            axis, angle, origin = c["rot"]
            e["origin"] = [num(v) for v in origin]
            e["rotation"] = [angle if axis == "x" else 0, angle if axis == "y" else 0, angle if axis == "z" else 0]
        for face, (tex, uv) in cube_faces(c).items():
            e["faces"][face] = {"uv": uv, "texture": tex_names.index(tex)}
        elements.append(e)
        outliner.append(uid)
    textures = []
    for i, t in enumerate(tex_names):
        textures.append({"path": "", "name": t + ".png", "folder": "block", "namespace": MOD_ID, "id": str(i), "particle": False,
                         "render_mode": "default", "render_sides": "auto", "frame_time": 1, "frame_order_type": "loop", "frame_order": "",
                         "frame_interpolate": False, "visible": True, "internal": True, "saved": False,
                         "uuid": str(uuid.uuid5(uuid.NAMESPACE_URL, f"{b['id']}/tex/{t}")),
                         "source": "data:image/png;base64," + texture_png_b64(t)})
    return {"meta": {"format_version": "4.10", "model_format": "java_block", "box_uv": False}, "name": b["id"], "parent": "block/block",
            "ambientocclusion": True, "front_gui_light": False, "visible_box": [1, 1, 0], "variable_placeholders": "",
            "variable_placeholder_buttons": [], "timeline_setups": [], "unhandled_marker_colors": [],
            "resolution": {"width": 16, "height": 16}, "elements": elements, "outliner": outliner, "textures": textures}


# --- blockstates ---------------------------------------------------------------------
YROT = {"north": 0, "east": 90, "south": 180, "west": 270}
# Portes : même table que les portes vanilla (facing=east sans rotation ; ouverte : +90 charnière à gauche, +270 à droite)
DOOR_Y = {"east": 0, "south": 90, "west": 180, "north": 270}
SIDES = ("north", "east", "south", "west")


def connexions_suffix(mask):
    """Nom du modèle d'une vitre ou d'une rambarde selon ses raccords : lettres n, e, s, w présentes, « seul » sans raccord."""
    s = "".join(d[0] for d, on in zip(SIDES, mask) if on)
    return s or "seul"


def connexions_masks():
    return [tuple(bool(i >> k & 1) for k in range(4)) for i in range(16)]


def door_models(bid):
    return [f"{bid}_{half}_{hinge}{'_ouverte' if op else ''}" for half in ("bas", "haut") for hinge in ("gauche", "droite") for op in (False, True)]


def blockstate(b):
    mid = lambda n: f"{MOD_ID}:block/{n}"
    k = b["kind"]
    if k in ("full", "deco"):
        return {"variants": {"": {"model": mid(b["id"])}}}
    if k == "pillar":
        return {"variants": {"axis=y": {"model": mid(b["id"])}, "axis=z": {"model": mid(b["id"]), "x": 90},
                             "axis=x": {"model": mid(b["id"]), "x": 90, "y": 90}}}
    if k == "facing":
        return {"variants": {f"facing={d}": ({"model": mid(b["id"])} if y == 0 else {"model": mid(b["id"]), "y": y}) for d, y in YROT.items()}}
    if k == "mirror":
        return {"variants": {"miroir=false": {"model": mid(b["id"])}, "miroir=true": {"model": mid(b["id"] + "_miroir")}}}
    if k == "slab":
        return {"variants": {"type=bottom": {"model": mid(b["id"])}, "type=top": {"model": mid(b["id"] + "_haut")},
                             "type=double": {"model": mid(b["base"])}}}
    if k == "door":
        v = {}
        for facing, by in DOOR_Y.items():
            for half, hm in (("lower", "bas"), ("upper", "haut")):
                for hinge, hn in (("left", "gauche"), ("right", "droite")):
                    for op in (False, True):
                        y = (by + (0 if not op else (90 if hinge == "left" else 270))) % 360
                        e = {"model": mid(f"{b['id']}_{hm}_{hn}{'_ouverte' if op else ''}")}
                        if y: e["y"] = y
                        v[f"facing={facing},half={half},hinge={hinge},open={str(op).lower()}"] = e
        return {"variants": v}
    if k in ("pane", "fence"):
        # une variante par jeu de raccords (16), chacune vers un modèle entier fait dans Blockbench : waterlogged est omis
        return {"variants": {",".join(f"{d}={str(on).lower()}" for d, on in sorted(zip(SIDES, m))): {"model": mid(b["id"] + "_" + connexions_suffix(m))}
                             for m in connexions_masks()}}
    if k == "lantern":
        return {"variants": {"hanging=false": {"model": mid(b["id"])}, "hanging=true": {"model": mid(b["id"] + "_pendue")}}}
    if k == "leaves":
        return {"variants": {"": {"model": mid(b["id"])}}}
    if k == "stairs":
        # même table que les escaliers vanilla : le côté haut regarde la direction « facing »
        base_y = {"east": 0, "south": 90, "west": 180, "north": 270}
        v = {}
        for facing, by in base_y.items():
            for half in ("bottom", "top"):
                for shape in ("straight", "inner_left", "inner_right", "outer_left", "outer_right"):
                    model = {"straight": "", "inner": "_interieur", "outer": "_exterieur"}[shape.split("_")[0]]
                    left = shape.endswith("left")
                    if half == "bottom":
                        y = (by - 90) % 360 if left else by
                    else:
                        y = by if (left or shape == "straight") else (by + 90) % 360
                    e = {"model": mid(b["id"] + model), "uvlock": True}
                    if half == "top": e["x"] = 180
                    if y: e["y"] = y
                    v[f"facing={facing},half={half},shape={shape}"] = e
        return {"variants": v}
    raise ValueError(k)


def extra_models(b):
    """modèles additionnels : {nom: json}"""
    k = b["kind"]
    out = {}
    if b["bb"]:
        return out
    tex = {"bottom": f"{MOD_ID}:block/{b['tex']}", "top": f"{MOD_ID}:block/{b['tex']}", "side": f"{MOD_ID}:block/{b['tex']}"}
    if k == "stairs":
        out[b["id"]] = {"parent": "minecraft:block/stairs", "textures": tex}
        out[b["id"] + "_interieur"] = {"parent": "minecraft:block/inner_stairs", "textures": tex}
        out[b["id"] + "_exterieur"] = {"parent": "minecraft:block/outer_stairs", "textures": tex}
    elif k == "slab":
        out[b["id"]] = {"parent": "minecraft:block/slab", "textures": tex}
        out[b["id"] + "_haut"] = {"parent": "minecraft:block/slab_top", "textures": tex}
    elif k == "full":
        out[b["id"]] = {"parent": "minecraft:block/cube_all", "textures": {"all": f"{MOD_ID}:block/{b['tex']}"}}
    elif k == "mirror":
        out[b["id"]] = {"parent": "minecraft:block/cube_all", "textures": {"all": f"{MOD_ID}:block/{b['tex']}"}}
        out[b["id"] + "_miroir"] = {"parent": "minecraft:block/cube_all", "textures": {"all": f"{MOD_ID}:block/{b['tex']}_miroir"}}
    return out


def item_model(b):
    """Porte : icône plate (texture d'item faite dans Blockbench) ; vitre et rambarde : leur modèle raccordé est-ouest ; sinon le modèle du bloc."""
    bid = b["id"]
    if b["kind"] == "door":
        return {"parent": "minecraft:item/generated", "textures": {"layer0": f"{MOD_ID}:item/{bid}"}}
    if b["kind"] in ("pane", "fence"):
        return {"parent": f"{MOD_ID}:block/{bid}_ew"}
    return {"parent": f"{MOD_ID}:block/{bid}"}


def loot(b):
    entry = {"type": "minecraft:item", "name": f"{MOD_ID}:{b['id']}"}
    if b["kind"] == "door":
        # comme les portes vanilla : seule la moitié basse donne la porte, sinon elle tomberait deux fois
        entry["conditions"] = [{"condition": "minecraft:block_state_property", "block": f"{MOD_ID}:{b['id']}", "properties": {"half": "lower"}}]
    if b["kind"] == "slab":
        entry["functions"] = [{"function": "minecraft:set_count", "count": 2, "add": False,
                               "conditions": [{"condition": "minecraft:block_state_property", "block": f"{MOD_ID}:{b['id']}",
                                               "properties": {"type": "double"}}]}]
    return {"type": "minecraft:block",
            "pools": [{"rolls": 1, "bonus_rolls": 0, "entries": [entry], "conditions": [{"condition": "minecraft:survives_explosion"}]}]}


def write_all():
    write_textures()
    kit = []
    for b in BLOCKS:
        bid = b["id"]
        wj(os.path.join(ASSETS, "blockstates", bid + ".json"), blockstate(b))
        models = extra_models(b)
        if b["cubes"] and not b["bb"]:
            models[bid] = model_json(b)
            wj(os.path.join(BB, bid + ".bbmodel"), bbmodel(b))
        for n, m in models.items():
            wj(os.path.join(ASSETS, "models", "block", n + ".json"), m)
        wj(os.path.join(ASSETS, "models", "item", bid + ".json"), item_model(b))
        wj(os.path.join(DATA, "loot_table", "blocks", bid + ".json"), loot(b))
        e = {"id": bid, "kind": b["kind"], "name": b["name"], "role": b["role"], "orient": b["orient"], "light": b["light"],
             "hardness": b["hardness"], "sound": b["sound"]}
        if b["base"]: e["base"] = b["base"]
        if b.get("seat"): e["assise"] = True
        if b["cubes"] or b["hitbox"]: e["boxes"] = hitboxes(b)
        kit.append(e)
    wj(os.path.join(DATA, "cite_kit", "kit.json"), {"tab": TAB_TITLE, "blocks": kit})
    write_java_blocks()
    write_geants()
    write_lang()
    write_doc()
    check_resources()


# --- blocs écrits en Java et pièces géantes --------------------------------------------------
GEANT_PLEIN = "geant_plein"
GEANT_VIDE = "geant_vide"
GEANT_MAX_TUILES = 64
GEANT_REFUS = "message.interregne.geant.pas_de_place"
GEANT_REFUS_NOMS = {"fr_fr": "Pas assez de place pour poser toute la pièce", "en_us": "Not enough room to place the whole piece"}


def geants():
    return json.load(open(os.path.join(DATA, "cite_kit", "geants.json"), encoding="utf-8"))["pieces"]


def geants_cellules():
    """Pièces exportées par kb.js (KB.saveGeant) : cellules occupées, tuiles dessinées, formes."""
    p = os.path.join(DATA, "cite_kit", "geants_cellules.json")
    if not os.path.exists(p):
        return {}
    return json.load(open(p, encoding="utf-8")).get("pieces", {})


def write_java_blocks():
    mid = lambda n: f"{MOD_ID}:block/{n}"
    for jb in JAVA_BLOCKS:
        bid = jb["id"]
        if jb["state"] == "facing":
            state = {"variants": {f"facing={d}": ({"model": mid(bid)} if y == 0 else {"model": mid(bid), "y": y}) for d, y in YROT.items()}}
        else:
            state = {"variants": {"": {"model": mid(bid)}}}
        wj(os.path.join(ASSETS, "blockstates", bid + ".json"), state)
        wj(os.path.join(ASSETS, "models", "item", bid + ".json"), {"parent": mid(jb.get("item", bid))})
        if jb["loot"]:
            wj(os.path.join(DATA, "loot_table", "blocks", bid + ".json"), loot({"id": bid, "kind": "java"}))


def write_geants():
    """Blockstate complet de chaque pièce (64 parts × 4 orientations) : une part dessinée pointe vers son modèle de tuile
    exporté par kb.js, toute autre part vers le modèle vide commun. Ni butin ni item de tuile : l'item de la pièce (GeantItem)
    a son modèle réduit, ou le béton de repli tant que la pièce n'est pas exportée."""
    cells = geants_cellules()
    mid = lambda n: f"{MOD_ID}:block/{n}"
    for g in geants():
        gid = g["id"]
        tuiles = set(cells.get(gid, {}).get("tuiles", []))
        v = {}
        for d, y in YROT.items():
            for part in range(GEANT_MAX_TUILES):
                e = {"model": mid(f"{gid}_t{part}" if part in tuiles else GEANT_VIDE)}
                if y: e["y"] = y
                v[f"facing={d},part={part}"] = e
        wj(os.path.join(ASSETS, "blockstates", gid + ".json"), {"variants": v})
        item = {"parent": mid(gid + "_objet")} if gid in cells else {"parent": f"minecraft:block/{g['repli']}_concrete"}
        wj(os.path.join(ASSETS, "models", "item", gid + ".json"), item)
    wj(os.path.join(ASSETS, "blockstates", GEANT_PLEIN + ".json"), {"variants": {"": {"model": mid(GEANT_VIDE)}}})


def lang_keys():
    keys = {f"block.{MOD_ID}.{b['id']}": b["name"] for b in BLOCKS}
    keys.update({f"block.{MOD_ID}.{jb['id']}": jb["name"] for jb in JAVA_BLOCKS})
    keys.update({f"block.{MOD_ID}.{g['id']}": g["nom"] for g in geants()})
    keys[f"block.{MOD_ID}.{GEANT_PLEIN}"] = "Remplissage de pièce géante"
    keys[GEANT_REFUS] = GEANT_REFUS_NOMS["fr_fr"]
    keys["itemGroup.interregne.cite_kit"] = TAB_TITLE
    return keys


def check_resources():
    """Les blocs hors kit.json (Java, pièces géantes) ne sont pas vus par KitResourcesTest : on vérifie ici que tout modèle
    référencé existe, et toutes ses textures."""
    missing = []

    def model(ref):
        ns, path = ref.split(":")
        if ns != MOD_ID:
            return
        f = os.path.join(ASSETS, "models", path + ".json")
        if not os.path.exists(f):
            missing.append(ref); return
        m = json.load(open(f, encoding="utf-8"))
        if "parent" in m:
            model(m["parent"] if ":" in m["parent"] else "minecraft:" + m["parent"])
        for t in m.get("textures", {}).values():
            if ":" in t and t.split(":")[0] == MOD_ID and not os.path.exists(os.path.join(ASSETS, "textures", t.split(":")[1] + ".png")):
                missing.append(t)

    ids = [jb["id"] for jb in JAVA_BLOCKS] + [g["id"] for g in geants()] + [GEANT_PLEIN] + [b["id"] for b in BLOCKS]
    for bid in ids:
        st = json.load(open(os.path.join(ASSETS, "blockstates", bid + ".json"), encoding="utf-8"))
        for v in {json.dumps(x, sort_keys=True) for x in st["variants"].values()}:
            model(json.loads(v)["model"])
        if bid != GEANT_PLEIN:
            model(f"{MOD_ID}:item/{bid}")
    for g in geants():
        for t in geants_cellules().get(g["id"], {}).get("tuiles", []):
            if t >= GEANT_MAX_TUILES:
                missing.append(f"{g['id']} part {t} > 63")
    if missing:
        print("RESSOURCES MANQUANTES :", sorted(set(missing)))


# --- traductions (insertion textuelle : le fichier est en CRLF, sans retour final) ----------------------
def write_lang():
    p = os.path.join(ASSETS, "lang", "fr_fr.json")
    raw = open(p, encoding="utf-8", newline="").read()
    keys = lang_keys()
    lines = raw.split("\r\n")
    kept = [l for l in lines if not any(l.lstrip().startswith(f'"{k}"') for k in keys)]
    anchor = next(i for i, l in enumerate(kept) if l.lstrip().startswith('"block.interregne.caisse_minerai"'))
    new = [f'  {json.dumps(k)}: {json.dumps(v, ensure_ascii=False)},' for k, v in keys.items()]
    kept[anchor + 1:anchor + 1] = new
    out = "\r\n".join(kept)
    json.loads(out)
    open(p, "w", encoding="utf-8", newline="").write(out)
    # en_us : le kit n'y est pas traduit, seul le message de refus des pièces géantes (GeantItem) y est
    p = os.path.join(ASSETS, "lang", "en_us.json")
    raw = open(p, encoding="utf-8", newline="").read()
    lines = [l for l in raw.split("\r\n") if not l.lstrip().startswith(f'"{GEANT_REFUS}"')]
    anchor = next(i for i, l in enumerate(lines) if l.lstrip().startswith('"block.interregne.caisse_minerai"'))
    lines[anchor + 1:anchor + 1] = [f'  {json.dumps(GEANT_REFUS)}: {json.dumps(GEANT_REFUS_NOMS["en_us"])},']
    out = "\r\n".join(lines)
    json.loads(out)
    open(p, "w", encoding="utf-8", newline="").write(out)


def write_doc():
    lines = ["# Kit de blocs de la cité impériale", "",
             "Blocs décoratifs et de construction de la cité, tous dans l'onglet créatif « Cité impériale ». Package Java : `fr.kodistan.interregne.cite.kit`.",
             "Source de vérité : `art/cite-kit/kit_models.py` pour le catalogue ; les modèles 3D et les textures de **tous** les blocs sont faits dans Blockbench (sources `art/cite-kit/bbmodel/*.bbmodel`, scripts de construction `art/cite-kit/blockbench-scripts/`), jamais générés par script. Ne pas retoucher à la main les fichiers générés "
             "(`assets/interregne/blockstates|models|textures`, `data/interregne/loot_table/blocks`, `data/interregne/cite_kit/kit.json`).", "",
             "## Comment s'en servir dans un chantier de construction", "",
             "- Identifiant à utiliser dans le code : `interregne:<id>` (ou `KitBlocks.get(\"<id>\")` côté Java).",
             "- **orientable** (propriété `facing`) : le devant du bloc regarde la direction `facing`. Pour un objet fixé à un mur (enseigne, bannière, auvent, bec de fontaine), le dos est contre le mur : `facing` = direction qui s'éloigne du mur, vers la rue.",
             "- **escaliers de toit** : `facing` désigne la direction vers laquelle monte l'escalier, donc le côté haut regarde le faîtage. Mettre `half=bottom` pour un toit normal.",
             "- **dalles** : propriété `type` (bottom, top, double), comme les dalles vanilla.",
             "- **miroir** (colombage diagonal) : propriété booléenne `miroir`.",
             "- Aucun bloc n'exige d'outil ; ils tombent toujours en se cassant (loot table à soi-même).", "",
             "| Identifiant | Nom | Rôle | Orientation |", "|---|---|---|---|"]
    names = {"porte": "porte (facing, half, hinge, open)", "connexions": "raccords aux voisins (north, east, south, west)",
             "lanterne": "posée ou suspendue (hanging)", "non": "non", "facing": "orientable (facing)", "stairs": "orientable (facing, half, shape)", "dalle": "type bottom/top/double", "miroir": "propriété miroir", "axe": "propriété axis"}
    for b in BLOCKS:
        lines.append(f"| `{b['id']}` | {b['name']} | {b['role']} | {names[b['orient']]} |")
    lines += ["", "## Devantures de boutique", "",
              "Chaque boutique porte un grand panneau de devanture, un bloc `devanture_<métier>` modélisé dans Blockbench (une très grosse fiole pour l'apothicaire, une tête de cheval pour les écuries...). C'est la « publicité » de la boutique : il doit donner envie d'entrer.",
              "- Le modèle dépasse volontairement de son bloc (limite du jeu : de -16 à 32) : environ 1,75 bloc de large et 2 de haut. Les cellules voisines (une de chaque côté, une au-dessus, une en dessous) doivent rester vides, et le mur auquel il s'accroche est juste derrière (`facing` = côté de la rue).",
              "- Deux familles : suspendu (fiole, bouclier et épées, bague, grimoire, sac, pièce, cible : potence en fer forgé, chaînes ou corde) et sur console (enclume, chapeau de mage, tête de cheval, chope, marteau de commissaire-priseur, dés : planche et équerres de fer au pied de l'objet).",
              "- Les poser par `Devanture.put(canvas, x, y, z, direction, \"<métier>\")` (package `cite.build`), jamais à la main : le test `ShopFrontSignsTest` vérifie que chaque boutique en a une, accrochée à un mur, avec la place autour.",
              "- Métiers : " + ", ".join(sorted(b["id"][len("devanture_"):] for b in BLOCKS if b["id"].startswith("devanture_"))) + "."]
    lines += ["", "## Genres vanilla, blocs en Java et pièces géantes", "",
              "- **Portes** (`door`) : 8 modèles par porte (`<id>_bas|haut_gauche|droite[_ouverte]`), même table de blockstate que les portes vanilla, icône d'item plate (`textures/item/<id>.png`), butin seulement sur la moitié basse. Fermée, la face cloutée (face ouest du modèle sans rotation) regarde le côté d'où l'on pose la porte, la rue quand `Brush.door` la pose.",
              "- **Vitre** (`pane`) et **rambarde** (`fence`) : un modèle par jeu de raccords (`<id>_seul`, `<id>_n`, `<id>_ne`…, lettres n, e, s, w), exporté du même `.bbmodel` par `KB.saveSet`.",
              "- **Lanterne** (`lantern`) : `<id>` posée, `<id>_pendue` suspendue. **Haie** (`leaves`) : un modèle, non occultant comme un feuillage.",
              "- **Blocs en Java** (hors `kit.json`) : " + ", ".join(f"`{jb['id']}`" for jb in JAVA_BLOCKS) + ". Les aiguilles des horloges et la bannière en tissu sont des modèles GeckoLib (`geo/block`, `animations/block`, sources `bbmodel/<id>_geo.bbmodel`) ; leur modèle de bloc ne sert qu'à l'item et aux particules.",
              "- **Pièces géantes** (`geants.json`) : modélisées entières dans Blockbench puis découpées en tuiles par `KB.saveGeant(\"<id>\")`, qui écrit les modèles `<id>_t<part>`, le modèle réduit d'item `<id>_objet` et les cellules occupées dans `geants_cellules.json` (cellule occupée si les cubes en couvrent au moins un quart). Toujours posées par `Geant.put`. Le blockstate couvre les 64 parts × 4 orientations ; les parts sans tuile pointent vers `geant_vide`.",
              ""]
    lines += ["", "## Ajouter ou retoucher un bloc", "",
              "1. Modéliser et peindre le bloc dans Blockbench (format Java Block/Item, devant vers le nord, dos contre le mur) : un script par bloc dans `art/cite-kit/blockbench-scripts/build*.js`, exécuté dans Blockbench par `KB.make(\"<id>\")`, qui exporte le modèle JSON, les textures `mat_*` et le `.bbmodel` source.",
              "2. Déclarer le bloc (identifiant, nom, rôle, propriétés) dans `art/cite-kit/kit_models.py` ; ses hitbox sont écrites par le script Blockbench dans `bb_hitboxes.json`.",
              "3. `python art/cite-kit/gen_kit.py` régénère blockstates, loot, traductions, catalogue et ce fichier. Il ne touche ni aux modèles ni aux textures des blocs.",
              "4. Le test `KitResourcesTest` vérifie que chaque bloc a blockstate, modèle, textures, loot et traduction.", ""]
    w(os.path.join(ROOT, "mod", "docs", "cite-imperiale-kit.md"), "\n".join(lines))


# --- aperçu (rendu logiciel isométrique, pour contrôler les modèles sans lancer le jeu) --------------------
def render(b, size=128, yaw=35, pitch=28):
    cubes = b["cubes"]
    if not cubes:
        cubes = [dict(frm=[0, 0, 0], to=[16, 16, 16], tex=b["tex"], rot=None, faces={}, hit=True, name=None)]
        if b["kind"] in ("slab",):
            cubes[0]["to"] = [16, 8, 16]
    ya, pa = math.radians(yaw), math.radians(pitch)
    cam = (math.sin(ya) * math.cos(pa), math.sin(pa), -math.cos(ya) * math.cos(pa))
    fwd = (-cam[0], -cam[1], -cam[2])
    up0 = (0, 1, 0)
    right = (fwd[1] * up0[2] - fwd[2] * up0[1], fwd[2] * up0[0] - fwd[0] * up0[2], fwd[0] * up0[1] - fwd[1] * up0[0])
    ln = math.sqrt(sum(v * v for v in right)); right = tuple(v / ln for v in right)
    up = (right[1] * fwd[2] - right[2] * fwd[1], right[2] * fwd[0] - right[0] * fwd[2], right[0] * fwd[1] - right[1] * fwd[0])
    scale = size / 26.0
    cx = cy = size / 2

    def proj(p):
        p = (p[0] - 8, p[1] - 8, p[2] - 8)
        sx = sum(p[i] * right[i] for i in range(3)) * scale + cx
        sy = -sum(p[i] * up[i] for i in range(3)) * scale + cy
        d = sum(p[i] * cam[i] for i in range(3))
        return sx, sy, d

    def rotate(p, c):
        if not c["rot"]:
            return p
        axis, angle, o = c["rot"]
        a = math.radians(angle)
        dx, dy, dz = p[0] - o[0], p[1] - o[1], p[2] - o[2]
        if axis == "x": dy, dz = dy * math.cos(a) - dz * math.sin(a), dy * math.sin(a) + dz * math.cos(a)
        elif axis == "y": dx, dz = dx * math.cos(a) + dz * math.sin(a), -dx * math.sin(a) + dz * math.cos(a)
        else: dx, dy = dx * math.cos(a) - dy * math.sin(a), dx * math.sin(a) + dy * math.cos(a)
        return (o[0] + dx, o[1] + dy, o[2] + dz)

    img = Image.new("RGBA", (size, size), (214, 226, 238, 255))
    zbuf = [[-1e9] * size for _ in range(size)]
    shade_k = {"up": 1.0, "north": 0.82, "south": 0.82, "east": 0.68, "west": 0.68, "down": 0.5}
    for c in cubes:
        (x1, y1, z1), (x2, y2, z2) = c["frm"], c["to"]
        # origine uv (u0,v0), sens de u, sens de v (en 3D)
        spec = {
            "north": ((x2, y2, z1), (-1, 0, 0), (0, -1, 0), (0, 0, -1)),
            "south": ((x1, y2, z2), (1, 0, 0), (0, -1, 0), (0, 0, 1)),
            "east": ((x2, y2, z2), (0, 0, -1), (0, -1, 0), (1, 0, 0)),
            "west": ((x1, y2, z1), (0, 0, 1), (0, -1, 0), (-1, 0, 0)),
            "up": ((x1, y2, z1), (1, 0, 0), (0, 0, 1), (0, 1, 0)),
            "down": ((x1, y1, z2), (1, 0, 0), (0, 0, -1), (0, -1, 0)),
        }
        faces = cube_faces(c)
        for face, (org, du, dv, nrm) in spec.items():
            tex, uv = faces[face]
            n = rotate((nrm[0] + 8, nrm[1] + 8, nrm[2] + 8), dict(c, rot=c["rot"] and (c["rot"][0], c["rot"][1], (8, 8, 8))))
            n = (n[0] - 8, n[1] - 8, n[2] - 8)
            if sum(n[i] * cam[i] for i in range(3)) <= 0.001:
                continue
            u_len = (x2 - x1) if face in ("north", "south", "up", "down") else (z2 - z1)
            v_len = (y2 - y1) if face not in ("up", "down") else ((z2 - z1))
            o3 = rotate(org, c)
            pu = rotate((org[0] + du[0] * u_len, org[1] + du[1] * u_len, org[2] + du[2] * u_len), c)
            pv = rotate((org[0] + dv[0] * v_len, org[1] + dv[1] * v_len, org[2] + dv[2] * v_len), c)
            s0, su, sv = proj(o3), proj(pu), proj(pv)
            e1 = (su[0] - s0[0], su[1] - s0[1]); e2 = (sv[0] - s0[0], sv[1] - s0[1])
            det = e1[0] * e2[1] - e1[1] * e2[0]
            if abs(det) < 1e-6:
                continue
            tx = TEXTURES[tex]
            tx = tx[0] if isinstance(tx, list) else tx
            minx = int(max(0, min(s0[0], su[0], sv[0], su[0] + e2[0]) - 1)); maxx = int(min(size - 1, max(s0[0], su[0], sv[0], su[0] + e2[0]) + 1))
            miny = int(max(0, min(s0[1], su[1], sv[1], su[1] + e2[1]) - 1)); maxy = int(min(size - 1, max(s0[1], su[1], sv[1], su[1] + e2[1]) + 1))
            for py in range(miny, maxy + 1):
                for pxx in range(minx, maxx + 1):
                    dx, dy = pxx + 0.5 - s0[0], py + 0.5 - s0[1]
                    s = (dx * e2[1] - dy * e2[0]) / det
                    t = (e1[0] * dy - e1[1] * dx) / det
                    if s < 0 or s > 1 or t < 0 or t > 1:
                        continue
                    d = s0[2] + s * (su[2] - s0[2]) + t * (sv[2] - s0[2])
                    if d <= zbuf[py][pxx]:
                        continue
                    u = uv[0] + s * (uv[2] - uv[0]); v = uv[1] + t * (uv[3] - uv[1])
                    col = tx.getpixel((min(15, max(0, int(u))), min(15, max(0, int(v)))))
                    if col[3] < 128:
                        continue
                    k = shade_k[face]
                    zbuf[py][pxx] = d
                    img.putpixel((pxx, py), (int(col[0] * k), int(col[1] * k), int(col[2] * k), 255))
    return img


def write_preview():
    cols = 10
    size = 128
    BLOCKS_ = [b for b in BLOCKS if not b["bb"]]
    rows = (len(BLOCKS_) + cols - 1) // cols
    sheet = Image.new("RGBA", (cols * size, rows * size), (255, 255, 255, 255))
    for i, b in enumerate(BLOCKS_):
        sheet.paste(render(b, size), ((i % cols) * size, (i // cols) * size))
    sheet.save(os.path.join(HERE, "apercu.png"))
    # planche zoomée par blocs custom
    custom = [b for b in BLOCKS if b["cubes"] and not b["bb"]]
    cols = 6
    big = 256
    rows = (len(custom) + cols - 1) // cols
    sheet = Image.new("RGBA", (cols * big, rows * big), (255, 255, 255, 255))
    for i, b in enumerate(custom):
        sheet.paste(render(b, big), ((i % cols) * big, (i // cols) * big))
    sheet.save(os.path.join(HERE, "apercu_custom.png"))
    return custom


if __name__ == "__main__":
    write_all()
    print(len(BLOCKS), "blocs,", len(TEXTURES), "textures")
    if "--preview" in sys.argv:
        write_preview()
        print("aperçu écrit")
