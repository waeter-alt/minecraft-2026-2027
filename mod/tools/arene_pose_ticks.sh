#!/usr/bin/env bash
# Ce que coûte au serveur l'ouverture d'une arène (fermeture de la précédente, chunks, lecture, pose, 10 s qui suivent) :
# serveur dédié dans un monde plat neuf, les 7 arènes deux fois, puis deux joueurs qui entrent l'un après l'autre dans trois
# arènes, puis des changements d'arène avec 1 et 10 joueurs dedans.
# Le déroulé est dans dev/gametest/ArenaImportTests.Measure : aucun client, les joueurs n'existent que sur le serveur. Depuis mod/ :
#   bash ~/.claude/skills/oneshot/heavy.sh "pose arenes" -- bash tools/arene_pose_ticks.sh mesurer <nom>     environ 12 min
#   … mesurer <nom> entree                                    seulement les entrées, environ 3 min
#   bash tools/arene_pose_ticks.sh lire <nom>                 le tableau d'un relevé
#   bash tools/arene_pose_ticks.sh comparer <nom> <nom>       les blocs et entités qui diffèrent, arène par arène
# GRADLE_PLUS=-PskipEnvSync : sans resynchroniser l environnement. Retard : de combien un tick commence après son heure. Un tick de 50 ms où
# Minecraft écrit des chunks sur disque jusqu'à l'échéance n'en donne aucun : lui seul dit si les autres joueurs attendent.
# Sorties dans run/pose-arene/<nom>/ : ticks.csv, serveur.log, <arène>.txt.gz (chaque bloc de l'arène, une fois l'eau posée).
set -u
cd "$(dirname "$0")/.."
B=run/pose-arene

mesurer() {
  local R="$B/$1" P=run/server/server.properties S=run/server FLAG code=0
  rm -rf "$R" "$S/pose-arene" "$S/logs/latest.log"; mkdir -p "$R" "$S"
  local EULA="$S/eula.txt" RACINE; RACINE="$(cd "$(git rev-parse --git-common-dir)/.." && pwd)"
  grep -q "eula=true" "$EULA" 2>/dev/null || cp "$RACINE/../mc-jouer/mod/run/server/eula.txt" "$EULA" 2>/dev/null
  grep -q "eula=true" "$EULA" 2>/dev/null || { echo "EULA de Minecraft non acceptée dans $EULA : on ne l'accepte pas à la place de Duncan."; return 5; }
  FLAG="$RACINE/.claude/testing.flag"
  [ -f "$P" ] && cp "$P" "$R/server.properties.avant"
  printf '%s\n' "level-name=pose-arene" 'level-type=minecraft\:flat' "server-port=25781" "enable-rcon=false" "online-mode=false" \
    "spawn-monsters=false" "allow-flight=true" "view-distance=8" "simulation-distance=6" "max-players=20" "max-tick-time=-1" > "$P"
  local A_MOI=0; [ -f "$FLAG" ] || { echo "Pose des arènes : serveur de mesure" > "$FLAG"; A_MOI=1; }
  INTERREGNE_TICKS="$(cygpath -m "$PWD/$R/ticks.csv")" INTERREGNE_POSE="$(cygpath -m "$PWD/$R")" INTERREGNE_POSE_QUOI="${2:-}" JAVA_TOOL_OPTIONS="-Xmx${XMX_SERVEUR:-4G}" \
    ./gradlew runServer ${GRADLE_PLUS:-} --console=plain < /dev/null > "$R/gradle.log" 2>&1 || code=$?
  cp "$S/logs/latest.log" "$R/serveur.log" 2>/dev/null
  if [ -f "$R/server.properties.avant" ]; then cp "$R/server.properties.avant" "$P"; else rm -f "$P"; fi
  rm -rf "$S/pose-arene"
  [ $A_MOI = 1 ] && rm -f "$FLAG"
  [ $code = 0 ] && grep -q "\[pose\] .* mesure fin" "$R/serveur.log" || { echo "mesure pas allée au bout (code $code), voir $R/gradle.log"; return 1; }
  lire "$1"
}

lire() {
  python -I -X utf8 - "$B/$1" <<'PY'
import re, sys, os, csv
R = sys.argv[1]
ticks, bruts = [], []
avant = prevu = None
for r in csv.DictReader(open(os.path.join(R, "ticks.csv"), encoding="utf-8"), delimiter=";"):
    fin, total = int(r["heure"]), float(r["total"])
    debut = fin - total
    # Le fil du serveur travaille aussi entre deux ticks (chunk lu, commande) : un tick qui commence après l'heure prévue
    # (une toutes les 50 ms) et après la fin du précédent le dit. 15 ms de marge pour le réveil de Windows.
    entre = 0
    if avant is not None:
        prevu += 50
        entre = debut - max(avant, prevu)
        if debut < prevu or debut - prevu > 2000: prevu = debut
    else: prevu = debut
    occupe = total + (entre if entre > 15 else 0)
    if entre > 15: prevu = max(prevu, debut - 50)
    ticks.append((fin - occupe, fin, occupe))
    bruts.append((debut, total))
    avant = fin
# Les ticks sont prévus toutes les 50 ms et ne commencent jamais en avance : le plus à l'heure des 200 suivants donne l'heure juste
# (les suivants seulement : après un gel de plus de 2 s, Minecraft renonce aux ticks perdus et l'heure se décale)
phases_de = [d - 50 * i for i, (d, _) in enumerate(bruts)]
retards = [p - min(phases_de[i:i + 200]) for i, p in enumerate(phases_de)]
ouvert, situations, entrees = {}, [], []
for ligne in open(os.path.join(R, "serveur.log"), encoding="utf-8", errors="replace"):
    m = re.search(r"\[pose\] (\d+) (\S+) (\S+) (debut|fin)", ligne)
    if m:
        t, arene, phase, quoi = int(m[1]), m[2], m[3], m[4]
        if phase.startswith(("passage", "dedans", "repos", "avantentree")) and quoi == "debut":
            situations.append([phase, arene, t, None, [], []])
        if phase.startswith("entree"):
            if quoi == "debut": entrees.append([phase[6:], arene, t, t, ""])
            else: entrees[-1][3] = t
        if quoi == "debut":
            ouvert[phase] = t
        elif phase in ouvert and situations:
            a = ouvert.pop(phase)
            if phase == situations[-1][0]:
                situations[-1][3] = t
            else:
                situations[-1][4].append((phase, a, t))
    m = re.search(r"\[pose\] \S+ entree\d : (.*)", ligne)
    if m: entrees[-1][4] = m[1].strip()
    m = re.search(r"(\S+) sort, inventaire rendu \((\d+) ms\)", ligne)
    if m and situations:
        situations[-1][5].append(int(m[2]))
def juge(a, b):
    """La plus longue occupation d'affilée du fil du serveur entre a et b, et combien de ticks y passent plus de 50 ms."""
    parts = [min(f, b) - max(d, a) for d, f, _ in ticks if f > a and d < b]
    return (max(parts, default=0), sum(p > 50 for p in parts))
def retard(a, b):
    """Le plus grand retard d'un tick commencé après un tick qui touche à la période, et combien dépassent 15 ms (le réveil de Windows)."""
    rs = [retards[i + 1] for i, (d, f, _) in enumerate(ticks[:-1]) if f > a and d < b]
    return "%d ms (%d)" % (max(rs, default=0), sum(r > 15 for r in rs))
PH = ["fermeture", "lecture", "chunks", "pose", "ecoulement", "reveil", "apres", "vie"]
print("| situation | arène | durée avant ouverture | tick le plus long | ticks > 50 ms | pire retard du tick suivant (nb > 15 ms) | " + " | ".join(PH) + " |")
print("|" + "---|" * (6 + len(PH)))
for s, arene, a, b, phases, sort in situations:
    b = b or a
    apres = next((d for p, d, f in phases if p == "apres"), b)
    gros = [o for d, f, o in ticks if f > a and d < b]
    cases = []
    for p in PH:
        iv = [(d, f) for q, d, f in phases if q == p]
        if not iv: cases.append(""); continue
        js = [juge(*i) for i in iv]
        cases.append("%d ms (%d), dure %.1f s" % (max(j[0] for j in js), sum(j[1] for j in js), sum(f - d for d, f in iv) / 1000))
    print("| %s | %s | %.1f s | %d ms | %d | %s | %s |" % (s, arene, (apres - a) / 1000, max(gros, default=0), sum(o > 50 for o in gros), retard(a, b), " | ".join(cases)))
    if sort: print("|  | sorties (ms) | %s |" % ", ".join(map(str, sort)) + " |" * (3 + len(PH)))
if entrees:
    print("\n| entrée | arène | ce que dit le serveur | les deux ticks les plus longs | pire retard du tick suivant (nb > 15 ms) |")
    print("|---|---|---|---|---|")
    for n, arene, a, b, dit in entrees:
        longs = sorted((t for (d, f, _), (_, t) in zip(ticks, bruts) if f > a and d < b), reverse=True)[:2]
        print("| joueur %s | %s | %s | %s | %s |" % (n, arene, dit, ", ".join("%.0f ms" % x for x in longs), retard(a, b)))
PY
}

comparer() {
  python -I -X utf8 - "$B/$1" "$B/$2" <<'PY'
import sys, gzip, os, re, collections, hashlib
A, B = sys.argv[1:3]
def reseau(m):
    """Create garde en mémoire les machines d'un réseau quand leur chunk se décharge : Size compte aussi les anciennes, Stress dépend
    de l'ordre de chargement. Size ne sert qu'à la jauge de stress ; Stress seulement s'il dépasse la capacité, et cela reste comparé."""
    v = {k: float(x) for k, x in re.findall(r"\b(Stress|Capacity):(-?[\d.]+(?:E-?\d+)?)", m[0])}
    reste = re.sub(r"\b(Size|Stress):[^,}]*,?", "", m[0]).replace(",}", "}")
    return reste + (" EN SURCHARGE" if v.get("Stress", 0) > v.get("Capacity", 0) else "")
def lit(d, n):
    blocs, bruts, entites = {}, {}, collections.Counter()
    for l in gzip.open(os.path.join(d, n), "rt", encoding="utf-8"):
        p, r = l.rstrip("\n").split("\t", 1)
        if p == "entite": entites[r] += 1
        else:
            net = re.sub(r",?LootTableSeed:-?\d+L", "", r)
            # Tirés au hasard à chaque ouverture : butin, objet des socles
            if "arena_pedestal}" in net: net = re.sub(r"\{color:.*", "", net)
            net = re.sub(r"Network:\{[^{}]*\}", reseau, net)
            blocs[p], bruts[p] = net, r
    return blocs, entites, bruts
def empreinte(b, e):
    return hashlib.sha256("\n".join("%s %s" % i for i in sorted(b.items()) + sorted(e.items())).encode()).hexdigest()[:12]
mal = 0
for n in sorted(os.listdir(A)):
    if not n.endswith(".txt.gz"): continue
    (b1, e1, r1), (b2, e2, r2) = lit(A, n), lit(B, n)
    ecarts = [(p, b1.get(p, "air"), b2.get(p, "air")) for p in sorted(b1.keys() | b2.keys()) if b1.get(p) != b2.get(p)]
    print("%s : %d blocs, %d entités, empreintes %s / %s, %d bloc(s) et %d entité(s) différents" % (n[:-7], len(b1), sum(e1.values()), empreinte(b1, e1), empreinte(b2, e2), len(ecarts), sum(((e1 - e2) + (e2 - e1)).values())))
    mal += bool(ecarts) or e1 != e2
    genres = collections.Counter((re.sub(r"[\[\t].*", "", x), re.sub(r"[\[\t].*", "", y)) for _, x, y in ecarts)
    passe = collections.Counter(re.sub(r"[\[\t].*", "", r1[p]) for p in r1 if r1[p] != r2.get(p) and b1[p] == b2.get(p))
    if passe: print("   sans compter : " + ", ".join("%d %s" % (c, x) for x, c in passe.most_common()))
    for (x, y), c in genres.most_common(12): print("   %d × %s -> %s" % (c, x, y))
    for p, x, y in ecarts[:12]: print("   en %s : %s -> %s" % (p, x[:150], y[:150]))
    for e, c in ((e1 - e2)).items(): print("   entité en moins : %s × %d" % (e, c))
    for e, c in ((e2 - e1)).items(): print("   entité en plus : %s × %d" % (e, c))
sys.exit(1 if mal else 0)
PY
}

case "${1:-}" in
  mesurer) mesurer "${2:?nom du relevé}" "${3:-}" ;;
  lire) lire "${2:?nom du relevé}" ;;
  comparer) comparer "${2:?premier relevé}" "${3:?second relevé}" ;;
  *) sed -n '2,14p' "$0"; exit 2 ;;
esac
