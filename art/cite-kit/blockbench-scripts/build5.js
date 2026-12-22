// Cité, retouches n° 1 (stand de tir fermé, Entrepôts de la Couronne) : exécuté DANS Blockbench (risky_eval) après kb.js et KB.setRoot.
// Trois cibles colorées du mini-jeu (blocs du kit), trois pièces géantes (geants.json) : la grande enseigne en cible du stand,
// la toile de fond peinte (désert) et l'enseigne des Entrepôts. KB.R5.all() construit et exporte les six.
(function(){
var fs = require('fs');
var R5 = {};
var HITFILE = KB.BBDIR + '/bb_hitboxes.json';
function setHit(id, boxes){
  var h = {}; try { h = JSON.parse(fs.readFileSync(HITFILE, 'utf8')); } catch(e){}
  h[id] = boxes;
  var o = {}; Object.keys(h).sort().forEach(function(k){ o[k] = h[k]; });
  fs.writeFileSync(HITFILE, JSON.stringify(o, null, 1));
}
function H(h){ return KB.hex(h); }
function sh(c, k){ return [0,1,2].map(function(i){ return Math.max(0, Math.min(255, Math.round(c[i]*k))); }).concat([255]); }
function rn(x, y, s){ var n = Math.sin((x+16)*127.1 + (y+16)*311.7 + (s||0)*74.7) * 43758.5453; return n - Math.floor(n); }

// Disque face au nord (devant en z1), fait de n tranches horizontales ; la face avant reçoit la texture ronde entière
// (carré [cx-R, cx+R] → uv 0..16), les flancs la couleur du bord (coin de la texture), le dos est coupé ou en bois.
function disque(name, cx, cy, R, z1, z2, tex, n, dos){
  for(var i = 0; i < n; i++){
    var y0 = cy - R + i*2*R/n, y1 = y0 + 2*R/n, ym = (y0 + y1)/2, hw = Math.sqrt(Math.max(0, R*R - (ym-cy)*(ym-cy)));
    hw = Math.max(hw, R*0.3);
    var x1 = cx - hw, x2 = cx + hw, k = 16/(2*R), r = function(v){ return Math.round(v*1000)/1000; };
    var front = [r((cx+R-x2)*k), r((cy+R-y1)*k), r((cx+R-x1)*k), r((cy+R-y0)*k)];
    var edge = {tex: tex, uv: [0,0,0.5,0.5]};
    KB.cube(name + '_' + i, [r(x1), r(y0), z1], [r(x2), r(y1), z2], {tex: tex, faces: {north: {uv: front}, east: edge, west: edge, up: edge, down: edge,
      south: dos ? {tex: dos, uv: [0,0,16,16]} : {off: true}}});
  }
}

// Peinture d'une cible ronde : anneaux [rayon relatif, couleur] du centre vers le bord ; hors du disque, la couleur du bord.
function peintureCible(anneaux, bord, seed){
  return function(p, c){
    var S = c.width, m = (S-1)/2;
    for(var y = 0; y < S; y++) for(var x = 0; x < S; x++){
      var d = Math.sqrt((x-m)*(x-m) + (y-m)*(y-m)) / (S/2), col = bord;
      for(var i = 0; i < anneaux.length; i++){ if(d < anneaux[i][0]){ col = anneaux[i][1]; break; } }
      var n = rn(x, y, seed);
      if(n > 0.93) col = sh(col, 1.08); else if(n < 0.06) col = sh(col, 0.9);
      p.px(x, y, col);
    }
  };
}

// --- cibles du mini-jeu (texture de 16 px, comme tout bloc du kit : KitResourcesTest) : centre du disque à 1,25 bloc du sol (ArcheryRange.CENTRE_HEIGHT), rayon de la table de la conception ----
var CIBLES = {
  rouge: {R: 9.6, n: 8, c: '#c8302c', b: '#f2ead6', nom: 'mat_cible_rouge'},
  bleue: {R: 8, n: 7, c: '#2c58b8', b: '#f2ead6', nom: 'mat_cible_bleue'},
  or:    {R: 5.6, n: 5, c: '#e8b830', b: '#7a2418', nom: 'mat_cible_or'}
};
R5.cible = function(key){
  var q = CIBLES[key], id = 'cible_tir_' + key;
  KB.fresh(id);
  var C = H(q.c), B = H(q.b);
  var tex = KB.addTex(q.nom, peintureCible([[0.2, key === 'or' ? H('#fff0a0') : C], [0.4, B], [0.6, C], [0.78, B], [0.92, C], [1.0, H('#3a2414')]], H('#4a2e1c'), key.length), 16, 16);
  tex.particle = true;
  var bois = KB.useTex('mat_bois_sombre'), fer = KB.useTex('mat_fer'), cy = 20;
  disque('disque', 8, cy, q.R, 6, 7.6, tex, q.n, bois);
  var cote = {uv: [7, 0, 9, 16]}, bout = {uv: [7, 7, 9, 9]};
  KB.cube('poteau', [7, 0, 7.6], [9, cy + 1, 9.4], {tex: bois, faces: {north: cote, south: cote, east: cote, west: cote, up: bout, down: bout}});
  KB.cube('jambe_g', [3, 0, 8.2], [5, 1.4, 12.6], {tex: bois});
  KB.cube('jambe_d', [11, 0, 8.2], [13, 1.4, 12.6], {tex: bois});
  KB.cube('semelle', [3, 0, 4.6], [13, 1.2, 8.2], {tex: bois});
  KB.cube('charniere', [4, 1.2, 5.6], [12, 2.4, 6.8], {tex: fer});
  KB.cube('gond_g', [5.2, 0.6, 6.8], [6.4, 3.4, 7.8], {tex: fer});
  KB.cube('gond_d', [9.6, 0.6, 6.8], [10.8, 3.4, 7.8], {tex: fer});
  var res = KB.saveOne(id);
  var lo = Math.max(0, 8 - q.R), hi = Math.min(16, 8 + q.R);
  setHit(id, [[3, 0, 4.6, 13, 2.4, 12.6], [Math.floor(lo*10)/10, 2.4, 5.6, Math.ceil(hi*10)/10, Math.min(24, Math.ceil(cy + q.R)), 9.4]]);
  return res;
};

// --- grande enseigne en cible du stand de tir (pièce géante 7 × 7 × 2) ---------------------------------------------
R5.enseigne_cible_geante = function(){
  var id = 'enseigne_cible_geante';
  KB.fresh(id);
  var or = H('#e8c040'), rouge = H('#c8302c'), blanc = H('#f2ead6'), bleu = H('#2c4c9c'), bois = H('#5a3a28');
  var tex = KB.addTex('mat_enseigne_cible', function(p, c){
    var S = c.width, m = (S-1)/2;
    for(var y = 0; y < S; y++) for(var x = 0; x < S; x++){
      var d = Math.sqrt((x-m)*(x-m) + (y-m)*(y-m)) / (S/2), col;
      if(d < 0.12) col = or; else if(d < 0.26) col = rouge; else if(d < 0.4) col = blanc; else if(d < 0.54) col = bleu;
      else if(d < 0.68) col = blanc; else if(d < 0.84) col = rouge; else if(d < 0.9) col = or; else col = bois;
      if(d >= 0.9){ var g = rn(Math.floor(x/3), y, 4); col = sh(bois, 0.85 + g*0.3); if(((x + Math.floor(y/2)) % 9) === 0) col = sh(bois, 0.7); }
      var b = [0.12,0.26,0.4,0.54,0.68,0.84].some(function(t){ return Math.abs(d - t) < 0.012; });
      if(b) col = sh(col, 0.78);
      var n = rn(x, y, 7); if(n > 0.94) col = sh(col, 1.07); else if(n < 0.05) col = sh(col, 0.92);
      p.px(x, y, col);
    }
    // clous dorés sur la couronne de bois
    for(var a = 0; a < 16; a++){ var t = a*Math.PI/8, cx = Math.round(m + Math.cos(t)*S*0.47), cy2 = Math.round(m + Math.sin(t)*S*0.47);
      p.rect(cx-1, cy2-1, 2, 2, or); p.px(cx-1, cy2-1, H('#fff0a0')); }
  }, 128, 128);
  tex.particle = true;
  disque('#disque', 56, 56, 55, 18, 30, tex, 14, null);
  var fer = KB.useTex('mat_fer'), orT = KB.useTex('kit_or'), fut = KB.useTex('mat_cible_fleche'), plume = KB.useTex('kit_cuir_rouge'), blancT = KB.useTex('mat_toile');
  KB.cube('bouton', [51, 51, 15], [61, 61, 18], {tex: orT});
  [[61, 63, 1], [33, 76, 2], [80, 38, 3]].forEach(function(f){
    var x = f[0], y = f[1], k = f[2];
    KB.cube('fleche_' + k, [x-1.5, y-1.5, 4], [x+1.5, y+1.5, 18], {tex: fut});
    KB.cube('plume_h_' + k, [x-0.6, y+1.5, 2], [x+0.6, y+6, 9], {tex: k === 2 ? blancT : plume});
    KB.cube('plume_b_' + k, [x-0.6, y-6, 2], [x+0.6, y-1.5, 9], {tex: k === 2 ? blancT : plume});
    KB.cube('plume_g_' + k, [x-6, y-0.6, 2], [x-1.5, y+0.6, 9], {tex: k === 2 ? plume : blancT});
    KB.cube('plume_d_' + k, [x+1.5, y-0.6, 2], [x+6, y+0.6, 9], {tex: k === 2 ? plume : blancT});
  });
  KB.cube('patte_h', [50, 104, 26], [62, 112, 32], {tex: fer});
  KB.cube('patte_b', [50, 0, 26], [62, 8, 32], {tex: fer});
  return KB.saveGeant(id);
};

// --- toile de fond peinte du stand (pièce géante 11 × 8 × 1) : désert, mesas, dunes, cactus --------------------------
R5.toile_desert = function(){
  var id = 'toile_desert', W = 176, Hh = 128;
  KB.fresh(id);
  var tex = KB.addTex('mat_toile_desert', function(p){
    var ciel = ['#4f8fd8', '#62a2e0', '#7ab4e6', '#97c6e8', '#b8d6e2', '#e2dcb4', '#f4d48a', '#f8c070'].map(H);
    for(var y = 0; y < Hh; y++) for(var x = 0; x < W; x++){
      var t = Math.min(0.999, y / 78), i = Math.floor(t*ciel.length), f = t*ciel.length - i;
      // bandes tramées entre deux teintes, à la manière d'un décor peint en pixel art
      var col = (f > 0.5 && ((x + y) % 2 === 0)) || f > 0.8 ? ciel[Math.min(ciel.length-1, i+1)] : ciel[i];
      p.px(x, y, col);
    }
    var sx = 132, sy = 34;
    for(var y2 = 0; y2 < 60; y2++) for(var x2 = 100; x2 < W; x2++){
      var d = Math.sqrt((x2-sx)*(x2-sx) + (y2-sy)*(y2-sy));
      if(d < 11) p.px(x2, y2, d < 8 ? H('#fff6c0') : H('#ffe68a'));
      else if(d < 15 && ((x2 + y2) % 2 === 0)) p.px(x2, y2, H('#fbe0a0'));
    }
    [[24, 18, 22], [70, 10, 16], [104, 26, 12], [160, 14, 14]].forEach(function(n){
      for(var k = 0; k < n[2]; k++){ var w = Math.round(Math.sqrt(Math.max(0, 1 - Math.pow((k - n[2]/2)/(n[2]/2), 2))) * 4) + 1;
        p.rect(n[0] + k, n[1] - w, 1, w, H('#ffffff')); p.px(n[0] + k, n[1], H('#d8e6f0')); }
    });
    var mesa = H('#b8746a'), mesaO = H('#9a5a58'), mesaL = H('#d0907a');
    [[6, 40, 58], [52, 30, 64], [112, 48, 60], [150, 26, 66]].forEach(function(m){
      var x0 = m[0], w = m[1], top = m[2];
      for(var x3 = x0; x3 < x0 + w && x3 < W; x3++){
        var slope = Math.min(x3 - x0, x0 + w - 1 - x3), yTop = top + Math.max(0, 6 - slope*2);
        for(var y3 = yTop; y3 < 84; y3++){ var c3 = (x3 - x0) < w*0.35 ? mesaL : mesa; if(y3 === yTop) c3 = mesaL; if((y3 - top) % 7 === 3) c3 = mesaO; p.px(x3, y3, c3); }
      }
    });
    // dunes en trois plans, ombrées sur le versant opposé au soleil
    var plans = [{base: 82, a: 5, f: 21, ph: 0.4, c: '#e8bc68'}, {base: 94, a: 7, f: 15, ph: 1.3, c: '#dca452'}, {base: 110, a: 6, f: 27, ph: 2.1, c: '#c88a3c'}];
    plans.forEach(function(pl, k){
      var c = H(pl.c);
      for(var x4 = 0; x4 < W; x4++){
        var yT = Math.round(pl.base + pl.a*Math.sin(x4/pl.f + pl.ph)), der = Math.cos(x4/pl.f + pl.ph);
        for(var y4 = yT; y4 < Hh; y4++){
          var col4 = der > 0.25 ? sh(c, 0.86) : c;
          if(y4 === yT) col4 = sh(c, 1.12);
          var n4 = rn(x4, y4, 11 + k); if(n4 > 0.95) col4 = sh(col4, 1.08); else if(n4 < 0.04) col4 = sh(col4, 0.9);
          if(((x4*3 + y4*7 + k) % 23) === 0 && y4 > yT + 2) col4 = sh(col4, 0.92);
          p.px(x4, y4, col4);
        }
      }
    });
    // cactus (saguaro) : tronc, bras, ombre au sol
    function cactus(x, yBas, h, bras){
      var v = H('#4f8a3a'), vS = H('#3a6a2a'), vL = H('#6fa84e');
      p.rect(x, yBas - h, 4, h, v); p.rect(x, yBas - h, 1, h, vL); p.rect(x + 3, yBas - h, 1, h, vS); p.rect(x + 1, yBas - h - 1, 2, 1, v);
      bras.forEach(function(b){
        var by = yBas - b[1], bx = b[0] < 0 ? x - 4 : x + 5;
        p.rect(b[0] < 0 ? x - 4 : x + 4, by, 4, 3, v);
        p.rect(bx, by - b[2], 3, b[2], v);
        p.rect(bx, by - b[2], 1, b[2], vL);
        p.rect(bx + 1, by - b[2] - 1, 1, 1, v);
      });
      p.rect(x - 2, yBas, 9, 1, sh(H('#c88a3c'), 0.75));
    }
    cactus(24, 116, 30, [[-1, 16, 9], [1, 22, 8]]);
    cactus(146, 114, 24, [[1, 12, 8]]);
    cactus(92, 98, 12, [[-1, 6, 4]]);
    [[8, 122], [58, 120], [118, 124], [168, 121]].forEach(function(t){ p.rect(t[0], t[1], 3, 1, H('#8a6a2a')); p.px(t[0] + 1, t[1] - 1, H('#a8843a')); p.px(t[0] + 3, t[1] - 2, H('#a8843a')); });
    [[40, 124], [100, 118], [132, 126]].forEach(function(t){ p.rect(t[0], t[1], 3, 2, H('#9a8a78')); p.px(t[0], t[1], H('#c0b2a0')); });
  }, 256, 256);
  tex.particle = true;
  var edge = {tex: tex, uv: [0, 0, 0.5, 0.5]};
  KB.cube('#toile', [0, 0, 10], [W, Hh, 16], {tex: tex, faces: {north: {uv: [0, 0, 11, 8]}, east: edge, west: edge, up: edge, down: edge, south: {off: true}}});
  var bois = KB.useTex('mat_bois_sombre');
  KB.cube('latte_haut', [0, 124, 8], [W, 128, 10], {tex: bois});
  KB.cube('latte_bas', [0, 0, 8], [W, 4, 10], {tex: bois});
  return KB.saveGeant(id);
};

// --- enseigne des Entrepôts de la Couronne (pièce géante 16 × 6 × 1) : panneau lettré, cadre doré, couronne -----------
// Police 5 × 7 des seules lettres du nom.
var GLYPHES = {
  A: ['01110','10001','10001','11111','10001','10001','10001'], C: ['01111','10000','10000','10000','10000','10000','01111'],
  D: ['11110','10001','10001','10001','10001','10001','11110'], E: ['11111','10000','10000','11110','10000','10000','11111'],
  L: ['10000','10000','10000','10000','10000','10000','11111'], N: ['10001','11001','10101','10101','10011','10001','10001'],
  O: ['01110','10001','10001','10001','10001','10001','01110'], P: ['11110','10001','10001','11110','10000','10000','10000'],
  R: ['11110','10001','10001','11110','10100','10010','10001'], S: ['01111','10000','10000','01110','00001','00001','11110'],
  T: ['11111','00100','00100','00100','00100','00100','00100'], U: ['10001','10001','10001','10001','10001','10001','01110']
};
function ecrire(p, texte, cx, y, s, coul, ombreC, reflet){
  var w = texte.length*6*s - s, x0 = Math.round(cx - w/2), o = Math.max(1, Math.floor(s/2));
  texte.split('').forEach(function(ch, i){
    var accent = ch === 'Ô', g = GLYPHES[accent ? 'O' : ch];
    if(!g) return;
    var gx = x0 + i*6*s;
    [o, 0].forEach(function(d){
      var col = d ? ombreC : coul;
      g.forEach(function(row, r){ row.split('').forEach(function(b, c){
        if(b !== '1') return;
        p.rect(gx + c*s + d, y + r*s + d, s, s, col);
        if(!d && (r === 0 || g[r-1][c] !== '1')) p.rect(gx + c*s, y + r*s, s, 1, reflet);
      }); });
      if(accent){
        var ay = y - 2*s - 1 + d;
        p.rect(gx + 2*s + d, ay, s, s, col); p.rect(gx + s + d, ay + s, s, s, col); p.rect(gx + 3*s + d, ay + s, s, s, col);
      }
    });
  });
}
R5.enseigne_entrepots = function(){
  var id = 'enseigne_entrepots', W = 256, HP = 56;
  KB.fresh(id);
  var tex = KB.addTex('mat_enseigne_entrepots', function(p){
    var fond = H('#1f3a7a'), fondS = H('#18305f'), fondL = H('#2a4a8e');
    for(var y = 0; y < HP; y++) for(var x = 0; x < W; x++){
      var col = (y % 8 === 0) ? fondS : fond;
      var n = rn(Math.floor(x/4), y, 3); if(n > 0.9) col = fondL; else if(n < 0.06) col = fondS;
      p.px(x, y, col);
    }
    p.rect(0, 0, W, 4, H('#7a5a1a')); p.rect(0, HP - 4, W, 4, H('#7a5a1a')); p.rect(0, 0, 4, HP, H('#7a5a1a')); p.rect(W - 4, 0, 4, HP, H('#7a5a1a'));
    var or = H('#f2c94c'), orO = H('#4a2e08'), orR = H('#fff2a8');
    ecrire(p, 'ENTREPÔTS', 128, 12, 3, or, orO, orR);
    ecrire(p, 'DE LA COURONNE', 128, 37, 2, or, orO, orR);
    // une caisse cerclée de chaque côté du nom
    [10, 214].forEach(function(cx){
      var b = H('#a8743c'), bS = H('#7a5028'), bL = H('#c8924e'), fe = H('#4a4a52');
      p.rect(cx, 14, 32, 28, b);
      for(var k = 1; k < 4; k++) p.rect(cx, 14 + k*7, 32, 1, bS);
      p.rect(cx, 14, 32, 2, bL); p.rect(cx, 40, 32, 2, bS);
      for(var d = 0; d < 26; d++){ p.rect(cx + 3 + d, 15 + d, 2, 1, bS); }
      p.rect(cx, 14, 3, 28, fe); p.rect(cx + 29, 14, 3, 28, fe);
      p.rect(cx + 13, 24, 6, 6, H('#e3c05a')); p.rect(cx + 14, 25, 4, 4, H('#c8302c'));
    });
  }, 256, 256);
  tex.particle = true;
  var bord = {tex: tex, uv: [0, 0, 0.25, 0.25]};
  KB.cube('#panneau', [0, 0, 8], [W, HP, 16], {tex: tex, faces: {north: {uv: [0, 0, 16, 3.5]}, east: bord, west: bord, up: bord, down: bord, south: {off: true}}});
  var orT = KB.useTex('mat_or_poli'), velours = KB.useTex('mat_velours'), rubis = KB.useTex('mat_rubis'), saphir = KB.useTex('mat_saphir'), fer = KB.useTex('mat_fer'), perle = KB.useTex('mat_toile');
  KB.cube('cadre_haut', [0, HP - 4, 6], [W, HP, 8], {tex: orT});
  KB.cube('cadre_bas', [0, 0, 6], [W, 4, 8], {tex: orT});
  KB.cube('cadre_gauche', [0, 4, 6], [4, HP - 4, 8], {tex: orT});
  KB.cube('cadre_droit', [W - 4, 4, 6], [W, HP - 4, 8], {tex: orT});
  // couronne : bandeau serti, cinq fleurons perlés, bonnet de velours, globe et croix
  KB.cube('bonnet', [104, 60, 8.5], [152, 80, 13.5], {tex: velours});
  KB.cube('bandeau', [96, 56, 6], [160, 66, 14], {tex: orT});
  [[103, rubis], [115.5, saphir], [128, rubis], [140.5, saphir], [153, rubis]].forEach(function(g, i){
    KB.cube('gemme_' + i, [g[0] - 3, 58, 5], [g[0] + 3, 64, 6], {tex: g[1]});
  });
  [[100, 12], [114, 18], [128, 14], [142, 18], [156, 12]].forEach(function(f, i){
    KB.cube('fleuron_' + i, [f[0] - 4, 66, 7], [f[0] + 4, 66 + f[1], 13], {tex: orT});
    if(i !== 2) KB.cube('perle_' + i, [f[0] - 3, 66 + f[1], 7.5], [f[0] + 3, 72 + f[1], 12.5], {tex: perle});
  });
  KB.cube('globe', [124, 80, 7], [132, 88, 13], {tex: orT});
  KB.cube('croix_v', [126.5, 88, 8.5], [129.5, 96, 11.5], {tex: orT});
  KB.cube('croix_h', [124, 90.5, 8.5], [132, 93.5, 11.5], {tex: orT});
  return KB.saveGeant(id);
};

R5.all = function(){
  var out = {};
  ['rouge', 'bleue', 'or'].forEach(function(k){ out['cible_tir_' + k] = R5.cible(k); });
  out.enseigne_cible_geante = R5.enseigne_cible_geante();
  out.toile_desert = R5.toile_desert();
  out.enseigne_entrepots = R5.enseigne_entrepots();
  return out;
};
KB.R5 = R5;
return 'build5 ok';
})()
