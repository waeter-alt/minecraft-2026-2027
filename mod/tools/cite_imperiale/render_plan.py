"""Rendu à plat du plan chiffré de la cité impériale (mod/src/main/resources/interregne/cite_imperiale/plan.json, lu aussi par le générateur en jeu).

python mod/tools/cite_imperiale/render_plan.py
  -> mod/docs/img/cite-imperiale-plan.png        (plan numéroté + légende)
  -> mod/docs/img/cite-imperiale-plan-dessin.png (plan posé sur le dessin de Duncan, pour vérifier la fidélité)
"""
import json
import math
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[2]
OUT = ROOT / "mod" / "docs" / "img"
DESSIN = ROOT / "art" / "inspiration" / "cite-imperiale" / "plan-dessine-duncan.png"

X0, X1, Z0, Z1 = -520, 560, -440, 470
S = 1.6  # pixels par bloc
LEGEND_W = 720

COL = {
    "herbe": (74, 140, 52), "foret": (30, 74, 28), "roche": (190, 190, 186), "champs": (196, 160, 40),
    "fleuve": (20, 150, 215), "canal": (140, 210, 240), "sol_cite": (150, 150, 150), "mur": (52, 52, 56),
    "route": (240, 214, 140), "plateforme": (150, 20, 35), "batiment": (120, 84, 50), "parcelle": (255, 255, 255),
    "zone_libre": (235, 235, 210), "maisons": (150, 112, 70), "place": (236, 220, 170), "escalier": (245, 245, 245),
    "porte": (60, 60, 64), "marche": (230, 120, 60),
}


def font(size, bold=False):
    for name in (("arialbd.ttf" if bold else "arial.ttf"), "DejaVuSans.ttf"):
        try:
            return ImageFont.truetype(name, size)
        except OSError:
            pass
    return ImageFont.load_default()


def P(x, z):
    return ((x - X0) * S, (z - Z0) * S)


def poly_pts(pts):
    return [P(x, z) for x, z in pts]


def thick_line(d, pts, width_blocks, color):
    w = max(1, int(width_blocks * S))
    xy = poly_pts(pts)
    d.line(xy, fill=color, width=w, joint="curve")
    r = w / 2
    for x, y in xy:
        d.ellipse([x - r, y - r, x + r, y + r], fill=color)


def shape_bbox_center(el):
    if "rect" in el:
        x1, z1, x2, z2 = el["rect"]
        return (x1 + x2) / 2, (z1 + z2) / 2
    if "circle" in el:
        return el["circle"][0], el["circle"][1]
    if "ring" in el:
        return el["ring"][0], el["ring"][1] - (el["ring"][2] + el["ring"][3]) / 2
    if "arc" in el:
        cx, cz, r1, r2, a0, a1 = el["arc"]
        a = math.radians(a0 + (a1 - a0) * 0.3)  # pas au milieu : la fontaine y a déjà son numéro
        return cx + (r1 + r2) / 2 * math.cos(a), cz + (r1 + r2) / 2 * math.sin(a)
    pts = el["poly"]
    return sum(p[0] for p in pts) / len(pts), sum(p[1] for p in pts) / len(pts)


def size_label(el):
    if "rect" in el:
        x1, z1, x2, z2 = el["rect"]
        return f"{x2 - x1} × {z2 - z1}"
    if "circle" in el:
        return f"Ø {el['circle'][2] * 2}"
    if "ring" in el:
        return "anneau"
    if "arc" in el:
        cx, cz, r1, r2, a0, a1 = el["arc"]
        return f"{round(math.radians(a1 - a0) * (r1 + r2) / 2)} × {r2 - r1}"
    return "zone"


def draw_shape(d, el, fill, outline=None, width=2):
    if "rect" in el:
        x1, z1, x2, z2 = el["rect"]
        d.rectangle([*P(x1, z1), *P(x2, z2)], fill=fill, outline=outline, width=width)
    elif "circle" in el:
        cx, cz, r = el["circle"]
        d.ellipse([*P(cx - r, cz - r), *P(cx + r, cz + r)], fill=fill, outline=outline, width=width)
    elif "ring" in el:
        cx, cz, r1, r2 = el["ring"]
        for a in range(0, 360, 20):
            if a % 90 == 0:
                continue  # laisser passer les rues
            ax, az = cx + (r1 + r2) / 2 * math.cos(math.radians(a)), cz + (r1 + r2) / 2 * math.sin(math.radians(a))
            h = (r2 - r1) / 2
            d.rectangle([*P(ax - h, az - h), *P(ax + h, az + h)], fill=fill, outline=outline)
    elif "arc" in el:
        d.polygon(poly_pts(arc_poly(el["arc"])), fill=fill, outline=outline, width=width)
    else:
        d.polygon(poly_pts(el["poly"]), fill=fill, outline=outline, width=width)


def arc_poly(arc):
    cx, cz, r1, r2, a0, a1 = arc
    steps = [a0 + (a1 - a0) * i / 40 for i in range(41)]
    pt = lambda r, a: [cx + r * math.cos(math.radians(a)), cz + r * math.sin(math.radians(a))]
    return [pt(r2, a) for a in steps] + [pt(r1, a) for a in reversed(steps)]


def render(plan, base=None):
    W, H = int((X1 - X0) * S), int((Z1 - Z0) * S)
    if base is None:
        img = Image.new("RGB", (W, H), COL["herbe"])
        alpha = 255
    else:
        img = base.convert("RGB")
        alpha = 150
    layer = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)

    def c(name, a=None):
        return (*COL[name], alpha if a is None else a)

    if base is None:
        for t in plan["terrain"]:
            d.polygon(poly_pts(t["poly"]), fill=c(t["kind"]))
        # parcellaire des champs, limité au polygone des champs
        champs = next(t for t in plan["terrain"] if t["kind"] == "champs")
        lines = Image.new("RGBA", (W, H), (0, 0, 0, 0))
        ld = ImageDraw.Draw(lines)
        for zz in range(160, 470, 45):
            thick_line(ld, [(X0, zz), (X1, zz + 10)], 1.2, (150, 120, 30, 255))
        for xx in range(-500, 560, 70):
            thick_line(ld, [(xx, 0), (xx + 15, 470)], 1.2, (150, 120, 30, 255))
        mask = Image.new("L", (W, H), 0)
        ImageDraw.Draw(mask).polygon(poly_pts(champs["poly"]), fill=255)
        layer.paste(lines, (0, 0), Image.composite(lines, Image.new("RGBA", (W, H)), mask).getchannel("A"))

    fl = plan["fleuve"]
    thick_line(d, fl["points"], fl["largeur"], c("fleuve"))

    enc = plan["enceinte"]
    d.polygon(poly_pts(enc["hexagone"]), fill=c("sol_cite"))

    for el in plan["elements"]:
        if el["kind"] == "plateforme":
            draw_shape(d, el, c("plateforme"))

    # Quartiers d'abord : leurs rues passent par-dessus
    for el in plan["elements"]:
        if el["kind"] == "zone_libre":
            draw_shape(d, el, c("zone_libre", 170 if base is None else 110), outline=(90, 90, 60, 255), width=3)

    for r in plan["routes"]:
        thick_line(d, r["line"], r["largeur"], c("route"))
    for e in plan["eau"]:
        if "line" in e:
            thick_line(d, e["line"], e["largeur"], c("canal"))
        else:
            cx, cz, r = e["circle"]
            d.ellipse([*P(cx - r, cz - r), *P(cx + r, cz + r)], fill=c("canal"))

    for el in plan["elements"]:
        if el["kind"] == "pont":
            draw_shape(d, el, (110, 70, 40, 255))

    order = ["maisons", "parcelle", "place", "escalier", "marche", "batiment", "porte"]
    for kind in order:
        for el in plan["elements"]:
            if el["kind"] != kind:
                continue
            if kind == "zone_libre":
                draw_shape(d, el, c("zone_libre", 170 if base is None else 110), outline=(90, 90, 60, 255), width=3)
            elif kind == "parcelle":
                draw_shape(d, el, (255, 255, 255, 60), outline=(255, 255, 255, 255), width=3)
            elif kind == "maisons":
                draw_shape(d, el, c("maisons", 200))
            elif kind == "batiment" and el["ref"] == 1:
                draw_shape(d, el, (90, 10, 20, 255), outline=(30, 0, 5, 255), width=3)
            else:
                draw_shape(d, el, c(kind), outline=(40, 30, 20, 255), width=2)

    # fontaine
    d.ellipse([*P(-8, -8), *P(8, 8)], fill=c("canal"), outline=(40, 90, 120, 255), width=2)

    # murs
    hexa = enc["hexagone"] + [enc["hexagone"][0]]
    thick_line(d, hexa, 6, c("mur"))
    for m in enc["murs_interieurs"]:
        thick_line(d, m["line"], 4, c("mur"))
    for t in enc["tours"]:
        (cx, cz), r = t["c"], t["r"]
        d.ellipse([*P(cx - r, cz - r), *P(cx + r, cz + r)], fill=c("mur"))

    img = Image.alpha_composite(img.convert("RGBA"), layer)
    d = ImageDraw.Draw(img)

    # grille tous les 50 blocs + échelle
    fg = font(16)
    for x in range(-500, X1, 50):
        X, _ = P(x, 0)
        d.line([(X, 0), (X, H)], fill=(255, 255, 255, 40 if x else 110), width=1)
    for z in range(-400, Z1, 50):
        _, Z = P(0, z)
        d.line([(0, Z), (W, Z)], fill=(255, 255, 255, 40 if z else 110), width=1)
    for x in range(-500, X1, 100):
        d.text((P(x, 0)[0] + 3, 3), f"x {x}", fill="white", font=fg, stroke_width=2, stroke_fill="black")
    for z in range(-400, Z1, 100):
        d.text((3, P(0, z)[1] + 3), f"z {z}", fill="white", font=fg, stroke_width=2, stroke_fill="black")
    bx, by = 30, H - 50
    d.rectangle([bx, by, bx + 100 * S, by + 10], fill="white", outline="black")
    d.rectangle([bx, by, bx + 50 * S, by + 10], fill="black")
    d.text((bx, by - 24), "100 blocs (≈ 18 s de sprint)", fill="white", font=font(18, True), stroke_width=2, stroke_fill="black")
    d.text((W - 60, 20), "N ↑", fill="white", font=font(30, True), stroke_width=3, stroke_fill="black")

    # numéros
    fn = font(17, True)
    seen = set()
    for el in plan["elements"]:
        if el["kind"] in ("plateforme", "pont"):
            continue
        x, z = shape_bbox_center(el)
        if el["ref"] == 1 and "rect" in el:
            pass
        X, Y = P(x, z)
        key = (el["ref"], round(X), round(Y))
        if key in seen:
            continue
        seen.add(key)
        r = 13
        d.ellipse([X - r, Y - r, X + r, Y + r], fill=(255, 250, 230), outline=(20, 20, 20), width=2)
        d.text((X, Y), str(el["ref"]), fill=(20, 20, 20), font=fn, anchor="mm")
    return img


def legend(plan, h):
    img = Image.new("RGB", (LEGEND_W, h), (250, 246, 236))
    d = ImageDraw.Draw(img)
    d.text((24, 20), "Cité impériale — plan chiffré", fill=(110, 15, 30), font=font(30, True))
    d.text((24, 60), "Origine = fontaine. Tailles en blocs. Y = altitude du sol.", fill=(60, 60, 60), font=font(17))
    y = 100
    f, fb = font(16), font(16, True)
    rows = {}
    for el in plan["elements"]:
        if el["kind"] in ("plateforme", "pont"):
            continue
        rows.setdefault(el["ref"], []).append(el)
    for ref in sorted(rows):
        els = rows[ref]
        name = els[0]["name"]
        if len(els) > 1:
            name = els[0].get("groupe", name) + f"  (×{len(els)})"
        ys = sorted({e["y"] for e in els})
        yl = f"Y{ys[0]}" if len(ys) == 1 else f"Y{ys[0]}–{ys[-1]}"
        size = size_label(els[0])
        d.ellipse([24, y, 46, y + 22], fill=(255, 250, 230), outline=(20, 20, 20), width=2)
        d.text((35, y + 11), str(ref), fill="black", font=font(13, True), anchor="mm")
        d.text((58, y + 2), name, fill="black", font=fb)
        d.text((470, y + 2), size, fill=(60, 60, 60), font=f)
        d.text((600, y + 2), yl, fill=(60, 60, 60), font=f)
        y += 30
    y += 10
    d.text((24, y), "Relief : fleuve Y62 → porte Y70 → place Y78 → paliers Y80-86 → palais Y100", fill=(60, 60, 60), font=font(15))
    y += 24
    d.text((24, y), "Parcelles blanches = vides, pour tes huttes MineColonies.", fill=(60, 60, 60), font=font(15))
    return img


def main():
    plan = json.loads((ROOT / "mod" / "src" / "main" / "resources" / "interregne" / "cite_imperiale" / "plan.json").read_text(encoding="utf-8"))
    OUT.mkdir(parents=True, exist_ok=True)
    m = render(plan)
    out = Image.new("RGB", (m.width + LEGEND_W, m.height), "white")
    out.paste(m.convert("RGB"), (0, 0))
    out.paste(legend(plan, m.height), (m.width, 0))
    out.save(OUT / "cite-imperiale-plan.png")

    # superposition sur le dessin : pixel du dessin -> bloc
    k = plan["echelle_dessin"]["blocs_par_pixel"]
    fx, fz = plan["echelle_dessin"]["fontaine_px"]
    dessin = Image.open(DESSIN).convert("RGB")
    W, H = m.size
    scale = k * S
    big = dessin.resize((round(dessin.width * scale), round(dessin.height * scale)))
    base = Image.new("RGB", (W, H), (40, 40, 40))
    ox = P(-fx * k, 0)[0]
    oz = P(0, -fz * k)[1]
    base.paste(big, (round(ox), round(oz)))
    over = render(plan, base=base)
    over.convert("RGB").save(OUT / "cite-imperiale-plan-dessin.png")
    print("ok", OUT)


if __name__ == "__main__":
    main()
