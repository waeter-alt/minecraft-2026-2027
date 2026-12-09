(function(){
var fs = require('fs');
var HITFILE = KB.BBDIR + '/bb_hitboxes.json';

KB.reset = function(name){
  Cube.all.slice().forEach(function(c){ c.remove(false); });
  Group.all.slice().forEach(function(g){ g.remove(false); });
  Texture.all.slice().forEach(function(t){ t.remove(true); });
  Project.name = name;
  Project.geometry_name = name;
  Project.parent = 'minecraft:block/block';
};
KB.tex = function(name, particle){
  var t = Texture.all.filter(function(x){ return x.name === name + '.png'; })[0];
  if(!t){
    var fn = KBT[name];
    if(!fn) throw new Error('texture inconnue ' + name);
    t = KB.addTex(name, fn);
  }
  if(particle){ Texture.all.forEach(function(x){ x.particle = false; }); t.particle = true; }
  return t;
};
KB.hits = function(){
  try { return JSON.parse(fs.readFileSync(HITFILE, 'utf8')); } catch(e){ return {}; }
};
KB.setHit = function(id, boxes){
  var h = KB.hits(); h[id] = boxes;
  var keys = Object.keys(h).sort(); var o = {}; keys.forEach(function(k){ o[k] = h[k]; });
  fs.writeFileSync(HITFILE, JSON.stringify(o, null, 1));
};
KB.fullTex = function(t){ return KB.cube('bloc', [0,0,0], [16,16,16], {tex:t}); };

KB.def = {};
var ROOFS = ['tuile_rouge','tuile_rouge_sombre','tuile_brune','tuile_ardoise','tuile_violette'];

KB.models = {};
ROOFS.forEach(function(r){
  KB.models[r] = function(){ var t = KB.tex(r, true); KB.cube('tuiles', [0,0,0], [16,16,16], {tex:t}); };
  KB.models[r + '_escalier'] = function(){ var t = KB.tex(r, true);
    KB.cube('marche', [0,0,0], [16,8,16], {tex:t}); KB.cube('dossier', [8,8,0], [16,16,16], {tex:t}); };
  KB.models[r + '_escalier_interieur'] = function(){ var t = KB.tex(r, true);
    KB.cube('marche', [0,0,0], [16,8,16], {tex:t}); KB.cube('dossier', [8,8,0], [16,16,16], {tex:t}); KB.cube('coin', [0,8,8], [8,16,16], {tex:t}); };
  KB.models[r + '_escalier_exterieur'] = function(){ var t = KB.tex(r, true);
    KB.cube('marche', [0,0,0], [16,8,16], {tex:t}); KB.cube('coin', [8,8,8], [16,16,16], {tex:t}); };
  KB.models[r + '_dalle'] = function(){ var t = KB.tex(r, true); KB.cube('dalle', [0,0,0], [16,8,16], {tex:t}); };
  KB.models[r + '_dalle_haut'] = function(){ var t = KB.tex(r, true); KB.cube('dalle', [0,8,0], [16,16,16], {tex:t}); };
});
['crepi_creme','crepi_blanc','crepi_ocre','colombage_droit','colombage_croix','colombage_diagonale','colombage_diagonale_miroir','colombage_losange','colombage_fenetre',
 'soubassement_pierre_moussue','pave_cite_a','pave_cite_b','pave_place','dalle_quai'].forEach(function(n){
  KB.models[n] = function(){ var t = KB.tex(n, true); KB.fullTex(t); };
});
KB.models.colombage_brun = function(){
  var s = KB.tex('colombage_brun', true), e = KB.tex('colombage_brun_haut');
  KB.cube('poutre', [0,0,0], [16,16,16], {tex:s, faces:{up:{tex:e}, down:{tex:e}}});
};

KB.models.lanterne_rue = function(){
  var st = KB.tex('mat_pierre', true), fe = KB.tex('mat_fer'), vr = KB.tex('mat_verre_lanterne'), br = KB.tex('mat_bronze');
  KB.cube('socle', [4.5,0,4.5], [11.5,2,11.5], {tex:st});
  KB.cube('socle_haut', [5.5,2,5.5], [10.5,3.5,10.5], {tex:st});
  KB.cube('poteau', [7.2,3.5,7.2], [8.8,11,8.8], {tex:fe});
  KB.cube('bague', [6.6,5,6.6], [9.4,6,9.4], {tex:br});
  KB.cube('console_x', [4.5,10.2,7.5], [11.5,11,8.5], {tex:fe});
  KB.cube('console_z', [7.5,10.2,4.5], [8.5,11,11.5], {tex:fe});
  KB.cube('plateau', [5,11,5], [11,11.8,11], {tex:fe});
  KB.cube('verre', [5.8,11.8,5.8], [10.2,14.8,10.2], {tex:vr});
  [[5.2,5.2],[10,5.2],[5.2,10],[10,10]].forEach(function(q,i){ KB.cube('montant_'+i, [q[0],11.8,q[1]], [q[0]+0.8,14.8,q[1]+0.8], {tex:fe}); });
  KB.cube('toit', [4.5,14.8,4.5], [11.5,15.5,11.5], {tex:fe});
  KB.cube('toit_haut', [6,15.5,6], [10,15.8,10], {tex:fe});
  KB.cube('fleuron', [7.2,15.8,7.2], [8.8,16,8.8], {tex:br});
  KB.setHit('lanterne_rue', [[5,0,5,11,16,11]]);
};
KB.models.lanterne_suspendue = function(){
  var fe = KB.tex('mat_fer', true), vr = KB.tex('mat_verre_lanterne'), br = KB.tex('mat_bronze');
  KB.cube('anneau', [6.5,15.2,7.5], [9.5,16,8.5], {tex:fe});
  KB.cube('chaine_1', [7.4,13.5,7.4], [8.6,15.2,8.6], {tex:fe});
  KB.cube('chaine_2', [7.7,12,7.2], [8.3,13.5,8.8], {tex:fe});
  KB.cube('toit', [6.5,11.2,6.5], [9.5,12,9.5], {tex:br});
  KB.cube('toit_bas', [5,10.2,5], [11,11.2,11], {tex:fe});
  KB.cube('verre', [5.8,5,5.8], [10.2,10.2,10.2], {tex:vr});
  [[5.2,5.2],[10,5.2],[5.2,10],[10,10]].forEach(function(q,i){ KB.cube('montant_'+i, [q[0],4.6,q[1]], [q[0]+0.8,10.2,q[1]+0.8], {tex:fe}); });
  KB.cube('base', [5,4,5], [11,5,11], {tex:fe});
  KB.cube('pointe', [7,3,7], [9,4,9], {tex:br});
  KB.setHit('lanterne_suspendue', [[5,3,5,11,16,11]]);
};
KB.models.banc = function(){
  var cl = KB.tex('mat_bois_clair', true), so = KB.tex('mat_bois_sombre');
  KB.cube('assise_1', [0,6.5,4], [16,8,8], {tex:cl});
  KB.cube('assise_2', [0,6.5,8.3], [16,8,12], {tex:cl});
  KB.cube('dossier_bas', [0.5,9.5,11], [15.5,11.5,12], {tex:cl});
  KB.cube('dossier_haut', [0.5,12.5,11], [15.5,14.5,12], {tex:cl});
  KB.cube('montant_g', [0,8,10.6], [2.2,15,12.2], {tex:so});
  KB.cube('montant_d', [13.8,8,10.6], [16,15,12.2], {tex:so});
  KB.cube('accoudoir_g', [0,9.2,4], [2.2,10.2,11], {tex:so});
  KB.cube('accoudoir_d', [13.8,9.2,4], [16,10.2,11], {tex:so});
  [[0.4,4.4],[13.8,4.4],[0.4,9.8],[13.8,9.8]].forEach(function(q,i){ KB.cube('pied_'+i, [q[0],0,q[1]], [q[0]+1.8,6.5,q[1]+1.8], {tex:so}); });
  KB.cube('traverse_g', [0.8,2.5,5.5], [2,3.5,10.5], {tex:so});
  KB.cube('traverse_d', [14,2.5,5.5], [15.2,3.5,10.5], {tex:so});
  KB.setHit('banc', [[0,0,4,16,8,12],[0,8,10.6,16,15,12.2]]);
};
KB.models.jardiniere = function(){
  var cl = KB.tex('mat_bois_clair', true), so = KB.tex('mat_bois_sombre'), fe = KB.tex('mat_fer'), te = KB.tex('mat_terre'), fo = KB.tex('mat_feuillage');
  var br = KB.tex('mat_bloom_rouge'), bj = KB.tex('mat_bloom_jaune'), bp = KB.tex('mat_bloom_rose'), bv = KB.tex('mat_bloom_violet');
  KB.cube('caisse', [0,1,3], [16,7.5,13], {tex:cl});
  KB.cube('pied_g', [0.5,0,3.5], [3,1,12.5], {tex:so});
  KB.cube('pied_d', [13,0,3.5], [15.5,1,12.5], {tex:so});
  KB.cube('cerclage_g', [3.5,1,2.8], [5,7.6,13.2], {tex:fe});
  KB.cube('cerclage_d', [11,1,2.8], [12.5,7.6,13.2], {tex:fe});
  KB.cube('terre', [0.8,7.5,3.8], [15.2,8,12.2], {tex:te});
  KB.cube('feuillage', [1,8,4], [15,9.2,12], {tex:fo});
  KB.cube('fleur_1', [1.5,9,4.5], [5,11.2,8], {tex:br});
  KB.cube('fleur_2', [5.5,9,7], [9.5,12.2,11], {tex:bj});
  KB.cube('fleur_3', [10.5,9,4.5], [14.5,11.4,8.5], {tex:bp});
  KB.cube('fleur_4', [2.5,9,8.5], [6,11,11.5], {tex:bv});
  KB.cube('fleur_5', [10,9,8.8], [13.5,10.6,11.6], {tex:br});
  KB.setHit('jardiniere', [[0,0,3,16,12,13]]);
};
KB.models.fontaine_bec = function(){
  var st = KB.tex('mat_pierre', true), cl = KB.tex('mat_pierre_claire'), br = KB.tex('mat_bronze'), ea = KB.tex('mat_eau');
  KB.cube('dosseret', [3,6,13], [13,15,16], {tex:st});
  KB.cube('corniche', [2,15,12], [14,16,16], {tex:cl});
  KB.cube('pilastre_g', [2.5,6,12.5], [4.5,15,13], {tex:cl});
  KB.cube('pilastre_d', [11.5,6,12.5], [13.5,15,13], {tex:cl});
  KB.cube('masque', [5.5,8,11.6], [10.5,13,13], {tex:br});
  KB.cube('crinière', [5,12,12], [11,13.5,13], {tex:br});
  KB.cube('bec', [7,7.2,10], [9,9.2,11.6], {tex:br});
  KB.cube('jet', [7.3,3.2,10.2], [8.7,7.2,11.2], {tex:ea});
  KB.cube('margelle_av', [2,0,4], [14,4,5], {tex:cl});
  KB.cube('margelle_g', [2,0,5], [3,4,15], {tex:cl});
  KB.cube('margelle_d', [13,0,5], [14,4,15], {tex:cl});
  KB.cube('margelle_ar', [2,0,14], [14,4,15], {tex:cl});
  KB.cube('fond', [2.5,0,5], [13.5,1,14], {tex:st});
  KB.cube('eau', [3,1,5], [13,3.2,14], {tex:ea});
  KB.setHit('fontaine_bec', [[3,6,13,13,16,16],[2,0,4,14,4,15]]);
};
KB.models.borne = function(){
  var st = KB.tex('mat_pierre', true), cl = KB.tex('mat_pierre_claire'), fe = KB.tex('mat_fer');
  KB.cube('socle', [4,0,4], [12,3,12], {tex:st});
  KB.cube('fut', [5,3,5], [11,9,11], {tex:st});
  KB.cube('collier', [4.6,5.5,4.6], [11.4,6.5,11.4], {tex:fe});
  KB.cube('chapeau', [4,9,4], [12,11,12], {tex:cl});
  KB.cube('dome', [5.5,11,5.5], [10.5,12,10.5], {tex:cl});
  KB.setHit('borne', [[4,0,4,12,12,12]]);
};
function volet(color,id){
  return function(){
    var b = KB.tex('mat_volet_' + color, true), so = KB.tex('mat_bois_sombre');
    KB.cube('panneau', [0.5,0.5,14.6], [15.5,15.5,16], {tex:b});
    KB.cube('montant_g', [0,0,13.8], [2.5,16,14.6], {tex:b});
    KB.cube('montant_d', [13.5,0,13.8], [16,16,14.6], {tex:b});
    KB.cube('traverse_h', [2.5,13.8,13.8], [13.5,16,14.6], {tex:b});
    KB.cube('traverse_b', [2.5,0,13.8], [13.5,2.2,14.6], {tex:b});
    KB.cube('traverse_m', [2.5,7.2,13.8], [13.5,8.8,14.6], {tex:b});
    [3.5,5.2,9.5,11.5].forEach(function(y,i){
      KB.cube('lame_'+i, [2.6,y,13.4], [13.4,y+1.4,14.6], {tex:b, rot:[22.5,0,0], origin:[8,y+0.7,14]});
    });
    KB.cube('gond_h', [0.5,12.2,13.4], [2.2,13,13.8], {tex:so});
    KB.cube('gond_b', [0.5,3,13.4], [2.2,3.8,13.8], {tex:so});
    KB.setHit(id, [[0,0,13.4,16,16,16]]);
  };
}
KB.models.volet = volet('bois','volet');
KB.models.volet_vert = volet('vert','volet_vert');
KB.models.volet_rouge = volet('rouge','volet_rouge');
KB.models.volet_bleu = volet('bleu','volet_bleu');

KB.make = function(name){
  if(!KB.work){ KB.work = ModelProject.all.filter(function(m){return m.name==='cite_kit_roofs';})[0]; }
  KB.work.select();
  KB.reset(name);
  KB.models[name]();
  var r = KB.save(name);
  return name;
};
window.KB = KB;
return 'ok';
})()
