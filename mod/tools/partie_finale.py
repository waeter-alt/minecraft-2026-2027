# Pilote de la partie finale (tools/partie_finale.sh) : un serveur dédié et deux clients PlayDriver cachés, déroulés
# acte par acte depuis tools/partie_finale/acteN.txt. Lancé par partie_finale.sh, jamais seul (verrou, drapeau, ménage).
#
# Syntaxe d'un déroulé (une ligne = un ordre) :
#   == titre                     section du compte rendu
#   depart <état|monde>          recopie un état sauvé (run/partie-finale/etats/<état>) ou le monde de départ ($MONDE)
#                                dans run/server/world ; serveur arrêté
#   etat <nom>                   sauve run/server/world dans etats/<nom> ; serveur arrêté
#   serveur-start | serveur-stop | serveur-kill (arrêt brutal, Stop-Process -Force sur la JVM du serveur)
#   client-start N | client-quit N | client-kill N
#   N: <ordre PlayDriver>        ordre au client N (1 = Duncan, 2 = Luca) ; sans « N: », client 1
#   ensemble <ordre du client 1> || <ordre du client 2>   les deux en même temps ; attend les deux réponses
#   rcon <commande>              console du serveur ; ok-rcon / ko-rcon <regex>
#   ok / ko <regex>              réponse du dernier ordre PlayDriver ; ok-sortie / ko-sortie : tout ce que ce client a
#                                écrit depuis l'ordre d'avant (chat, écrans) ; ok-log / ko-log : journal serveur depuis « marque »
#   marque | dors <s>
#   releve <nom>                 save-all flush puis relevé des données (joueurs, données du mod, villes) dans releves/<nom>.json
#   compare <a> <b> [regex]      seulement les clés qui contiennent regex ; compare deux relevés (sauf les clés de tools/partie_finale/ignore.txt) : PASS si identiques
#   capture N <nom>              capture du client N, copiée dans $CAPTURES/<acte>-<nom>.png
#   note <texte>                 ligne libre dans le compte rendu
#   si N <mot> [k]               les k lignes suivantes seulement si l'écran du client N contient <mot>
#   config <clé> <valeur>        réglage de world/serverconfig/interregne-server.toml (serveur lancé une fois)
#   capte A,B <regex>            variables prises dans les groupes de la regex, sur la dernière réponse rcon
#   set NOM valeur               variable $NOM, gardée pour les actes suivants (run/partie-finale/vars.json)
#   ok-client / ko-client N <regex>  journal du client N (latest.log)
#   nbt <fichier du monde> <a/b/c>   valeur sauvée (après rcon save-all flush) ; ok-nbt / ko-nbt <regex>
#   $X1 $Y1 $Z1 (pieds), $S1 (bloc sous les pieds) : position du client 1 lue dans sa dernière réponse « state » ; idem 2
#   Avec INTERACTIF=1, après le déroulé, le pilote lit encore <dossier de l'acte>/suite.txt (même syntaxe ; écrire à côté
#   puis renommer) jusqu'à une ligne « fin ».
#   … :: libellé                 libellé du PASS / FAIL
# Pendant toute la partie, un garde regarde toutes les 20 s si un jeu tourne (jeux.txt de heavy.sh, jeu Steam/Epic/Xbox,
# Minecraft hors worktree, processus inconnu de plus de 2,5 Go) : il arrête alors proprement les processus notés de la
# partie (et eux seuls), le dit, et sort en code 3.
import json, os, re, shutil, socket, struct, subprocess, sys, threading, time, traceback

HERE = os.path.dirname(os.path.abspath(__file__))
# SERVEUR_PROD=<dossier> : un serveur installé comme par launcher/serveur/installer.ps1, monde compris (pas de « depart », d'« etat » ni de « releve »)
PROD = os.environ.get("SERVEUR_PROD")
GARDE_PERIODE = 20
GROS_INCONNU_MO = 2560
CONNUS = {n.lower() for n in [
    "System", "Registry", "Memory Compression", "MsMpEng", "explorer", "dwm", "svchost", "claude", "Claude", "chrome", "opera",
    "opera_gx", "msedge", "firefox", "brave", "Code", "Cursor", "Discord", "wallpaper32", "wallpaper64", "steamwebhelper", "steam",
    "python", "pythonw", "node", "blender", "vmmem", "vmmemWSL", "WindowsTerminal", "powershell", "pwsh", "bash", "SearchHost",
    "Blockbench", "obs64", "Spotify", "Teams", "ms-teams", "OneDrive", "MsMpEngCP", "audiodg", "Idle", "csrss", "lsass"]}


def lire_jeux():
    base = (os.environ.get("LOCALAPPDATA") or os.path.expanduser("~/.cache")).replace("\\", "/")
    try:
        with open(os.path.join(base, "oneshot", "jeux.txt"), encoding="utf-8", errors="replace") as f:
            return {l.strip().lower() for l in f if l.strip()}
    except OSError:
        return set()


PS_PROCESSUS = ("Get-CimInstance Win32_Process | ForEach-Object { '{0}|{1}|{2}|{3}|{4}' -f $_.ProcessId, $_.Name, "
                "[int]($_.WorkingSetSize/1MB), $_.ExecutablePath, ($_.CommandLine -replace '[\\r\\n|]', ' ') }; "
                "'RAM|' + [int]((Get-CimInstance Win32_OperatingSystem).FreePhysicalMemory/1024)")


def processus():
    out = subprocess.run(["powershell.exe", "-NoProfile", "-NonInteractive", "-Command", PS_PROCESSUS], capture_output=True,
                         text=True, encoding="utf-8", errors="replace", timeout=90).stdout
    procs, ram = [], None
    for line in out.splitlines():
        if line.startswith("RAM|"):
            ram = int(line[4:] or 0)
            continue
        parts = line.split("|", 4)
        if len(parts) == 5 and parts[0].isdigit():
            procs.append((int(parts[0]), parts[1], int(parts[2] or 0), parts[3] or "", parts[4] or ""))
    return procs, ram


RAM_PLANCHER_MO = 1536


def jeu_detecte(procs, mes_pids):
    """Le premier jeu trouvé (texte), ou None."""
    jeux = lire_jeux()
    for pid, name, mo, path, cmd in procs:
        if pid in mes_pids:
            continue
        low = name.lower()
        base = low[:-4] if low.endswith(".exe") else low
        p = path.lower()
        if low in jeux or base in jeux:
            return "%s (liste des jeux)" % name
        if base in CONNUS or "\\wallpaper_engine\\" in p:
            continue
        # Lanceurs (client Riot, Epic Games Launcher) exclus : ils tournent souvent sans jeu ; les jeux Riot sont dans jeux.txt
        if "\\steamapps\\common\\" in p or "\\xboxgames\\" in p or ("\\epic games\\" in p and "\\launcher\\" not in p and "\\epic online services\\" not in p):
            return "%s (%s)" % (name, path)
        if base in ("java", "javaw"):
            c = cmd.lower().replace("/", "\\")
            if "gradledaemon" in c or "gradle-wrapper" in c or "gradle-launcher" in c:
                continue
            # les JVM des worktrees (les nôtres, celles des autres agents) d'abord : leur ligne de commande contient
            # « net.minecraft… », qu'un test sur « .minecraft » prenait pour le jeu de Duncan
            if "\\.claude\\worktrees\\" in c:
                continue
            # tests et compilations de la version « jouer » (JUnit, GameTests, worker Gradle) : pas un jeu
            if "junit" in c or "gametest" in c or "gradle worker" in c or "gradleworkermain" in c:
                continue
            if "mc-jouer" in c or "\\.minecraft\\" in c or "prismlauncher" in c or "modrinth" in c or "curseforge" in c:
                return "Minecraft de Duncan (java %d, %d Mo)" % (pid, mo)
            if mo > GROS_INCONNU_MO:
                return "java inconnu %d (%d Mo)" % (pid, mo)
            continue
        if mo > GROS_INCONNU_MO and base not in CONNUS:
            return "%s (%d Mo, inconnu)" % (name, mo)
    return None


def longp(path):
    """Chemin absolu au format long de Windows : le worktree est profond, les fichiers d'arène dépassent 260 caractères."""
    p = os.path.abspath(path)
    return p if os.name != "nt" or p.startswith("\\\\?\\") else "\\\\?\\" + p


def strip(text):
    return re.sub("§.", "", text)


class Partie:
    def __init__(self, deroule, acte, R, monde, ports, captures, ram_min):
        self.R = R
        self.acte = acte
        self.monde = monde
        self.PORT, self.RCON_PORT, self.RCON_PASS = ports
        self.captures = captures
        self.ram_min = ram_min
        self.wt = os.path.basename(subprocess.run(["git", "rev-parse", "--show-toplevel"], capture_output=True, text=True).stdout.strip())
        self.log = open(os.path.join(R, "deroule.log"), "a", encoding="utf-8")
        self.results = []
        self.server = None
        self.server_n = 0
        self.server_pid = None
        self.clients = {}       # n -> Popen (gradle)
        self.client_pid = {}    # n -> pid de la JVM
        self.seq = {}
        self.out_mark = {}
        self.out_prev = {}
        self.pd_last = {1: "", 2: ""}
        self.last_client = 1
        self.rcon_last = ""
        self.log_mark = 0
        self.arret = None       # raison de l'arrêt (jeu détecté)
        self.lock = threading.Lock()
        # Variables gardées d'un acte à l'autre (position des hôtels de ville…) : run/partie-finale/vars.json
        self.vars_path = os.path.join(R, "..", "vars.json")
        try:
            with open(self.vars_path, encoding="utf-8") as f:
                self.vars = json.load(f)
        except (OSError, ValueError):
            self.vars = {}
        self.nbt_last = ""
        self.sauter = 0
        with open(deroule, encoding="utf-8") as f:
            self.lines = f.read().splitlines()

    # ---------- compte rendu ----------
    def say(self, line):
        with self.lock:
            print(line, flush=True)
            self.log.write(time.strftime("%H:%M:%S ") + line + "\n")
            self.log.flush()

    def check(self, kind, pattern, label, text):
        ok = re.search(pattern, text, re.S | re.I) is not None
        if kind.startswith("ko"):
            ok = not ok
        self.results.append((ok, label or pattern))
        self.say(("PASS " if ok else "FAIL ") + (label or pattern) + ("" if ok else "   [attendu %s%s]" % ("absence de " if kind.startswith("ko") else "", pattern)))

    # ---------- garde ----------
    def mes_pids(self):
        s = set(p for p in [self.server_pid] + list(self.client_pid.values()) if p)
        for p in [self.server] + list(self.clients.values()):
            if p is not None:
                s.add(p.pid)
        return s

    def garde(self):
        while self.arret is None:
            time.sleep(GARDE_PERIODE)
            try:
                procs, ram = processus()
                # à un client (mode repli), un jeu est permis ; seule la RAM libre arrête la partie
                jeu = jeu_detecte(procs, self.mes_pids()) if os.environ.get("CLIENTS", "2") == "2" else None
                if not jeu and ram is not None and ram < RAM_PLANCHER_MO:
                    jeu = "RAM libre %d Mo < %d Mo" % (ram, RAM_PLANCHER_MO)
            except Exception as e:
                self.say("garde : lecture des processus impossible (%s)" % e)
                continue
            if jeu:
                self.arret = jeu
                self.say("!!! JEU DÉTECTÉ : %s. Arrêt propre des processus de la partie (PID %s)." % (jeu, sorted(self.mes_pids())))
                self.tout_arreter()
                return

    def tout_arreter(self):
        for n in list(self.clients):
            self.client_quit(n, attente=40)
        if self.server is not None:
            self.server_stop(attente=180)
        self.balayer()

    def balayer(self, duree=90):
        """Tant qu'une JVM de la partie (serveur, client 1 ou 2 de ce worktree) existe encore, y compris un client que Gradle
        finissait de lancer, on la tue : elles sont à nous, le verrou client est pris pour toute la partie."""
        fin = time.time() + duree
        vues = 0
        while time.time() < fin:
            pids = [x for x in (self.jvm_pid(m) for m in ("pilote1Run", "pilote2Run", "serverRun")) if x]
            for x in pids:
                self.say("balayage : JVM %d de la partie encore là, arrêtée" % x)
                self.kill(x)
            vues = 0 if pids else vues + 1
            if vues >= 3:
                return
            time.sleep(10)

    def kill_arbre(self, pid):
        if pid:
            subprocess.run(["taskkill", "/T", "/F", "/PID", str(pid)], capture_output=True)

    # ---------- serveur ----------
    def rcon(self, cmd, timeout=60):
        s = socket.create_connection(("127.0.0.1", int(self.RCON_PORT)), timeout=timeout)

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
            send(1, 3, self.RCON_PASS)
            i, _ = recv()
            if i == -1:
                raise ConnectionError("rcon refusé")
            send(2, 2, cmd)
            _, text = recv()
            return strip(text)
        finally:
            s.close()

    def gradle(self, task, log, xmx):
        env = dict(os.environ)
        # Mémoire bornée de la JVM du jeu : JAVA_TOOL_OPTIONS passe par le démon Gradle jusqu'à la JVM lancée ; celle du
        # démon et du wrapper gardent leur propre -Xmx (ligne de commande, prioritaire).
        env["JAVA_TOOL_OPTIONS"] = "-Xmx%s" % xmx
        return subprocess.Popen(["cmd", "/c", os.path.abspath("gradlew.bat"), task, "--console=plain"], stdin=subprocess.DEVNULL,
                                stdout=open(log, "w", encoding="utf-8", errors="replace"), stderr=subprocess.STDOUT, env=env)

    def jvm_pid(self, marqueur):
        ps = ("Get-CimInstance Win32_Process -Filter \"name='java.exe'\" | Where-Object { $_.CommandLine -like '*%s*%s*' -and "
              "$_.CommandLine -notlike '*GradleDaemon*' -and $_.CommandLine -notlike '*gradle-wrapper*' } | ForEach-Object { $_.ProcessId }") % (self.wt, marqueur)
        out = subprocess.run(["powershell.exe", "-NoProfile", "-Command", ps], capture_output=True, text=True).stdout.split()
        return int(out[0]) if out else None

    def noter_pids(self):
        with open(os.path.join(self.R, "pids.txt"), "w", encoding="utf-8") as f:
            f.write("serveur gradle=%s jvm=%s\n" % (self.server.pid if self.server else "-", self.server_pid or "-"))
            for n, p in self.clients.items():
                f.write("client%d gradle=%s jvm=%s\n" % (n, p.pid, self.client_pid.get(n) or "-"))

    def server_start(self):
        self.server_n += 1
        log = os.path.join(self.R, "serveur-%d.log" % self.server_n)
        self.server = self.serveur_livre(log) if PROD else self.gradle("runServer", log, os.environ.get("XMX_SERVEUR", "4G"))
        start = time.time()
        while time.time() - start < 1200 and self.arret is None:
            if self.server.poll() is not None:
                return "ERREUR serveur arrêté (code %s), voir %s" % (self.server.returncode, log)
            try:
                self.rcon("list", timeout=5)
                self.log_mark = 0
                self.server_pid = self.jvm_pid("serverRun")
                self.noter_pids()
                return "ok, prêt en %d s (JVM %s)" % (time.time() - start, self.server_pid)
            except OSError:
                time.sleep(3)
        return "ERREUR serveur pas prêt en 20 min"

    def serveur_livre(self, log):
        """Le serveur livré à Luca (launcher/serveur/, NeoForge installé) au lieu de runServer : seuls les comptes, les ports et la
        mémoire changent. L'étiquette le fait reconnaître comme une JVM de ce worktree."""
        path = os.path.join(PROD, "server.properties")
        with open(path, encoding="utf-8") as f:
            text = f.read()
        for k, v in (("online-mode", "false"), ("enforce-secure-profile", "false"), ("server-port", self.PORT), ("enable-rcon", "true"),
                     ("rcon.port", self.RCON_PORT), ("rcon.password", self.RCON_PASS)):
            text = re.sub(r"(?m)^%s=.*\n?" % re.escape(k), "", text).rstrip("\n") + "\n%s=%s\n" % (k, v)
        with open(path, "w", encoding="utf-8") as f:
            f.write(text)
        return subprocess.Popen(["java", "@user_jvm_args.txt", "-Xms1G", "-Xmx" + os.environ.get("XMX_SERVEUR", "4G"),
                                 "-Dinterregne.essai=" + os.path.join(os.getcwd(), "serverRun"),
                                 "@libraries/net/neoforged/neoforge/21.1.268/win_args.txt", "nogui"], cwd=PROD, stdin=subprocess.DEVNULL,
                                stdout=open(log, "w", encoding="utf-8", errors="replace"), stderr=subprocess.STDOUT)

    def server_stop(self, attente=300):
        if self.server is None:
            return "pas de serveur"
        try:
            self.rcon("stop")
        except OSError:
            pass
        try:
            self.server.wait(attente)
        except subprocess.TimeoutExpired:
            self.kill(self.server_pid)
            self.server.wait(60)
            self.server = None
            return "ERREUR le serveur ne s'arrête pas en %d s : tué" % attente
        self.server = None
        self.server_pid = None
        return "ok"

    def server_kill(self):
        if self.server is None:
            return "pas de serveur"
        pid = self.server_pid or self.jvm_pid("serverRun")
        if not pid:
            return "ERREUR JVM du serveur introuvable"
        self.kill(pid)
        try:
            self.server.wait(120)
        except subprocess.TimeoutExpired:
            pass
        self.server = None
        self.server_pid = None
        return "ok, JVM %d tuée" % pid

    def kill(self, pid):
        if pid:
            subprocess.run(["powershell.exe", "-NoProfile", "-Command", "Stop-Process -Id %d -Force -ErrorAction SilentlyContinue" % pid],
                           capture_output=True)

    # ---------- clients ----------
    def pdir(self, n):
        return os.path.join("run", "client%d" % n, "playdriver")

    def client_start(self, n):
        if n in self.clients and self.clients[n].poll() is None:
            return "déjà lancé"
        if any(c.poll() is None for c in self.clients.values()):
            # Un second client : RAM revérifiée juste avant
            _, ram = processus()
            if ram is not None and ram < 4096:
                return "ERREUR RAM libre %d Mo : second client refusé" % ram
        d = self.pdir(n)
        shutil.rmtree(d, ignore_errors=True)
        os.makedirs(d, exist_ok=True)
        old = os.path.join("run", "client%d" % n, "logs", "latest.log")
        if os.path.exists(old):
            os.remove(old)
        self.seq[n] = 0
        self.out_mark[n] = self.out_prev[n] = 0
        self.clients[n] = self.gradle("runPilote%d" % n, os.path.join(self.R, "client%d.log" % n), os.environ.get("XMX_CLIENT", "3G"))
        start = time.time()
        while time.time() - start < 1200 and self.arret is None:
            if self.clients[n].poll() is not None:
                return "ERREUR client %d arrêté (code %s)" % (n, self.clients[n].returncode)
            # PID de la JVM noté dès qu'elle existe : un arrêt pendant le démarrage la retrouve
            if not self.client_pid.get(n):
                self.client_pid[n] = self.jvm_pid("pilote%dRun" % n)
                if self.client_pid[n]:
                    self.noter_pids()
            if os.path.exists(old):
                with open(old, encoding="utf-8", errors="replace") as f:
                    if "[playdriver] actif" in f.read():
                        self.client_pid[n] = self.jvm_pid("pilote%dRun" % n)
                        self.noter_pids()
                        return "ok, client %d prêt en %d s (JVM %s)" % (n, time.time() - start, self.client_pid[n])
            time.sleep(3)
        return "ERREUR client %d pas prêt en 20 min" % n

    def client_quit(self, n, attente=120):
        p = self.clients.get(n)
        if p is None or p.poll() is not None:
            self.clients.pop(n, None)
            return "pas de client %d" % n
        try:
            self.pd(n, "quit", timeout=30)
            p.wait(attente)
            r = "ok"
        except Exception:
            self.kill(self.client_pid.get(n) or self.jvm_pid("pilote%dRun" % n))
            self.kill_arbre(p.pid)
            r = "client %d tué (pas fermé en %d s)" % (n, attente)
        self.clients.pop(n, None)
        self.client_pid.pop(n, None)
        return r

    def client_kill(self, n):
        pid = self.client_pid.get(n) or self.jvm_pid("pilote%dRun" % n)
        self.kill(pid)
        p = self.clients.pop(n, None)
        if p is not None:
            try:
                p.wait(60)
            except subprocess.TimeoutExpired:
                pass
        self.client_pid.pop(n, None)
        return "ok, JVM %s tuée" % pid

    def outbox(self, n):
        path = os.path.join(self.pdir(n), "outbox.txt")
        if not os.path.exists(path):
            return []
        with open(path, encoding="utf-8", errors="replace") as f:
            return f.read().splitlines()

    def pd(self, n, order, timeout=900):
        p = self.clients.get(n)
        if p is None or p.poll() is not None:
            return "ERREUR pas de client %d" % n
        self.seq[n] += 1
        seq = self.seq[n]
        self.out_prev[n] = self.out_mark[n]
        self.out_mark[n] = len(self.outbox(n))
        inbox = os.path.join(self.pdir(n), "inbox.txt")
        with open(inbox + ".tmp", "w", encoding="utf-8") as f:
            f.write(order + "\n")
        os.replace(inbox + ".tmp", inbox)
        pat = re.compile(r"^\d+ #%d .* -> (.*)$" % seq)
        start = time.time()
        while time.time() - start < timeout:
            for line in self.outbox(n)[self.out_mark[n]:]:
                m = pat.match(line)
                if m:
                    return m.group(1)
            if p.poll() is not None:
                return "ERREUR client %d arrêté" % n
            if self.arret is not None and order != "quit":
                return "ERREUR partie arrêtée"
            time.sleep(0.3)
        return "ERREUR pas de réponse en %d s" % timeout

    def since_prev(self, n):
        return "\n".join(self.outbox(n)[self.out_prev.get(n, 0):])

    def server_log(self):
        path = os.path.join(PROD or os.path.join("run", "server"), "logs", "latest.log")
        if not os.path.exists(path):
            return ""
        with open(path, encoding="utf-8", errors="replace") as f:
            return f.read()

    # ---------- mondes et états ----------
    def depart(self, nom):
        if self.server is not None:
            return "ERREUR serveur en marche"
        src = os.path.join(self.R, "..", "etats", nom)
        if not os.path.isdir(src):
            src = self.monde if nom == "monde" else nom
        if not os.path.exists(os.path.join(src, "level.dat")):
            return "ERREUR pas de monde : %s" % src
        shutil.rmtree(longp(os.path.join("run", "server", "world")), ignore_errors=True)
        shutil.copytree(longp(src), longp(os.path.join("run", "server", "world")), ignore=shutil.ignore_patterns("session.lock"))
        return "ok, depuis %s" % os.path.normpath(src)

    def etat(self, nom):
        if self.server is not None:
            return "ERREUR serveur en marche"
        dst = os.path.join(self.R, "..", "etats", nom)
        shutil.rmtree(longp(dst), ignore_errors=True)
        shutil.copytree(longp(os.path.join("run", "server", "world")), longp(dst), ignore=shutil.ignore_patterns("session.lock"))
        return "ok, %s" % os.path.normpath(dst)

    # ---------- relevé ----------
    def releve(self, nom):
        if self.server is not None:
            r = self.rcon("save-all flush", timeout=180)
            if "Saved" not in r:
                return "ERREUR save-all : " + r
        sys.path.insert(0, HERE)
        import partie_finale_releve as pr
        data = pr.relever(os.path.join("run", "server", "world"), os.path.join("run", "server", "usercache.json"))
        os.makedirs(os.path.join(self.R, "..", "releves"), exist_ok=True)
        with open(os.path.join(self.R, "..", "releves", nom + ".json"), "w", encoding="utf-8") as f:
            json.dump(data, f, ensure_ascii=False, indent=0, sort_keys=True)
        return "ok, %d valeurs (%s)" % (len(data), pr.resume(data))

    def compare(self, a, b, label, filtre=None):
        sys.path.insert(0, HERE)
        import partie_finale_releve as pr
        with open(os.path.join(self.R, "..", "releves", a + ".json"), encoding="utf-8") as f:
            da = json.load(f)
        with open(os.path.join(self.R, "..", "releves", b + ".json"), encoding="utf-8") as f:
            db = json.load(f)
        if filtre:
            f_ = re.compile(filtre)
            da = {k: v for k, v in da.items() if f_.search(k)}
            db = {k: v for k, v in db.items() if f_.search(k)}
        diffs, ignored = pr.comparer(da, db, os.path.join(HERE, "partie_finale", "ignore.txt"))
        out = os.path.join(self.R, "..", "releves", "%s__%s.txt" % (a, b))
        with open(out, "w", encoding="utf-8") as f:
            f.write("%d écarts, %d ignorés (clés volatiles)\n" % (len(diffs), len(ignored)))
            f.writelines(d + "\n" for d in diffs)
            f.write("\n--- ignorés ---\n")
            f.writelines(d + "\n" for d in ignored)
        for d in diffs[:40]:
            self.say("   écart " + d[:300])
        self.results.append((not diffs, label or ("rien de perdu entre %s et %s" % (a, b))))
        self.say(("PASS " if not diffs else "FAIL ") + (label or ("rien de perdu entre %s et %s" % (a, b)))
                 + " (%d écarts, %d ignorés, %s)" % (len(diffs), len(ignored), out))

    # ---------- déroulé ----------
    def run(self, line):
        line = line.rstrip()
        if not line or line.lstrip().startswith("#"):
            return True
        if self.arret is not None:
            return False
        if self.sauter > 0:
            self.sauter -= 1
            self.say("(sauté) " + line)
            return True
        line = line.replace("$PORT", self.PORT)
        for k in sorted(self.vars, key=len, reverse=True):
            line = line.replace("$" + k, str(self.vars[k]))
        label = ""
        if " :: " in line:
            line, label = line.split(" :: ", 1)
        n = None
        m = re.match(r"^([12]):\s*(.*)$", line)
        if m:
            n, line = int(m.group(1)), m.group(2)
        verb, _, arg = line.partition(" ")
        if verb == "fin":
            return False
        if verb == "==":
            self.say("\n== " + arg)
        elif verb == "note":
            self.say("NOTE " + arg)
        elif verb == "ensemble":
            ordres = [o.strip() for o in arg.split("||")]
            retours = {}
            fils = [threading.Thread(target=lambda i=i, o=o: retours.__setitem__(i, self.pd(i, o))) for i, o in enumerate(ordres, 1)]
            for f in fils:
                f.start()
            for f in fils:
                f.join()
            for i, o in enumerate(ordres, 1):
                self.say("%d: %s -> %s" % (i, o, retours[i]))
        elif verb == "depart":
            self.say("depart %s -> %s" % (arg, self.depart(arg)))
        elif verb == "etat":
            self.say("etat %s -> %s" % (arg, self.etat(arg)))
        elif verb == "serveur-start":
            self.say("serveur-start -> " + self.server_start())
        elif verb == "serveur-stop":
            self.say("serveur-stop -> " + self.server_stop())
        elif verb == "serveur-kill":
            self.say("serveur-kill -> " + self.server_kill())
        elif verb in ("client-start", "client-quit", "client-kill"):
            k = int(arg or n or 1)
            r = {"client-start": self.client_start, "client-quit": self.client_quit, "client-kill": self.client_kill}[verb](k)
            self.say("%s %d -> %s" % (verb, k, r))
        elif verb == "dors":
            end = time.time() + float(arg)
            while time.time() < end and self.arret is None:
                time.sleep(0.5)
        elif verb == "rcon":
            try:
                self.rcon_last = self.rcon(arg)
            except OSError as e:
                self.rcon_last = "ERREUR rcon " + str(e)
            self.say("rcon " + arg + " -> " + self.rcon_last.replace("\n", " ¶ ")[:1500])
        elif verb == "marque":
            self.log_mark = len(self.server_log())
        elif verb in ("ok", "ko"):
            text = self.pd_last.get(n or self.last_client, "")
            if text.startswith("ERREUR"):
                # un ordre en échec ne prouve rien, même si le motif cherché y figure
                self.results.append((False, label or arg))
                self.say("FAIL " + (label or arg) + "   [l'ordre a échoué : %s]" % text[:200])
            else:
                self.check(verb, arg, label, text)
        elif verb in ("ok-rcon", "ko-rcon"):
            self.check(verb, arg, label, self.rcon_last)
        elif verb in ("ok-sortie", "ko-sortie"):
            self.check(verb, arg, label, self.since_prev(n or self.last_client))
        elif verb in ("ok-log", "ko-log"):
            text = self.server_log()
            self.check(verb, arg, label, text[self.log_mark:] if self.log_mark <= len(text) else text)
        elif verb == "si":
            # si N <texte> [k] : les k lignes suivantes (1 par défaut) ne se jouent que si l'écran du client N contient texte
            parts = arg.split()
            k, texte, nb = int(parts[0]), parts[1], int(parts[2]) if len(parts) > 2 else 1
            ecran = self.pd(k, "screen")
            if texte.lower() not in ecran.lower():
                self.sauter = nb
            self.say("si %s -> %s" % (arg, "oui" if not self.sauter else "non"))
        elif verb == "config":
            # réglage du mod dans le monde du serveur (relu à chaud par NeoForge) : config <clé> <valeur>
            k, _, v = arg.partition(" ")
            path = os.path.join(PROD, "config", "interregne-server.toml") if PROD else os.path.join("run", "server", "world", "serverconfig", "interregne-server.toml")
            if not os.path.exists(path):
                # ce serveur de dev range la config du mod dans run/server/config (remise en place par partie_finale.sh)
                path = os.path.join("run", "server", "config", "interregne-server.toml")
            try:
                with open(path, encoding="utf-8") as f:
                    text = f.read()
                new, n = re.subn(r"(?m)^(\s*)%s\s*=.*$" % re.escape(k), lambda m: "%s%s = %s" % (m.group(1), k, v), text)
                with open(path, "w", encoding="utf-8") as f:
                    f.write(new)
                self.say("config %s = %s -> %s" % (k, v, "ok" if n else "ERREUR clé absente"))
            except OSError as e:
                self.say("config %s -> ERREUR %s" % (k, e))
        elif verb == "capte":
            # capte NOM1,NOM2 <regex> : groupes de la regex dans la dernière réponse rcon, gardés comme « set »
            noms, _, rx = arg.partition(" ")
            m = re.search(rx, self.rcon_last)
            if m:
                for k, v in zip(noms.split(","), m.groups()):
                    self.vars[k] = v
                with open(self.vars_path, "w", encoding="utf-8") as f:
                    json.dump(self.vars, f, indent=1)
            self.say("capte %s -> %s" % (noms, m.groups() if m else "RIEN"))
        elif verb == "set":
            k, _, v = arg.partition(" ")
            self.vars[k] = v
            with open(self.vars_path, "w", encoding="utf-8") as f:
                json.dump(self.vars, f, indent=1)
            self.say("set %s = %s" % (k, v))
        elif verb == "nbt":
            path, _, keys = arg.partition(" ")
            try:
                import nbtlib
                node = nbtlib.load(os.path.join("run", "server", "world", path))
                for k in keys.split("/"):
                    node = node[k]
                self.nbt_last = str(node)
            except Exception as e:
                self.nbt_last = "ERREUR nbt " + repr(e)
            self.say("nbt " + arg + " -> " + self.nbt_last[:800])
        elif verb in ("ok-client", "ko-client"):
            # journal du client N (lignes [Musique] de /musique, qui ne passent pas par le chat)
            k, _, pat = arg.partition(" ")
            path = os.path.join("run", "client%s" % k, "logs", "latest.log")
            text = open(path, encoding="utf-8", errors="replace").read() if os.path.exists(path) else ""
            self.check(verb, pat, label, text)
        elif verb in ("ok-nbt", "ko-nbt"):
            self.check(verb, arg, label, self.nbt_last)
        elif verb == "releve":
            self.say("releve %s -> %s" % (arg, self.releve(arg)))
        elif verb == "compare":
            parts = arg.split()
            self.compare(parts[0], parts[1], label, parts[2] if len(parts) > 2 else None)
        elif verb == "capture":
            k, nom = arg.split(" ", 1)
            r = self.pd(int(k), "shot " + nom)
            src = os.path.join(self.pdir(int(k)), "out", nom + ".png")
            if os.path.exists(src) and self.captures:
                os.makedirs(self.captures, exist_ok=True)
                shutil.copy(src, os.path.join(self.captures, "%s-%s.png" % (self.acte, nom)))
            self.say("capture %s %s -> %s" % (k, nom, r))
        else:
            k = n or 1
            self.last_client = k
            self.pd_last[k] = self.pd(k, line)
            m = re.search(r" pos (-?[\d.]+) (-?[\d.]+) (-?[\d.]+),", self.pd_last[k])
            if m:
                import math
                x, y, z = (math.floor(float(v)) for v in m.groups())
                self.vars.update({"X%d" % k: x, "Y%d" % k: y, "Z%d" % k: z, "S%d" % k: y - 1})
            self.say("%d: %s -> %s" % (k, line, self.pd_last[k][:1500]))
        return True

    def safe(self, line):
        try:
            return self.run(line)
        except Exception:
            self.say("ERREUR sur « %s » : %s" % (line, traceback.format_exc().replace("\n", " ¶ ")))
            self.results.append((False, "exception sur « %s »" % line))
            return True

    def jouer(self):
        threading.Thread(target=self.garde, daemon=True).start()
        try:
            going = True
            for line in self.lines:
                if not self.safe(line):
                    going = False
                    break
            if os.environ.get("INTERACTIF") == "1" and going:
                suite = os.path.join(self.R, "suite.txt")
                self.say("(interactif : ordres dans %s, « fin » pour finir)" % suite)
                while going and self.arret is None:
                    if os.path.exists(suite):
                        with open(suite, encoding="utf-8") as f:
                            more = f.read().splitlines()
                        os.remove(suite)
                        for line in more:
                            if not self.safe(line):
                                going = False
                                break
                        self.say("(attente)")
                    else:
                        time.sleep(1)
        finally:
            if self.arret is None:
                for k in list(self.clients):
                    self.client_quit(k)
                if self.server is not None:
                    self.server_stop()
                self.balayer(40)
            bad = [l for ok, l in self.results if not ok]
            summary = "%d PASS, %d FAIL" % (len(self.results) - len(bad), len(bad))
            if self.arret:
                summary += " ; PARTIE ARRÊTÉE : jeu détecté (%s)" % self.arret
            with open(os.path.join(self.R, "resultat.txt"), "w", encoding="utf-8") as f:
                f.write(summary + "\n" + "".join("FAIL " + l + "\n" for l in bad))
            self.say("\n" + summary)
        return 3 if self.arret else (1 if bad else 0)


def main():
    cmd = sys.argv[1]
    if cmd == "garde":
        # Avant de lancer : aucun jeu, assez de RAM. Code 0 = ok, 3 = jeu, 4 = RAM.
        ram_min = int(sys.argv[2])
        procs, ram = processus()
        jeu = jeu_detecte(procs, set())
        if jeu and os.environ.get("CLIENTS", "2") != "2":
            # Un seul client caché : la règle ordinaire du verrou (un client à la fois, même pendant un jeu)
            print("jeu en cours (%s), mais un seul client caché : permis" % jeu)
            jeu = None
        if jeu:
            print("jeu en cours : %s" % jeu)
            return 3
        if ram is not None and ram < ram_min:
            print("RAM libre %d Mo < %d Mo" % (ram, ram_min))
            return 4
        print("ok : aucun jeu, RAM libre %s Mo" % ram)
        return 0
    if cmd == "jouer":
        deroule, acte, R, monde, port, rport, rpass, captures, ram_min = sys.argv[2:11]
        return Partie(deroule, acte, R, monde, (port, rport, rpass), captures, int(ram_min)).jouer()
    return 2


if __name__ == "__main__":
    sys.exit(main())
