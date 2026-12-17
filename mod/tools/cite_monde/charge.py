"""Relit un .npz de scan.py avec son registre d'états et de biomes."""
import numpy as np

from blocs import Biomes, Registre


def registre_depuis(cles):
    reg = Registre()
    for k in cles:
        k = str(k); n = k.split('[')[0]; props = {}
        if '[' in k:
            for kv in k[k.index('[') + 1:-1].split(','):
                a, b = kv.split('=', 1); props[a] = b
        reg.id(n, **props)
    return reg


def charger(path):
    d = dict(np.load(path))
    reg = registre_depuis(d.pop('cles'))
    bio = Biomes()
    for n in d.pop('biomes'):
        bio.id(str(n))
    return d, reg, bio
