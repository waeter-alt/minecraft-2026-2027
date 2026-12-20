#!/usr/bin/env python3
"""Points de boucle des morceaux d'arène (voir mod/docs/musiques.md, « Boucles des morceaux d'arène »).

    python mod/tools/boucles_musique.py              choisit les points, écrit music_loops.json et les extraits
    python mod/tools/boucles_musique.py --verifier   recontrôle les points écrits ; code 1 si un morceau échoue

Les .ogg ne sont que lus (ceux que ./gradlew syncEnv installe dans mod/run/client). Le jeu joue l'intro une fois puis
[loopStart, loopEnd) sans fin, avec un fondu à puissance constante : la même chose que rendu() ci-dessous.
numpy et soundfile seulement.
"""

import argparse
import hashlib
import json
import re
import sys
from pathlib import Path

import numpy as np
import soundfile as sf

RACINE = Path(__file__).resolve().parents[2]
MUSIQUES = RACINE / "mod/run/client/interregne/musiques/assets/interregne/sounds/music/arene"
FICHES = RACINE / "launcher/pack/interregne/musiques/assets/interregne/sounds/music/arene"
POINTS = RACINE / "mod/src/main/resources/assets/interregne/music_loops.json"
EXTRAITS = RACINE / ".claude/oneshot/arenes-retours-3/boucles"

HOP = 256
WIN = 1024
TEMPO_MIN, TEMPO_MAX = 80.0, 200.0
FONDUS_MS = (50, 30, 80)
AVANCE_S = 0.010  # la coupe tombe juste avant l'attaque du temps fort
CALAGE_S = 0.009  # recherche du calage à l'échantillon (la longueur doit rester à 10 ms d'un nombre de mesures)
FENETRE_S = 0.200  # énergie et spectre de part et d'autre du raccord
TOLERANCE_LONGUEUR_S = 0.010
MESURES_MIN = 32
INTRO_DB, OUTRO_DB = -2, -4  # sous la médiane des mesures : en dessous, on n'est pas encore (ou plus) dans le morceau
POIDS_CORRELATION = 0.3
FINALISTES = 40
EXTRAIT_S = 5.0


def lire(chemin):
    x, sr = sf.read(chemin, dtype="float32", always_2d=True)
    return x, sr


def empreinte(chemin):
    return hashlib.sha256(chemin.read_bytes()).hexdigest()


# --- tempo et grille --------------------------------------------------------------------------------------------------

def attaques(mono, sr):
    """Flux spectral (toutes fréquences, et graves seules) débarrassé de sa moyenne locale."""
    n = 1 + (len(mono) - WIN) // HOP
    fenetre = np.hanning(WIN).astype("float32")
    spectre = np.empty((n, WIN // 2 + 1), np.float32)
    for a in range(0, n, 4000):
        idx = np.arange(a, min(n, a + 4000))[:, None] * HOP + np.arange(WIN)
        spectre[a:a + len(idx)] = np.abs(np.fft.rfft(mono[idx] * fenetre, axis=1))
    log = np.log1p(30 * spectre)
    montee = np.maximum(0, np.diff(log, axis=0, prepend=log[:1]))
    graves = int(np.ceil(200 * WIN / sr)) + 1
    largeur = int(sr / HOP * 0.5) | 1

    def relief(flux):
        return np.maximum(0, flux - np.convolve(flux, np.ones(largeur) / largeur, "same"))

    temps = (np.arange(n) * HOP + WIN / 2) / sr
    return temps, relief(montee.sum(1)), relief(montee[:, :graves].sum(1))


def tempo(env, sr):
    """BPM : le peigne (fondamentale et harmoniques) le plus fort dans la transformée de l'enveloppe d'attaques."""
    taille = 1 << 22
    module = np.abs(np.fft.rfft(env - env.mean(), taille))
    bpms = np.arange(TEMPO_MIN, TEMPO_MAX, 0.001)
    pas_hz = (sr / HOP) / taille
    axe = np.arange(len(module))
    score = sum(np.interp(h * bpms / 60 / pas_hz, axe, module) for h in (1, 2, 4, 8))
    return float(bpms[np.argmax(score)])


def grille(mono, sr, temps, env, graves, bpm):
    """Instant de chaque temps (s) : phase la plus chargée en graves, puis recalée sur les attaques du signal."""
    periode = 60 / bpm
    poids = env / (env.sum() + 1e-9) + 2 * graves / (graves.sum() + 1e-9)
    cases = max(1, int(round(periode * 1000)))
    histo = np.bincount((np.mod(temps, periode) / periode * cases).astype(int) % cases, weights=poids, minlength=cases)
    gauss = np.exp(-0.5 * (np.arange(-30, 31) / 8.0) ** 2)
    lisse = np.convolve(np.r_[histo[-30:], histo, histo[:30]], gauss, "same")[30:-30]
    phase = np.argmax(lisse) / cases * periode
    instants = np.arange(phase, len(mono) / sr, periode)

    h = 64
    enveloppe = np.sqrt(np.convolve(mono.astype(np.float64) ** 2, np.ones(2 * h) / (2 * h), "same"))[::h]
    montee = np.maximum(0, np.diff(np.log(enveloppe + 1e-3)))
    demi = int(0.050 * sr / h)
    cumul = np.zeros(2 * demi + 1)
    for t in instants:
        c = int(t * sr / h)
        if c - demi >= 0 and c + demi + 1 <= len(montee):
            cumul += montee[c - demi:c + demi + 1]
    instants = instants + (np.argmax(cumul) - demi) * h / sr
    return instants[instants >= 0]


def traits(mono, sr, instants, periode):
    """Un vecteur par temps : chroma et énergie par bandes (ce à quoi ressemble ce temps)."""
    taille = 4096
    freq = np.fft.rfftfreq(taille, 1 / sr)
    notes = np.where((freq > 55) & (freq < 2000), np.round(12 * np.log2(np.maximum(freq, 1) / 440)).astype(int) % 12, -1)
    bords = np.geomspace(40, 16000, 25)
    fenetre = np.hanning(taille)
    vecteurs, puissances = [], []
    for t in instants:
        a, b = int(t * sr), int((t + periode) * sr)
        if b > len(mono):
            break
        morceau = mono[a:b]
        p = 0
        for s in range(0, max(1, len(morceau) - taille + 1), taille // 2):
            tranche = morceau[s:s + taille]
            p = p + np.abs(np.fft.rfft(np.pad(tranche, (0, taille - len(tranche))) * fenetre)) ** 2
        chroma = np.array([np.sqrt(p[notes == i]).sum() for i in range(12)])
        chroma /= np.linalg.norm(chroma) + 1e-9
        bandes = [10 * np.log10(p[(freq >= bords[i]) & (freq < bords[i + 1])].sum() + 1e-6) for i in range(24)]
        vecteurs.append(np.r_[chroma * 40, bandes])
        puissances.append(np.mean(morceau.astype(np.float64) ** 2))
    return np.array(vecteurs), np.array(puissances)


class Morceau:
    """Tout ce que l'on mesure sur un fichier : tempo, grille, mesures, fin d'intro et début d'outro."""

    def __init__(self, chemin):
        self.chemin = chemin
        self.x, self.sr = lire(chemin)
        mono = self.x.mean(1)
        temps, env, graves = attaques(mono, self.sr)
        self.bpm = tempo(env, self.sr)
        self.temps = grille(mono, self.sr, temps, env, graves, self.bpm)
        self.traits, puissances = traits(mono, self.sr, self.temps, 60 / self.bpm)
        self.temps = self.temps[:len(self.traits)]

        # temps fort : des 4 phases, celle où le morceau change le plus d'une mesure à l'autre
        nouveaute = np.zeros(len(self.traits))
        for k in range(4, len(self.traits) - 4):
            nouveaute[k] = np.linalg.norm(self.traits[k - 4:k].mean(0) - self.traits[k:k + 4].mean(0))
        phases = [np.sum(np.sort(nouveaute[p::4])[::-1][:8]) for p in range(4)]
        self.phase = int(np.argmax(phases))
        self.mesures = (len(self.traits) - self.phase) // 4

        db = np.array([10 * np.log10(puissances[self.phase + 4 * i:self.phase + 4 * i + 4].mean() + 1e-12) for i in range(self.mesures)])
        def pleines(seuil):
            return [i for i in range(self.mesures - 3) if (db[i:i + 4] >= np.median(db) + seuil).all()]

        self.intro = max(4, pleines(INTRO_DB)[0])  # première mesure après l'intro
        self.outro = pleines(OUTRO_DB)[-1] + 4  # première mesure de l'outro ou du fondu

        ecarts = np.random.default_rng(0).integers(0, len(self.traits), (2000, 2))
        self.ecart_typique = float(np.median(np.linalg.norm(self.traits[ecarts[:, 0]] - self.traits[ecarts[:, 1]], axis=1)))
        self.sauts = np.abs(np.diff(self.x, axis=0)).max(1)
        self.saut_99 = float(np.percentile(self.sauts, 99))
        self.seuils = self._barres_naturelles()

    def debut_mesure(self, i):
        """Échantillon juste avant le premier temps de la mesure i."""
        return int(round((self.temps[self.phase + 4 * i] - AVANCE_S) * self.sr))

    def longueur_mesures(self, n):
        return n * 4 * 60 / self.bpm

    def _barres_naturelles(self):
        """Ce que valent l'écart d'énergie et l'écart de spectre aux barres de mesure ordinaires du morceau."""
        n = int(FENETRE_S * self.sr)
        energies, spectres = [], []
        for i in range(self.intro, min(self.outro + 1, self.mesures)):
            b = self.debut_mesure(i)
            if b - n < 0 or b + n > len(self.x):
                continue
            e, s = ecarts_raccord(self.x[b - n:b], self.x[b:b + n], self.sr)
            energies.append(e)
            spectres.append(s)
        return (float(np.percentile(energies, 5)), float(np.percentile(energies, 95)), float(np.percentile(spectres, 75)))


# --- raccord ----------------------------------------------------------------------------------------------------------

def ecarts_raccord(avant, apres, sr):
    """(écart d'énergie en dB, distance de spectre en dB) entre les deux côtés d'une barre."""
    energie = 10 * np.log10((np.mean(apres.astype(np.float64) ** 2) + 1e-12) / (np.mean(avant.astype(np.float64) ** 2) + 1e-12))

    def bandes(morceau):
        p = np.abs(np.fft.rfft(morceau.mean(1) * np.hanning(len(morceau)))) ** 2
        freq = np.fft.rfftfreq(len(morceau), 1 / sr)
        bords = np.geomspace(40, 16000, 33)
        return np.array([10 * np.log10(p[(freq >= bords[i]) & (freq < bords[i + 1])].sum() + 1e-6) for i in range(32)])

    return float(energie), float(np.sqrt(np.mean((bandes(avant) - bandes(apres)) ** 2)))


def fondu(x, debut, fin, longueur):
    """La queue [fin-longueur, fin) mêlée à puissance constante à [debut-longueur, debut) (comme LoopedPcm)."""
    t = (np.arange(1, longueur + 1) / (longueur + 1))[:, None] * np.pi / 2
    return np.clip(x[fin - longueur:fin] * np.cos(t) + x[debut - longueur:debut] * np.sin(t), -1, 1)


def rendu(x, debut, fin, longueur, avant, apres):
    """Ce qu'on entend autour de la jonction : `avant` échantillons avant le saut, `apres` échantillons après."""
    queue = np.concatenate([x[fin - avant - longueur:fin - longueur], fondu(x, debut, fin, longueur)])
    return np.concatenate([queue[-avant:], x[debut:debut + apres]]), avant


def controle(m, debut, fin, longueur_fondu, mesures):
    """Les quatre critères du raccord. Chaque valeur avec son seuil ; « ok » s'ils passent tous."""
    n = int(FENETRE_S * m.sr)
    son, j = rendu(m.x, debut, fin, longueur_fondu, n + 1, n)
    # saut d'échantillon aux deux coutures : entrée dans le fondu, sortie vers le début de boucle
    entree = j - longueur_fondu
    saut = float(max(np.abs(son[entree] - son[entree - 1]).max(), np.abs(son[j] - son[j - 1]).max()))
    energie, spectre = ecarts_raccord(son[j - n:j], son[j:j + n], m.sr)
    erreur = (fin - debut) / m.sr - m.longueur_mesures(mesures)
    bas, haut, spectre_max = m.seuils
    return {
        "saut": saut, "saut_max": m.saut_99,
        "energie": energie, "energie_min": bas, "energie_max": haut,
        "spectre": spectre, "spectre_max": spectre_max,
        "erreur_ms": erreur * 1000,
        "ok": saut <= m.saut_99 and bas <= energie <= haut and spectre <= spectre_max and abs(erreur) <= TOLERANCE_LONGUEUR_S,
    }


def caler(m, debut, mesures):
    """Fin de boucle : début + les mesures, ajustée à l'échantillon près sur la forme d'onde."""
    mono = m.x.mean(1).astype(np.float64)
    avant, apres = int(0.25 * m.sr), int(0.5 * m.sr)
    theorie = debut + int(round(m.longueur_mesures(mesures) * m.sr))
    marge = int(CALAGE_S * m.sr)
    if debut - avant < 0 or theorie + marge + apres > len(mono):
        return None, 0.0
    cible = mono[debut - avant:debut + apres]
    zone = mono[theorie - marge - avant:theorie + marge + apres]
    taille = 1 << int(np.ceil(np.log2(len(zone) + len(cible))))
    produit = np.fft.irfft(np.fft.rfft(zone, taille) * np.conj(np.fft.rfft(cible, taille)), taille)[:2 * marge + 1]
    carres = np.r_[0, np.cumsum(zone ** 2)]
    normes = np.sqrt((carres[len(cible):len(cible) + 2 * marge + 1] - carres[:2 * marge + 1]) * np.sum(cible ** 2))
    corr = produit / (normes + 1e-12)
    d = int(np.argmax(corr))
    return theorie - marge + d, float(corr[d])


def choisir(m):
    """Parmi les paires de barres les plus ressemblantes qui passent le contrôle, celle qui se raccorde le mieux."""
    f, p = m.traits, m.phase
    corps = m.outro - m.intro
    minimum = max(MESURES_MIN, int(0.5 * corps))
    candidats = []
    for a in range(m.intro, m.outro):
        for b in range(a + minimum, m.outro + 1):
            n = b - a
            if n % 4 or p + 4 * b + 16 > len(f):
                continue
            i, k = p + 4 * a, p + 4 * b
            apres = np.linalg.norm(f[i:i + 16] - f[k:k + 16], axis=1).mean()
            avant = np.linalg.norm(f[i - 16:i] - f[k - 16:k], axis=1).mean()
            note = (0.6 * apres + 0.4 * avant) / m.ecart_typique
            # à ressemblance égale : des carrures de 8 mesures, et la boucle la plus longue
            note += (0.04 if n % 8 else 0) - 0.12 * n / corps
            candidats.append((note, a, n))
    finalistes = []
    for note, a, n in sorted(candidats):
        if len(finalistes) == FINALISTES:
            break
        debut = m.debut_mesure(a)
        fin, correlation = caler(m, debut, n)
        if fin is None:
            continue
        for ms in FONDUS_MS:
            longueur = int(m.sr * ms / 1000)
            resultat = controle(m, debut, fin, longueur, n)
            if resultat["ok"]:
                resultat.update(correlation=correlation, premiere_mesure=a)
                finalistes.append((note - POIDS_CORRELATION * correlation, debut, fin, longueur, n, resultat))
                break
    # la même forme d'onde des deux côtés vaut mieux qu'une ressemblance un peu plus forte à l'échelle des mesures
    return min(finalistes, key=lambda c: c[0])[1:] if finalistes else None


# --- sorties ----------------------------------------------------------------------------------------------------------

def horloge(echantillons, sr):
    s = echantillons / sr
    return "%d:%05.2f" % (int(s // 60), s % 60)


def ligne(nom, bpm, debut, fin, longueur, mesures, sr, r):
    return ("| %s | %.2f | %s | %s | %d | %d ms | %.3f / %.3f | %+.1f (%+.1f à %+.1f) | %.1f / %.1f | %+.1f ms | %s |" % (
        nom, bpm, horloge(debut, sr), horloge(fin, sr), mesures, round(longueur * 1000 / sr),
        r["saut"], r["saut_max"], r["energie"], r["energie_min"], r["energie_max"], r["spectre"], r["spectre_max"],
        r["erreur_ms"], "OK" if r["ok"] else "ÉCHEC"))


ENTETE = ("| Morceau | BPM | Début de boucle | Fin de boucle | Mesures | Fondu | Saut / 99e centile | "
          "Énergie dB (5e à 95e) | Spectre dB / 75e | Longueur | Verdict |\n|" + "---|" * 11)


def ecrire_extrait(dossier, nom, m, debut, fin, longueur):
    dossier.mkdir(parents=True, exist_ok=True)
    n = int(EXTRAIT_S * m.sr)
    son, _ = rendu(m.x, debut, fin, longueur, n, n)
    sf.write(dossier / (nom + "-jonction.wav"), son, m.sr, subtype="PCM_16")


def empreinte_publiee(dossier, nom):
    fiche = dossier / (nom + ".ogg.pw.toml")
    trouve = re.search(r'^hash = "([0-9a-f]{64})"', fiche.read_text(encoding="utf-8"), re.M) if fiche.is_file() else None
    return trouve.group(1) if trouve else None


def noms_publies(fiches):
    return sorted(f.name[:-len(".ogg.pw.toml")] for f in fiches.glob("*.ogg.pw.toml"))


def analyser(args):
    noms = noms_publies(args.fiches)
    # les pistes d'une autre pool (le Domaine impérial, voir musique_domaine.py) gardent leurs points
    anciens = json.loads(args.points.read_text(encoding="utf-8")) if args.points.is_file() else {}
    points = {piste: p for piste, p in anciens.items() if not piste.startswith("music.arene.")}
    lignes, echecs = [], []
    for nom in noms:
        fichier = args.musiques / (nom + ".ogg")
        if not fichier.is_file():
            echecs.append("%s : fichier absent (./gradlew syncEnv) : %s" % (nom, fichier))
            continue
        m = Morceau(fichier)
        choix = choisir(m)
        if choix is None:
            echecs.append("%s : aucune paire de points ne passe le contrôle (%.2f BPM)" % (nom, m.bpm))
            continue
        debut, fin, longueur, mesures, r = choix
        points["music.arene." + nom] = {
            "sha256": empreinte(fichier), "sampleRate": m.sr, "frames": len(m.x),
            "loopStart": debut, "loopEnd": fin, "crossfade": longueur, "bpm": round(m.bpm, 3), "bars": mesures,
        }
        lignes.append(ligne(nom, m.bpm, debut, fin, longueur, mesures, m.sr, r))
        ecrire_extrait(args.extraits, nom, m, debut, fin, longueur)
        print("%s : intro %d mesures, outro à la mesure %d/%d, boucle depuis la mesure %d, corrélation %.2f" % (
            nom, m.intro, m.outro, m.mesures, r["premiere_mesure"], r["correlation"]), flush=True)
    args.points.write_text(json.dumps(points, indent=2) + "\n", encoding="utf-8", newline="\n")
    return lignes, echecs


def verifier(args):
    points = json.loads(args.points.read_text(encoding="utf-8"))
    lignes, echecs = [], []
    for nom in noms_publies(args.fiches):
        p = points.get("music.arene." + nom)
        fichier = args.musiques / (nom + ".ogg")
        if p is None:
            echecs.append("%s : aucun point de boucle" % nom)
            continue
        if not fichier.is_file():
            echecs.append("%s : fichier absent (./gradlew syncEnv) : %s" % (nom, fichier))
            continue
        somme = empreinte(fichier)
        if somme != p["sha256"] or somme != empreinte_publiee(args.fiches, nom):
            echecs.append("%s : l'empreinte du fichier, des points et de la fiche publiée ne concordent pas" % nom)
            continue
        m = Morceau(fichier)
        debut, fin, longueur, mesures = p["loopStart"], p["loopEnd"], p["crossfade"], p["bars"]
        if not (longueur <= debut < fin <= len(m.x) and longueur <= fin - debut and p["frames"] == len(m.x) and p["sampleRate"] == m.sr):
            echecs.append("%s : points hors du fichier" % nom)
            continue
        r = controle(m, debut, fin, longueur, mesures)
        if abs(m.bpm - p["bpm"]) > 0.05:
            echecs.append("%s : tempo remesuré %.3f, écrit %.3f" % (nom, m.bpm, p["bpm"]))
        if debut < m.debut_mesure(m.intro) or fin > m.debut_mesure(m.outro) + int(0.05 * m.sr):
            echecs.append("%s : la boucle déborde sur l'intro ou l'outro" % nom)
        if not r["ok"]:
            echecs.append("%s : le raccord dépasse un seuil" % nom)
        lignes.append(ligne(nom, m.bpm, debut, fin, longueur, mesures, m.sr, r))
        ecrire_extrait(args.extraits, nom, m, debut, fin, longueur)
    return lignes, echecs


def main():
    a = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    a.add_argument("--verifier", action="store_true", help="contrôle les points écrits, sans les changer")
    a.add_argument("--musiques", type=Path, default=MUSIQUES, help="dossier des .ogg (lecture seule)")
    a.add_argument("--fiches", type=Path, default=FICHES, help="dossier des .pw.toml publiés")
    a.add_argument("--points", type=Path, default=POINTS)
    a.add_argument("--extraits", type=Path, default=EXTRAITS, help="jonctions à écouter (hors git)")
    args = a.parse_args()
    sys.stdout.reconfigure(encoding="utf-8")

    lignes, echecs = verifier(args) if args.verifier else analyser(args)
    print("\n" + ENTETE)
    print("\n".join(lignes))
    print("\nExtraits (5 s avant + 5 s après la jonction) : %s" % args.extraits)
    for e in echecs:
        print("ÉCHEC " + e)
    print("%d morceaux contrôlés, %d échec(s)" % (len(lignes), len(echecs)))
    return 1 if echecs or not lignes else 0


if __name__ == "__main__":
    sys.exit(main())
