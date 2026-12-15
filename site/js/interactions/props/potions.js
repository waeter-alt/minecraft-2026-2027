// Fioles de l'alchimiste (interaction 13, curiosité) : la fiole visée luit ; au clic elle
// bouillonne. Rouge = pulsation chaude, bleue = brume froide qui coule sur la table, violette =
// étincelles arcaniques. Ordre rouge → bleue → violette : un feu follet s'échappe et vole jusqu'au
// coffre (easter egg).
import * as THREE from 'three';
import { ease, hump } from '../kit.js';
import { SECRETS } from '../../lore.js';

const COLORS = {
  red: { glow: '#ff5a3a', sparks: ['#ff6b4a', '#ffb35c', '#ffd86b'] },
  blue: { glow: '#5aa8ff', sparks: ['#9fd0ff', '#e8f4ff'] },
  violet: { glow: '#b46cf2', sparks: ['#c77dff', '#f3e6ff', '#9b5cff'] },
};
const ORDER = ['red', 'blue', 'violet'];

export default function potionsProp({ engine, kit, audio, hud }) {
  const history = [];
  const busy = new Set();
  const glowK = { red: 0, blue: 0, violet: 0 };
  const glowT = { red: 0, blue: 0, violet: 0 };
  let hoverColor = null;
  let wispDone = false;
  let wispFlying = false;

  engine.onTick((dt, time) => {
    for (const c of ORDER) {
      const target = Math.max(glowT[c], hoverColor === c ? 0.35 + 0.1 * Math.sin(time * 5) : 0);
      glowK[c] += (target - glowK[c]) * Math.min(1, dt * 8);
      const n = engine.node('potions', `liquid_${c}`);
      if (n) kit.glow(n, glowK[c] < 0.002 ? 0 : glowK[c], COLORS[c].glow);
    }
  });

  function colorOf(hit) {
    const n = hit && hit.node && hit.node.name;
    const m = n && /_(red|blue|violet)$/.exec(n);
    if (m) return m[1];
    if (hit && hit.point && hit.node) {
      let best = 'blue';
      let bd = Infinity;
      for (const c of ORDER) {
        const p = kit.world('potions', `potion_${c}`);
        if (!p) continue;
        const d = p.distanceTo(hit.point);
        if (d < bd) {
          bd = d;
          best = c;
        }
      }
      return best;
    }
    return ORDER[history.length % 3];
  }

  function vialTop(c) {
    const n = engine.node('potions', `potion_${c}`);
    if (!n) return kit.top('potions');
    const b = new THREE.Box3().setFromObject(n);
    const p = b.getCenter(new THREE.Vector3());
    p.y = b.max.y;
    return p;
  }

  async function brew(c) {
    busy.add(c);
    const vial = engine.node('potions', `potion_${c}`);
    const top = vialTop(c);
    audio.play('bubbles', { n: 8 });
    engine.fx.emit('bubbles', top.clone().setY(top.y - 0.2), 16, { color: ['#ffffff', COLORS[c].sparks[0]], spread: 0.12, up: 1.0, life: 1.1 });
    if (c === 'red') {
      engine.fx.emit('sparks', top, 26, { color: COLORS.red.sparks, speed: 1.1, up: 1.4, life: 1 });
      engine.fx.emit('embers', top, 14, { spread: 0.1, up: 1.2, speed: 0.4 });
    } else if (c === 'blue') {
      const base = kit.world('potions');
      base.y = 0.18;
      engine.fx.emit('smoke', top, 10, { color: ['#bfe0ff', '#9fc8ff'], spread: 0.1, up: -0.1, speed: 0.3, life: 2.5, size: 0.6, alpha: 0.4 });
      engine.fx.emit('smoke', base, 30, { color: ['#bfe0ff', '#9fc8ff', '#e8f4ff'], spread: { x: 1.2, y: 0.03, z: 0.6 }, up: 0.04, speed: 0.55, life: 3.2, size: 0.9, alpha: 0.32, gravity: -0.02 });
    } else {
      engine.fx.emit('sparks', top, 60, { color: COLORS.violet.sparks, speed: 1.8, up: 1.8, life: 1.3 });
      audio.play('magic');
    }
    const r0 = vial ? vial.rotation.z : 0;
    await kit.tween(1.4, (k, t) => {
      glowT[c] = c === 'red' ? 1.6 * Math.abs(Math.sin(t * Math.PI * 3)) * (1 - t * 0.6) : 1.4 * hump(t);
      if (vial) vial.rotation.z = r0 + Math.sin(t * 40) * 0.09 * (1 - t);
    }, ease.linear);
    glowT[c] = 0;
    if (vial) vial.rotation.z = r0;
    busy.delete(c);
  }

  // Feu follet : du goulot de la fiole violette jusqu'au sceau du coffre.
  async function wisp() {
    if (wispFlying) return;
    wispFlying = true;
    const from = vialTop('violet');
    const to = engine.chest.sealWorld ? engine.chest.sealWorld().clone() : new THREE.Vector3(0, 3.3, 0);
    const mid = from.clone().lerp(to, 0.5);
    mid.y += 4;
    const s = kit.glowSprite('#d9b3ff', 0.9);
    const core = kit.glowSprite('#ffffff', 0.35);
    s.add(core);
    s.position.copy(from);
    engine.scene.add(s);
    const curve = new THREE.QuadraticBezierCurve3(from, mid, to);
    let acc = 0;
    audio.play('magic');
    await kit.tween(2.2, (k, t, dt) => {
      curve.getPoint(k, s.position);
      s.position.x += Math.sin(t * 20) * 0.12;
      s.position.y += Math.cos(t * 17) * 0.1;
      s.scale.setScalar(0.8 + Math.sin(t * 30) * 0.12);
      acc += dt;
      if (acc > 0.03) {
        acc = 0;
        engine.fx.emit('sparks', s.position, 2, { color: ['#d9b3ff', '#a8fff2', '#ffffff'], speed: 0.25, up: 0.1, life: 0.7, size: 0.08 });
      }
    }, ease.inOut, { force: true });
    engine.scene.remove(s);
    s.material.dispose();
    core.material.dispose();
    engine.fx.emit('sparks', to, 80, { color: ['#d9b3ff', '#f3e6ff', '#a8fff2'], speed: 2.2, up: 2, life: 1.3 });
    engine.lights.flare('chest', 1.5, 1.2);
    engine.chest.setGemColor('#a8fff2');
    audio.play('fanfare');
    hud.bubble('Le feu follet a trouvé le coffre…', to.clone().setY(to.y + 1.2), { kind: 'moon', duration: 3 });
    if (!wispDone) {
      wispDone = true;
      hud.toast({ title: SECRETS.potions.name, text: SECRETS.potions.text, kind: 'secret' });
    }
    await kit.wait(3.5);
    if (!window.__rainbow) engine.chest.setGemColor(null);
    wispFlying = false;
  }

  return {
    ids: ['potions'],
    curiosity: 'potions',
    info(hit) {
      const c = colorOf(hit);
      const name = { red: 'Fiole rouge', blue: 'Fiole bleue', violet: 'Fiole violette' }[c];
      return { label: name, hint: 'Clic : agiter la fiole' };
    },
    hover(on, hit) {
      hoverColor = on ? colorOf(hit) : null;
    },
    move(hit) {
      hoverColor = colorOf(hit);
    },
    click(hit) {
      const c = colorOf(hit);
      if (busy.has(c)) return;
      brew(c);
      history.push(c);
      while (history.length > 3) history.shift();
      if (history.join() === ORDER.join()) {
        history.length = 0;
        setTimeout(() => wisp(), engine.reducedMotion ? 0 : 700);
      }
    },
    get history() {
      return history.slice();
    },
  };
}
