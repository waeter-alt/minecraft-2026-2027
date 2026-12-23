// Cité, retouches n° 3 (T5) : enseigne « Bijouterie », exécuté DANS Blockbench (risky_eval) après kb.js, build6.js et KB.setRoot.
// KB.R7.enseigne_bijouterie() construit et exporte la pièce géante 5 × 1 × 1 (geants.json), posée par Bijouterie.java au-dessus
// de la bague. Le texte est peint dans la texture comme celles de build6.js (net sous Solas).
// Cinq blocs = 80 px : la police étroite de build6 à chasse fixe ne tient pas (« Bijouterie » ferait 90 px). On garde son dessin
// à 7 rangées mais chaque lettre prend sa largeur (i 1, j 2, B 4, les autres 3) : 35 unités × 2 = 70 px, capitales de 14 px.
// Le j n'a qu'une rangée de jambage : avec deux, le texte ferait 18 px et déborderait du bandeau sur la bague.
(function(){
if(!KB.R6) throw new Error('charger build6.js avant build7.js');
var R7 = {};
function H(h){ return KB.hex(h); }
function rn(x, y, s){ var n = Math.sin((x+16)*127.1 + (y+16)*311.7 + (s||0)*74.7) * 43758.5453; return n - Math.floor(n); }

var TEXTE = 'Bijouterie';
var ECHELLE = 2;
var LARGEUR_MAX = 80;

// Police proportionnelle : seulement les lettres du nom, une lettre absente fait échouer glyphe() de build6.
var PROPORTIONNELLE = {
  B: ['1110','1001','1001','1110','1001','1001','1110'],
  i: ['1','0','1','1','1','1','1'],
  j: ['01','00','11','01','01','01','01','10'],
  o: ['000','000','010','101','101','101','010'],
  u: ['000','000','101','101','101','101','011'],
  t: ['010','010','111','010','010','010','001'],
  e: ['000','000','010','101','111','100','011'],
  r: ['000','000','101','110','100','100','100']
};

R7.largeur = function(){ return KB.R6.mesure(TEXTE, ECHELLE, PROPORTIONNELLE); };

// Bandeau de bois sombre dans un cadre de laiton, 5 × 1 contre le mur ; il monte de 3 px dans la rangée du dessus (libre de x 5 à 9),
// jamais vers le bas où pend la bague. Lettres d'or, ombre bleu joaillier (0x2C6AD8 assombri), saphirs aux deux bouts.
R7.enseigne_bijouterie = function(){
  var id = 'enseigne_bijouterie', L = 5, W = L * 16, Hp = 19, s = ECHELLE;
  var w = R7.largeur();
  if(w > LARGEUR_MAX) throw new Error('« ' + TEXTE + ' » fait ' + w + ' px > ' + LARGEUR_MAX + ' px');
  var bleu = H('#2c6ad8'), bleuS = H('#14305f'), bleuL = H('#7fa8f0');
  KB.fresh(id);
  var tex = KB.addTex('mat_' + id, function(p){
    var b = H('#4a2e1c'), bS = H('#36200f'), bL = H('#5c3a24');
    for(var y = 0; y < Hp; y++) for(var x = 0; x < W; x++){
      var n = rn(Math.floor(x/5), y, 41), col = n > 0.88 ? bL : n < 0.1 ? bS : b;
      if(y === 9 && rn(x, 7, 3) > 0.6) col = bS;
      p.px(x, y, col);
    }
    KB.R6.ecrire(p, TEXTE, W/2, 1, s, PROPORTIONNELLE, H('#f2c94c'), bleuS, H('#fff2a8'));
    // saphir 4 × 4 hors du bandeau peint, pour les cabochons
    p.rect(224, 224, 4, 4, bleu); p.rect(224, 224, 2, 1, bleuL); p.px(224, 225, bleuL); p.rect(225, 227, 3, 1, bleuS); p.rect(227, 225, 1, 3, bleuS);
  }, 256, 256);
  tex.particle = true;
  var z2 = 16, z1 = z2 - 6, zf = z1 - 2, bord = {tex: tex, uv: [0, 0, 0.25, 0.25]};
  KB.cube('#panneau', [0, 0, z1], [W, Hp, z2], {tex: tex, faces: {north: {uv: [0, 0, W/16, Hp/16]}, east: bord, west: bord, up: bord, down: bord, south: {off: true}}});
  var laiton = KB.useTex('mat_laiton');
  KB.cube('cadre_haut', [0, Hp - 1, zf], [W, Hp, z1], {tex: laiton});
  KB.cube('cadre_bas', [0, 0, zf], [W, 1, z1], {tex: laiton});
  KB.cube('cadre_gauche', [W - 2, 1, zf], [W, Hp - 1, z1], {tex: laiton});
  KB.cube('cadre_droit', [0, 1, zf], [2, Hp - 1, z1], {tex: laiton});
  var sap = {tex: tex, uv: [224/16, 224/16, 228/16, 228/16]};
  // dans la marge de 2 à 3 px que le texte laisse de chaque côté, sur le cadre
  [[W - 3, 'gauche'], [0, 'droit']].forEach(function(a){
    KB.cube('#saphir_' + a[1], [a[0], 8, zf - 1], [a[0] + 3, 11, zf], {tex: tex, faces: {north: sap, south: sap, east: sap, west: sap, up: sap, down: sap}});
  });
  var out = KB.saveGeant(id);
  return {largeur: w, max: LARGEUR_MAX, capitales: 7 * s, export: out};
};

R7.IDS = ['enseigne_bijouterie'];
R7.all = function(){ var out = {}; R7.IDS.forEach(function(id){ out[id] = R7[id](); }); return out; };
KB.R7 = R7;
return 'build7 ok, « ' + TEXTE + ' » = ' + R7.largeur() + ' px (max ' + LARGEUR_MAX + ')';
})()
