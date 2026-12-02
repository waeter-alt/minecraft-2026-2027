// Figurines (interaction 10, curiosité) : le pion saute vers un autre lieu de la carte ;
// les deux étendards s'affrontent (petite secousse + étincelles).
import * as THREE from 'three';
import { ease, hump } from '../kit.js';

export default function pawnsProp({ engine, kit, audio, hud }) {
  const busy = new Set();
  const entry = engine.manifest.models.find((m) => m.id === 'map') || {};
  const size = entry.footprint ? [entry.footprint[0], entry.footprint[2]] : [6, 4.4];
  const spots = Object.entries(entry.hotspots_uv || {})
    .filter(([k]) => !k.startsWith('_') && k !== 'brumes')
    .map(([k, uv]) => ({ id: k, p: new THREE.Vector3((uv[0] - 0.5) * size[0], 0.05, -(uv[1] - 0.5) * size[1]) }));

  function hopTo(n, to, h = 0.9, dur = 0.7, spin = Math.PI * 2) {
    const from = n.position.clone();
    const r0 = n.rotation.y;
    return kit.tween(dur, (k) => {
      n.position.lerpVectors(from, to, ease.inOut(k));
      n.position.y = from.y + (to.y - from.y) * k + hump(k) * h;
      n.rotation.y = r0 + spin * ease.inOut(k);
    }, ease.linear);
  }

  async function move(n) {
    busy.add(n.name);
    const others = ['pawn_knight', 'pawn_tower', 'pawn_banner_red', 'pawn_banner_blue'].map((x) => engine.node('pawns', x)).filter((x) => x && x !== n);
    const free = spots.filter((s) => others.every((o) => o.position.distanceTo(s.p) > 0.6) && n.position.distanceTo(s.p) > 0.3);
    const list = free.length ? free : spots;
    const dest = list[Math.floor(Math.random() * list.length)];
    audio.play('toc');
    await hopTo(n, dest.p.clone().add(new THREE.Vector3((Math.random() - 0.5) * 0.2, 0, (Math.random() - 0.5) * 0.2)), 1.0, 0.75);
    audio.play('toc');
    const wp = n.getWorldPosition(new THREE.Vector3());
    engine.fx.emit('sparks', wp.clone().setY(0.2), 12, { color: ['#ffd86b'], speed: 0.8, up: 0.6, life: 0.6 });
    busy.delete(n.name);
  }

  async function clash() {
    const a = engine.node('pawns', 'pawn_banner_red');
    const b = engine.node('pawns', 'pawn_banner_blue');
    if (!a || !b) return;
    busy.add('clash');
    const pa = a.position.clone();
    const pb = b.position.clone();
    const mid = pa.clone().add(pb).multiplyScalar(0.5);
    const dir = pb.clone().sub(pa).setY(0).normalize();
    const ta = mid.clone().addScaledVector(dir, -0.22);
    const tb = mid.clone().addScaledVector(dir, 0.22);
    audio.play('whoosh');
    await Promise.all([hopTo(a, ta, 0.6, 0.45, 0), hopTo(b, tb, 0.6, 0.45, 0)]);
    const wm = a.parent.localToWorld(mid.clone()).setY(0.7);
    engine.camera.shake(0.18, 0.3);
    engine.fx.emit('sparks', wm, 50, { color: ['#ff6b4a', '#ffd86b', '#7f9fff'], speed: 2, up: 1.4, life: 0.9 });
    audio.play('shing');
    hud.bubble('Escarmouche !', wm.clone().setY(1.4), { kind: 'gold', duration: 1.8 });
    await kit.tween(0.25, (k) => {
      a.rotation.z = hump(k) * 0.35;
      b.rotation.z = -hump(k) * 0.35;
    });
    await Promise.all([hopTo(a, pa, 0.4, 0.5, 0), hopTo(b, pb, 0.4, 0.5, 0)]);
    busy.delete('clash');
  }

  return {
    ids: ['pawns'],
    curiosity: 'pawns',
    info(hit) {
      const n = hit && hit.node && hit.node.name;
      if (n === 'pawn_banner_red' || n === 'pawn_banner_blue') return { label: 'Étendards rivaux', hint: 'Clic : les faire s’affronter' };
      if (n === 'pawn_knight') return { label: 'Le cavalier', hint: 'Clic : chevaucher ailleurs' };
      if (n === 'pawn_tower') return { label: 'La tour', hint: 'Clic : la déplacer' };
      return null;
    },
    click(hit) {
      const name = (hit && hit.node && hit.node.name) || 'pawn_knight';
      if (name === 'pawn_banner_red' || name === 'pawn_banner_blue') {
        if (!busy.has('clash')) clash();
        return;
      }
      const n = engine.node('pawns', name) || engine.node('pawns', 'pawn_knight');
      if (n && !busy.has(n.name)) move(n);
    },
  };
}
