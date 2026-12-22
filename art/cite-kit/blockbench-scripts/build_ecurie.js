// Hutte Écurie (T1) : le fer à cheval en volume, dessiné une fois (RE.fer) et repris par deux blocs du kit.
// Exécuté DANS Blockbench (risky_eval) après kb.js seul : KB.Ecurie.all() construit et exporte les deux modèles (KB.saveOne),
// leurs sources .bbmodel et leurs hitbox (bb_hitboxes.json). Puis python art/cite-kit/gen_kit.py.
//  - enseigne_ecurie (facing) : le fer à plat, ouverture en haut, sur une plaque de bois sombre, collé à la face sud de sa case
//    (facing=north : le devant regarde le nord, le dos touche le mur au sud, comme les volets) ;
//  - girouette_fer_a_cheval (deco) : l'épi de la girouette (tige, rotule, croix des points cardinaux) surmonté du même fer, redressé, en or.
// Le 1.21.1 n'accepte que -45/-22.5/0/22.5/45 par élément : l'arc est fait de segments tournés de ces angles,
// un segment plus proche de la verticale est un barreau vertical tourné de l'écart restant.
(function(){
var fs = require('fs');
var RE = {};

function setHit(id, boxes){
  var file = KB.BBDIR + '/bb_hitboxes.json', h = {};
  try { h = JSON.parse(fs.readFileSync(file, 'utf8')); } catch(e){}
  h[id] = boxes;
  var o = {}; Object.keys(h).sort().forEach(function(k){ o[k] = h[k]; });
  fs.writeFileSync(file, JSON.stringify(o, null, 1));
}
function r3(v){ return Math.round(v * 1000) / 1000; }
// Cube qui peut dépasser du bloc (le fer de la girouette monte au-dessus de y 16) : ses uv sont prises à sa taille, depuis le coin
// de la texture, pour ne jamais lire hors de la texture (KitResourcesTest).
function cube(n, f, t, o){
  var out = f.concat(t).some(function(v){ return v < 0 || v > 16; });
  if(out){
    var dx = t[0] - f[0], dy = t[1] - f[1], dz = t[2] - f[2], sz = {north: [dx, dy], south: [dx, dy], east: [dz, dy], west: [dz, dy], up: [dx, dz], down: [dx, dz]};
    o.faces = {};
    Object.keys(sz).forEach(function(k){ o.faces[k] = {uv: [0, 0, r3(Math.min(16, sz[k][0])), r3(Math.min(16, sz[k][1]))]}; });
  }
  return KB.cube(n, f, t, o);
}

// Le fer, dans le plan XY, ouverture vers le haut. (cx, cy) = centre de l'arc du bas, s = échelle (1 = 10 px de large),
// z1..z2 = épaisseur, tf = texture du fer, tc = texture des clous (en relief côté nord, z < z1).
RE.fer = function(nom, cx, cy, s, z1, z2, tf, tc){
  var R = 4 * s, B = 2 * s, L = 2.3 * s, n = 0;
  // arc du bas : centres à θ = -157,5° ... -22,5°, tous les 22,5°
  for(var k = 1; k <= 7; k++){
    var th = -180 + 22.5 * k, a = th * Math.PI / 180, x = cx + R * Math.cos(a), y = cy + R * Math.sin(a);
    var phi = th + 90, rot, f, t;
    if(Math.abs(phi) <= 45){ rot = phi; f = [x - L/2, y - B/2]; t = [x + L/2, y + B/2]; }
    else { rot = phi > 0 ? phi - 90 : phi + 90; f = [x - B/2, y - L/2]; t = [x + B/2, y + L/2]; }
    cube(nom + '_arc_' + k, [r3(f[0]), r3(f[1]), z1], [r3(t[0]), r3(t[1]), z2], {tex: tf, rot: [0, 0, rot], origin: [r3(x), r3(y), (z1 + z2) / 2]});
  }
  // branches droites, de l'arc jusqu'aux crampons
  var haut = cy + 5 * s;
  [-1, 1].forEach(function(sg){
    var x0 = cx + sg * R - B/2;
    cube(nom + '_branche_' + (sg < 0 ? 'o' : 'e'), [r3(x0), r3(cy - 0.4 * s), z1], [r3(x0 + B), r3(haut), z2], {tex: tf});
    // crampon : le bout de la branche, un peu plus large et épais
    cube(nom + '_crampon_' + (sg < 0 ? 'o' : 'e'), [r3(x0 - 0.3 * s), r3(haut), r3(z1 - 0.3 * s)], [r3(x0 + B + 0.3 * s), r3(haut + 1.1 * s), z2], {tex: tf});
  });
  // clous en relief : deux par branche, deux sur l'arc
  var c = 0.9 * s, d = 0.45 * s, pts = [[cx - R, cy + 1.2 * s], [cx - R, cy + 3.4 * s], [cx + R, cy + 1.2 * s], [cx + R, cy + 3.4 * s],
    [cx + R * Math.cos(-2.36), cy + R * Math.sin(-2.36)], [cx + R * Math.cos(-0.785), cy + R * Math.sin(-0.785)]];
  pts.forEach(function(p){
    cube(nom + '_clou_' + (n++), [r3(p[0] - c/2), r3(p[1] - c/2), r3(z1 - d)], [r3(p[0] + c/2), r3(p[1] + c/2), z1], {tex: tc});
  });
  return {bas: r3(cy - R - B/2), haut: r3(haut + 1.1 * s), large: r3(2 * (R + B/2 + 0.3 * s))};
};

RE.enseigne_ecurie = function(){
  var id = 'enseigne_ecurie';
  KB.fresh(id);
  var bois = KB.useTex('mat_bois_sombre'), fer = KB.useTex('mat_fer'), laiton = KB.useTex('mat_laiton');
  bois.particle = true;
  // plaque de bois sombre, coins abattus (deux cubes en croix), 1 px contre le mur
  KB.cube('plaque', [2.5, 1.5, 15], [13.5, 14.5, 16], {tex: bois});
  KB.cube('plaque_large', [2, 2, 15.01], [14, 14, 15.99], {tex: bois});
  // filet de laiton en haut et en bas de la plaque
  KB.cube('filet_haut', [3, 13.7, 14.7], [13, 14.2, 15], {tex: laiton});
  KB.cube('filet_bas', [3, 1.8, 14.7], [13, 2.3, 15], {tex: laiton});
  var b = RE.fer('fer', 8, 7.2, 1, 13.8, 15, fer, laiton);
  var out = KB.saveOne(id);
  setHit(id, [[2, 1, 13, 14, 15, 16]]);
  return {fer: b, export: out};
};

RE.girouette_fer_a_cheval = function(){
  var id = 'girouette_fer_a_cheval';
  KB.fresh(id);
  var fe = KB.useTex('mat_fer'), or = KB.useTex('kit_or'), br = KB.useTex('mat_bronze');
  or.particle = true;
  // épi repris de la girouette (build2.js, M.girouette) : tige, rotule, croix et lettres des points cardinaux
  KB.cube('mat', [7.5, 0, 7.5], [8.5, 10.6, 8.5], {tex: fe});
  KB.cube('rotule', [7, 8.4, 7], [9, 9.6, 9], {tex: or});
  KB.cube('croix_ns', [7.75, 9.2, 2], [8.25, 9.8, 14], {tex: fe});
  KB.cube('croix_eo', [2, 9.2, 7.75], [14, 9.8, 8.25], {tex: fe});
  KB.cube('lettre_n', [7.4, 9, 0.9], [8.6, 10.4, 2.2], {tex: or});
  KB.cube('lettre_s', [7.4, 9, 13.8], [8.6, 10.4, 15.1], {tex: or});
  KB.cube('lettre_e', [13.8, 9, 7.4], [15.1, 10.4, 8.6], {tex: or});
  KB.cube('lettre_o', [0.9, 9, 7.4], [2.2, 10.4, 8.6], {tex: or});
  KB.cube('bague', [7.2, 10.2, 7.2], [8.8, 10.8, 8.8], {tex: br});
  // le même fer, redressé au bout de la tige, en or, clous de bronze (dans le plan nord-sud du bloc, épaisseur 1,2 px)
  var s = 0.72, bas = 10.6, cy = bas + 4 * s + s;
  var b = RE.fer('fer', 8, r3(cy), s, 7.4, 8.6, or, br);
  var out = KB.saveOne(id);
  setHit(id, [[7, 0, 7, 9, 16, 9]]);
  return {fer: b, export: out};
};

RE.IDS = ['enseigne_ecurie', 'girouette_fer_a_cheval'];
RE.all = function(){ var out = {}; RE.IDS.forEach(function(id){ out[id] = RE[id](); }); return out; };
KB.Ecurie = RE;
return 'build_ecurie ok';
})()
