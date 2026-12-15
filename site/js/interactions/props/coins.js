// Piles de Couronnes (interaction 4, curiosité) : une pièce saute, tourne et retombe en tintant ;
// compteur « Couronnes : n » ; au 10e clic, la grande pile s'effondre puis se reconstruit.
// Les pièces sont un InstancedMesh du moteur : on anime directement ses matrices.
import * as THREE from 'three';
import { ease, hump } from '../kit.js';

export default function coinsProp({ engine, kit, audio, hud }) {
  let mesh = null;
  let base = [];
  let groups = [];
  let clicks = 0;
  let collapsing = false;
  const flying = new Set();
  const m4 = new THREE.Matrix4();
  const tmpP = new THREE.Vector3();
  const tmpQ = new THREE.Quaternion();
  const tmpS = new THREE.Vector3();
  const X = new THREE.Vector3(1, 0, 0);

  function bind() {
    const r = engine.get('coins');
    let found = null;
    if (r) r.traverse((o) => { if (!found && o.isInstancedMesh) found = o; });
    if (found === mesh && base.length) return !!mesh;
    mesh = found;
    base = [];
    groups = [];
    if (!mesh) return false;
    for (let i = 0; i < mesh.count; i++) {
      mesh.getMatrixAt(i, m4);
      const p = new THREE.Vector3();
      const q = new THREE.Quaternion();
      const s = new THREE.Vector3();
      m4.decompose(p, q, s);
      base.push({ p, q, s });
    }
    const e = engine.manifest.models.find((m) => m.id === 'coins') || {};
    let i = 0;
    (e.stacks || []).forEach((s) => {
      groups.push({ from: i, to: i + s.count - 1, stack: true });
      i += s.count;
    });
    for (; i < mesh.count; i++) groups.push({ from: i, to: i, stack: false });
    return true;
  }
  engine.onAsset((id) => {
    if (id === 'coins') {
      mesh = null;
      base = [];
    }
  });

  function setInstance(i, p, q, s) {
    m4.compose(p, q, s || base[i].s);
    mesh.setMatrixAt(i, m4);
    mesh.instanceMatrix.needsUpdate = true;
  }

  async function hop(i) {
    if (flying.has(i)) return;
    flying.add(i);
    const b = base[i];
    const spin = Math.PI * 2 * (2 + Math.floor(Math.random() * 2));
    const h = 1.4 + Math.random() * 0.5;
    audio.play('coin', { pitch: 1.15 });
    await kit.tween(0.95, (k) => {
      tmpP.copy(b.p);
      tmpP.y += hump(k) * h;
      tmpQ.copy(b.q).multiply(new THREE.Quaternion().setFromAxisAngle(X, spin * ease.out(k)));
      setInstance(i, tmpP, tmpQ);
    }, ease.linear);
    setInstance(i, b.p, b.q);
    audio.play('coin');
    const wp = mesh.localToWorld(b.p.clone());
    engine.fx.emit('sparks', wp, 6, { color: ['#ffd86b', '#fff3c4'], speed: 0.6, up: 0.6, life: 0.5, size: 0.06 });
    flying.delete(i);
  }

  async function collapse(g) {
    collapsing = true;
    const idx = [];
    for (let i = g.to; i >= g.from; i--) idx.push(i);
    const center = base[g.from].p.clone();
    const targets = idx.map(() => {
      const a = Math.random() * Math.PI * 2;
      const r = 0.45 + Math.random() * 0.9;
      return {
        p: new THREE.Vector3(center.x + Math.cos(a) * r, 0.045, center.z + Math.sin(a) * r),
        q: new THREE.Quaternion().setFromEuler(new THREE.Euler((Math.random() - 0.5) * 0.12, Math.random() * Math.PI * 2, 0)),
      };
    });
    audio.play('coins', { n: idx.length });
    engine.camera.shake(0.08, 0.3);
    await kit.tween(0.8, (k) => {
      idx.forEach((i, n) => {
        const kk = Math.max(0, Math.min(1, (k - n * 0.04) / 0.7));
        tmpP.lerpVectors(base[i].p, targets[n].p, ease.out(kk));
        tmpP.y += hump(kk) * 0.6;
        tmpQ.slerpQuaternions(base[i].q, targets[n].q, kk);
        tmpQ.multiply(new THREE.Quaternion().setFromAxisAngle(X, (1 - kk) * kk * 8));
        setInstance(i, tmpP, tmpQ);
      });
    }, ease.linear);
    const wc = mesh.localToWorld(center.clone());
    hud.bubble('Patatras !', wc.clone().setY(0.8), { kind: 'gold', duration: 1.6 });
    await kit.wait(1.3);
    // Reconstruction, de la base vers le sommet.
    const order = idx.slice().reverse();
    const tgt = order.map((i) => targets[idx.indexOf(i)]);
    let lastN = -1;
    await kit.tween(1.2, (k) => {
      order.forEach((i, n) => {
        const kk = Math.max(0, Math.min(1, (k - n * 0.08) / 0.4));
        if (kk > 0.98 && n > lastN) {
          lastN = n;
          audio.play('coin', { pitch: 0.9 + n * 0.04 });
        }
        tmpP.lerpVectors(tgt[n].p, base[i].p, ease.inOut(kk));
        tmpP.y += hump(kk) * 0.5;
        tmpQ.slerpQuaternions(tgt[n].q, base[i].q, kk);
        setInstance(i, tmpP, tmpQ);
      });
    }, ease.linear);
    order.forEach((i) => setInstance(i, base[i].p, base[i].q));
    engine.fx.emit('sparks', wc.clone().setY(0.6), 24, { color: ['#ffd86b', '#fff3c4'], speed: 1.2, up: 1.2 });
    collapsing = false;
  }

  return {
    ids: ['coins'],
    curiosity: 'coins',
    click(hit) {
      if (!bind() || collapsing) {
        audio.play('coin');
        return;
      }
      clicks++;
      let g = groups.find((x) => hit.instanceId !== undefined && hit.instanceId >= x.from && hit.instanceId <= x.to);
      if (!g) g = groups[0];
      const p = kit.world('coins');
      if (clicks % 10 === 0) {
        const big = groups.filter((x) => x.stack).sort((a, b) => b.to - b.from - (a.to - a.from))[0] || g;
        collapse(big);
      } else {
        hop(g.stack ? g.to : g.from);
      }
      const at = mesh.localToWorld(base[g.to].p.clone());
      at.y += 0.6;
      hud.bubble(`Couronnes : ${clicks}`, at || p, { kind: 'gold', duration: 1.6 });
    },
    get clicks() {
      return clicks;
    },
  };
}
