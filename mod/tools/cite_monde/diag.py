"""Diagnostic d'une position : colonnes du monde neuf et du monde fini autour, et valeurs du dessin.
  python diag.py <brut> <sortie> <travail> x y z [rayon]"""
import sys, numpy as np
from blocs import Registre, Biomes
import rendu
brut, sortie, trav = sys.argv[1:4]; x, y, z = map(int, sys.argv[4:7]); r = int(sys.argv[7]) if len(sys.argv) > 7 else 1
reg, bio = Registre(), Biomes()
Lb, Lo = rendu.Lecteur(brut, reg, bio), rendu.Lecteur(sortie, reg, bio)
D = np.load(trav + '/dessin.npz'); x0, x1, z0, z1 = D['box']
j = (z - z0, x - x0)
print({k: D[k][j] for k in ('masque', 'modif', 'W', 'G', 'inner', 's', 'eau_nat_gardee')})
ab = lambda i: reg.cles[i].replace('minecraft:', '')[:22].ljust(22)
for dz in range(-r, r + 1):
    for dx in range(-r, r + 1):
        jj = (z + dz - z0, x + dx - x0)
        print(f'-- ({x+dx},{z+dz}) modif={D["modif"][jj]} W={D["W"][jj]} G={D["G"][jj]} s={D["s"][jj]:.2f} garde={D["eau_nat_gardee"][jj]}')
        cb, co = Lb.colonne(x + dx, z + dz), Lo.colonne(x + dx, z + dz)
        for yy in range(y + 3, y - 4, -1):
            print(f'   {yy:4d} brut {ab(cb[yy + 64])} fini {ab(co[yy + 64])}')
