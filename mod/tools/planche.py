"""Planches du rejeu du tutoriel : une image par étape, une rangée par bulle, les échelles 2, 3 et 4 côte à côte.

    python -I -X utf8 tools/planche.py [dossier]        depuis mod/ (défaut : run/client/uishot/tuto-rejeu)

Le dossier est celui qu'écrit la cible UiShot `tuto-rejeu` (docs/tutoriel.md, « Rejeu complet ») : des captures
`<nnn>-<n° d'étape>_<étape>-<guide>-<index>_s<échelle>.png` et son `done.txt`. Sous chaque rangée, la légende reprend ce
que done.txt écrit sous ces captures : le texte de la bulle (ou la carte du HUD pour une vue du monde), la cible éclairée,
la bulle, le clic hors zone, et toutes les lignes `!` en rouge. Les planches vont dans `<dossier>/planches/`, avec un
`index.txt` qui les liste et compte les lignes `!` par étape.

Rien n'est supposé en place : le script ne lit que le dossier donné et crée `planches/` lui-même.
"""
import os
import re
import sys
from collections import OrderedDict

from PIL import Image, ImageDraw, ImageFont

THUMB_W = 520
CAPTION_LINE = 18
MARGIN = 10
NAME = re.compile(r"^(\d{3})-(\d{2})_(.+?)_s(\d)\.png$")


def font(size):
    for name in ("arial.ttf", "DejaVuSans.ttf", "segoeui.ttf"):
        try:
            return ImageFont.truetype(name, size)
        except OSError:
            continue
    return ImageFont.load_default()


def read_report(path):
    """Les lignes de done.txt rangées sous la capture qui les précède : {nom de fichier: [lignes]}, plus les lignes
    d'étape (« --- étape », « rejeu : ») à part."""
    notes = {}
    general = []
    current = None
    if not os.path.exists(path):
        return notes, general
    with open(path, encoding="utf-8") as f:
        for raw in f:
            line = raw.rstrip("\n")
            name = line.split("  [", 1)[0].strip()
            if NAME.match(name):
                current = name
                notes[current] = []
            elif line.startswith("    ") and current is not None:
                notes[current].append(line.strip())
            else:
                current = None if not line.startswith("    ") else current
                general.append(line.strip())
    return notes, general


def wrap(draw, text, fnt, width):
    words = text.split(" ")
    lines, cur = [], ""
    for word in words:
        test = (cur + " " + word).strip()
        if draw.textlength(test, font=fnt) <= width:
            cur = test
        else:
            if cur:
                lines.append(cur)
            cur = word
    if cur:
        lines.append(cur)
    return lines or [""]


def caption_of(notes_by_scale):
    """Légende d'une rangée : les lignes de la 1re échelle, puis ce que les autres ajoutent (lignes `!`, clic hors zone),
    sans répéter une cible ou une bulle qui ne diffère que par ses coordonnées."""
    seen = OrderedDict()
    first = min(notes_by_scale)
    for scale, lines in sorted(notes_by_scale.items()):
        for line in lines:
            key = re.sub(r" -?\d+ -?\d+ \d+ \d+", "", line)
            if line.startswith("!"):
                key += " (échelle %d)" % scale
            seen.setdefault(key, line if scale == first or not line.startswith("!") else "%s (échelle %d)" % (line, scale))
    return list(seen.values())


def main():
    folder = sys.argv[1] if len(sys.argv) > 1 else os.path.join("run", "client", "uishot", "tuto-rejeu")
    if not os.path.isdir(folder):
        print("ÉCHEC : dossier %s absent (lancer d'abord UiShot screen=tuto-rejeu)" % folder, file=sys.stderr)
        return 1
    notes, general = read_report(os.path.join(folder, "done.txt"))

    # étape -> bulle (nnn-guide-index) -> échelle -> fichier
    steps = OrderedDict()
    for name in sorted(os.listdir(folder)):
        m = NAME.match(name)
        if not m:
            continue
        seq, number, rest, scale = m.group(1), m.group(2), m.group(3), int(m.group(4))
        step_id = rest.split("-", 1)[0]
        step_key = "%s_%s" % (number, step_id)
        steps.setdefault(step_key, OrderedDict()).setdefault(seq + "-" + rest, {})[scale] = name
    if not steps:
        print("ÉCHEC : aucune capture du rejeu dans %s" % folder, file=sys.stderr)
        return 1

    out_dir = os.path.join(folder, "planches")
    os.makedirs(out_dir, exist_ok=True)
    for old in os.listdir(out_dir):
        if old.endswith(".png") or old == "index.txt":
            os.remove(os.path.join(out_dir, old))
    title_font, text_font = font(22), font(15)
    scratch = ImageDraw.Draw(Image.new("RGB", (10, 10)))
    index = []
    for step_key, bubbles in steps.items():
        rows = []
        bangs = 0
        for bubble_key, files in bubbles.items():
            scales = sorted(files)
            thumbs = []
            for scale in scales:
                with Image.open(os.path.join(folder, files[scale])) as img:
                    img = img.convert("RGB")
                    h = round(img.height * THUMB_W / img.width)
                    thumbs.append((scale, img.resize((THUMB_W, h), Image.LANCZOS)))
            lines = caption_of({s: notes.get(files[s], []) for s in scales})
            bangs += sum(1 for line in lines if line.startswith("!"))
            width = 3 * THUMB_W + 4 * MARGIN
            wrapped = []
            for line in [bubble_key] + lines:
                for part in wrap(scratch, line, text_font, width - 2 * MARGIN):
                    wrapped.append((part, line.startswith("!")))
            rows.append((thumbs, wrapped))
        width = 3 * THUMB_W + 4 * MARGIN
        height = 40
        for thumbs, wrapped in rows:
            height += max(t.height for _, t in thumbs) + 22 + len(wrapped) * CAPTION_LINE + 2 * MARGIN
        sheet = Image.new("RGB", (width, height), (245, 240, 228))
        draw = ImageDraw.Draw(sheet)
        draw.text((MARGIN, 8), "Rejeu du tutoriel, étape %s : %d bulle(s) ou vue(s), %d ligne(s) « ! »" % (step_key.replace("_", " ", 1), len(rows), bangs),
                  fill=(40, 30, 20), font=title_font)
        y = 40
        for thumbs, wrapped in rows:
            x = MARGIN
            for scale, thumb in thumbs:
                draw.text((x, y), "échelle %d" % scale, fill=(90, 70, 40), font=text_font)
                sheet.paste(thumb, (x, y + 20))
                x += THUMB_W + MARGIN
            y += max(t.height for _, t in thumbs) + 22
            for part, bang in wrapped:
                draw.text((MARGIN, y), part, fill=(170, 20, 20) if bang else (40, 30, 20), font=text_font)
                y += CAPTION_LINE
            y += MARGIN
            draw.line((MARGIN, y, width - MARGIN, y), fill=(200, 185, 160), width=1)
            y += MARGIN
        path = os.path.join(out_dir, "etape-%s.png" % step_key)
        sheet.save(path)
        index.append("etape-%s.png : %d rangée(s), %d ligne(s) « ! »" % (step_key, len(rows), bangs))
    with open(os.path.join(out_dir, "index.txt"), "w", encoding="utf-8") as f:
        f.write("\n".join(index + [""] + [g for g in general if g.startswith("rejeu") or g.startswith("!")]) + "\n")
    print("planche.py : %d planche(s) dans %s" % (len(index), out_dir))
    for line in index:
        print("  " + line)
    return 0


if __name__ == "__main__":
    sys.exit(main())
