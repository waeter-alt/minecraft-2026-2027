// Plan de la Cité impériale (interaction 9, curiosité) : survol = les coins frémissent ; clic = la
// caméra se penche sur le plan (0,8 s), fenêtre « plan » avec un sceau par lieu (boutiques et repères) ;
// au retour, la caméra revient.
let mapImage = null;

// Image peinte du plan, lue sur la texture du GLB (sinon : SVG de repli, js/engine/city-plan.js).
export function readMapImage(engine) {
  if (mapImage) return mapImage;
  const sheet = engine.node('map', 'map_sheet');
  let tex = null;
  if (sheet) sheet.traverse((o) => { if (!tex && o.isMesh && o.material && o.material.map) tex = o.material.map; });
  const img = tex && tex.image;
  if (!img || !img.width || img.width < 512) return null;
  try {
    const W = Math.min(1600, img.width);
    const H = Math.round((W * img.height) / img.width);
    const c = document.createElement('canvas');
    c.width = W;
    c.height = H;
    const g = c.getContext('2d');
    if (tex.flipY) {
      g.translate(0, H);
      g.scale(1, -1);
    }
    g.drawImage(img, 0, 0, W, H);
    mapImage = c.toDataURL('image/webp', 0.86);
  } catch {
    mapImage = null;
  }
  return mapImage;
}

export default function mapProp({ engine, kit, audio, overlays }) {
  let busy = false;
  let hovering = false;
  engine.onTick((dt, time) => {
    const s = engine.node('map', 'map_sheet');
    if (!s) return;
    s.scale.y = hovering ? 1 + Math.sin(time * 26) * 0.18 : 1;
  });
  return {
    ids: ['map'],
    curiosity: 'map',
    hover(on) {
      hovering = on;
    },
    async click() {
      if (busy) return;
      busy = true;
      hovering = false;
      audio.play('whoosh');
      engine.camera.focus('map', { duration: 0.8, elevation: 62 });
      await kit.wait(engine.reducedMotion ? 0.05 : 0.85);
      await overlays.openMap();
      engine.camera.focus(null, { duration: 0.8 });
      busy = false;
    },
  };
}
