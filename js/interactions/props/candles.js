// Bougeoir (interaction 6, curiosité) : clic sur une bougie = on la souffle ; reclic = rallumée.
// Les trois éteintes : la pièce s'assombrit et des runes d'encre lunaire apparaissent sur la
// table autour du coffre (easter egg).
import * as THREE from 'three';
import { SECRETS } from '../../lore.js';

function runeTexture() {
  const S = 1024;
  const c = document.createElement('canvas');
  c.width = c.height = S;
  const g = c.getContext('2d');
  const cx = S / 2;
  g.translate(cx, cx);
  g.strokeStyle = '#ffffff';
  g.fillStyle = '#ffffff';
  g.lineCap = 'round';
  g.shadowColor = '#ffffff';
  g.shadowBlur = 10;
  const ring = (r, w, a = 1) => {
    g.globalAlpha = a;
    g.lineWidth = w;
    g.beginPath();
    g.arc(0, 0, r, 0, Math.PI * 2);
    g.stroke();
    g.globalAlpha = 1;
  };
  ring(500, 3, 0.8);
  ring(488, 1.5, 0.6);
  ring(372, 2.5, 0.8);
  ring(360, 1.2, 0.5);
  // Glyphes runiques : petits assemblages de traits, tous différents.
  let seed = 7;
  const rnd = () => ((seed = (seed * 16807) % 2147483647) / 2147483647);
  const N = 30;
  for (let i = 0; i < N; i++) {
    const a = (i / N) * Math.PI * 2;
    g.save();
    g.rotate(a);
    g.translate(0, -430);
    g.lineWidth = 5;
    g.beginPath();
    g.moveTo(0, -34);
    g.lineTo(0, 34);
    const k = Math.floor(rnd() * 5);
    for (let j = 0; j <= k % 3; j++) {
      const y = -26 + rnd() * 52;
      const s = rnd() < 0.5 ? -1 : 1;
      g.moveTo(0, y);
      g.lineTo(s * (14 + rnd() * 10), y + (rnd() < 0.5 ? -16 : 16));
    }
    if (k > 2) {
      g.moveTo(-12, -8);
      g.lineTo(12, 8);
    }
    g.stroke();
    g.restore();
    // Petits losanges entre les glyphes.
    g.save();
    g.rotate(a + Math.PI / N);
    g.translate(0, -430);
    g.beginPath();
    g.moveTo(0, -7);
    g.lineTo(5, 0);
    g.lineTo(0, 7);
    g.lineTo(-5, 0);
    g.closePath();
    g.fill();
    g.restore();
  }
  // Inscription intérieure.
  const txt = 'LIS CE QUE LA TABLE CACHE · LE TRÔNE ATTEND · ';
  g.font = '600 34px Cinzel, Georgia, serif';
  const step = (Math.PI * 2) / txt.length;
  for (let i = 0; i < txt.length; i++) {
    g.save();
    g.rotate(i * step);
    g.translate(0, -318);
    g.textAlign = 'center';
    g.fillText(txt[i], 0, 0);
    g.restore();
  }
  ring(292, 1.5, 0.5);
  const t = new THREE.CanvasTexture(c);
  t.colorSpace = THREE.SRGBColorSpace;
  t.anisotropy = 8;
  return t;
}

export default function candlesProp({ engine, kit, audio, hud }) {
  let runes = null;
  let runesK = 0;
  let runesTarget = 0;
  let dim = 1;
  let revealed = false;
  let hoverI = -1;

  function ensureRunes() {
    if (runes) return runes;
    const mat = new THREE.MeshBasicMaterial({
      map: runeTexture(),
      color: new THREE.Color('#9fb8ff').multiplyScalar(1.6),
      transparent: true,
      opacity: 0,
      blending: THREE.AdditiveBlending,
      depthWrite: false,
      polygonOffset: true,
      polygonOffsetFactor: -2,
    });
    runes = new THREE.Mesh(new THREE.PlaneGeometry(10.4, 10.4), mat);
    runes.rotation.x = -Math.PI / 2;
    runes.position.set(0, 0.02, 0.1);
    runes.renderOrder = 2;
    runes.name = 'moon_runes';
    engine.scene.add(runes);
    return runes;
  }

  engine.onTick((dt, time) => {
    if (!runes && runesTarget === 0) return;
    const r = ensureRunes();
    runesK += (runesTarget - runesK) * Math.min(1, dt * (runesTarget ? 0.9 : 2.5));
    const flick = 0.85 + 0.15 * Math.sin(time * 2.3);
    r.material.opacity = runesK * flick;
    r.visible = runesK > 0.005;
    r.rotation.z = time * 0.05;
    const target = runesTarget ? 0.32 : 1;
    dim += (target - dim) * Math.min(1, dt * 2);
    engine.lights.dim(dim);
  });

  function which(hit) {
    const n = hit && hit.node && hit.node.name;
    const m = n && /^candle_(\d)$/.exec(n);
    if (m) return +m[1];
    if (hit && hit.point && hit.node) {
      let best = 1;
      let bd = Infinity;
      for (let i = 0; i < 3; i++) {
        const p = kit.world('candles', `flame_${i}`);
        if (!p) continue;
        const d = Math.abs(p.x - hit.point.x) + Math.abs(p.z - hit.point.z) * 0.5;
        if (d < bd) {
          bd = d;
          best = i;
        }
      }
      return best;
    }
    // Clavier : on souffle la première bougie encore allumée, sinon on rallume tout.
    for (let i = 0; i < 3; i++) if (engine.lights.candleState(i)) return i;
    return -1;
  }

  function sync() {
    const allOut = [0, 1, 2].every((i) => !engine.lights.candleState(i));
    runesTarget = allOut ? 1 : 0;
    if (allOut) {
      ensureRunes();
      audio.play('magic');
      if (!revealed) {
        revealed = true;
        hud.toast({ title: SECRETS.candles.name, text: SECRETS.candles.text, kind: 'secret' });
      }
      hud.bubble('Des runes s’éveillent…', new THREE.Vector3(0, 0.4, 3.9), { kind: 'moon', duration: 3 });
    }
  }

  return {
    ids: ['candles'],
    curiosity: 'candles',
    info(hit) {
      const i = which(hit);
      if (i < 0) return { hint: 'Clic : rallumer les bougies' };
      return { hint: engine.lights.candleState(i) ? 'Clic : souffler la bougie' : 'Clic : rallumer la bougie' };
    },
    hover(on, hit) {
      if (!on) {
        hoverI = -1;
        return;
      }
      const i = which(hit);
      if (i === hoverI) return;
      hoverI = i;
      if (i >= 0 && engine.lights.candleState(i)) engine.lights.flare(`candle${i}`, 0.5, 0.8);
    },
    move(hit) {
      this.hover(true, hit);
    },
    click(hit) {
      const i = which(hit);
      if (i < 0) {
        [0, 1, 2].forEach((k) => engine.lights.candle(k, true));
        audio.play('click');
        sync();
        return;
      }
      const on = engine.lights.candleState(i);
      engine.lights.candle(i, !on);
      audio.play(on ? 'blow' : 'click');
      sync();
    },
    get runes() {
      return runesK;
    },
  };
}
