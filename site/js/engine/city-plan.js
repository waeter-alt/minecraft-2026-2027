// Plan simplifié de la Cité impériale, pour les replis : texture de la carte quand map.glb manque
// (textures.js > paintMap) et SVG de la fenêtre « plan » quand la texture n'est pas lisible
// (overlays.js). Mêmes coordonnées que le plan chiffré (blocs, origine = fontaine, x vers l'est,
// z vers le sud) et même cadrage que la texture peinte (art/site/paint_city.py).
export const FRAME = { x0: -400, z0: -318, w: 800, h: 600 };

export const CITY = {
  hex: [[0, -300], [245, -175], [245, 80], [0, 150], [-245, 80], [-245, -175]],
  towers: [[-245, -175], [245, -175], [-245, 80], [245, 80]],
  innerWalls: [[[-40, -125], [-150, 107]], [[40, -125], [150, 107]], [[-245, -175], [-40, -125]], [[245, -175], [40, -125]]],
  platform: [[0, -293], [212, -185], [205, -178], [40, -130], [-40, -130], [-205, -178], [-212, -185]],
  forest: [[-520, -440], [-180, -440], [-200, -330], [-280, -250], [-300, -150], [-380, -90], [-520, -80]],
  rock: [[120, -440], [560, -440], [530, -260], [440, -180], [330, -160], [300, -230], [200, -330]],
  river: [[-560, 128], [-502, 125], [-426, 124], [-352, 133], [-284, 150], [-235, 162], [-199, 174], [-163, 193], [-127, 215], [-91, 234], [-55, 250], [-19, 261], [17, 265], [53, 258], [89, 242], [125, 224], [161, 206], [197, 194], [233, 184], [269, 172], [305, 158], [341, 144], [377, 128], [413, 108], [449, 84], [485, 51], [520, 10], [549, -36], [580, -100]],
  terraces: [
    [[-238, -168], [-47, -121], [-67.5, -75], [-238, -75]], [[-67.5, -75], [-109.9, 20], [-238, 20], [-238, -75]], [[-109.9, 20], [-146, 101], [-238, 84], [-238, 20]],
    [[238, -168], [47, -121], [67.5, -75], [238, -75]], [[67.5, -75], [109.9, 20], [238, 20], [238, -75]], [[109.9, 20], [146, 101], [238, 84], [238, 20]],
  ],
  crescent: [[86, -17.1], [66.3, -5.5], [45.1, 3.1], [22.8, 8.3], [0, 10], [-22.8, 8.3], [-45.1, 3.1], [-66.3, -5.5], [-86, -17.1], [-66, -45.8], [-50.9, -36.9], [-34.6, -30.3], [-17.5, -26.3], [0, -25], [17.5, -26.3], [34.6, -30.3], [50.9, -36.9], [66, -45.8]],
  houses: [[[-9, 128], [-9, 141], [-30, 135], [-48, 130], [-48, 128]], [[-71, 78], [-128, 106], [-140, 103], [-126, 76], [-100, 77]], [[10, 92], [10, 118], [60, 118], [60, 95], [40, 90]], [[-45, 62], [-20, 62], [-20, 87], [-45, 87]], [[20, 120], [45, 120], [45, 131], [20, 131]]],
  // [x0, z0, x1, z1, toit] : r = tuiles rouges, s = ardoise, v = violet, o = bois, g = pelouse (stand de tir)
  buildings: [[-50, -250, 50, -190, 'r'], [-46, -100, -18, -56, 's'], [20, -88, 47, -60, 'r'], [65, 0, 92, 25, 's'], [28, 12, 61, 42, 'r'], [-92, 0, -65, 25, 'r'], [-63, 12, -28, 42, 'v'], [94, 32, 108, 50, 's'], [100, 55, 118, 73, 'r'], [64, 92, 94, 115, 'r'], [-105, 30, -80, 50, 'r'], [-118, 55, -103, 70, 's'], [-98, 55, -73, 74, 'r'], [-50, 100, -14, 124, 'o'], [26, 66, 71, 86, 'g'], [-59, 62, -46, 90, 'r'], [-150, 118, -135, 130, 'r'], [135, 118, 150, 130, 'r']],
  stair: [-15, -130, 15, -24],
  gate: [-20, 138, 20, 246],
  bridge: [-8, 246, 8, 330],
};

const ROOF = { r: '#b2382a', s: '#56607a', v: '#6a4596', o: '#9a6a3c', g: '#8fb060' };
const INK = '#4a2e14';
const pts = (a) => a.map((p) => p.join(',')).join(' ');

/** SVG du plan (viewBox en blocs, cadrage identique à la texture peinte). */
export function cityPlanSvg() {
  const { x0, z0, w, h } = FRAME;
  const rects = CITY.buildings.map(([a, b, c, d, t]) => `<rect x="${a}" y="${b}" width="${c - a}" height="${d - b}" fill="${ROOF[t]}" stroke="${INK}" stroke-width="1.2"/>`).join('');
  return `<svg viewBox="${x0} ${z0} ${w} ${h}" preserveAspectRatio="none" xmlns="http://www.w3.org/2000/svg" aria-hidden="true">
    <defs><radialGradient id="cpg" cx="50%" cy="45%" r="70%"><stop offset="0" stop-color="#f1dfb4"/><stop offset=".8" stop-color="#e3c58d"/><stop offset="1" stop-color="#b98a4e"/></radialGradient></defs>
    <rect x="${x0}" y="${z0}" width="${w}" height="${h}" fill="url(#cpg)"/>
    <rect x="${x0}" y="${z0}" width="${w}" height="${h}" fill="#9fb06a" opacity=".35"/>
    <polygon points="${pts(CITY.forest)}" fill="#4f7a3c" opacity=".55"/>
    <polygon points="${pts(CITY.rock)}" fill="#9a9384" opacity=".55"/>
    <polyline points="${pts(CITY.river)}" fill="none" stroke="${INK}" stroke-width="94" stroke-linejoin="round" opacity=".7"/>
    <polyline points="${pts(CITY.river)}" fill="none" stroke="#7fa9b3" stroke-width="88" stroke-linejoin="round"/>
    <polygon points="${pts(CITY.hex)}" fill="#d9cdb0"/>
    ${CITY.terraces.map((t) => `<polygon points="${pts(t)}" fill="#a9bd78"/>`).join('')}
    <polygon points="${pts(CITY.platform)}" fill="#b5735c"/>
    <polygon points="${pts(CITY.crescent)}" fill="#efe3c2" stroke="#8a7550" stroke-width="1.2"/>
    <circle cx="0" cy="0" r="30" fill="#efe3c2" stroke="#8a7550" stroke-width="1.2"/>
    <circle cx="0" cy="0" r="12" fill="#6fa3ad" stroke="#efe6d0" stroke-width="3"/>
    <rect x="${CITY.stair[0]}" y="${CITY.stair[1]}" width="30" height="106" fill="#f6f0e2" stroke="${INK}" stroke-width="1.2"/>
    <line x1="0" y1="-128" x2="0" y2="-24" stroke="#6fa3ad" stroke-width="3"/>
    ${CITY.houses.map((t) => `<polygon points="${pts(t)}" fill="#c8452f" stroke="${INK}" stroke-width="1" opacity=".85"/>`).join('')}
    <g fill="none" stroke-linejoin="round">
      <polygon points="${pts(CITY.hex)}" stroke="${INK}" stroke-width="10"/>
      <polygon points="${pts(CITY.hex)}" stroke="#b3aa98" stroke-width="7"/>
      ${CITY.innerWalls.map((l) => `<polyline points="${pts(l)}" stroke="${INK}" stroke-width="7"/><polyline points="${pts(l)}" stroke="#b3aa98" stroke-width="4.5"/>`).join('')}
    </g>
    <rect x="-20" y="138" width="40" height="108" fill="#b3aa98" stroke="${INK}" stroke-width="2"/>
    <rect x="-8" y="246" width="16" height="84" fill="#8a5530" stroke="${INK}" stroke-width="1.5"/>
    ${rects}
    ${CITY.towers.map(([x, z]) => `<circle cx="${x}" cy="${z}" r="22" fill="#8f877a" stroke="${INK}" stroke-width="2.5"/><circle cx="${x}" cy="${z}" r="9" fill="#56607a" stroke="${INK}" stroke-width="1.5"/>`).join('')}
  </svg>`;
}

/** Dessine le plan sur un contexte 2D de w x h pixels (repli de la texture de la carte). */
export function drawCityPlan(g, w, h) {
  const { x0, z0, w: fw, h: fh } = FRAME;
  g.save();
  g.scale(w / fw, h / fh);
  g.translate(-x0, -z0);
  const poly = (a, fill, stroke, lw) => {
    g.beginPath();
    a.forEach(([x, z], i) => (i ? g.lineTo(x, z) : g.moveTo(x, z)));
    g.closePath();
    if (fill) {
      g.fillStyle = fill;
      g.fill();
    }
    if (stroke) {
      g.strokeStyle = stroke;
      g.lineWidth = lw;
      g.stroke();
    }
  };
  const line = (a, stroke, lw) => {
    g.beginPath();
    a.forEach(([x, z], i) => (i ? g.lineTo(x, z) : g.moveTo(x, z)));
    g.strokeStyle = stroke;
    g.lineWidth = lw;
    g.lineJoin = 'round';
    g.stroke();
  };
  g.globalAlpha = 0.4;
  g.fillStyle = '#9fb06a';
  g.fillRect(x0, z0, fw, fh);
  g.globalAlpha = 0.55;
  poly(CITY.forest, '#4f7a3c');
  poly(CITY.rock, '#9a9384');
  g.globalAlpha = 1;
  line(CITY.river, 'rgba(74,46,20,.7)', 94);
  line(CITY.river, '#7fa9b3', 88);
  poly(CITY.hex, '#d9cdb0');
  CITY.terraces.forEach((t) => poly(t, '#a9bd78'));
  poly(CITY.platform, '#b5735c');
  poly(CITY.crescent, '#efe3c2', '#8a7550', 1.2);
  g.beginPath();
  g.arc(0, 0, 30, 0, Math.PI * 2);
  g.fillStyle = '#efe3c2';
  g.fill();
  g.beginPath();
  g.arc(0, 0, 12, 0, Math.PI * 2);
  g.fillStyle = '#6fa3ad';
  g.fill();
  const [sx0, sz0, sx1, sz1] = CITY.stair;
  g.fillStyle = '#f6f0e2';
  g.fillRect(sx0, sz0, sx1 - sx0, sz1 - sz0);
  CITY.houses.forEach((t) => poly(t, '#c8452f', INK, 1));
  poly(CITY.hex, null, INK, 10);
  poly(CITY.hex, null, '#b3aa98', 7);
  CITY.innerWalls.forEach((l) => {
    line(l, INK, 7);
    line(l, '#b3aa98', 4.5);
  });
  g.fillStyle = '#b3aa98';
  g.fillRect(-20, 138, 40, 108);
  g.fillStyle = '#8a5530';
  g.fillRect(-8, 246, 16, 84);
  for (const [a, b, c, d, t] of CITY.buildings) {
    g.fillStyle = ROOF[t];
    g.fillRect(a, b, c - a, d - b);
    g.strokeStyle = INK;
    g.lineWidth = 1.2;
    g.strokeRect(a, b, c - a, d - b);
  }
  for (const [x, z] of CITY.towers) {
    g.beginPath();
    g.arc(x, z, 22, 0, Math.PI * 2);
    g.fillStyle = '#8f877a';
    g.fill();
    g.lineWidth = 2.5;
    g.strokeStyle = INK;
    g.stroke();
    g.beginPath();
    g.arc(x, z, 9, 0, Math.PI * 2);
    g.fillStyle = '#56607a';
    g.fill();
  }
  g.restore();
}
