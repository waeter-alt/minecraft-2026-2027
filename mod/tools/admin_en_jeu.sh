#!/usr/bin/env bash
# La fenêtre /admin dans un vrai client (PlayDriver, runPilote1, caché, joueur « Duncan ») connecté à un vrai serveur
# dédié local (runServer), action par action. Depuis mod/, sous UNE prise du verrou, en arrière-plan :
#   bash ~/.claude/skills/oneshot/heavy.sh "admin en jeu" -- bash tools/admin_en_jeu.sh
# Variables :
#   MONDE=ColoniesV2      monde de run/client/saves recopié neuf dans run/server/world (deux villes : guerre possible)
#   SCENARIO=<fichier>    déroulé (défaut tools/admin_en_jeu.txt, syntaxe en tête de ce fichier)
#   INTERACTIF=1          après le déroulé, lit encore run/admin-en-jeu/suite.txt (même syntaxe, écrire à côté puis
#                         renommer) jusqu'à une ligne « fin »
# Sortie : run/admin-en-jeu/deroule.log (chaque ligne, sa réponse, PASS/FAIL), resultat.txt (bilan), serveur-N.log,
# client.log, captures dans run/client1/playdriver/out/. Code de sortie : 0 si aucun FAIL.
# Tout ce qui est écrit dans run/ (monde, eula, server.properties, requêtes) l'est ici, sous le verrou : run/ est partagé
# par les agents du worktree. server.properties est rendu tel quel à la fin.
set -u
main() {
cd "$(dirname "$0")/.."
[ -f gradlew ] || { echo "A lancer depuis <worktree>/mod"; exit 2; }
MONDE="${MONDE:-ColoniesV2}"
SCENARIO="${SCENARIO:-tools/admin_en_jeu.txt}"
SRC="run/client/saves/$MONDE"
[ -f "$SRC/level.dat" ] || { echo "Monde « $MONDE » absent de run/client/saves : ./gradlew syncEnv"; exit 1; }
[ -f "$SCENARIO" ] || { echo "Déroulé introuvable : $SCENARIO"; exit 2; }

R=run/admin-en-jeu
P=run/client1
PORT=25741
RCON_PORT=25742
RCON_PASS="admin-en-jeu-$RANDOM$RANDOM"
ROOT="$(cd "$(git rev-parse --git-common-dir)/.." && pwd)"
WT="$(basename "$(git rev-parse --show-toplevel)")"
FLAG="$ROOT/.claude/testing.flag"
SAUVE="$(mktemp -d)"

rm -rf "$R" && mkdir -p "$R"
cp run/server/server.properties "$SAUVE/server.properties" 2>/dev/null
cleanup() {
  # un client ou un serveur reste après une erreur ou un délai dépassé : seulement ceux de ce worktree
  powershell.exe -NoProfile -Command "Get-CimInstance Win32_Process -Filter \"name='java.exe'\" | Where-Object { (\$_.CommandLine -like '*$WT*pilote1Run*' -or \$_.CommandLine -like '*$WT*serverRun*') -and \$_.CommandLine -notlike '*GradleDaemon*' -and \$_.CommandLine -notlike '*gradle-launcher*' } | ForEach-Object { Stop-Process -Id \$_.ProcessId -Force; 'arrêté ' + \$_.ProcessId }"
  if [ -f "$SAUVE/server.properties" ]; then cp "$SAUVE/server.properties" run/server/server.properties; fi
  rm -f "$P/uishot/request.properties" "$FLAG"
  rm -rf "$SAUVE"
}
trap cleanup EXIT
echo "Serveur dédié + client PlayDriver : /admin (admin_en_jeu.sh)" > "$FLAG"

# Monde neuf, aucune requête de scénario laissée par un autre agent (elle arrêterait le serveur)
rm -rf run/server/world
cp -r "$SRC" run/server/world
rm -f run/server/world/session.lock
rm -rf run/server/scenario
echo eula=true > run/server/eula.txt
# personne n'est opérateur au départ : le déroulé essaie /admin sans, puis fait « op »
echo "[]" > run/server/ops.json
touch run/server/server.properties
for kv in "server-port=$PORT" "enable-rcon=true" "rcon.port=$RCON_PORT" "rcon.password=$RCON_PASS" "online-mode=false" "spawn-protection=0" "allow-flight=true"; do
  k="${kv%%=*}"
  sed -i "/^$k=/d" run/server/server.properties
  echo "$kv" >> run/server/server.properties
done
# client : ni monde ouvert d'office ni ordres d'avant
rm -rf "$P/playdriver" "$P/uishot"
mkdir -p "$P/playdriver"

echo "commit $(git rev-parse --short HEAD), monde $MONDE, déroulé $SCENARIO"
python -I -X utf8 - "$SCENARIO" "$R" "$P" "$PORT" "$RCON_PORT" "$RCON_PASS" "${INTERACTIF:-0}" <<'PY'
import os, re, socket, struct, subprocess, sys, threading, time, traceback

scenario, R, P, PORT, RCON_PORT, RCON_PASS, INTERACTIF = sys.argv[1:8]
INBOX = os.path.join(P, "playdriver", "inbox.txt")
OUTBOX = os.path.join(P, "playdriver", "outbox.txt")
SERVER_LOG = os.path.join("run", "server", "logs", "latest.log")
deroule = open(os.path.join(R, "deroule.log"), "a", encoding="utf-8")
results = []
state = {"server": None, "client": None, "server_n": 0, "seq": 0, "out_mark": 0, "out_prev": 0, "rcon": "", "pd": "", "log_mark": 0}

def say(line):
    print(line, flush=True)
    deroule.write(line + "\n")
    deroule.flush()

def strip(text):
    return re.sub("§.", "", text)

def rcon(cmd, timeout=30):
    s = socket.create_connection(("127.0.0.1", int(RCON_PORT)), timeout=timeout)
    def send(i, kind, body):
        data = struct.pack("<ii", i, kind) + body.encode("utf-8") + b"\0\0"
        s.sendall(struct.pack("<i", len(data)) + data)
    def recv():
        head = b""
        while len(head) < 4:
            chunk = s.recv(4 - len(head))
            if not chunk:
                raise ConnectionError("rcon fermé")
            head += chunk
        n = struct.unpack("<i", head)[0]
        body = b""
        while len(body) < n:
            chunk = s.recv(n - len(body))
            if not chunk:
                raise ConnectionError("rcon fermé")
            body += chunk
        i, kind = struct.unpack("<ii", body[:8])
        return i, body[8:-2].decode("utf-8", "replace")
    try:
        send(1, 3, RCON_PASS)
        i, _ = recv()
        if i == -1:
            raise ConnectionError("rcon refusé")
        send(2, 2, cmd)
        _, text = recv()
        return strip(text)
    finally:
        s.close()

def gradle(task, log):
    return subprocess.Popen(["cmd", "/c", os.path.abspath("gradlew.bat"), task, "--console=plain"], stdin=subprocess.DEVNULL, stdout=open(log, "w", encoding="utf-8", errors="replace"),
                            stderr=subprocess.STDOUT)

def server_start():
    state["server_n"] += 1
    log = os.path.join(R, "serveur-%d.log" % state["server_n"])
    state["server"] = gradle("runServer", log)
    start = time.time()
    while time.time() - start < 1200:
        if state["server"].poll() is not None:
            return "ERREUR serveur arrêté (code %s), voir %s" % (state["server"].returncode, log)
        try:
            rcon("list", timeout=5)
            state["log_mark"] = 0
            return "ok, prêt en %d s" % (time.time() - start)
        except OSError:
            time.sleep(3)
    return "ERREUR serveur pas prêt en 20 min"

def server_stop():
    if state["server"] is None:
        return "pas de serveur"
    try:
        rcon("stop")
    except OSError:
        pass
    try:
        state["server"].wait(300)
    except subprocess.TimeoutExpired:
        return "ERREUR le serveur ne s'arrête pas"
    state["server"] = None
    return "ok"

def client_start():
    old = os.path.join(P, "logs", "latest.log")
    if os.path.exists(old):
        os.remove(old)
    state["client"] = gradle("runPilote1", os.path.join(R, "client.log"))
    start = time.time()
    # PlayDriver crée son dossier au premier tick : l'attendre, puis un ordre neutre qui passe dès l'écran titre
    while time.time() - start < 1200:
        if state["client"].poll() is not None:
            return "ERREUR client arrêté (code %s)" % state["client"].returncode
        if os.path.isdir(os.path.join(P, "playdriver")) and os.path.exists(os.path.join(P, "logs", "latest.log")):
            with open(os.path.join(P, "logs", "latest.log"), encoding="utf-8", errors="replace") as f:
                if "[playdriver] actif" in f.read():
                    return "ok, client prêt en %d s" % (time.time() - start)
        time.sleep(3)
    return "ERREUR client pas prêt en 20 min"

def outbox_lines():
    if not os.path.exists(OUTBOX):
        return []
    with open(OUTBOX, encoding="utf-8", errors="replace") as f:
        return f.read().splitlines()

def pd(order, timeout=900):
    if state["client"] is None or state["client"].poll() is not None:
        return "ERREUR pas de client"
    state["seq"] += 1
    seq = state["seq"]
    state["out_prev"] = state["out_mark"]
    state["out_mark"] = len(outbox_lines())
    tmp = INBOX + ".tmp"
    with open(tmp, "w", encoding="utf-8") as f:
        f.write(order + "\n")
    os.replace(tmp, INBOX)
    pat = re.compile(r"^\d+ #%d .* -> (.*)$" % seq)
    start = time.time()
    while time.time() - start < timeout:
        for line in outbox_lines()[state["out_mark"]:]:
            m = pat.match(line)
            if m:
                return m.group(1)
        if state["client"].poll() is not None:
            return "ERREUR client arrêté"
        time.sleep(0.3)
    return "ERREUR pas de réponse en %d s" % timeout

def since_prev():
    """Everything the client wrote since the order before the last one started (chat, screens, admin answers)."""
    return "\n".join(outbox_lines()[state["out_prev"]:])

def server_log():
    if not os.path.exists(SERVER_LOG):
        return ""
    with open(SERVER_LOG, encoding="utf-8", errors="replace") as f:
        return f.read()

def check(kind, pattern, label, text):
    ok = re.search(pattern, text, re.S | re.I) is not None
    if kind.startswith("ko"):
        ok = not ok
    results.append((ok, label or pattern))
    say(("PASS " if ok else "FAIL ") + (label or pattern) + ("" if ok else "   [attendu %s %s]" % ("absence de" if kind.startswith("ko") else "", pattern)))

def run(line):
    line = line.rstrip()
    if not line or line.lstrip().startswith("#"):
        return True
    line = line.replace("$PORT", PORT)
    label = ""
    if " :: " in line:
        line, label = line.split(" :: ", 1)
    verb, _, arg = line.partition(" ")
    if verb == "fin":
        return False
    if verb == "==":
        say("\n== " + arg)
    elif verb == "serveur-start":
        say("serveur-start -> " + server_start())
    elif verb == "serveur-stop":
        say("serveur-stop -> " + server_stop())
    elif verb == "client-start":
        say("client-start -> " + client_start())
    elif verb == "dors":
        time.sleep(float(arg))
    elif verb == "rcon":
        try:
            state["rcon"] = rcon(arg)
        except OSError as e:
            state["rcon"] = "ERREUR rcon " + str(e)
        say("rcon " + arg + " -> " + state["rcon"].replace("\n", " ¶ ")[:1500])
    elif verb == "nbt":
        # nbt <file under run/server/world> <path/of/keys> : a saved value (after « rcon save-all flush »)
        path, _, keys = arg.partition(" ")
        try:
            import nbtlib
            node = nbtlib.load(os.path.join("run", "server", "world", path))
            for k in keys.split("/"):
                node = node[k]
            state["nbt"] = str(node)
        except Exception as e:
            state["nbt"] = "ERREUR nbt " + repr(e)
        say("nbt " + arg + " -> " + state["nbt"][:600])
    elif verb in ("ok-nbt", "ko-nbt"):
        check(verb, arg, label, state.get("nbt", ""))
    elif verb == "marque":
        state["log_mark"] = len(server_log())
    elif verb in ("ok", "ko"):
        check(verb, arg, label, state["pd"])
    elif verb in ("ok-rcon", "ko-rcon"):
        check(verb, arg, label, state["rcon"])
    elif verb in ("ok-sortie", "ko-sortie"):
        check(verb, arg, label, since_prev())
    elif verb in ("ok-log", "ko-log"):
        text = server_log()
        # latest.log starts over at midnight: a mark past its end means it was rolled
        check(verb, arg, label, text[state["log_mark"]:] if state["log_mark"] <= len(text) else text)
    elif verb == "rcon-fond":
        threading.Thread(target=lambda: say("rcon-fond " + arg + " -> " + strip(rcon(arg, timeout=120)).replace("\n", " ¶ ")[:300]), daemon=True).start()
    else:
        state["pd"] = pd(line)
        say(line + " -> " + state["pd"][:1500])
    return True

def safe(line):
    try:
        return run(line)
    except Exception:
        say("ERREUR sur « %s » : %s" % (line, traceback.format_exc().replace("\n", " ¶ ")))
        results.append((False, "exception sur « %s »" % line))
        return True

try:
    with open(scenario, encoding="utf-8") as f:
        lines = f.read().splitlines()
    going = True
    for line in lines:
        if not safe(line):
            going = False
            break
    if INTERACTIF == "1" and going:
        suite = os.path.join(R, "suite.txt")
        say("\n(interactif : ordres dans %s, « fin » pour finir)" % suite)
        while going:
            if os.path.exists(suite):
                with open(suite, encoding="utf-8") as f:
                    more = f.read().splitlines()
                os.remove(suite)
                for line in more:
                    if not safe(line):
                        going = False
                        break
            else:
                time.sleep(1)
finally:
    if state["client"] is not None and state["client"].poll() is None:
        try:
            pd("quit", timeout=60)
            state["client"].wait(120)
        except Exception:
            pass
    if state["server"] is not None:
        server_stop()
    bad = [l for ok, l in results if not ok]
    summary = "%d PASS, %d FAIL" % (len(results) - len(bad), len(bad))
    with open(os.path.join(R, "resultat.txt"), "w", encoding="utf-8") as f:
        f.write(summary + "\n" + "".join("FAIL " + l + "\n" for l in bad))
    say("\n" + summary)
    sys.exit(1 if bad else 0)
PY
code=$?
cp "$P/logs/latest.log" "$R/client-latest.log" 2>/dev/null
cp run/server/logs/latest.log "$R/serveur-latest.log" 2>/dev/null
echo "admin_en_jeu : code $code, $(cat "$R/resultat.txt" 2>/dev/null | head -1)"
return $code
}; main "$@"; exit $?   # une seule ligne : bash a tout lu avant de lancer, on peut retoucher ce fichier pendant un passage
