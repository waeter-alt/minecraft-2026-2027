# Relevé automatique de la partie finale (tools/partie_finale.py, ordres « releve » et « compare ») : tout ce qu'un
# joueur ou une ville ne doit jamais perdre, lu dans les fichiers du monde après « save-all flush ».
#   joueurs : inventaire (case par case, composants compris : bourse, sacs), coffre de l'Ender, accessoires, niveau d'XP,
#             mode de jeu, dimension, données attachées (NeoForge) ;
#   données : tous les data/*.dat du mod (trésors, banque, Influence, garnison, contrats, alliances, guerres, routes,
#             murailles, tuto, arènes…), de MineColonies (gestionnaire) et de Pufferfish's Skills, de toutes les dimensions ;
#   villes  : nom, propriétaire, joueurs et rangs, bâtiments (type, position, niveau, construit), nombre d'habitants.
# Les listes sont triées avant d'être aplaties : un ordre de HashMap qui change au redémarrage n'est pas un écart.
import glob, json, os, re

import nbtlib

DATA_GARDEES = re.compile(r"^(interregne_.*|minecolonies_colony_manager|puffish_skills|neoforge_data_attachments)\.dat$")


def canon(tag):
    """Valeur NBT -> objet JSON stable."""
    if isinstance(tag, dict):
        return {str(k): canon(v) for k, v in tag.items()}
    if isinstance(tag, (list, nbtlib.tag.ByteArray, nbtlib.tag.IntArray, nbtlib.tag.LongArray)):
        items = [canon(v) for v in tag]
        if items and all(isinstance(i, dict) for i in items):
            items.sort(key=lambda i: json.dumps(i, sort_keys=True, ensure_ascii=False))
        return items
    if isinstance(tag, (nbtlib.tag.Float, nbtlib.tag.Double)):
        return round(float(tag), 4)
    if isinstance(tag, nbtlib.tag.String):
        return str(tag)
    try:
        return int(tag)
    except (TypeError, ValueError):
        return str(tag)


def aplatir(prefix, obj, out):
    if isinstance(obj, dict):
        if not obj:
            out[prefix] = "{}"
        for k, v in obj.items():
            aplatir(prefix + "/" + k, v, out)
    elif isinstance(obj, list):
        if not obj:
            out[prefix] = "[]"
        elif all(not isinstance(i, (dict, list)) for i in obj):
            out[prefix] = json.dumps(obj, ensure_ascii=False)
        else:
            for i, v in enumerate(obj):
                aplatir("%s[%d]" % (prefix, i), v, out)
    else:
        out[prefix] = obj


def objet(stack):
    s = canon(stack)
    ident = s.pop("id", "?")
    count = s.pop("count", s.pop("Count", 1))
    s.pop("Slot", None)
    comp = s.get("components")
    return "%s x%s%s" % (ident, count, (" " + json.dumps(comp, sort_keys=True, ensure_ascii=False)) if comp else "")


def fichiers(world):
    """Tous les fichiers du monde, chemins relatifs avec des « / » (os.walk en chemin long : glob prend « ? » pour un joker)."""
    racine = os.path.abspath(world)
    if os.name == "nt":
        racine = "\\\\?\\" + racine
    for d, _, fs in os.walk(racine):
        for f in fs:
            full = os.path.join(d, f)
            yield os.path.relpath(full, racine).replace("\\", "/"), full


def relever(world, usercache):
    out = {}
    tous = sorted(fichiers(world))
    noms = {}
    try:
        with open(usercache, encoding="utf-8") as f:
            noms = {e["uuid"]: e["name"] for e in json.load(f)}
    except (OSError, ValueError, KeyError):
        pass
    for rel, path in tous:
        if not re.match(r"^playerdata/[^/]+\.dat$", rel):
            continue
        uuid = rel[len("playerdata/"):-4]
        p = nbtlib.load(path)
        j = "joueurs/" + noms.get(uuid, uuid)
        for stack in p.get("Inventory", []):
            out["%s/inv/%d" % (j, int(stack.get("Slot", -1)))] = objet(stack)
        for stack in p.get("EnderItems", []):
            out["%s/ender/%d" % (j, int(stack.get("Slot", -1)))] = objet(stack)
        for k in ("XpLevel", "XpTotal", "playerGameType", "Dimension"):
            if k in p:
                out["%s/%s" % (j, k)] = canon(p[k])
        if "neoforge:attachments" in p:
            aplatir(j + "/attache", canon(p["neoforge:attachments"]), out)
        if "NeoForgeData" in p:
            aplatir(j + "/neoforge", canon(p["NeoForgeData"]), out)
    for rel, path in tous:
        if not re.match(r"^(data|DIM[^/]*/data|dimensions/[^/]+/[^/]+/data)/[^/]+\.dat$", rel):
            continue
        if not DATA_GARDEES.match(rel.rsplit("/", 1)[1]):
            continue
        try:
            aplatir("donnees/" + rel, canon(nbtlib.load(path)), out)
        except Exception as e:  # un fichier illisible est un écart en soi
            out["donnees/" + rel] = "ILLISIBLE " + repr(e)
    for rel, path in tous:
        if not re.match(r"^minecolonies/.*/colony\d+\.dat$", rel):
            continue
        rel = rel[len("minecolonies/"):]
        try:
            c = nbtlib.load(path)
        except Exception as e:
            out["villes/" + rel] = "ILLISIBLE " + repr(e)
            continue
        v = "villes/" + rel
        out[v + "/nom"] = str(c.get("name", ""))
        out[v + "/abandonnee"] = canon(c.get("abandoned", 0))
        for k in ("owner", "ownerid"):
            if k in c:
                out[v + "/" + k] = canon(c[k])
        perms = canon(c.get("permissionMap", []))
        aplatir(v + "/permissions", perms, out)
        for b in c.get("buildingManager", {}).get("buildings", []):
            loc = b.get("location", {})
            cle = "%s@%s,%s,%s" % (b.get("type", "?"), loc.get("x", "?"), loc.get("y", "?"), loc.get("z", "?"))
            out["%s/batiments/%s/niveau" % (v, cle)] = canon(b.get("level", 0))
            out["%s/batiments/%s/construit" % (v, cle)] = canon(b.get("isBuilt", 0))
        out[v + "/habitants"] = len(c.get("citizenManager", {}).get("citizens", []))
    return out


def resume(data):
    joueurs = sorted({k.split("/")[1] for k in data if k.startswith("joueurs/")})
    villes = sorted({data[k] for k in data if k.startswith("villes/") and k.endswith("/nom")})
    return "joueurs %s ; villes %s" % (", ".join(joueurs) or "-", ", ".join(villes) or "-")


def comparer(a, b, ignore_path):
    motifs = []
    try:
        with open(ignore_path, encoding="utf-8") as f:
            motifs = [re.compile(l.strip()) for l in f if l.strip() and not l.lstrip().startswith("#")]
    except OSError:
        pass
    diffs, ignored = [], []
    for k in sorted(set(a) | set(b)):
        va, vb = a.get(k, "<absent>"), b.get(k, "<absent>")
        if va == vb:
            continue
        line = "%s : %s  ->  %s" % (k, json.dumps(va, ensure_ascii=False)[:200], json.dumps(vb, ensure_ascii=False)[:200])
        (ignored if any(m.search(k) for m in motifs) else diffs).append(line)
    return diffs, ignored
