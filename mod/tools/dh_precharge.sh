#!/usr/bin/env bash
# Précharge les LOD de Distant Horizons d'un monde, sur un serveur dédié local (runServer, piloté par rcon), sans
# toucher aux blocs déjà là : DH fabrique ses LOD dans sa propre base, les chunks existants sont seulement lus.
# Depuis mod/, sous le verrou, en arrière-plan :
#   MONDE=DH_Couronne X=56 Z=1968 RAYON=256 bash ~/.claude/skills/oneshot/heavy.sh "dh precharge" -- bash tools/dh_precharge.sh
# Variables : MONDE (dans run/client/saves), X Z (centre, en blocs), RAYON (en chunks, 32 au moins), SORTIE (défaut <MONDE>_dh,
# dans run/client/saves ; remplacée si elle existe), MAX_S (durée max du préchargement, défaut 36000).
# Pendant le préchargement, le serveur ne fait pas vivre le monde (pas de tick aléatoire, de feu ni de monstres, rayon
# des chunks de spawn à 0) ; les règles d'origine sont remises avant l'arrêt. Vérification : tools/dh_verif_regions.py
# compare les blocs de chaque chunk avant et après (sortie en erreur si un chunk existant a changé). SANS_VERIF=1 la saute
# (environ 10 min), quand la copie préchargée ne sert qu'à prendre ses tuiles (cite_monde/remettre_origine.py lod-greffer).
# Journal : run/dh-precharge/journal.log, serveur.log, verif.txt.
set -u
cd "$(dirname "$0")/.."
MONDE="${MONDE:?MONDE=<nom dans run/client/saves>}"
X="${X:?X=<centre en blocs>}"; Z="${Z:?Z=<centre en blocs>}"; RAYON="${RAYON:?RAYON=<en chunks>}"
SORTIE="${SORTIE:-${MONDE}_dh}"
SRC="run/client/saves/$MONDE"
[ -f "$SRC/level.dat" ] || { echo "Monde absent : $SRC"; exit 1; }
R=run/dh-precharge
ROOT="$(cd "$(git rev-parse --git-common-dir)/.." && pwd)"
WT="$(basename "$(git rev-parse --show-toplevel)")"
FLAG="$ROOT/.claude/testing.flag"
SAUVE="$(mktemp -d)"
RCON_PORT=25752
RCON_PASS="dh-$RANDOM$RANDOM"
rm -rf "$R" && mkdir -p "$R"
cp run/server/server.properties "$SAUVE/server.properties" 2>/dev/null
cleanup() {
  powershell.exe -NoProfile -Command "Get-CimInstance Win32_Process -Filter \"name='java.exe'\" | Where-Object { \$_.CommandLine -like '*$WT*serverRun*' -and \$_.CommandLine -notlike '*GradleDaemon*' -and \$_.CommandLine -notlike '*gradle-launcher*' } | ForEach-Object { Stop-Process -Id \$_.ProcessId -Force; 'arrêté ' + \$_.ProcessId }"
  [ -f "$SAUVE/server.properties" ] && cp "$SAUVE/server.properties" run/server/server.properties
  rm -f "$FLAG"; rm -rf "$SAUVE"
}
trap cleanup EXIT
echo "Serveur dédié : préchargement Distant Horizons ($MONDE)" > "$FLAG"

[ "${SANS_VERIF:-0}" = 1 ] || python -I -X utf8 tools/dh_verif_regions.py photo "$SRC" "$R/avant.json" | tee -a "$R/journal.log"
rm -rf run/server/world && cp -r "$SRC" run/server/world && rm -f run/server/world/session.lock
rm -rf run/server/scenario
echo eula=true > run/server/eula.txt
touch run/server/server.properties
for kv in "server-port=25751" "enable-rcon=true" "rcon.port=$RCON_PORT" "rcon.password=$RCON_PASS" "online-mode=false" "level-name=world"; do
  sed -i "/^${kv%%=*}=/d" run/server/server.properties; echo "$kv" >> run/server/server.properties
done

python -I -X utf8 - "$R" "$RCON_PORT" "$RCON_PASS" "$X" "$Z" "$RAYON" "${MAX_S:-36000}" <<'PY'
import os, re, socket, struct, subprocess, sys, time
R, PORT, PASS, X, Z, RAYON, MAX_S = sys.argv[1:8]
journal = open(os.path.join(R, "journal.log"), "a", encoding="utf-8")
def log(t):
    line = time.strftime("%H:%M:%S ") + t
    print(line, flush=True); journal.write(line + "\n"); journal.flush()
def rcon(cmd, timeout=60):
    s = socket.create_connection(("127.0.0.1", int(PORT)), timeout=timeout)
    def send(i, k, b):
        d = struct.pack("<ii", i, k) + b.encode() + b"\0\0"; s.sendall(struct.pack("<i", len(d)) + d)
    def recv():
        h = b""
        while len(h) < 4: h += s.recv(4 - len(h))
        n = struct.unpack("<i", h)[0]; b = b""
        while len(b) < n: b += s.recv(n - len(b))
        return struct.unpack("<i", b[:4])[0], b[8:-2].decode("utf-8", "replace")
    try:
        send(1, 3, PASS)
        if recv()[0] == -1: raise ConnectionError("rcon refusé")
        send(2, 2, cmd); return re.sub("§.", "", recv()[1])
    finally:
        s.close()
srv = subprocess.Popen(["cmd", "/c", os.path.abspath("gradlew.bat"), "runServer", "--console=plain"], stdin=subprocess.DEVNULL,
                       stdout=open(os.path.join(R, "serveur.log"), "w", encoding="utf-8", errors="replace"), stderr=subprocess.STDOUT)
t0 = time.time()
while True:
    if srv.poll() is not None: log("ERREUR serveur arrêté au démarrage"); sys.exit(1)
    try: rcon("list", 5); break
    except OSError:
        if time.time() - t0 > 1200: log("ERREUR serveur pas prêt en 20 min"); sys.exit(1)
        time.sleep(3)
log("serveur prêt en %d s" % (time.time() - t0))
regles = {"randomTickSpeed": "0", "doFireTick": "false", "doMobSpawning": "false", "doDaylightCycle": "false", "spawnChunkRadius": "0"}
origine = {}
for k, v in regles.items():
    m = re.search(r"currently set to: (\S+)", rcon("gamerule " + k))
    origine[k] = m.group(1) if m else None
    log("gamerule %s : %s -> %s" % (k, origine[k], v)); rcon("gamerule %s %s" % (k, v))
rep = rcon("dh pregen start minecraft:overworld %s %s %s" % (X, Z, RAYON))
log(rep)
if "starting pregen" not in rep.lower():
    log("ERREUR le préchargement n'a pas démarré (RAYON >= 32 chunks)")
    MAX_S = "0"
t1 = time.time(); last = ""
while True:
    if MAX_S == "0": break
    time.sleep(30)
    st = rcon("dh pregen status").strip()
    if st != last: log(st); last = st
    if "not running" in st.lower() or "complete" in st.lower(): break
    if time.time() - t1 > int(MAX_S):
        log("durée max atteinte : arrêt du préchargement"); log(rcon("dh pregen stop")); break
log("préchargement fini en %d s" % (time.time() - t1))
for k, v in origine.items():
    if v is not None: rcon("gamerule %s %s" % (k, v))
log("règles remises : %s" % origine)
log(rcon("save-all flush", 600))
try: rcon("stop")
except OSError: pass
srv.wait(600)
log("serveur arrêté")
PY
rc=$?
[ $rc = 0 ] || { echo "préchargement en échec ($rc)"; exit $rc; }
if [ "${SANS_VERIF:-0}" = 1 ]; then vrc=0; else
python -I -X utf8 tools/dh_verif_regions.py photo run/server/world "$R/apres.json" | tee -a "$R/journal.log"
python -I -X utf8 tools/dh_verif_regions.py compare "$R/avant.json" "$R/apres.json" > "$R/verif.txt"; vrc=$?
cat "$R/verif.txt" | tee -a "$R/journal.log"
fi
rm -rf "run/client/saves/$SORTIE" && { [ "${SANS_VERIF:-0}" = 1 ] && mv run/server/world "run/client/saves/$SORTIE" || cp -r run/server/world "run/client/saves/$SORTIE"; }
du -sh "run/client/saves/$SORTIE" | tee -a "$R/journal.log"
find "run/client/saves/$SORTIE" -iname "*distant*" -exec du -sh {} \; | tee -a "$R/journal.log"
exit $vrc
