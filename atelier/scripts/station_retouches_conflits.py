# [claude-build]
"""station_retouches_conflits.py - les retouches de Luca (station_retouches.json) qui tombent sur une case dont le generateur a change le
bloc : avant de poser une refonte du decor, on les lui montre, pour qu'il choisisse (sa retouche, ou le nouveau bloc).
    python atelier/scripts/station_retouches_conflits.py        liste celles de la refonte de la piscine (zone 1 : Hall et Vestiaire)"""
import station_retouches


def conflits(avant, apres, retouches):
    """[(case, bloc d'avant, bloc d'apres, retouche)] : les retouches posees sur une case dont le bloc du generateur a change."""
    return [(p, avant.get(p), apres.get(p), r) for p, r in sorted(retouches.items()) if avant.get(p) != apres.get(p)]


def main():
    import station_acte1 as a1
    liste = conflits(a1.construire(refonte=False)[0], a1.construire()[0], station_retouches.charger())
    for p, av, ap, r in liste:
        print(f"{p} : avant {station_retouches.etat(av) if av else 'rien'} -> refonte {station_retouches.etat(ap) if ap else 'rien'} ; "
              f"retouche de Luca {station_retouches.etat(r)}")
    print(f"{len(liste)} retouche(s) en conflit")


if __name__ == "__main__":
    main()
