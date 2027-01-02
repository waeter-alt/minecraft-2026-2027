# Pilote de la guerre simple (tools/guerre_simple.sh) : le pilote de la partie finale (tools/partie_finale.py, mêmes ordres),
# sur un monde à part, avec ce qu'une bataille demande de plus :
#   monde                       recopie le monde gardé dans run/server/guerre_simple ; serveur arrêté
#   garde-monde [nom]           garde run/server/guerre_simple pour les passages suivants ; serveur arrêté. Avec un nom : dans
#                               run/client/saves/<nom>, commandes permises, pour un client seul (banc de fluidité)
#   attends <s> <regex>         jusqu'à ce que le journal du serveur, depuis « marque », contienne regex ; ses groupes nommés
#                               deviennent des variables ; FAIL si rien n'est venu
#   calme <s> <nom>             laisse tourner et retient ces secondes comme fenêtre de ticks
#   fenetre <nom> <a> <b>       fenêtre de ticks entre deux heures en millisecondes (variables captées par « attends »)
#   calcul <NOM> <opération>    garde dans $NOM le résultat d'une opération sur des entiers (+ - * // et parenthèses)
#   heure <NOM>                 garde l'heure, en millisecondes, dans la variable $NOM
#   ticks                       pour chaque fenêtre, écrits dans ticks.txt : durée des ticks, et temps réel entre deux fins de
#                               tick (ce que le serveur fait entre deux ticks n'est dans la durée d'aucun), puis les arrêts
#   montre <fichier>            recopie un fichier du dossier du passage dans le compte rendu
#   cadre N <joueur> <moment> [nom]   place le client N devant le rassemblement, la brèche ou le repli, puis en garde l'image
# Lancé par guerre_simple.sh, jamais seul (verrou, drapeau, ménage).
import gzip, json, os, re, shutil, sys, time

ICI = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.dirname(ICI))
import partie_finale as pf

MONDE = "guerre_simple"
# Entre deux fins de tick, 50 ms quand tout va bien : au double, un tick a manqué
ARRET_MS = 100


def centile(valeurs, part):
    return valeurs[min(len(valeurs) - 1, int(len(valeurs) * part))]


class Guerre(pf.Partie):
    def __init__(self, *args):
        super().__init__(*args)
        self.fenetres = {}
        self.actif = os.path.join("run", "server", MONDE)

    def rcon(self, cmd, timeout=900):
        # Fonder deux villes fabrique le terrain d'une traite : la réponse peut prendre plusieurs minutes
        return super().rcon(cmd, timeout)

    def note_resultat(self, ok, label):
        self.results.append((ok, label))
        self.say(("PASS " if ok else "FAIL ") + label)

    def attends(self, arg, label):
        secondes, _, motif = arg.partition(" ")
        fin = time.time() + float(secondes)
        while time.time() < fin and self.arret is None:
            texte = self.server_log()
            depuis = texte[self.log_mark:] if self.log_mark <= len(texte) else texte
            m = re.search(motif, depuis)
            if m:
                self.vars.update({k: v for k, v in m.groupdict().items() if v is not None})
                with open(self.vars_path, "w", encoding="utf-8") as f:
                    json.dump(self.vars, f, indent=1)
                self.note_resultat(True, "%s   [%s]" % (label or motif, m.group(0)[:300]))
                return
            rate = re.search(r"\[(banc|mesure|bataille)\] ÉCHEC.*|\[war\] terrain de .* est annulée", depuis)
            if rate:
                self.note_resultat(False, "%s   [%s]" % (label or motif, rate.group(0)[:300]))
                return
            if self.server is None or self.server.poll() is not None:
                break
            time.sleep(1)
        self.note_resultat(False, "%s   [rien au journal en %s s]" % (label or motif, secondes))

    def ticks(self):
        lus = []
        with open(os.path.join(self.R, "ticks.csv"), encoding="utf-8", errors="replace") as f:
            next(f)
            for ligne in f:
                t = ligne.split(";")
                if len(t) >= 3 and t[1].isdigit():
                    h = int(t[1])
                    # (heure de fin, durée, temps depuis la fin du tick d'avant, numéro)
                    lus.append((h, float(t[2].replace(",", ".")), h - lus[-1][0] if lus else 0, t[0]))
        sortie = ["%-14s %6s  %9s %9s %9s %8s  %9s %9s %9s" % ("fenêtre", "ticks", "médiane", "99e", "pire", "> 50 ms", "écart 99e", "pire", "> %d ms" % ARRET_MS)]
        arrets = []
        for nom, (a, b) in self.fenetres.items():
            dedans = [t for t in lus if a <= t[0] <= b]
            v = sorted(t[1] for t in dedans)
            e = sorted(t[2] for t in dedans)
            if len(v) < max(1, (b - a) / 1000 * 4):
                self.note_resultat(False, "ticks « %s » : %d ticks seulement en %.1f s" % (nom, len(v), (b - a) / 1000))
            if not v:
                continue
            sortie.append("%-14s %6d  %6.2f ms %6.2f ms %6.1f ms %8d  %6d ms %6d ms %9d" % (
                nom, len(v), centile(v, 0.5), centile(v, 0.99), v[-1], sum(x > 50 for x in v), centile(e, 0.99), e[-1], sum(x > ARRET_MS for x in e)))
            arrets += [(nom,) + t for t in dedans if t[2] > ARRET_MS]
            self.results.append((True, "ticks " + nom))
        if arrets:
            sortie += ["", "Plus de %d ms entre deux fins de tick :" % ARRET_MS]
            sortie += ["  %-14s %s.%03d  tick %s : %d ms, dont %.1f dans le tick" % (nom, time.strftime("%H:%M:%S", time.localtime(h / 1000)), h % 1000, n, ecart, ms)
                       for nom, h, ms, ecart, n in arrets]
        with open(os.path.join(self.R, "ticks.txt"), "w", encoding="utf-8") as f:
            f.write("\n".join(sortie) + "\n")
        for l in sortie:
            self.say("   " + l)

    def run(self, line):
        nu = line.strip()
        verbe = nu.split(" ", 1)[0]
        if self.arret is not None or self.sauter > 0 or verbe not in ("monde", "garde-monde", "attends", "calme", "fenetre", "heure", "ticks", "montre", "cadre", "calcul"):
            return super().run(line)
        for k in sorted(self.vars, key=len, reverse=True):
            nu = nu.replace("$" + k, str(self.vars[k]))
        nu, _, label = nu.partition(" :: ")
        arg = nu.partition(" ")[2]
        garde = os.path.join("run", "client", "saves", arg) if verbe == "garde-monde" and arg else os.path.join(self.R, "..", "monde")
        if verbe in ("monde", "garde-monde"):
            de, vers = (garde, self.actif) if verbe == "monde" else (self.actif, garde)
            shutil.rmtree(pf.longp(vers), ignore_errors=True)
            shutil.copytree(pf.longp(de), pf.longp(vers), ignore=shutil.ignore_patterns("session.lock"))
            if verbe == "garde-monde" and arg:
                niveau = os.path.join(garde, "level.dat")
                with gzip.open(niveau) as f:
                    nbt = f.read()
                with gzip.open(niveau, "wb") as f:
                    f.write(nbt.replace(b"\x01\x00\x0dallowCommands\x00", b"\x01\x00\x0dallowCommands\x01"))
            self.say(verbe + " -> ok")
        elif verbe == "attends":
            self.attends(arg, label)
        elif verbe == "calme":
            secondes, nom = arg.split(" ", 1)
            debut = int(time.time() * 1000)
            super().run("dors " + secondes)
            self.fenetres[nom] = (debut, int(time.time() * 1000))
        elif verbe == "fenetre":
            nom, a, b = arg.split()
            if a.isdigit() and b.isdigit():
                self.fenetres[nom] = (int(a), int(b))
            else:
                self.note_resultat(False, "fenêtre « %s » sans début ou sans fin" % nom)
        elif verbe == "heure":
            super().run("set %s %d" % (arg, time.time() * 1000))
        elif verbe == "calcul":
            nom, _, operation = arg.partition(" ")
            if re.fullmatch(r"[\d\s+*/()-]+", operation):
                super().run("set %s %d" % (nom, eval(operation)))
            else:
                self.note_resultat(False, "calcul « %s » : une valeur manque" % arg)
        elif verbe == "ticks":
            self.ticks()
        elif verbe == "montre":
            chemin = os.path.join(self.R, arg)
            if not os.path.exists(chemin):
                self.note_resultat(False, "%s absent" % arg)
            else:
                with open(chemin, encoding="utf-8", errors="replace") as f:
                    self.say("--- %s (écrit à %s)\n%s" % (arg, time.strftime("%H:%M:%S", time.localtime(os.path.getmtime(chemin))), f.read().rstrip()))
        elif verbe == "cadre":
            n, joueur, moment, *nom = arg.split()
            super().run("rcon war banc cadre %s %s" % (joueur, moment))
            self.check("ok-rcon", "Cadré", "client %s devant : %s" % (n, moment), self.rcon_last)
            super().run("dors 4")
            super().run("capture %s %s-%s" % (n, nom[0] if nom else moment, joueur.lower()))
        return True


if __name__ == "__main__":
    deroule, acte, R, port, rport, rpass, captures, ram = sys.argv[1:9]
    # Lus par le serveur (ReleveTicks, ReleveBataille) : Gradle passe l'environnement jusqu'à sa JVM
    os.environ["INTERREGNE_TICKS"] = os.path.abspath(os.path.join(R, "ticks.csv"))
    os.environ["INTERREGNE_BATAILLE"] = os.path.abspath(R)
    sys.exit(Guerre(deroule, acte, R, MONDE, (port, rport, rpass), captures, int(ram)).jouer())
