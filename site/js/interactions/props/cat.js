// Chat de la taverne (interaction 25, bonus) : survol = une oreille tourne ; clic = il s'étire,
// change de position et ronronne ; au 3e clic, il va se coucher sur le coffre fermé.
import * as THREE from 'three';
import { ease, hump } from '../kit.js';
import { SECRETS } from '../../lore.js';

export default function catProp({ engine, kit, audio, hud }) {
  let busy = false;
  let pets = 0;
  let onChest = false;
  let hovering = false;
  let home = null;
  let twitch = 0;

  engine.onTick((dt, time) => {
    const ear = engine.node('cat', 'ear_L');
    const tail = engine.node('cat', 'cat_tail');
    twitch = Math.max(0, twitch - dt);
    if (ear) ear.rotation.y = hovering || twitch > 0 ? Math.sin(time * 14) * 0.35 : ear.rotation.y * 0.9;
    if (tail && !busy) tail.rotation.y = Math.sin(time * 1.3) * 0.12;
  });

  engine.chest.onChange((s) => {
    if (s === 'opening' && onChest) jumpHome();
  });

  function root() {
    return engine.get('cat');
  }
  function remember() {
    const r = root();
    if (r && !home) home = { p: r.position.clone(), ry: r.rotation.y };
  }

  async function leap(to, ry, h = 2.6, dur = 0.9) {
    const r = root();
    const p0 = r.position.clone();
    const r0 = r.rotation.y;
    audio.play('whoosh');
    await kit.tween(dur, (k) => {
      r.position.lerpVectors(p0, to, ease.inOut(k));
      r.position.y = p0.y + (to.y - p0.y) * ease.inOut(k) + hump(k) * h;
      r.rotation.y = r0 + (ry - r0) * ease.inOut(k);
    }, ease.linear);
    r.position.copy(to);
    r.rotation.y = ry;
    audio.play('toc');
  }

  async function jumpHome() {
    if (!home) return;
    onChest = false;
    busy = true;
    await leap(home.p, home.ry, 1.8, 0.8);
    busy = false;
  }

  async function stretch() {
    busy = true;
    const body = engine.node('cat', 'cat_body');
    const head = engine.node('cat', 'cat_head');
    const tail = engine.node('cat', 'cat_tail');
    const r = root();
    audio.play('purr');
    twitch = 1.5;
    const ry0 = r ? r.rotation.y : 0;
    const turn = (Math.random() < 0.5 ? -1 : 1) * (0.4 + Math.random() * 0.4);
    await kit.tween(1.4, (k) => {
      const s = hump(k);
      if (body) body.scale.set(1 + s * 0.16, 1 - s * 0.12, 1 - s * 0.04);
      if (head) {
        head.rotation.z = s * 0.35;
        head.rotation.y = Math.sin(k * Math.PI * 2) * 0.3;
      }
      if (tail) tail.rotation.y = Math.sin(k * Math.PI * 4) * 0.5;
      if (r && !onChest) r.rotation.y = ry0 + turn * ease.inOut(k);
    }, ease.linear);
    if (body) body.scale.set(1, 1, 1);
    if (head) head.rotation.set(0, 0, 0);
    const at = kit.top('cat');
    at.y += 0.3;
    hud.bubble('Mrrrr…', at, { kind: 'gold', duration: 1.8 });
    busy = false;
  }

  return {
    ids: ['cat'],
    curiosity: null,
    hover(on) {
      hovering = on;
    },
    info() {
      return onChest ? { hint: 'Clic : le caresser (il ne bougera pas)' } : null;
    },
    async click() {
      if (busy) return;
      remember();
      pets++;
      if (pets >= 3 && !onChest && engine.chest.state === 'closed' && root()) {
        pets = 0;
        busy = true;
        onChest = true;
        await leap(new THREE.Vector3(1.4, 3.27, -0.95), -0.2, 3.2, 1.1);
        engine.fx.emit('sparks', kit.top('cat'), 16, { color: ['#ffd86b'], speed: 0.8, up: 1, life: 0.8 });
        hud.toast({ title: SECRETS.cat.name, text: SECRETS.cat.text, kind: 'secret' });
        busy = false;
        stretch();
        return;
      }
      stretch();
    },
    get onChest() {
      return onChest;
    },
  };
}
