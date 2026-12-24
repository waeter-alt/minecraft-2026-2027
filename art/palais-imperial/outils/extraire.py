"""Copie en mémoire (lecture seule) du palais et de ses abords depuis la save Couronne_vacante -> site.npz (coordonnées du plan)."""
import sys, os, numpy as np
R = os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..', '..'))
sys.path.insert(0, os.path.join(R, 'mod', 'tools', 'cite_monde'))
from blocs import Monde, Registre, Biomes, decode_chunk, est_full
FX, FZ = 56, 1968
X0, X1, Y0, Y1, Z0, Z1 = -115, 115, 60, 200, -300, 70
reg, bio = Registre(), Biomes()
m = Monde(os.path.join(R, 'mod/run/client/saves/Couronne_vacante'))
A = np.zeros((Y1 - Y0 + 1, Z1 - Z0 + 1, X1 - X0 + 1), np.int32)
wx0, wx1, wz0, wz1 = X0 + FX, X1 + FX, Z0 + FZ, Z1 + FZ
for cx in range(wx0 >> 4, (wx1 >> 4) + 1):
    for cz in range(wz0 >> 4, (wz1 >> 4) + 1):
        c = m.chunk(cx, cz)
        if not est_full(c): continue
        b, _ = decode_chunk(c, reg, bio)
        bx, bz = cx * 16, cz * 16
        ax0, ax1, az0, az1 = max(bx, wx0), min(bx + 15, wx1), max(bz, wz0), min(bz + 15, wz1)
        A[:, az0 - wz0:az1 - wz0 + 1, ax0 - wx0:ax1 - wx0 + 1] = b[Y0 + 64:Y1 + 65, az0 - bz:az1 - bz + 1, ax0 - bx:ax1 - bx + 1]
np.savez_compressed(sys.argv[1], A=A, cles=np.array(reg.cles), origine=np.array([X0, Y0, Z0]))
print(A.shape, len(reg.cles))
