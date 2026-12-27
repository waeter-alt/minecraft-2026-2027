#!/usr/bin/env python3
"""Reculs d'une caravane vus du client, d'apres les positions de l'ordre PlayDriver « caravane ».

    python tools/caravane_recul.py releve.csv [autre.csv...]

Le sens de la marche est celui du trajet du cheval sur 40 ticks : un pas qui va contre lui de plus de 2 cm est un recul,
un pas de plus de 60 cm (trois fois la vitesse reglee) un a-coup.
"""
import csv
import math
import sys
from collections import defaultdict

RECUL, ACOUP, FENETRE = 0.02, 0.60, 40


def lire(chemin):
    traces = defaultdict(dict)
    with open(chemin, encoding="utf-8") as f:
        for l in csv.DictReader(f, delimiter=";"):
            traces[(l["type"], l["id"])][int(l["tick"])] = tuple(float(l[c]) for c in "xyz")
    return traces


def cap(cheval, t):
    """Direction du trajet du cheval autour de t, None s'il ne va nulle part (arret, combat)."""
    a = next((cheval[i] for i in range(t - FENETRE, t + 1) if i in cheval), None)
    b = next((cheval[i] for i in range(t + FENETRE, t - 1, -1) if i in cheval), None)
    if a is None or b is None:
        return None
    dx, dz = b[0] - a[0], b[2] - a[2]
    n = math.hypot(dx, dz)
    return None if n < 1 else (dx / n, dz / n)


def main():
    for chemin in sys.argv[1:]:
        traces = lire(chemin)
        chevaux = [v for (role, _), v in traces.items() if role == "cheval"]
        if not chevaux:
            print(f"{chemin} : aucun cheval vu")
            continue
        cheval = max(chevaux, key=len)
        ts = sorted(cheval)
        caps = {t: cap(cheval, t) for t in ts}
        longueur = sum(math.hypot(cheval[b][0] - cheval[a][0], cheval[b][2] - cheval[a][2]) for a, b in zip(ts[::20], ts[20::20]))
        ys = [p[1] for p in cheval.values()]
        tourne = [math.degrees(math.atan2(c[1], c[0])) for c in caps.values() if c]
        print(f"{chemin} : {len(ts)} ticks ({len(ts) / 20:.0f} s), {longueur:.0f} blocs, denivele {max(ys) - min(ys):.1f}, "
              f"caps {min(tourne):.0f} a {max(tourne):.0f} degres")
        print(f"  {'':12}{'pas':>7}{'reculs':>8}{'max':>8}{'cumul':>8}{'a-coups':>9}{'pas max':>9}")
        par_role = defaultdict(list)
        for (role, _), trace in traces.items():
            for t, p in trace.items():
                if t - 1 in trace and caps.get(t):
                    q = trace[t - 1]
                    dx, dz = p[0] - q[0], p[2] - q[2]
                    par_role[role].append((dx * caps[t][0] + dz * caps[t][1], math.hypot(dx, dz)))
        for role in ("cheval", "charrette", "conducteur", "escorte"):
            pas = par_role.get(role)
            if not pas:
                print(f"  {role:12} absent")
                continue
            reculs = [-a for a, _ in pas if a < -RECUL]
            print(f"  {role:12}{len(pas):7}{len(reculs):8}{max(reculs, default=0):8.2f}{sum(reculs):8.2f}"
                  f"{sum(1 for _, d in pas if d > ACOUP):9}{max(d for _, d in pas):9.2f}")


if __name__ == "__main__":
    main()
