// Cité, retouches n° 2 (enseignes) : exécuté DANS Blockbench (risky_eval) après kb.js et KB.setRoot.
// Neuf pièces géantes de geants.json, au style de l'enseigne des Entrepôts (build5.js) : panneau peint, cadre en cubes, icônes.
// KB.R6.all() construit et exporte les neuf ; KB.R6.une(id) une seule. Le texte est peint dans la texture (net sous Solas).
// Les tables TEXTES, POLICE, BATON, ETROITE et ACCENTS sont relues par EnseignesTextesTest : une entrée par ligne, ne pas les reformater.
(function(){
var R6 = {};
function H(h){ return KB.hex(h); }
function sh(c, k){ return [0,1,2].map(function(i){ return Math.max(0, Math.min(255, Math.round(c[i]*k))); }).concat([255]); }
function mix(a, b, t){ return [0,1,2].map(function(i){ return Math.round(a[i]*(1-t) + b[i]*t); }).concat([255]); }
function rn(x, y, s){ var n = Math.sin((x+16)*127.1 + (y+16)*311.7 + (s||0)*74.7) * 43758.5453; return n - Math.floor(n); }

// Textes exacts de la fiche, accents et casse compris. « | » sépare les lignes d'une même enseigne.
var TEXTES = {
  'enseigne_bazar': 'BAZAR',
  'enseigne_apothicaire': 'Apothicaire',
  'ecriteau_forge': 'FORGE',
  'enseigne_stand_tir': 'Stand de Tir',
  'livre_geant/haut': 'Enchantements',
  'livre_geant/bas': 'de qualité|supérieure',
  'enseigne_mage': 'Magie et|sortilèges',
  'enseigne_armurerie': 'Armurerie',
  'enseigne_hotel_ventes': 'Hôtel|des ventes',
  'ecriteau_ecuries': 'Écuries',
  'enseigne_pub': 'PUB',
  'enseigne_enchanteur': 'Enchantements|de qualité|supérieure'
};
// Police de chaque texte (le livre, calligraphié, est fait à part avec sa texture : on ne contrôle ici que ses caractères).
var POLICE = {
  'enseigne_bazar': 'baton',
  'enseigne_apothicaire': 'etroite',
  'ecriteau_forge': 'baton',
  'enseigne_stand_tir': 'etroite',
  'livre_geant/haut': 'baton',
  'livre_geant/bas': 'baton',
  'enseigne_mage': 'etroite',
  'enseigne_armurerie': 'etroite',
  'enseigne_hotel_ventes': 'baton',
  'ecriteau_ecuries': 'etroite',
  'enseigne_pub': 'baton',
  'enseigne_enchanteur': 'etroite'
};

// Police bâton 5 × 7 : 7 rangées au-dessus de la ligne de base, 2 de jambage (g, j, p, q, y). Minuscules : hauteur d'x de 5 (rangées 2 à 6),
// les rangées 0 et 1 restent libres pour l'accent ; ı est le i sans point, base de î et ï.
var BATON = {
  A: ['01110','10001','10001','11111','10001','10001','10001'],
  B: ['11110','10001','10001','11110','10001','10001','11110'],
  C: ['01111','10000','10000','10000','10000','10000','01111'],
  D: ['11110','10001','10001','10001','10001','10001','11110'],
  E: ['11111','10000','10000','11110','10000','10000','11111'],
  F: ['11111','10000','10000','11110','10000','10000','10000'],
  G: ['01111','10000','10000','10011','10001','10001','01111'],
  H: ['10001','10001','10001','11111','10001','10001','10001'],
  I: ['01110','00100','00100','00100','00100','00100','01110'],
  J: ['00111','00010','00010','00010','00010','10010','01100'],
  K: ['10001','10010','10100','11000','10100','10010','10001'],
  L: ['10000','10000','10000','10000','10000','10000','11111'],
  M: ['10001','11011','10101','10101','10001','10001','10001'],
  N: ['10001','11001','10101','10101','10011','10001','10001'],
  O: ['01110','10001','10001','10001','10001','10001','01110'],
  P: ['11110','10001','10001','11110','10000','10000','10000'],
  Q: ['01110','10001','10001','10001','10101','10010','01101'],
  R: ['11110','10001','10001','11110','10100','10010','10001'],
  S: ['01111','10000','10000','01110','00001','00001','11110'],
  T: ['11111','00100','00100','00100','00100','00100','00100'],
  U: ['10001','10001','10001','10001','10001','10001','01110'],
  V: ['10001','10001','10001','10001','10001','01010','00100'],
  W: ['10001','10001','10001','10101','10101','10101','01010'],
  X: ['10001','10001','01010','00100','01010','10001','10001'],
  Y: ['10001','10001','01010','00100','00100','00100','00100'],
  Z: ['11111','00001','00010','00100','01000','10000','11111'],
  a: ['00000','00000','01110','00001','01111','10001','01111'],
  b: ['10000','10000','11110','10001','10001','10001','11110'],
  c: ['00000','00000','01111','10000','10000','10000','01111'],
  d: ['00001','00001','01111','10001','10001','10001','01111'],
  e: ['00000','00000','01110','10001','11111','10000','01111'],
  f: ['00110','01001','01000','11100','01000','01000','01000'],
  g: ['00000','00000','01111','10001','10001','10001','01111','00001','01110'],
  h: ['10000','10000','10110','11001','10001','10001','10001'],
  i: ['00100','00000','01100','00100','00100','00100','01110'],
  'ı': ['00000','00000','01100','00100','00100','00100','01110'],
  j: ['00010','00000','00110','00010','00010','00010','00010','10010','01100'],
  k: ['10000','10000','10010','10100','11000','10100','10010'],
  l: ['01100','00100','00100','00100','00100','00100','01110'],
  m: ['00000','00000','11010','10101','10101','10101','10101'],
  n: ['00000','00000','10110','11001','10001','10001','10001'],
  o: ['00000','00000','01110','10001','10001','10001','01110'],
  p: ['00000','00000','11110','10001','10001','10001','11110','10000','10000'],
  q: ['00000','00000','01111','10001','10001','10001','01111','00001','00001'],
  r: ['00000','00000','10110','11001','10000','10000','10000'],
  s: ['00000','00000','01111','10000','01110','00001','11110'],
  t: ['01000','01000','11100','01000','01000','01001','00110'],
  u: ['00000','00000','10001','10001','10001','10011','01101'],
  v: ['00000','00000','10001','10001','10001','01010','00100'],
  w: ['00000','00000','10001','10001','10101','10101','01010'],
  x: ['00000','00000','10001','01010','00100','01010','10001'],
  y: ['00000','00000','10001','10001','10001','10001','01111','00001','01110'],
  z: ['00000','00000','11111','00010','00100','01000','11111']
};

// Variante étroite 4 × 7 pour les noms longs : même dessin, quatre colonnes ; I, i, ı et l en trois, M, W, m et w gardent cinq (trois fûts).
var ETROITE = {
  A: ['0110','1001','1001','1111','1001','1001','1001'],
  B: ['1110','1001','1001','1110','1001','1001','1110'],
  C: ['0111','1000','1000','1000','1000','1000','0111'],
  D: ['1110','1001','1001','1001','1001','1001','1110'],
  E: ['1111','1000','1000','1110','1000','1000','1111'],
  F: ['1111','1000','1000','1110','1000','1000','1000'],
  G: ['0111','1000','1000','1011','1001','1001','0111'],
  H: ['1001','1001','1001','1111','1001','1001','1001'],
  I: ['111','010','010','010','010','010','111'],
  J: ['0011','0001','0001','0001','0001','1001','0110'],
  K: ['1001','1010','1100','1100','1010','1001','1001'],
  L: ['1000','1000','1000','1000','1000','1000','1111'],
  M: ['10001','11011','10101','10101','10001','10001','10001'],
  N: ['1001','1101','1101','1011','1011','1001','1001'],
  O: ['0110','1001','1001','1001','1001','1001','0110'],
  P: ['1110','1001','1001','1110','1000','1000','1000'],
  Q: ['0110','1001','1001','1001','1001','1010','0101'],
  R: ['1110','1001','1001','1110','1010','1001','1001'],
  S: ['0111','1000','1000','0110','0001','0001','1110'],
  T: ['1111','0110','0110','0110','0110','0110','0110'],
  U: ['1001','1001','1001','1001','1001','1001','0110'],
  V: ['1001','1001','1001','1001','1001','0110','0110'],
  W: ['10001','10001','10001','10101','10101','10101','01010'],
  X: ['1001','1001','0110','0110','0110','1001','1001'],
  Y: ['1001','1001','0110','0110','0110','0110','0110'],
  Z: ['1111','0001','0010','0110','0100','1000','1111'],
  a: ['0000','0000','0110','0001','0111','1001','0111'],
  b: ['1000','1000','1110','1001','1001','1001','1110'],
  c: ['0000','0000','0111','1000','1000','1000','0111'],
  d: ['0001','0001','0111','1001','1001','1001','0111'],
  e: ['0000','0000','0110','1001','1111','1000','0111'],
  f: ['0011','0100','0100','1110','0100','0100','0100'],
  g: ['0000','0000','0111','1001','1001','1001','0111','0001','0110'],
  h: ['1000','1000','1110','1001','1001','1001','1001'],
  i: ['010','000','110','010','010','010','111'],
  'ı': ['000','000','110','010','010','010','111'],
  j: ['0010','0000','0110','0010','0010','0010','0010','1010','0100'],
  k: ['1000','1000','1001','1010','1100','1010','1001'],
  l: ['110','010','010','010','010','010','111'],
  m: ['00000','00000','11010','10101','10101','10101','10101'],
  n: ['0000','0000','1110','1001','1001','1001','1001'],
  o: ['0000','0000','0110','1001','1001','1001','0110'],
  p: ['0000','0000','1110','1001','1001','1001','1110','1000','1000'],
  q: ['0000','0000','0111','1001','1001','1001','0111','0001','0001'],
  r: ['0000','0000','1011','1100','1000','1000','1000'],
  s: ['0000','0000','0111','1000','0110','0001','1110'],
  t: ['0100','0100','1110','0100','0100','0100','0011'],
  u: ['0000','0000','1001','1001','1001','1001','0111'],
  v: ['0000','0000','1001','1001','1001','0110','0110'],
  w: ['00000','00000','10001','10001','10101','10101','01010'],
  x: ['0000','0000','1001','1001','0110','1001','1001'],
  y: ['0000','0000','1001','1001','1001','1001','0111','0001','0110'],
  z: ['0000','0000','1111','0010','0100','1000','1111']
};

// Lettres accentuées : lettre de base + accent dessiné par-dessus (minuscule : rangée 0, en demi-hauteur ; majuscule : au-dessus de la lettre).
var ACCENTS = {
  'À': ['A', 'grave'],
  'Â': ['A', 'circ'],
  'Ç': ['C', 'cedille'],
  'É': ['E', 'aigu'],
  'È': ['E', 'grave'],
  'Ê': ['E', 'circ'],
  'Ë': ['E', 'trema'],
  'Î': ['I', 'circ'],
  'Ô': ['O', 'circ'],
  'Ù': ['U', 'grave'],
  'Û': ['U', 'circ'],
  'à': ['a', 'grave'],
  'â': ['a', 'circ'],
  'ç': ['c', 'cedille'],
  'é': ['e', 'aigu'],
  'è': ['e', 'grave'],
  'ê': ['e', 'circ'],
  'ë': ['e', 'trema'],
  'î': ['ı', 'circ'],
  'ï': ['ı', 'trema'],
  'ô': ['o', 'circ'],
  'ù': ['u', 'grave'],
  'û': ['u', 'circ']
};
var POLICES = {baton: BATON, etroite: ETROITE};
var ESPACE = 3;

function glyphe(font, ch){
  var base = ch, acc = null;
  if(ACCENTS[ch]){ base = ACCENTS[ch][0]; acc = ACCENTS[ch][1]; }
  var g = font[base];
  if(!g) throw new Error('pas de glyphe pour « ' + ch + ' »');
  var rows = g.slice(); while(rows.length < 9) rows.push('');
  return {rows: rows, w: g[0].length, acc: acc, cap: base !== base.toLowerCase()};
}
function accentPx(type, w){
  var m = (w - 1) / 2, fl = Math.floor(m), ce = Math.ceil(m), a = [];
  if(type === 'aigu') return [[0, fl + 1], [1, fl]];
  if(type === 'grave') return [[0, ce - 1], [1, ce]];
  if(type === 'circ'){ for(var c = fl; c <= ce; c++) a.push([0, c]); a.push([1, fl - 1]); a.push([1, ce + 1]); return a; }
  if(type === 'trema') return [[1, fl - 1], [1, ce + 1]];
  if(type === 'cedille') return [[7, fl], [8, fl - 1], [8, fl]];
  return a;
}
function mesure(texte, s, font){
  var w = 0;
  texte.split('').forEach(function(ch){ w += ch === ' ' ? ESPACE * s : (glyphe(font, ch).w + 1) * s; });
  return w - s;
}
// Écrit texte centré sur cx, rangée 0 des lettres en y (pixels de texture), à l'échelle s : ombre portée, puis lettre, puis reflet
// d'un pixel en haut de chaque trait. court : la majuscule accentuée perd sa 2e rangée et son accent (1 px de haut) tient dans les
// 7 rangées, pour un écriteau qui n'a que la hauteur d'une ligne.
function ecrire(p, texte, cx, y, s, font, coul, ombre, reflet, court){
  var x = Math.round(cx - mesure(texte, s, font) / 2), o = Math.max(1, Math.floor(s / 2));
  texte.split('').forEach(function(ch){
    if(ch === ' '){ x += ESPACE * s; return; }
    var g = glyphe(font, ch), rects = [], on = {};
    var tasse = court && g.cap && g.acc && g.acc !== 'cedille';
    g.rows.forEach(function(row, r){
      if(tasse && r === 1) return;
      var rr = tasse && r === 0 ? 1 : r;
      row.split('').forEach(function(b, c){ if(b === '1'){ rects.push([x + c*s, y + rr*s, s, s]); on[rr + ',' + c] = 1; } });
    });
    var top = [];
    Object.keys(on).forEach(function(k){ var rc = k.split(',').map(Number); if(!on[(rc[0] - 1) + ',' + rc[1]]) top.push([x + rc[1]*s, y + rc[0]*s, s, 1]); });
    if(g.acc){
      accentPx(g.acc, g.w).forEach(function(a){
        var r = a[0], c = a[1];
        // minuscule : l'accent tient en pixels d'une demi-hauteur dans la rangée 0, la rangée 1 reste vide pour qu'il ne colle pas à la lettre
        if(r >= 7) rects.push([x + c*s, y + r*s, s, s]);
        else if(!g.cap){ var hh = Math.max(1, Math.floor(s / 2)); rects.push([x + c*s, y + r*hh, s, hh]); }
        else if(tasse) rects.push([x + c*s, y - 1 + r, s, 1]);
        else rects.push([x + c*s, y - 2*s - 1 + r*s, s, s]);
      });
    }
    rects.forEach(function(q){ p.rect(q[0] + o, q[1] + o, q[2], q[3], ombre); });
    rects.forEach(function(q){ p.rect(q[0], q[1], q[2], q[3], coul); });
    if(reflet) top.forEach(function(q){ p.rect(q[0], q[1], q[2], q[3], reflet); });
    x += (g.w + 1) * s;
  });
}
function lignes(id){ return TEXTES[id].split('|'); }
function police(id){ return POLICES[POLICE[id]]; }

// Fond de panneau : couleur de la boutique, lames horizontales et grain léger, liseré sombre au bord.
function fond(p, W, Hp, c, cS, cL, seed){
  for(var y = 0; y < Hp; y++) for(var x = 0; x < W; x++){
    var col = (y % 8 === 0) ? cS : c, n = rn(Math.floor(x/4), y, seed);
    if(n > 0.9) col = cL; else if(n < 0.06) col = cS;
    p.px(x, y, col);
  }
}

// Panneau peint du style des Entrepôts (devant au nord, dos contre le mur en z = D*16) : o = {id, L, D, y0, h, peint(p, W, Hp),
// cadre: {tex, g, d, h, b}} ; texture de 256 px, 1 texel par pixel de modèle. Rend {tex, W, z1} pour les cubes ajoutés ensuite.
function panneau(o){
  var W = o.L * 16, Hp = o.h, z2 = o.D * 16, z1 = z2 - 8, y0 = o.y0 || 0;
  var tex = KB.addTex('mat_' + o.id, function(p){ o.peint(p, W, Hp); }, 256, 256);
  tex.particle = true;
  var bord = {tex: tex, uv: [0, 0, 0.25, 0.25]};
  KB.cube('#panneau', [0, y0, z1], [W, y0 + Hp, z2], {tex: tex, faces: {north: {uv: [0, 0, W/16, Hp/16]}, east: bord, west: bord, up: bord, down: bord, south: {off: true}}});
  if(o.cadre){
    var k = o.cadre, t = KB.useTex(k.tex), zf = z1 - 2;
    if(k.h) KB.cube('cadre_haut', [0, y0 + Hp - k.h, zf], [W, y0 + Hp, z1], {tex: t});
    if(k.b) KB.cube('cadre_bas', [0, y0, zf], [W, y0 + k.b, z1], {tex: t});
    if(k.g) KB.cube('cadre_gauche', [W - k.g, y0 + k.b, zf], [W, y0 + Hp - k.h, z1], {tex: t});
    if(k.d) KB.cube('cadre_droit', [0, y0 + k.b, zf], [k.d, y0 + Hp - k.h, z1], {tex: t});
  }
  return {tex: tex, W: W, z1: z1};
}

// --- petites icônes peintes (pixel art), coin haut gauche en (x, y) --------------------------------------------------------
var ICONES = {
  ballot: function(p, x, y){
    var t = H('#c8a26a'), tS = H('#9a7444'), tL = H('#e2c48c'), corde = H('#6a4424');
    p.rect(x + 1, y + 4, 14, 11, t); p.rect(x + 2, y + 3, 12, 1, t); p.rect(x + 1, y + 4, 14, 1, tL); p.rect(x + 1, y + 14, 14, 1, tS);
    p.rect(x + 1, y + 4, 1, 11, tL); p.rect(x + 14, y + 4, 1, 11, tS);
    p.rect(x + 7, y + 3, 2, 12, corde); p.rect(x + 1, y + 9, 14, 1, corde);
    p.rect(x + 6, y + 1, 4, 2, corde); p.px(x + 5, y, corde); p.px(x + 10, y, corde);
  },
  sac: function(p, x, y){
    var c = H('#8a5a30'), cS = H('#5e3c1e'), cL = H('#b07a44'), or = H('#f2c94c');
    p.rect(x + 3, y + 6, 10, 9, c); p.rect(x + 2, y + 8, 12, 6, c); p.rect(x + 5, y + 3, 6, 3, c);
    p.rect(x + 4, y + 2, 8, 1, cS); p.rect(x + 5, y + 5, 6, 1, cS); p.rect(x + 2, y + 14, 12, 1, cS); p.rect(x + 3, y + 7, 1, 6, cL);
    p.rect(x + 6, y + 9, 4, 4, or); p.rect(x + 7, y + 10, 2, 2, H('#c89a2a'));
  },
  croix: function(p, x, y){
    var b = H('#f4ecd2'), r = H('#c8302c');
    p.rect(x + 2, y, 3, 7, b); p.rect(x, y + 2, 7, 3, b); p.rect(x + 3, y + 1, 1, 5, r); p.rect(x + 1, y + 3, 5, 1, r);
  },
  cible: function(p, x, y){
    var cols = [H('#f2ead6'), H('#c8302c'), H('#f2ead6'), H('#e8b830')];
    for(var j = 0; j < 13; j++) for(var i = 0; i < 13; i++){
      var d = Math.sqrt((i - 6)*(i - 6) + (j - 6)*(j - 6));
      if(d <= 6.4) p.px(x + i, y + j, d > 4.8 ? cols[0] : d > 3.2 ? cols[1] : d > 1.6 ? cols[2] : cols[3]);
    }
  },
  etoile: function(p, x, y, c){
    p.rect(x + 2, y, 1, 5, c); p.rect(x, y + 2, 5, 1, c); p.px(x + 1, y + 1, c); p.px(x + 3, y + 1, c); p.px(x + 1, y + 3, c); p.px(x + 3, y + 3, c);
    p.px(x + 2, y + 2, H('#ffffff'));
  },
  pieces: function(p, x, y){
    var o = H('#f2c94c'), oS = H('#a8781c'), oL = H('#fff2a8');
    [[2, 11], [2, 8], [2, 5], [6, 13], [6, 10]].forEach(function(q){ p.rect(x + q[0], y + q[1], 8, 3, o); p.rect(x + q[0], y + q[1] + 2, 8, 1, oS); p.rect(x + q[0] + 1, y + q[1], 6, 1, oL); });
    p.rect(x + 3, y + 1, 6, 4, o); p.rect(x + 4, y + 2, 4, 2, oS); p.px(x + 5, y + 2, oL);
  }
};

// --- 1. Bazar : panneau turquoise de 8 × 2 contre le mur (z = 2 du modèle), corniche de 3 de profondeur sur deux consoles ----
R6.enseigne_bazar = function(){
  var id = 'enseigne_bazar', f = police(id);
  KB.fresh(id);
  panneau({id: id, L: 8, D: 3, h: 32, cadre: {tex: 'mat_or_poli', g: 3, d: 3, h: 3, b: 3}, peint: function(p, W, Hp){
    fond(p, W, Hp, H('#2a8a86'), H('#1f6c69'), H('#36a09a'), 21);
    // pas d'icône peinte : les consoles masquent les bords et le sac à dos géant posé sur la corniche fait l'emblème
    ecrire(p, lignes(id)[0], W/2, 6, 3, f, H('#f2c94c'), H('#123c3a'), H('#fff2a8'));
  }});
  // corniche : bandeau peint devant, dessus en tuiles turquoise (le toit du bazar), sous le sac à dos géant
  var tex = KB.addTex('mat_enseigne_bazar_bandeau', function(p){
    var t = H('#2a8a86'), tS = H('#1f6c69'), or = H('#f2c94c'), orS = H('#a8781c');
    for(var y = 0; y < 12; y++) for(var x = 0; x < 128; x++) p.px(x, y, (x >> 3) % 2 ? t : tS);
    p.rect(0, 0, 128, 2, or); p.rect(0, 2, 128, 1, orS);
    for(var x2 = 0; x2 < 128; x2 += 8){ p.rect(x2 + 2, 9, 4, 2, or); p.rect(x2 + 3, 11, 2, 1, or); }
  }, 128, 128);
  var tuile = KB.useTex('tuile_turquoise'), bois = KB.useTex('mat_bois_sombre'), orT = KB.useTex('mat_or_poli'), edge = {tex: tuile};
  KB.cube('#bandeau', [0, 36, 0], [128, 48, 2], {tex: tex, faces: {north: {uv: [0, 0, 16, 1.5]}, east: edge, west: edge, up: edge, down: edge, south: {off: true}}});
  KB.cube('corniche', [0, 36, 2], [128, 48, 40], {tex: tuile});
  // consoles en bois : un bras sous la corniche, un étai qui redescend vers le mur
  [[0, 8], [120, 128]].forEach(function(xx, i){
    KB.cube('console_bras_' + i, [xx[0], 16, 4], [xx[1], 36, 40], {tex: bois});
    KB.cube('console_etai_' + i, [xx[0] + 1, 4, 20], [xx[1] - 1, 16, 40], {tex: bois});
    KB.cube('console_or_' + i, [xx[0], 30, 3], [xx[1], 33, 4], {tex: orT});
  });
  return KB.saveGeant(id);
};

// --- 2. Apothicaire : 8 × 2, vert sauge, lettres crème, croix rouges -------------------------------------------------------
R6.enseigne_apothicaire = function(){
  var id = 'enseigne_apothicaire', f = police(id);
  KB.fresh(id);
  panneau({id: id, L: 8, D: 1, h: 32, cadre: {tex: 'mat_or_poli', g: 3, d: 3, h: 3, b: 3}, peint: function(p, W, Hp){
    fond(p, W, Hp, H('#5f7a4e'), H('#4c6440'), H('#6f8a5c'), 22);
    ecrire(p, lignes(id)[0], W/2, 7, 2, f, H('#f4ecd2'), H('#26321e'), H('#ffffff'));
    ICONES.croix(p, 4, 12); ICONES.croix(p, W - 11, 12);
  }});
  return KB.saveGeant(id);
};

// --- 3 et 8. Écriteaux sur deux poteaux : planche de bois d'une rangée en haut, lettres claires ; poteaux derrière la planche ----
function ecriteau(id, L, court){
  var f = police(id), W = L * 16;
  KB.fresh(id);
  var tex = KB.addTex('mat_' + id, function(p){
    var b = H('#5a3a24'), bS = H('#432a18'), bL = H('#6e4a2e');
    for(var y = 0; y < 32; y++) for(var x = 0; x < W; x++){
      var col = (y % 16 === 0 || y % 16 === 15) ? bS : b, n = rn(Math.floor(x/6), y, 31);
      if(n > 0.85) col = bL; else if(n < 0.1) col = bS;
      if(y % 16 === 8 && rn(x, 3, 5) > 0.5) col = bS;
      p.px(x, y, col);
    }
    // devant (rangées 0..15) : le nom ; derrière (16..31) : bois nu
    ecrire(p, lignes(id)[0], W/2, 1, 2, f, H('#ecdcb4'), H('#24160a'), null, court);
  }, 128, 128);
  tex.particle = true;
  var k = 16 / 128, bord = {tex: tex, uv: [0, 0, 0.5, 0.5]};
  KB.cube('#planche', [0, 32, 2], [W, 48, 8], {tex: tex, faces: {north: {uv: [0, 0, W*k, 16*k]}, south: {uv: [0, 16*k, W*k, 32*k]}, east: bord, west: bord, up: bord, down: bord}});
  var bois = KB.useTex('mat_bois_sombre');
  KB.cube('poteau_g', [W - 13, 0, 8], [W - 3, 48, 16], {tex: bois});
  KB.cube('poteau_d', [3, 0, 8], [13, 48, 16], {tex: bois});
  return KB.saveGeant(id);
}
R6.ecriteau_forge = function(){ return ecriteau('ecriteau_forge', 4, false); };
R6.ecriteau_ecuries = function(){ return ecriteau('ecriteau_ecuries', 5, true); };

// --- 4. Stand de tir : 9 × 2 rouge, lettres blanches, cibles peintes ; cimier : flèche couchée à travers une cible --------
R6.enseigne_stand_tir = function(){
  var id = 'enseigne_stand_tir', f = police(id);
  KB.fresh(id);
  var pn = panneau({id: id, L: 9, D: 1, h: 32, cadre: {tex: 'mat_or_poli', g: 3, d: 3, h: 3, b: 3}, peint: function(p, W, Hp){
    fond(p, W, Hp, H('#b02a26'), H('#8e201c'), H('#c43a32'), 23);
    p.rect(3, 3, W - 6, 2, H('#f2ead6')); p.rect(3, Hp - 5, W - 6, 2, H('#f2ead6'));
    ecrire(p, lignes(id)[0], W/2, 9, 2, f, H('#fbf6ea'), H('#4a0e0c'), H('#ffffff'));
    ICONES.cible(p, 4, 10); ICONES.cible(p, W - 17, 10);
  }});
  var W = pn.W, cx = W / 2, fut = KB.useTex('mat_cible_fleche'), fer = KB.useTex('mat_fer'), plume = KB.useTex('kit_cuir_rouge'), blanc = KB.useTex('mat_toile');
  var cib = KB.useTex('mat_cible_rouge'), bois = KB.useTex('mat_bois_sombre');
  KB.cube('#cible', [cx - 7, 33, 6], [cx + 7, 47, 8], {tex: cib, faces: {north: {uv: [0, 0, 16, 16]}, south: {tex: bois, uv: [0, 0, 16, 16]}}});
  KB.cube('cible_pied', [cx - 2, 32, 7], [cx + 2, 34, 10], {tex: bois});
  // la flèche passe derrière la cible, posée sur deux supports au-dessus du panneau
  KB.cube('fleche_fut', [16, 39, 9], [W - 22, 41, 11], {tex: fut});
  KB.cube('fleche_pointe', [10, 38, 8.5], [16, 42, 11.5], {tex: fer});
  KB.cube('fleche_pointe_bout', [7, 39, 9], [10, 41, 11], {tex: fer});
  KB.cube('plume_haut', [W - 30, 41, 9.5], [W - 20, 45, 10.5], {tex: plume});
  KB.cube('plume_bas', [W - 30, 35, 9.5], [W - 20, 39, 10.5], {tex: blanc});
  KB.cube('fleche_support_g', [30, 32, 9], [32, 39, 11], {tex: fer});
  KB.cube('fleche_support_d', [W - 32, 32, 9], [W - 30, 39, 11], {tex: fer});
  return KB.saveGeant(id);
};

// --- 6. Tour du mage : 7 × 3 violet nuit, deux lignes en or, étoiles -----------------------------------------------------
R6.enseigne_mage = function(){
  var id = 'enseigne_mage', f = police(id), l = lignes(id);
  KB.fresh(id);
  panneau({id: id, L: 7, D: 1, h: 48, cadre: {tex: 'mat_or_poli', g: 3, d: 3, h: 3, b: 3}, peint: function(p, W, Hp){
    fond(p, W, Hp, H('#2a1d4a'), H('#20163a'), H('#34265a'), 24);
    for(var i = 0; i < 40; i++){ var x = Math.floor(rn(i, 1, 9) * W), y = Math.floor(rn(i, 2, 9) * Hp); p.px(x, y, H('#5a4a8a')); }
    var or = H('#f2c94c');
    ecrire(p, l[0], W/2, 5, 2, f, or, H('#0e0820'), H('#fff2a8'));
    ecrire(p, l[1], W/2, 25, 2, f, or, H('#0e0820'), H('#fff2a8'));
    ICONES.etoile(p, 8, 9, H('#f2c94c')); ICONES.etoile(p, W - 13, 9, H('#f2c94c'));
    ICONES.etoile(p, 12, 16, H('#c8b8ff')); ICONES.etoile(p, W - 17, 16, H('#c8b8ff'));
  }});
  return KB.saveGeant(id);
};

// --- 7. Armurerie : 6 × 2 gris acier, lettres d'or, rivets ----------------------------------------------------------------
R6.enseigne_armurerie = function(){
  var id = 'enseigne_armurerie', f = police(id);
  KB.fresh(id);
  panneau({id: id, L: 6, D: 1, h: 32, cadre: {tex: 'mat_or_poli', g: 2, d: 2, h: 2, b: 2}, peint: function(p, W, Hp){
    var c = H('#4e5662'), cS = H('#3e444e'), cL = H('#626c7a');
    for(var y = 0; y < Hp; y++) for(var x = 0; x < W; x++){ var n = rn(x, Math.floor(y/2), 25); p.px(x, y, n > 0.85 ? cL : n < 0.12 ? cS : c); }
    ecrire(p, lignes(id)[0], W/2, 9, 2, f, H('#f2c94c'), H('#1a1c22'), H('#fff2a8'));
    [[4, 4], [W - 6, 4], [4, Hp - 6], [W - 6, Hp - 6]].forEach(function(r){ p.rect(r[0], r[1], 2, 2, H('#9aa2ae')); p.px(r[0], r[1], H('#d8dee6')); });
  }});
  return KB.saveGeant(id);
};

// --- 9. Hôtel des ventes : 10 × 2 bleu nuit sur la poutre, deux lignes en or, cadre de laiton, piles de pièces --------------
R6.enseigne_hotel_ventes = function(){
  var id = 'enseigne_hotel_ventes', f = police(id), l = lignes(id);
  KB.fresh(id);
  panneau({id: id, L: 10, D: 1, h: 32, cadre: {tex: 'mat_laiton', g: 4, d: 4, h: 1, b: 1}, peint: function(p, W, Hp){
    fond(p, W, Hp, H('#1a2448'), H('#141c3a'), H('#22305a'), 26);
    var or = H('#f2c94c'), o = H('#070a18'), r = H('#fff2a8');
    ecrire(p, l[0], W/2, 1, 2, f, or, o, r);
    ecrire(p, l[1], W/2, 17, 2, f, or, o, r);
    ICONES.pieces(p, 6, 9); ICONES.pieces(p, W - 22, 9);
  }});
  return KB.saveGeant(id);
};

// --- 10. PUB lumineux : 6 × 3, fond sombre, lettres en tubes ambrés (cubes à émission 15) et halo peint autour --------------
R6.enseigne_pub = function(){
  var id = 'enseigne_pub', f = police(id), txt = lignes(id)[0], s = 5, t = 3, L = 6, W = L*16, Hp = 48;
  KB.fresh(id);
  // cellules allumées, en pixels de texture
  var x0 = Math.round(W/2 - mesure(txt, s, f)/2), y0 = Math.round((Hp - 7*s)/2), on = [], x = x0;
  // un tube ne suit pas une diagonale : entre deux cellules en biais, on allume le coin extérieur (le plus loin du centre
  // de la lettre), sinon P, U et B perdent leurs angles et se lisent F, L_I
  txt.split('').forEach(function(ch){
    var g = glyphe(f, ch), cell = {}, at = function(r, c){ return !!cell[r + ',' + c]; };
    g.rows.forEach(function(row, r){ row.split('').forEach(function(b, c){ if(b === '1') cell[r + ',' + c] = 1; }); });
    var coins = [];
    Object.keys(cell).forEach(function(k){
      var rc = k.split(',').map(Number), r = rc[0], c = rc[1];
      [-1, 1].forEach(function(dc){
        if(!at(r + 1, c + dc) || at(r, c + dc) || at(r + 1, c)) return;
        var a = [r, c + dc], b = [r + 1, c], da = Math.pow(a[0] - 3, 2) + Math.pow(a[1] - 2, 2), db = Math.pow(b[0] - 3, 2) + Math.pow(b[1] - 2, 2);
        coins.push(da >= db ? a : b);
      });
    });
    coins.forEach(function(q){ cell[q[0] + ',' + q[1]] = 1; });
    Object.keys(cell).forEach(function(k){ var rc = k.split(',').map(Number); on.push([x + rc[1]*s, y0 + rc[0]*s]); });
    x += (g.w + 1) * s;
  });
  panneau({id: id, L: L, D: 1, h: Hp, cadre: {tex: 'mat_fer', g: 3, d: 3, h: 3, b: 3}, peint: function(p){
    var c = H('#1a1414'), cS = H('#120e0e'), halo = H('#8a3a14');
    for(var y = 0; y < Hp; y++) for(var xx = 0; xx < W; xx++){
      var col = (rn(Math.floor(xx/4), y, 27) < 0.08) ? cS : c, best = 0;
      on.forEach(function(q){ var d = Math.sqrt(Math.pow(xx + 0.5 - q[0] - s/2, 2) + Math.pow(y + 0.5 - q[1] - s/2, 2)); if(d < 7) best = Math.max(best, Math.pow(1 - d/7, 1.5)); });
      p.px(xx, y, best ? mix(col, halo, best * 0.8) : col);
    }
  }});
  var neon = KB.addTex('mat_neon_ambre', function(p){
    for(var y = 0; y < 16; y++) for(var xx = 0; xx < 16; xx++){ var n = rn(xx, y, 28); p.px(xx, y, n > 0.7 ? H('#ffe2a0') : H('#ffbe52')); }
  }, 16, 16);
  var key = {}; on.forEach(function(q){ key[q[0] + ',' + q[1]] = 1; });
  var has = function(a, b){ return !!key[a + ',' + b]; }, n = 0, done = {};
  // tube en coordonnées de texture [tx1, ty1] → [tx2, ty2] ; le nord est vu de face, donc x de texture = W - x du modèle
  function tube(tx1, ty1, tx2, ty2){
    var cb = KB.cube('tube_' + (n++), [W - tx2, Hp - ty2, 4], [W - tx1, Hp - ty1, 7], {tex: neon});
    cb.light_emission = 15;
  }
  var pad = (s - t) / 2;
  on.forEach(function(q){
    if(!has(q[0] - s, q[1])){
      var e = q[0]; while(has(e + s, q[1])) e += s;
      if(e > q[0]){ tube(q[0] + pad, q[1] + pad, e + s - pad, q[1] + s - pad); for(var k = q[0]; k <= e; k += s) done[k + ',' + q[1]] = 1; }
    }
    if(!has(q[0], q[1] - s)){
      var e2 = q[1]; while(has(q[0], e2 + s)) e2 += s;
      if(e2 > q[1]){ tube(q[0] + pad, q[1] + pad, q[0] + s - pad, e2 + s - pad); for(var k2 = q[1]; k2 <= e2; k2 += s) done[q[0] + ',' + k2] = 1; }
    }
  });
  on.forEach(function(q){ if(!done[q[0] + ',' + q[1]]) tube(q[0] + pad, q[1] + pad, q[0] + s - pad, q[1] + s - pad); });
  // pattes de fixation des tubes
  var fer = KB.useTex('mat_fer');
  [[18, 10], [W - 20, 10], [18, Hp - 12], [W - 20, Hp - 12]].forEach(function(a, i){ KB.cube('patte_' + i, [a[0], a[1], 5], [a[0] + 2, a[1] + 2, 8], {tex: fer}); });
  return KB.saveGeant(id);
};

R6.IDS = ['enseigne_bazar', 'enseigne_apothicaire', 'ecriteau_forge', 'enseigne_stand_tir', 'enseigne_mage', 'enseigne_armurerie', 'enseigne_hotel_ventes', 'ecriteau_ecuries', 'enseigne_pub'];
R6.une = function(id){ return R6[id](); };
R6.all = function(){ var out = {}; R6.IDS.forEach(function(id){ out[id] = R6[id](); }); return out; };
R6.TEXTES = TEXTES; R6.ecrire = ecrire; R6.mesure = mesure; R6.glyphe = glyphe; R6.POLICES = POLICES;
KB.R6 = R6;
return 'build6 ok';
})()
