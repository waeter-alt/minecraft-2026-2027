"""Lecture / écriture NBT et Anvil (.mca) pour Minecraft 1.21.1, sans dépendance hors numpy.

- NBT : chaque tag garde son type (Byte, Short, Int, Long, Float, Double, String, List, Compound,
  ByteArray, IntArray, LongArray). Relire puis réécrire un tag rend les mêmes octets (ordre des clés conservé).
- Région : Region(path) lit l'en-tête, get(cx, cz) rend le Compound d'un chunk (coordonnées locales 0..31),
  put(cx, cz, compound) le remplace, save(path) réécrit le fichier (zlib ; > 1 Mo -> fichier .mcc externe).
  Compressions lues : 1 gzip, 2 zlib, 3 aucune, 4 lz4 (refusée proprement si le module lz4 manque).
- Blocs : section_blocks(section) -> (palette, ndarray 4096 d'indices, ordre y,z,x) ; pack_states pour réécrire.
"""
from __future__ import annotations

import gzip
import io
import os
import struct
import time
import zlib
from array import array

import numpy as np

# ---------------------------------------------------------------- NBT

class Byte(int):
    tid = 1
class Short(int):
    tid = 2
class Int(int):
    tid = 3
class Long(int):
    tid = 4
class Float(float):
    tid = 5
class Double(float):
    tid = 6
class ByteArray(bytearray):
    tid = 7
class String(str):
    tid = 8
class List(list):
    tid = 9
    def __init__(self, items=(), elem=0):
        super().__init__(items)
        self.elem = elem if elem or not items else items[0].tid
class Compound(dict):
    tid = 10
class IntArray(array):
    tid = 11
    def __new__(cls, items=()):
        return super().__new__(cls, 'i', items)
class LongArray(array):
    tid = 12
    def __new__(cls, items=()):
        return super().__new__(cls, 'q', items)


def _read(buf: memoryview, pos: int, tid: int):
    if tid == 1:
        return Byte(struct.unpack_from('>b', buf, pos)[0]), pos + 1
    if tid == 2:
        return Short(struct.unpack_from('>h', buf, pos)[0]), pos + 2
    if tid == 3:
        return Int(struct.unpack_from('>i', buf, pos)[0]), pos + 4
    if tid == 4:
        return Long(struct.unpack_from('>q', buf, pos)[0]), pos + 8
    if tid == 5:
        return Float(struct.unpack_from('>f', buf, pos)[0]), pos + 4
    if tid == 6:
        return Double(struct.unpack_from('>d', buf, pos)[0]), pos + 8
    if tid == 7:
        n = struct.unpack_from('>i', buf, pos)[0]; pos += 4
        return ByteArray(buf[pos:pos + n]), pos + n
    if tid == 8:
        n = struct.unpack_from('>H', buf, pos)[0]; pos += 2
        return String(bytes(buf[pos:pos + n]).decode('utf-8', 'surrogatepass')), pos + n
    if tid == 9:
        et = buf[pos]; n = struct.unpack_from('>i', buf, pos + 1)[0]; pos += 5
        out = List(elem=et)
        for _ in range(max(n, 0)):
            v, pos = _read(buf, pos, et)
            out.append(v)
        return out, pos
    if tid == 10:
        out = Compound()
        while True:
            t = buf[pos]; pos += 1
            if t == 0:
                return out, pos
            n = struct.unpack_from('>H', buf, pos)[0]; pos += 2
            name = bytes(buf[pos:pos + n]).decode('utf-8', 'surrogatepass'); pos += n
            out[name], pos = _read(buf, pos, t)
    if tid == 11:
        n = struct.unpack_from('>i', buf, pos)[0]; pos += 4
        a = IntArray(); a.frombytes(bytes(buf[pos:pos + 4 * n])); a.byteswap()
        return a, pos + 4 * n
    if tid == 12:
        n = struct.unpack_from('>i', buf, pos)[0]; pos += 4
        a = LongArray(); a.frombytes(bytes(buf[pos:pos + 8 * n])); a.byteswap()
        return a, pos + 8 * n
    raise ValueError(f'tag NBT inconnu {tid} en {pos}')


def _tid(v) -> int:
    t = getattr(v, 'tid', None)
    if t is None:
        raise TypeError(f'valeur NBT sans type explicite : {type(v).__name__} {v!r} (utiliser Int(), String()…)')
    return t


def _write(out: io.BytesIO, v):
    t = _tid(v)
    if t == 1: out.write(struct.pack('>b', v))
    elif t == 2: out.write(struct.pack('>h', v))
    elif t == 3: out.write(struct.pack('>i', v))
    elif t == 4: out.write(struct.pack('>q', v))
    elif t == 5: out.write(struct.pack('>f', v))
    elif t == 6: out.write(struct.pack('>d', v))
    elif t == 7:
        out.write(struct.pack('>i', len(v))); out.write(bytes(v))
    elif t == 8:
        b = v.encode('utf-8', 'surrogatepass'); out.write(struct.pack('>H', len(b))); out.write(b)
    elif t == 9:
        et = v.elem if v else (v.elem or 0)
        if v:
            et = _tid(v[0])
        out.write(struct.pack('>bi', et, len(v)))
        for e in v:
            _write(out, e)
    elif t == 10:
        for k, e in v.items():
            b = k.encode('utf-8', 'surrogatepass')
            out.write(struct.pack('>bH', _tid(e), len(b))); out.write(b)
            _write(out, e)
        out.write(b'\x00')
    elif t in (11, 12):
        a = array(v.typecode, v); a.byteswap()
        out.write(struct.pack('>i', len(v))); out.write(a.tobytes())


def nbt_loads(data: bytes) -> tuple[str, Compound]:
    """Racine NBT nommée (format Java) -> (nom, Compound)."""
    buf = memoryview(data)
    if buf[0] != 10:
        raise ValueError('racine NBT non Compound')
    n = struct.unpack_from('>H', buf, 1)[0]
    name = bytes(buf[3:3 + n]).decode('utf-8')
    root, _ = _read(buf, 3 + n, 10)
    return name, root


def nbt_dumps(root: Compound, name: str = '') -> bytes:
    out = io.BytesIO()
    b = name.encode('utf-8')
    out.write(struct.pack('>bH', 10, len(b))); out.write(b)
    _write(out, root)
    return out.getvalue()


def read_dat(path: str) -> tuple[str, Compound]:
    """Fichier .dat (level.dat, data/*.dat) : gzip ou non compressé."""
    raw = open(path, 'rb').read()
    if raw[:2] == b'\x1f\x8b':
        raw = gzip.decompress(raw)
    return nbt_loads(raw)


def write_dat(path: str, root: Compound, name: str = ''):
    tmp = path + '.tmp'
    with open(tmp, 'wb') as f:
        f.write(gzip.compress(nbt_dumps(root, name)))
    os.replace(tmp, path)

# ---------------------------------------------------------------- Région

SECTOR = 4096


class Region:
    def __init__(self, path: str | None = None):
        self.path = path
        self.chunks: dict[int, bytes | Compound] = {}   # index -> NBT brut (bytes décompressés) ou Compound modifié
        self.stamps = [0] * 1024
        if path and os.path.exists(path) and os.path.getsize(path) >= 8192:
            self._load(path)

    @staticmethod
    def coords(path: str) -> tuple[int, int]:
        _, rx, rz, _ = os.path.basename(path).split('.')
        return int(rx), int(rz)

    def _load(self, path):
        data = open(path, 'rb').read()
        for i in range(1024):
            loc = struct.unpack_from('>I', data, 4 * i)[0]
            self.stamps[i] = struct.unpack_from('>I', data, 4096 + 4 * i)[0]
            off, cnt = loc >> 8, loc & 0xFF
            if off == 0 or cnt == 0:
                continue
            p = off * SECTOR
            if p + 5 > len(data):
                continue
            length, comp = struct.unpack_from('>IB', data, p)
            if comp & 0x80:
                rx, rz = self.coords(path)
                ext = os.path.join(os.path.dirname(path), f'c.{rx * 32 + (i & 31)}.{rz * 32 + (i >> 5)}.mcc')
                payload = open(ext, 'rb').read()
            else:
                payload = data[p + 5:p + 4 + length]
            self.chunks[i] = _decompress(payload, comp & 0x7F)

    def __contains__(self, cxz):
        return (cxz[0] & 31) + 32 * (cxz[1] & 31) in self.chunks

    def indices(self):
        return [(i & 31, i >> 5) for i in sorted(self.chunks)]

    def get(self, cx: int, cz: int) -> Compound | None:
        i = (cx & 31) + 32 * (cz & 31)
        v = self.chunks.get(i)
        if v is None:
            return None
        if isinstance(v, (bytes, bytearray)):
            v = nbt_loads(v)[1]
            self.chunks[i] = v
        return v

    def raw(self, cx: int, cz: int) -> bytes | None:
        v = self.chunks.get((cx & 31) + 32 * (cz & 31))
        return nbt_dumps(v) if isinstance(v, Compound) else v

    def put(self, cx: int, cz: int, chunk: Compound | bytes | None, stamp: int | None = None):
        i = (cx & 31) + 32 * (cz & 31)
        if chunk is None:
            self.chunks.pop(i, None); self.stamps[i] = 0
        else:
            self.chunks[i] = chunk; self.stamps[i] = int(time.time()) if stamp is None else stamp

    def save(self, path: str | None = None):
        path = path or self.path
        rx, rz = self.coords(path)
        d = os.path.dirname(path)
        head = bytearray(8192)
        body = io.BytesIO()
        sector = 2
        for i in range(1024):
            v = self.chunks.get(i)
            ext = os.path.join(d, f'c.{rx * 32 + (i & 31)}.{rz * 32 + (i >> 5)}.mcc')
            if v is None:
                continue
            raw = nbt_dumps(v) if isinstance(v, Compound) else bytes(v)
            comp = zlib.compress(raw, 6)
            if len(comp) + 5 > 255 * SECTOR:
                with open(ext, 'wb') as f:
                    f.write(comp)
                blob = struct.pack('>IB', 1, 2 | 0x80)
            else:
                if os.path.exists(ext):
                    os.remove(ext)
                blob = struct.pack('>IB', len(comp) + 1, 2) + comp
            n = (len(blob) + SECTOR - 1) // SECTOR
            body.write(blob + b'\x00' * (n * SECTOR - len(blob)))
            struct.pack_into('>I', head, 4 * i, (sector << 8) | n)
            struct.pack_into('>I', head, 4096 + 4 * i, self.stamps[i])
            sector += n
        tmp = path + '.tmp'
        with open(tmp, 'wb') as f:
            f.write(head); f.write(body.getvalue())
        os.replace(tmp, path)


def _decompress(payload: bytes, comp: int) -> bytes:
    if comp == 2:
        return zlib.decompress(payload)
    if comp == 1:
        return gzip.decompress(payload)
    if comp == 3:
        return bytes(payload)
    if comp == 4:
        try:
            import lz4.block  # type: ignore
        except ImportError as e:
            raise RuntimeError('chunk compressé en LZ4 : installer le module lz4') from e
        return lz4.block.decompress(payload)  # format LZ4 de Minecraft = flux lz4-java ; à vérifier si rencontré
    raise ValueError(f'compression inconnue {comp}')


def region_files(world_dim_dir: str, kind: str = 'region'):
    d = os.path.join(world_dim_dir, kind)
    if not os.path.isdir(d):
        return []
    return [os.path.join(d, f) for f in sorted(os.listdir(d)) if f.endswith('.mca') and os.path.getsize(os.path.join(d, f)) >= 8192]

# ---------------------------------------------------------------- Palettes de blocs

def _bits(n: int, minimum: int) -> int:
    return max(minimum, (n - 1).bit_length()) if n > 1 else 0


def unpack_indices(longs, count: int, bits: int) -> np.ndarray:
    if bits == 0 or longs is None or len(longs) == 0:
        return np.zeros(count, dtype=np.int32)
    per = 64 // bits
    a = np.frombuffer(array('q', longs).tobytes(), dtype=np.uint64)
    shifts = (np.arange(per, dtype=np.uint64) * np.uint64(bits))
    mask = np.uint64((1 << bits) - 1)
    vals = (a[:, None] >> shifts[None, :]) & mask
    return vals.reshape(-1)[:count].astype(np.int32)


def pack_indices(idx: np.ndarray, bits: int) -> LongArray:
    if bits == 0:
        return LongArray()
    per = 64 // bits
    n = (len(idx) + per - 1) // per
    v = np.zeros(n * per, dtype=np.uint64); v[:len(idx)] = idx.astype(np.uint64)
    v = v.reshape(n, per) << (np.arange(per, dtype=np.uint64) * np.uint64(bits))[None, :]
    longs = np.bitwise_or.reduce(v, axis=1).view(np.int64)
    return LongArray(longs.tolist())


def section_blocks(section: Compound):
    """-> (palette [Compound Name/Properties], indices ndarray(4096) ordre (y*16+z)*16+x). None si pas de blocs."""
    bs = section.get('block_states')
    if bs is None:
        return None
    pal = bs['palette']
    return pal, unpack_indices(bs.get('data'), 4096, _bits(len(pal), 4))


def pack_states(palette: list, indices: np.ndarray) -> Compound:
    """Construit un block_states compact (palette réduite aux entrées utilisées)."""
    used = np.unique(indices)
    remap = np.zeros(max(len(palette), 1), dtype=np.int32); remap[used] = np.arange(len(used))
    pal = List([palette[i] for i in used], elem=10)
    out = Compound(); out['palette'] = pal
    if len(pal) > 1:
        out['data'] = pack_indices(remap[indices], _bits(len(pal), 4))
    return out


def block_name(entry: Compound) -> str:
    return str(entry['Name'])
