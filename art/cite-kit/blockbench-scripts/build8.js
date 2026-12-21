// Enseigne de l'enchanteur (2026-12-21) : un parchemin roulé en haut et en bas, à la place du livre géant (retour de Duncan du
// 2026-12-12 : « parchemin roulé en haut et en bas, aucun mot coupé ; plus de livre »). Exécuté DANS Blockbench après kb.js,
// KB.setRoot et build6.js (police et écriture : KB.R6). KB.R8.variante('a'|'b'|'c') construit une variante pour les aperçus ;
// KB.R8.exporter(v) construit la variante v sous l'id enseigne_enchanteur et l'exporte en pièce géante (geants.json).
// Repère : pièce de L × H × 1, face avant au nord (z = 0), dos contre le mur (z = 16) ; 1 texel par pixel de modèle.
(function(){
var R8 = {};
var ID = 'enseigne_enchanteur';
function H(h){ return KB.hex(h); }
function rn(x, y, s){ var n = Math.sin((x+16)*127.1 + (y+16)*311.7 + (s||0)*74.7) * 43758.5453; return n - Math.floor(n); }
function mix(a, b, t){ return [0,1,2].map(function(i){ return Math.round(a[i]*(1-t) + b[i]*t); }).concat([255]); }

// Texte de l'enseigne : relu par EnseignesTextesTest via build6.js (TEXTES['enseigne_enchanteur']).
function lignes(){ return KB.R6.TEXTES[ID].split('|'); }
var L = 10, HT = 7, W = L * 16, HP = HT * 16;
// Rouleaux : axe x, centre z = 8, rayon ~7,5 (carré de 11 et le même tourné de 45° : un octogone)
var RZ = 8, RS = 11, YH = HP - 8, YB = 8;
// Papier : entre les rouleaux, tangent à leur face avant
var PX0 = 8, PX1 = W - 8, PY0 = YB, PY1 = YH, PZ0 = RZ - RS/2 + 0.5, PZ1 = PZ0 + 1.5;

// UV posées à la main : les UV automatiques de KB.cube suivent la position du cube et sortent de la texture de 16 px pour un
// cube loin de l'origine (le jeu y lit alors d'autres textures de l'atlas)
function uv(t, u){ var f = {}; ['north', 'east', 'south', 'west', 'up', 'down'].forEach(function(k){ f[k] = {tex: t, uv: u || [0, 0, 16, 16]}; }); return f; }

function roll(nom, y, tex, capTex, capR){
  var o = [W/2, y, RZ], h = RS/2;
  // coupé aux bords des tuiles de 3 blocs : un cube tourné reste entier à l'export et doit tenir dans sa tuile
  var bornes = [PX0 - 4, 48, 96, 144, PX1 + 4];
  for(var i = 0; i + 1 < bornes.length; i++){
    KB.cube(nom + '_' + i, [bornes[i], y - h, RZ - h], [bornes[i + 1], y + h, RZ + h], {tex: tex, origin: o, faces: uv(tex)});
    KB.cube(nom + '_' + i + '_45', [bornes[i], y - h, RZ - h], [bornes[i + 1], y + h, RZ + h], {tex: tex, origin: o, rot: [45, 0, 0], faces: uv(tex)});
  }
  // embouts : un peu plus gros que le rouleau
  var c = capR || h + 1;
  [[0, PX0 - 4], [PX1 + 4, W]].forEach(function(a, i){
    KB.cube(nom + '_bout' + i, [a[0], y - c, RZ - c], [a[1], y + c, RZ + c], {tex: capTex, origin: o, faces: uv(capTex)});
    var c45 = Math.min(c, 5.6);
    KB.cube(nom + '_bout' + i + '_45', [a[0], y - c45, RZ - c45], [a[1], y + c45, RZ + c45], {tex: capTex, origin: o, rot: [45, 0, 0], faces: uv(capTex)});
  });
}

function papier(tex){
  var w = PX1 - PX0, h = PY1 - PY0, bord = {tex: tex, uv: [0, 15, 0.5, 15.5]};
  KB.cube('#papier', [PX0, PY0, PZ0], [PX1, PY1, PZ1], {tex: tex, faces: {
    north: {uv: [0, 0, w/16, h/16]}, south: {uv: [0, 0, w/16, h/16]}, east: bord, west: bord, up: bord, down: bord}});
  // support sans face derrière le papier : il fait compter les cellules du milieu comme pleines (sinon leurs tuiles ne sont pas
  // posées et le papier n'est pas dessiné) et donne au parchemin une collision
  var off = {off: true};
  KB.cube('support', [PX0, PY0 + 8, PZ1], [PX1, PY1 - 8, PZ1 + 8], {faces: {north: off, south: off, east: off, west: off, up: off, down: off}});
}

// Fond de parchemin : grain, taches, bords brûlés plus foncés ; (w, h) = taille du papier en pixels
function parchemin(p, w, h, c, cS, cL, brule, seed){
  for(var y = 0; y < h; y++) for(var x = 0; x < w; x++){
    var n = rn(Math.floor(x/3), Math.floor(y/2), seed), col = c;
    if(n > 0.86) col = cL; else if(n < 0.1) col = cS;
    var d = Math.min(x, y, w - 1 - x, h - 1 - y);
    if(d < 4) col = mix(col, brule, (4 - d) / 5 + rn(x, y, seed + 3) * 0.15);
    p.px(x, y, col);
  }
  // quelques taches d'usure
  for(var i = 0; i < 6; i++){
    var cx = 10 + Math.floor(rn(i, 1, seed) * (w - 20)), cy = 8 + Math.floor(rn(i, 2, seed) * (h - 16)), r = 2 + Math.floor(rn(i, 3, seed) * 3);
    for(var j = -r; j <= r; j++) for(var k = -r; k <= r; k++) if(j*j + k*k <= r*r && rn(cx + k, cy + j, seed) > 0.35){ var q = p.get(cx + k, cy + j); p.px(cx + k, cy + j, mix(q, cS, 0.35)); }
  }
}

function texte(p, w, y0, encre, ombre, reflet, gap){
  var l = lignes(), f = KB.R6.POLICES.etroite;
  KB.R6.ecrire(p, l[0], w/2, y0, 2, f, encre, ombre, reflet);
  for(var i = 1; i < l.length; i++) KB.R6.ecrire(p, l[i], w/2, y0 + (gap || 24) * i + 4, 2, f, encre, ombre, reflet);
}

function fleuron(p, x, y, c){
  p.rect(x + 2, y, 1, 5, c); p.rect(x, y + 2, 5, 1, c); p.px(x + 1, y + 1, c); p.px(x + 3, y + 1, c); p.px(x + 1, y + 3, c); p.px(x + 3, y + 3, c);
}

function stries(nom, c, cS, cL, sens){
  return KB.addTex(nom, function(p){
    for(var y = 0; y < 16; y++) for(var x = 0; x < 16; x++){
      var v = sens ? x : y, col = (v % 4 === 0) ? cS : (v % 4 === 1 ? cL : c);
      if(rn(x, y, 5) > 0.9) col = cS;
      p.px(x, y, col);
    }
  });
}
function plein(nom, c, cS, cL){
  return KB.addTex(nom, function(p){
    for(var y = 0; y < 16; y++) for(var x = 0; x < 16; x++){
      var col = c, n = rn(x, y, 11);
      if(y < 2 || x < 2) col = cL; if(y > 13 || x > 13) col = cS; if(n > 0.92) col = cL;
      p.px(x, y, col);
    }
  });
}

// --- A : parchemin ancien, encre brune, rouleaux de bois sombre à embouts d'or, sceau de cire rouge --------------------------
R8.a = function(id){
  KB.fresh(id);
  var w = PX1 - PX0, h = PY1 - PY0;
  var tex = KB.addTex('mat_' + id, function(p){
    parchemin(p, w, h, H('#ecdcb0'), H('#d8c38e'), H('#f6ead0'), H('#8a5a2a'), 31);
    var encre = H('#4a2a14');
    texte(p, w, 12, encre, H('#c9b07c'), null, 22);
    // filet d'encre sous la première ligne, fleurons de part et d'autre des lignes courtes
    p.rect(30, 31, w - 60, 1, encre); fleuron(p, w/2 - 2, 29, encre);
    fleuron(p, 14, 41, H('#7a4a8a')); fleuron(p, w - 19, 41, H('#7a4a8a'));
  }, 256, 256);
  tex.particle = true;
  papier(tex);
  var bois = stries('mat_' + id + '_rouleau', H('#5a3418'), H('#3c2010'), H('#7a4a24'), false);
  var or = KB.useTex('mat_or_poli');
  roll('rouleau_haut', YH, bois, or); roll('rouleau_bas', YB, bois, or);
  // sceau de cire et ses deux rubans, devant le papier, sous le texte
  var cire = plein('mat_' + id + '_cire', H('#a8202a'), H('#701418'), H('#d84a4a'));
  var ruban = stries('mat_' + id + '_ruban', H('#6a3a9a'), H('#4a2470'), H('#8a5ac0'), true);
  var sx = PX0 + 14;
  KB.cube('ruban_g', [sx - 5, 8, PZ0 - 1], [sx - 2, 24, PZ0], {tex: ruban, faces: uv(ruban, [0, 0, 3, 16])});
  KB.cube('ruban_d', [sx + 2, 8, PZ0 - 1], [sx + 5, 24, PZ0], {tex: ruban, faces: uv(ruban, [0, 0, 3, 16])});
  KB.cube('sceau', [sx - 5, 18, PZ0 - 2], [sx + 5, 28, PZ0 - 1], {tex: cire, faces: uv(cire)});
  KB.cube('sceau_45', [sx - 5, 18, PZ0 - 2], [sx + 5, 28, PZ0 - 1], {tex: cire, origin: [sx, 23, PZ0 - 1.5], rot: [0, 0, 45], faces: uv(cire)});
  return Project;
};

// --- B : parchemin arcanique, encre violette à reflets d'or, bordure de runes, rouleaux de velours violet, lueur ---------------
R8.b = function(id){
  KB.fresh(id);
  var w = PX1 - PX0, h = PY1 - PY0;
  var tex = KB.addTex('mat_' + id, function(p){
    parchemin(p, w, h, H('#f0e2c0'), H('#dcc89a'), H('#faf0da'), H('#6a4a6a'), 47);
    var vio = H('#5a2a8a'), or = H('#d8a830');
    // cadre d'un filet violet, frise de runes en bas, sous le texte
    p.rect(4, 9, w - 8, 1, vio); p.rect(4, h - 10, w - 8, 1, vio); p.rect(4, 9, 1, h - 18, vio); p.rect(w - 5, 9, 1, h - 18, vio);
    for(var x = 12; x < w - 14; x += 6){
      var k = Math.floor(rn(x, 1, 3) * 4), y = h - 15;
      p.px(x + 1, y, vio); p.px(x + 1, y + 1, vio); p.px(x + 1, y + 2, vio);
      if(k === 0){ p.px(x, y, vio); p.px(x + 2, y + 2, vio); } else if(k === 1){ p.px(x + 2, y, vio); p.px(x, y + 2, vio); }
      else if(k === 2){ p.px(x, y + 1, vio); p.px(x + 2, y + 1, or); } else { p.px(x, y, or); p.px(x + 2, y, or); }
    }
    texte(p, w, 12, vio, H('#e8c060'), H('#a070e0'), 22);
    fleuron(p, 14, 41, or); fleuron(p, w - 19, 41, or);
    fleuron(p, 14, 63, H('#a070e0')); fleuron(p, w - 19, 63, H('#a070e0'));
  }, 256, 256);
  tex.particle = true;
  papier(tex);
  var velours = stries('mat_' + id + '_rouleau', H('#4a1e7a'), H('#30124f'), H('#6a3aa0'), false);
  var or = KB.useTex('mat_or_poli');
  roll('rouleau_haut', YH, velours, or); roll('rouleau_bas', YB, velours, or);
  // pompons d'or sous les embouts du bas
  [PX0 - 4, PX1].forEach(function(x, i){ KB.cube('pompon' + i, [x + 1, 0, RZ - 1], [x + 3, 2, RZ + 1], {tex: or}); });
  return Project;
};

// --- C : le papier lui-même roulé (spirales aux bouts, pas de tige), ruban rouge noué en haut, encre noire et lettrine rouge ----
R8.c = function(id){
  KB.fresh(id);
  var w = PX1 - PX0, h = PY1 - PY0;
  var tex = KB.addTex('mat_' + id, function(p){
    parchemin(p, w, h, H('#e8d4a2'), H('#cfb67c'), H('#f4e6c4'), H('#7a4a1e'), 59);
    texte(p, w, 12, H('#24180e'), H('#c4a870'), null, 22);
    // première lettre repeinte en rouge
    var l = lignes()[0], f = KB.R6.POLICES.etroite, x0 = Math.round(w/2 - KB.R6.mesure(l, 2, f)/2);
    var g = KB.R6.glyphe(f, l[0]);
    g.rows.forEach(function(row, r){ row.split('').forEach(function(b, c){ if(b === '1') p.rect(x0 + c*2, 12 + r*2, 2, 2, H('#b02020')); }); });
    p.rect(24, 31, w - 48, 1, H('#24180e'));
  }, 256, 256);
  tex.particle = true;
  papier(tex);
  // rouleaux de papier : le dos du parchemin, bouts en spirale
  var dos = stries('mat_' + id + '_rouleau', H('#dcc48e'), H('#b89a5e'), H('#efe0bc'), false);
  var spirale = KB.addTex('mat_' + id + '_spirale', function(p){
    for(var y = 0; y < 16; y++) for(var x = 0; x < 16; x++){
      var dx = x - 7.5, dy = y - 7.5, r = Math.sqrt(dx*dx + dy*dy), a = Math.atan2(dy, dx);
      var s = (r - a * 0.8 + 20) % 2.6;
      p.px(x, y, s < 0.9 ? H('#9a7a46') : H('#e4d0a0'));
    }
  });
  roll('rouleau_haut', YH, dos, spirale, RS/2); roll('rouleau_bas', YB, dos, spirale, RS/2);
  // ruban rouge noué sur le rouleau du haut
  var ruban = stries('mat_' + id + '_ruban', H('#b02028'), H('#7a1018'), H('#d84a4a'), true);
  KB.cube('noeud', [W/2 - 3, YH - 7, RZ - 7], [W/2 + 3, YH + 7, RZ - 6], {tex: ruban});
  KB.cube('boucle_g', [W/2 - 11, YH - 3, RZ - 8], [W/2 - 3, YH + 3, RZ - 7], {tex: ruban});
  KB.cube('boucle_d', [W/2 + 3, YH - 3, RZ - 8], [W/2 + 11, YH + 3, RZ - 7], {tex: ruban});
  KB.cube('pan_g', [W/2 - 6, YH - 13, PZ0 - 1], [W/2 - 3, YH - 7, PZ0], {tex: ruban, origin: [W/2 - 3, YH - 7, PZ0], rot: [0, 0, -22.5]});
  KB.cube('pan_d', [W/2 + 3, YH - 13, PZ0 - 1], [W/2 + 6, YH - 7, PZ0], {tex: ruban, origin: [W/2 + 3, YH - 7, PZ0], rot: [0, 0, 22.5]});
  return Project;
};

R8.variante = function(v){ return R8[v](ID + '_' + v); };
R8.exporter = function(v){ R8[v](ID); return KB.saveGeant(ID); };
R8.dims = {L: L, H: HT, W: W, HP: HP};
KB.R8 = R8;
return 'build8 ok';
})()
