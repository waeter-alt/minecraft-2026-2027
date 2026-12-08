(function(){
var fs = require('fs');

KB.imp = function(name){
  var b = fs.readFileSync(KB.ASSETS + '/textures/block/' + name + '.png');
  var t = new Texture({name:name+'.png', folder:'block', namespace:'interregne'});
  t.fromDataURL('data:image/png;base64,' + b.toString('base64'));
  t.add(false); t.namespace='interregne'; t.folder='block'; t.kb_imported = true;
  return t;
};
KB.tex = function(name, particle){
  var t = Texture.all.filter(function(x){ return x.name === name + '.png'; })[0];
  if(!t){
    if(KBT[name]) t = KB.addTex(name, KBT[name]); else t = KB.imp(name);
  }
  if(particle){ Texture.all.forEach(function(x){ x.particle = false; }); t.particle = true; }
  return t;
};
var _addTex = KB.addTex;
KB.addTex = function(name, painter, w, h){ var t = _addTex(name, painter, w, h); t.kb_canvas = KB.lastCanvas; return t; };
KB.cutouts = ['banniere_imperiale','girouette'];
KB.save = function(id, opts){
  opts = opts||{};
  var used = {};
  Cube.all.forEach(function(cb){ Object.keys(cb.faces).forEach(function(f){ if(cb.faces[f].texture) used[cb.faces[f].texture] = 1; }); });
  Texture.all.slice().forEach(function(t){ if(!used[t.uuid]) t.remove(true); });
  var json = Codecs.java_block.compile({});
  var obj = typeof json==='string' ? JSON.parse(json) : json;
  if(KB.cutouts.indexOf(id) >= 0) obj.render_type = 'minecraft:cutout';
  var outModel = KB.ASSETS + '/models/block/' + (opts.modelName||id) + '.json';
  fs.writeFileSync(outModel, JSON.stringify(obj,null,2));
  var bb = Codecs.project.compile({editor:true, history:false});
  fs.writeFileSync(KB.BBDIR + '/bbmodel/' + id + '.bbmodel', typeof bb==='string'?bb:JSON.stringify(bb));
  var done = [];
  Texture.all.forEach(function(t){
    var nm = t.name.replace(/\.png$/,'');
    if(!t.kb_imported){
      var buf = Buffer.from((t.kb_canvas||t.canvas).toDataURL('image/png').split(',')[1], 'base64');
      fs.writeFileSync(KB.ASSETS + '/textures/block/' + nm + '.png', buf);
    }
    done.push(nm);
  });
  return {model: outModel, textures: done};
};

var K = function(n, f, t, tx, o){ return KB.K3(n, f, t, tx, o); };
KB.K = K;
KB.octV = function(name, cx, cy, W, z1, z2, tex, o){
  o = o||{}; var s = W*(Math.SQRT2-1); var h = W/2, sh2 = s/2;
  var mk = function(suffix, f, t, rot, k){ var op={}; Object.keys(o).forEach(function(kk){op[kk]=o[kk];}); if(rot) op.rot=rot, op.origin=[cx,cy,(z1+z2)/2]; return K(name+suffix, [f[0],f[1],z1+k], [t[0],t[1],z2-k], tex, op); };
  mk('_a',[cx-h,cy-sh2],[cx+h,cy+sh2],null,0);
  mk('_b',[cx-sh2,cy-h],[cx+sh2,cy+h],null,0.02);
  mk('_c',[cx-h,cy-sh2],[cx+h,cy+sh2],[0,0,45],0.04);
  mk('_d',[cx-h,cy-sh2],[cx+h,cy+sh2],[0,0,-45],0.06);
};
KB.oct = function(name, cx, cz, W, y1, y2, tex, o){
  o = o||{}; var s = W*(Math.SQRT2-1); var h = W/2, sh2 = s/2, e = 0;
  var mk = function(suffix, f, t, rot, k){ var op={}; Object.keys(o).forEach(function(kk){op[kk]=o[kk];}); if(rot) op.rot=rot, op.origin=[cx,(y1+y2)/2,cz]; return K(name+suffix, [f[0],y1+k,f[1]], [t[0],y2-k,t[1]], tex, op); };
  mk('_a',[cx-h,cz-sh2],[cx+h,cz+sh2],null,0);
  mk('_b',[cx-sh2,cz-h],[cx+sh2,cz+h],null,0.02);
  mk('_c',[cx-h,cz-sh2],[cx+h,cz+sh2],[0,45,0],0.04);
  mk('_d',[cx-h,cz-sh2],[cx+h,cz+sh2],[0,-45,0],0.06);
};
var FU = function(){ var o={}; ['north','south','east','west','up','down'].forEach(function(f){ o[f]={uv:[0,0,16,16]}; }); return o; };
KB.FU = FU;
var M = KB.models;

function tx(){ return {
  P:KB.tex('mat_pierre'), PC:KB.tex('mat_pierre_claire'), PS:KB.tex('kit_pierre_sombre'), FE:KB.tex('mat_fer'), BR:KB.tex('mat_bronze'),
  OR:KB.tex('kit_or'), BC:KB.tex('mat_bois_clair'), BS:KB.tex('mat_bois_sombre'), CU:KB.tex('kit_cuir_rouge') }; }

// --- auvents -----------------------------------------------------------------
function auvent(col){
  return function(){
    var t = KB.tex('mat_auvent_'+col, true), bs = KB.tex('mat_bois_sombre'), fe = KB.tex('mat_fer');
    K('toile', [0,11.5,0], [16,12.5,16], t, {rot:[-22.5,0,0], origin:[8,12,8]});
    K('rail', [0,14.2,14], [16,16,16], bs);
    K('bavolet', [0,7.4,0.3], [16,9.4,1.3], t);
    for(var i=0;i<4;i++){ K('feston_'+i, [0.4+i*4,6,0.35], [3.6+i*4,7.4,1.25], t); K('pointe_'+i, [1.4+i*4,5.2,0.4], [2.6+i*4,6,1.2], t); }
    K('flanc_g', [0,9.2,1], [0.5,12.2,15], t, {rot:[-22.5,0,0], origin:[8,12,8]});
    K('flanc_d', [15.5,9.2,1], [16,12.2,15], t, {rot:[-22.5,0,0], origin:[8,12,8]});
    K('bras_g', [1.2,10.4,1.5], [2,11.2,15], fe, {rot:[-22.5,0,0], origin:[8,12,8]});
    K('bras_d', [14,10.4,1.5], [14.8,11.2,15], fe, {rot:[-22.5,0,0], origin:[8,12,8]});
    K('patte_g', [1,12,12], [2,14.2,14], fe);
    K('patte_d', [14,12,12], [15,14.2,14], fe);
    KB.setHit('auvent_raye_'+col, [[0,8,0,16,10,3],[0,10,3,16,13,9],[0,12,9,16,16,16]]);
  };
}
M.auvent_raye_rouge = auvent('rouge'); M.auvent_raye_bleu = auvent('bleu'); M.auvent_raye_vert = auvent('vert');

// --- étal et caisses -----------------------------------------------------------
M.etal_marche = function(){
  var c = tx(), leg = KB.tex('kit_legumes'), caisse = KB.tex('kit_caisse');
  KB.tex('mat_bois_clair', true);
  K('plateau', [0,7,2], [16,9,14], c.BC);
  [[0.5,2.5],[13.5,2.5],[0.5,11.5],[13.5,11.5]].forEach(function(q,i){ K('pied_'+i, [q[0],0,q[1]], [q[0]+2,7,q[1]+2], c.BS); });
  K('etagere', [1,2.5,3], [15,3.5,13], c.BC);
  K('traverse_av', [2.5,3.5,2.8], [13.5,5,3.8], c.BS);
  K('traverse_ar', [2.5,3.5,12.2], [13.5,5,13.2], c.BS);
  K('panier_bas', [2,3.5,5], [7,6.2,11], caisse);
  K('legumes_bas', [2.4,6.2,5.4], [6.6,6.8,10.6], leg);
  K('bord_av', [1,9,3], [15,10.2,4], c.BS);
  K('bord_g', [1,9,4], [2,10.2,12], c.BS);
  K('bord_d', [14,9,4], [15,10.2,12], c.BS);
  K('dosseret', [1,9,12], [15,13,13], c.BS);
  K('crochet_g', [3,12.6,11.4], [4,13.2,12], c.FE);
  K('crochet_d', [12,12.6,11.4], [13,13.2,12], c.FE);
  K('litiere', [2,9,4], [14,10,12], KB.tex('mat_etal_paille'));
  var pr = KB.tex('mat_pomme'), pv = KB.tex('mat_pomme_verte');
  [[2.4,4.6],[5.2,4.4],[8,4.6],[10.8,4.4],[3.6,7.4],[6.6,7.6],[9.6,7.4],[4.8,6],[8.4,6.2],[11.6,7.2]].forEach(function(q,i){
    K('pomme_'+i, [q[0],10+(i>6?0.9:0),q[1]], [q[0]+2.8,12.8+(i>6?0.9:0),q[1]+2.8], (i%4===3)?pv:pr, {rot:[0,(i*23)%45,0], faces:FU()});
  });
  K('etiquette', [6.5,8.4,2.7], [9.5,9.6,3.1], c.PC);
  KB.setHit('etal_marche', [[0,0,2,16,9,14],[1,9,3,15,13,13]]);
};
function caisse(key, tex2, fill){
  return function(){
    var c = tx(), cs = KB.tex('kit_caisse', true), it = KB.tex(tex2);
    K('socle', [1,0,1], [15,1.4,15], c.BS);
    [[1,1],[13,1],[1,13],[13,13]].forEach(function(q,i){ K('montant_'+i, [q[0],0,q[1]], [q[0]+2,10,q[1]+2], c.BS); });
    K('fond_planche', [3,1.4,1.2], [13,10,14.8], cs);
    [[1.8,4.2],[5.6,8],[1.8,4.2]].forEach(function(q){});
    [[2.6,4.6],[5.6,7.6]].forEach(function(q,i){
      K('lat_av_'+i, [3,q[0],0.8], [13,q[1],1.6], cs); K('lat_ar_'+i, [3,q[0],14.4], [13,q[1],15.2], cs);
      K('lat_g_'+i, [0.8,q[0],3], [1.6,q[1],13], cs); K('lat_d_'+i, [14.4,q[0],3], [15.2,q[1],13], cs);
    });
    K('lat_av_h', [3,8.6,0.8], [13,10,1.6], cs); K('lat_ar_h', [3,8.6,14.4], [13,10,15.2], cs);
    K('lat_g_h', [0.8,8.6,3], [1.6,10,13], cs); K('lat_d_h', [14.4,8.6,3], [15.2,10,13], cs);
    fill(c, it);
    KB.setHit('caisse_marchandises_'+key, [[1,0,1,15,11.5,15]]);
  };
}
M.caisse_marchandises_pommes = caisse('pommes','mat_etal_paille',function(c,it){
  var pr = KB.tex('mat_pomme'), pv = KB.tex('mat_pomme_verte');
  K('lit', [2,8.6,2], [14,9.6,14], it);
  [[2.4,2.4],[5.6,2.2],[8.8,2.6],[11.4,2.4],[2.6,5.6],[6,5.8],[9.2,5.4],[11.6,5.8],[2.4,9],[5.8,9.2],[9,9],[11.6,9.2],[4.2,3.9],[8,4],[10.8,7.4],[4,7.4],[7.6,7.4],[5.8,11.2],[9.4,11.4]].forEach(function(q,i){
    var up = (i>=12)?1.4:0;
    K('pomme_'+i, [q[0],9.4+up,q[1]], [q[0]+2.8,12.2+up,q[1]+2.8], (i%5===2)?pv:pr, {rot:[0,(i*29)%45,0], faces:FU()}); });
});
M.caisse_marchandises_poissons = caisse('poissons','mat_poisson',function(c,it){
  K('lit', [2,8.6,2], [14,9.8,14], KB.tex('mat_cristal'));
  [[2.2,2.4,0],[2.6,5.4,10],[2.2,8.4,-8],[2.4,11.2,6]].forEach(function(q,i){
    var y=9.8+(i%2)*0.9;
    K('poisson_'+i, [q[0],y,q[1]], [q[0]+10.6,y+1.9,q[1]+2.6], it, {rot:[0,q[2],0], faces:FU()});
    K('queue_'+i, [q[0]+10.4,y+0.2,q[1]-0.5], [q[0]+12.6,y+1.7,q[1]+3.1], it, {rot:[0,q[2],0], faces:FU()}); });
  K('glace', [3,11.6,3.4], [5.4,12.2,5.8], KB.tex('mat_cristal'));
  K('glace_2', [10,11.8,9.4], [12.4,12.4,11.8], KB.tex('mat_cristal'));
});
M.caisse_marchandises_tissus = caisse('tissus','mat_tissu_bleu',function(c,it){
  var r = KB.tex('mat_tissu_rouge'), j = KB.tex('mat_tissu_jaune'), v = KB.tex('mat_tissu_vert');
  K('pli_1', [2,8.6,2], [14,10.2,14], it, {faces:FU()});
  K('pli_2', [2.3,10.2,2.5], [13.7,11.6,13.3], r, {faces:FU()});
  K('pli_3', [2.8,11.6,3], [13.2,12.6,12.6], j, {faces:FU()});
  K('rouleau_1', [2.6,12.6,3.4], [6.2,14.8,12.6], v, {faces:FU()});
  K('rouleau_2', [7,12.6,3.8], [10.6,14.4,12.2], r, {faces:FU()});
  K('rouleau_3', [11,12.6,4.2], [13.6,14,11.8], it, {faces:FU()});
});
M.caisse_marchandises_legumes = caisse('legumes','mat_carotte',function(c,it){
  var ch = KB.tex('mat_chou');
  K('lit', [2,8.6,2], [14,9.6,14], KB.tex('mat_etal_paille'));
  [[2.4,2.6],[6.8,2.4],[11,2.8],[2.8,7],[11,7.4],[3,11],[7,11.4],[11.2,11]].forEach(function(q,i){
    K('chou_'+i, [q[0],9.6,q[1]], [q[0]+3.6,13+(i%2)*0.6,q[1]+3.6], ch, {rot:[0,(i*17)%45,0], faces:FU()}); });
  [[6.4,6.6,10],[6.8,7.6,-12],[7.6,6.2,32]].forEach(function(q,i){
    K('carotte_'+i, [q[0],12.8+i*0.2,q[1]], [q[0]+1.8,13.8+i*0.2,q[1]+4.6], it, {rot:[0,q[2],0], faces:FU()}); });
});

// --- tonneau couché ------------------------------------------------------------------
M.tonneau_couche = function(){
  var c = tx(), t = KB.tex('kit_tonneau', true), f = KB.tex('kit_tonneau_fond');
  var ends = {east:{tex:f}, west:{tex:f}};
  K('milieu', [1,0.6,3.6], [15,11.4,12.4], t, {faces:ends});
  K('haut_bas', [1,2.2,2.2], [15,9.8,13.8], t, {faces:ends});
  K('diag', [1.2,1.2,2.8], [14.8,10.8,13.2], t, {faces:ends});
  [[2.4,3.8],[5.6,7],[9,10.4],[12.2,13.6]].forEach(function(q,i){
    var e=(i===0||i===3)?0:0.35;
    K('cerclage_'+i+'_m', [q[0],0.3-e*0.0,3.3-e], [q[1],11.7,12.7+e], c.FE);
    K('cerclage_'+i+'_h', [q[0],1.9,1.9-e], [q[1],10.1,14.1+e], c.FE);
  });
  K('bonde', [7.2,9.8,7.2], [8.8,12,8.8], c.BS);
  K('cale_g', [1.4,0,2.2], [4,1.4,13.8], c.BS);
  K('cale_d', [12,0,2.2], [14.6,1.4,13.8], c.BS);
  KB.setHit('tonneau_couche', [[1,0,2,15,12,14]]);
};

// --- enseignes ---------------------------------------------------------------------------
function enseigne(ic){
  return function(){
    var c = tx(), icon = KB.tex('enseigne_'+ic);
    KB.tex('mat_bois_sombre', true);
    K('bras', [7.2,14,3], [8.8,15.4,16], c.FE);
    K('potence', [7.4,10,14.4], [8.6,15.4,15.6], c.FE);
    K('volute_h', [7.4,12.6,13], [8.6,14,14.2], c.FE);
    K('volute_b', [7.4,10.8,11.8], [8.6,12.2,13.4], c.FE);
    K('fleuron', [7,13.8,2.2], [9,15.8,3.4], c.BR);
    K('chaine_av', [7.6,11,4.4], [8.4,14,5.2], c.FE);
    K('chaine_ar', [7.6,11,10.8], [8.4,14,11.6], c.FE);
    K('anneau_av', [7.3,13.6,4.2], [8.7,14.2,5.4], c.BR);
    K('anneau_ar', [7.3,13.6,10.6], [8.7,14.2,11.8], c.BR);
    K('cadre', [7.2,1,3], [8.8,11,13], c.BS);
    K('goutte_g', [7.4,0,4], [8.6,1,5.4], c.BR);
    K('goutte_d', [7.4,0,10.6], [8.6,1,12], c.BR);
    var f = {north:{off:true}, south:{off:true}, up:{off:true}, down:{off:true}, east:{uv:[0,0,16,16]}, west:{uv:[0,0,16,16]}};
    K('plaque', [7.1,2,4], [8.9,10,12], icon, {faces:f});
    KB.setHit('enseigne_'+ic, [[7,0,3,9,15.8,16]]);
  };
}
['enclume','fiole','gemme','livre','chope','epee','etoile','sac','fer_a_cheval','cible','de','piece','cloche'].forEach(function(s){ M['enseigne_'+s] = enseigne(s); });

// --- remparts et palais --------------------------------------------------------------------------
M.merlon_cite = function(){
  var c = tx(); KB.tex('mat_pierre', true);
  K('base', [0,0,0], [16,6,16], c.P);
  K('bandeau', [0,6,0], [16,8,16], c.PC);
  K('creneau_g', [0,8,2], [6.5,15,14], c.P, {faces:{up:{tex:c.PC}}});
  K('creneau_d', [9.5,8,2], [16,15,14], c.P, {faces:{up:{tex:c.PC}}});
  K('linteau_av', [6.5,8,8], [9.5,15,14], c.P, {faces:{up:{tex:c.PC}}});
  K('linteau_ar', [6.5,12,2], [9.5,15,8], c.P, {faces:{up:{tex:c.PC}}});
  K('seuil', [6.5,8,2], [9.5,11,8], c.PS);
  K('chaperon_g', [-0,15,2.6], [6.5,16,13.4], c.PC, {faces:{}});
  K('chaperon_d', [9.5,15,2.6], [16,16,13.4], c.PC);
  K('chaperon_c', [6.5,15,2.6], [9.5,16,13.4], c.PC);
  K('corbeau_g', [1,5,0.2], [3,6,2], c.PS);
  K('corbeau_d', [13,5,0.2], [15,6,2], c.PS);
  K('corbeau_m', [7,5,0.2], [9,6,2], c.PS);
  KB.setHit('merlon_cite', [[0,0,0,16,8,16],[0,8,2,16,16,14]]);
};
M.banniere_imperiale = function(){
  var c = tx(), b = KB.tex('kit_banniere', true);
  K('hampe', [0,14,14.2], [16,15.4,15.8], c.BS);
  K('bouton_g', [-0,14.1,14.4], [1.2,15.3,15.6], c.OR);
  K('bouton_d', [14.8,14.1,14.4], [16,15.3,15.6], c.OR);
  K('anneau_g', [3,15.4,14.6], [4,16,15.4], c.FE); K('anneau_d', [12,15.4,14.6], [13,16,15.4], c.FE);
  var fa = function(uv){ return {north:{uv:uv}, south:{uv:uv}, up:{off:true}, down:{off:true}, east:{off:true}, west:{off:true}}; };
  K('etoffe_haut', [3,6,14.2], [13,14,14.9], b, {faces:fa([3,2,13,10])});
  K('etoffe_bas', [3,2,14.2], [13,6,14.9], b, {faces:fa([3,10,13,14]), rot:[6,0,0], origin:[8,6,14.5]});
  K('queue_g', [3,0,14.3], [6.5,2.6,14.9], b, {faces:fa([3,13.4,6.5,16]), rot:[10,0,0], origin:[5,2,14.5]});
  K('queue_d', [9.5,0,14.3], [13,2.6,14.9], b, {faces:fa([9.5,13.4,13,16]), rot:[10,0,0], origin:[11,2,14.5]});
  K('queue_m', [6.5,1.2,14.3], [9.5,2.6,14.9], b, {faces:fa([6.5,14,9.5,15.4]), rot:[6,0,0], origin:[8,2,14.5]});
  K('frange', [3,1.8,14.0], [13,2.3,15.0], c.OR);
  KB.setHit('banniere_imperiale', [[0,0,14,16,16,16]]);
};
M.girouette = function(){
  var c = tx(); KB.tex('kit_or', true);
  K('mat', [7.5,0,7.5], [8.5,13,8.5], c.FE);
  K('rotule', [7,8.4,7], [9,9.6,9], c.OR);
  K('croix_ns', [7.75,9.2,2], [8.25,9.8,14], c.FE);
  K('croix_eo', [2,9.2,7.75], [14,9.8,8.25], c.FE);
  K('lettre_n', [7.4,9,0.9], [8.6,10.4,2.2], c.OR);
  K('lettre_s', [7.4,9,13.8], [8.6,10.4,15.1], c.OR);
  K('lettre_e', [13.8,9,7.4], [15.1,10.4,8.6], c.OR);
  K('lettre_o', [0.9,9,7.4], [2.2,10.4,8.6], c.OR);
  K('corps', [7,12.2,4.4], [9,14.8,10.4], c.OR);
  K('poitrail', [7,13.4,9.6], [9,15.6,11.4], c.OR);
  K('cou', [7.2,15.2,10.4], [8.8,16,11.8], c.OR);
  K('tete', [7.1,15.6,11], [8.9,16.2,12.6], c.OR);
  K('bec', [7.4,15.4,12.6], [8.6,15.9,13.8], c.BR);
  K('crete', [7.5,16.2,11.2], [8.5,16.8,12.2], KB.tex('kit_cuir_rouge'));
  K('queue_1', [7.3,14,2.8], [8.7,16.4,4.6], c.OR);
  K('queue_2', [7.4,15.4,1.6], [8.6,17.2,3.2], c.OR);
  K('aile', [6.7,12.8,5.6], [9.3,14.4,8.6], c.BR);
  K('patte', [7.4,11.4,7.4], [8.6,12.6,8.6], c.FE);
  K('pique', [7.7,13,7.7], [8.3,14,8.3], c.OR);
  KB.setHit('girouette', [[6,0,6,10,16,10]]);
};

// --- ambiance ------------------------------------------------------------------------------
M.cible_tir = function(){
  var c = tx(), ci = KB.tex('mat_cible', true);
  K('disque_a', [1.8,7.2,7], [14.2,13.6,9], ci);
  K('disque_b', [2.8,5.8,7.02], [13.2,15,8.98], ci);
  K('disque_c', [4.4,4.2,7.04], [11.6,16.6,8.96], ci);
  K('anneau_h', [6,16.8,7.2], [10,17.4,8.8], c.BS);
  K('montant_g', [2.6,0,9.2], [4.2,14,10.8], c.BS);
  K('montant_d', [11.8,0,9.2], [13.4,14,10.8], c.BS);
  K('traverse_h', [2.6,12.4,8.8], [13.4,13.8,9.4], c.BS);
  K('traverse_b', [2.6,5,8.8], [13.4,6.2,9.4], c.BS);
  K('jambe', [7.2,0,10.4], [8.8,13,12], c.BS, {rot:[22,0,0], origin:[8,12,10.4]});
  K('patin_g', [1.6,0,7], [5.2,1.4,12.4], c.BS);
  K('patin_d', [10.8,0,7], [14.4,1.4,12.4], c.BS);
  K('fleche', [9.6,9.6,5.4], [10.4,10.4,7.2], c.BS);
  K('empennage', [9.4,9.2,4.8], [10.6,10.8,5.6], c.CU);
  KB.setHit('cible_tir', [[1.5,0,4,14.5,17,13]]);
};
M.mannequin_armure = function(){
  var c = tx(), ar = KB.tex('kit_armure', true), vi = KB.tex('kit_casque_face');
  K('socle', [3,0,3], [13,1.2,13], c.BS);
  K('socle_2', [4.5,1.2,4.5], [11.5,2,11.5], c.BS);
  K('mat', [7.2,2,7.2], [8.8,6,8.8], c.FE);
  K('jupe', [4.5,4.2,5.8], [11.5,7,10.2], ar);
  K('jupe_av', [6,2.8,5.6], [10,5,6.6], ar);
  K('ceinture', [4.8,6.8,5.6], [11.2,7.8,10.4], c.BR);
  K('plastron', [4,7.8,5.4], [12,12.8,10.6], ar);
  K('arete', [7.4,8.2,5], [8.6,12.4,5.5], c.PC);
  K('gorgerin', [5.2,12.8,6], [10.8,13.8,10], ar);
  K('epaule_g', [1.6,11,5.4], [4.4,13.4,10.6], ar, {rot:[0,0,12], origin:[3,12.2,8]});
  K('epaule_d', [11.6,11,5.4], [14.4,13.4,10.6], ar, {rot:[0,0,-12], origin:[13,12.2,8]});
  K('bras_g', [2.2,6.4,6.6], [4.2,11.2,9.4], ar);
  K('bras_d', [11.8,6.4,6.6], [13.8,11.2,9.4], ar);
  K('gantelet_g', [2,5.2,6.4], [4.4,6.6,9.6], c.FE);
  K('gantelet_d', [11.6,5.2,6.4], [14,6.6,9.6], c.FE);
  K('casque', [5,13.8,5.2], [11,16,10.8], ar, {faces:{north:{tex:vi}}});
  K('plumet', [7.4,15.8,6.2], [8.6,16,10.2], c.CU);
  K('bouclier', [11,6.4,3.8], [15,12.4,4.8], c.CU);
  K('bord_h', [10.7,12.2,3.4], [15.3,12.9,4.8], c.OR); K('bord_b', [10.7,5.9,3.4], [15.3,6.6,4.8], c.OR);
  K('bord_g', [10.7,6.6,3.4], [11.3,12.2,4.8], c.OR); K('bord_d', [14.7,6.6,3.4], [15.3,12.2,4.8], c.OR);
  K('bossage', [12.3,8.4,3.2], [13.7,10.4,3.9], c.OR);
  KB.setHit('mannequin_armure', [[1.5,0,3,14.5,16,13]]);
};
M.pot_geant = function(){
  var c = tx(), ce = KB.tex('kit_ceramique', true), et = KB.tex('kit_etiquette');
  KB.oct('pied', 8, 8, 8, 0, 1.5, ce);
  KB.oct('ventre', 8, 8, 11, 1.5, 9, ce);
  KB.oct('epaule', 8, 8, 8.6, 9, 11, ce);
  K('col', [5.5,11,5.5], [10.5,13.4,10.5], ce);
  K('levre', [5,13.4,5], [11,14.4,11], ce);
  K('bouchon', [5.4,14.4,5.4], [10.6,16,10.6], c.BC);
  K('ficelle', [5.2,12.6,5.2], [10.8,13.4,10.8], c.CU);
  K('etiquette', [4.6,3.2,2.45], [11.4,8.4,2.7], et);
  KB.setHit('pot_geant', [[2.5,0,2.5,13.5,16,13.5]]);
};
M.gemme_geante = function(){
  var c = tx(), g = KB.tex('kit_gemme', true);
  K('socle', [2.5,0,2.5], [13.5,2,13.5], c.PC);
  K('socle_2', [3.5,2,3.5], [12.5,3.4,12.5], c.P);
  K('griffe_1', [4.4,3.4,4.4], [5.8,6.4,5.8], c.OR); K('griffe_2', [10.2,3.4,4.4], [11.6,6.4,5.8], c.OR);
  K('griffe_3', [4.4,3.4,10.2], [5.8,6.4,11.6], c.OR); K('griffe_4', [10.2,3.4,10.2], [11.6,6.4,11.6], c.OR);
  K('pointe', [6.6,3.4,6.6], [9.4,5.4,9.4], g, {rot:[0,45,0], origin:[8,4,8]});
  K('pavillon', [5.4,5.4,5.4], [10.6,8.2,10.6], g, {rot:[0,45,0], origin:[8,7,8]});
  K('ceinture', [4.4,8.2,4.4], [11.6,10.4,11.6], g, {rot:[0,45,0], origin:[8,9,8]});
  K('couronne', [5.2,10.4,5.2], [10.8,12.6,10.8], g, {rot:[0,45,0], origin:[8,11,8]});
  K('table', [6.4,12.6,6.4], [9.6,13.8,9.6], g, {rot:[0,45,0], origin:[8,13,8]});
  K('eclat', [7.2,13.8,7.2], [8.8,15.4,8.8], g, {rot:[0,45,0], origin:[8,14,8]});
  KB.setHit('gemme_geante', [[3,0,3,13,15.5,13]]);
};
M.livre_flottant = function(){
  var c = tx(), pg = KB.tex('kit_livre_pages', true);
  K('dos', [7,5.4,3.6], [9,6.6,12.4], c.CU);
  K('couv_g', [2,5.2,3.4], [7.2,5.9,12.6], c.CU, {rot:[0,0,-10], origin:[7,5.5,8]});
  K('couv_d', [8.8,5.2,3.4], [14,5.9,12.6], c.CU, {rot:[0,0,10], origin:[9,5.5,8]});
  K('page_g1', [2.6,5.9,4], [7.4,6.7,12], pg, {rot:[0,0,-14], origin:[7.4,6,8]});
  K('page_d1', [8.6,5.9,4], [13.4,6.7,12], pg, {rot:[0,0,14], origin:[8.6,6,8]});
  K('page_g2', [3,6.7,4.4], [7.4,7.3,11.6], pg, {rot:[0,0,-22], origin:[7.4,6.8,8]});
  K('page_d2', [8.6,6.7,4.4], [13,7.3,11.6], pg, {rot:[0,0,22], origin:[8.6,6.8,8]});
  K('page_volante', [9,8.4,5], [12.4,9.2,10], pg, {rot:[0,0,50], origin:[9,8.4,7.5]});
  K('signet', [7.7,5.2,12.6], [8.3,5.6,14.4], c.OR);
  K('lueur_1', [3,10.5,3], [4,11.5,4], c.OR, {faces:{}}); K('lueur_2', [12,12,11], [13,13,12], c.OR); K('lueur_3', [7.5,13.4,6], [8.5,14.4,7], c.OR);
  K('lueur_4', [5,9,10], [5.8,9.8,10.8], c.OR);
  K('lien', [7.4,2.5,7.4], [8.6,5.2,8.6], c.OR);
  KB.setHit('livre_flottant', [[2,2.5,3.5,14,9.5,12.5]]);
};

// --- jeux -----------------------------------------------------------------------------------
M.machine_a_sous = function(){
  var c = tx(), co = KB.tex('kit_machine_corps', true), ec = KB.tex('kit_machine_ecran');
  K('socle', [1.5,0,2.5], [14.5,2,13.5], c.BS);
  K('corps_bas', [2,2,3], [14,6,13], co);
  K('plateau_gains', [4,2.4,1.2], [12,4.4,3.4], c.BR);
  K('fente', [5,4.6,2.6], [11,5.4,3.2], c.FE);
  K('console', [2.5,6,3.4], [13.5,8.4,12.6], co);
  K('corps_haut', [3,8.4,4], [13,14.4,12], co);
  K('ecran', [3.8,8.8,3.7], [12.2,14,4.1], ec, {faces:{north:{uv:[0,0,16,16]}, south:{off:true}, east:{off:true}, west:{off:true}, up:{off:true}, down:{off:true}}});
  K('cadre_ecran_h', [3.4,14,3.6], [12.6,14.8,4.3], c.OR);
  K('cadre_ecran_b', [3.4,8.2,3.6], [12.6,8.8,4.3], c.OR);
  K('cadre_g', [3.2,8.4,3.6], [3.9,14.4,4.3], c.OR);
  K('cadre_d', [12.1,8.4,3.6], [12.8,14.4,4.3], c.OR);
  K('enseigne', [2.5,14.4,4], [13.5,16,12], c.OR);
  K('ampoule_1', [4,14.8,3.4], [5.2,15.8,4.4], KB.tex('mat_flamme'));
  K('ampoule_2', [7.4,14.8,3.4], [8.6,15.8,4.4], KB.tex('mat_flamme'));
  K('ampoule_3', [10.8,14.8,3.4], [12,15.8,4.4], KB.tex('mat_flamme'));
  K('levier_axe', [14,6.4,7.4], [15.4,7.6,8.6], c.FE);
  K('levier_bras', [14.4,7.4,7.6], [15.2,13,8.4], c.FE);
  K('levier_boule', [13.8,12.8,7], [15.8,14.8,9], c.CU);
  KB.setHit('machine_a_sous', [[1.5,0,1,16,16,13.5]]);
};
M.table_jeu = function(){
  var c = tx(), tv = KB.tex('kit_tapis_vert', true);
  K('plateau', [0,11,0], [16,13.4,16], c.BS, {faces:{up:{tex:tv, uv:[0,0,16,16]}}});
  K('feutre', [1.2,13.4,1.2], [14.8,13.8,14.8], tv, {faces:{up:{uv:[0,0,16,16]}, north:{off:true}, south:{off:true}, east:{off:true}, west:{off:true}, down:{off:true}}});
  K('bord_av', [0,13.4,0], [16,14.6,1.2], c.CU); K('bord_ar', [0,13.4,14.8], [16,14.6,16], c.CU);
  K('bord_g', [0,13.4,1.2], [1.2,14.6,14.8], c.CU); K('bord_d', [14.8,13.4,1.2], [16,14.6,14.8], c.CU);
  K('jonc_av', [0.4,14.6,0.4], [15.6,15,1.2], c.OR); K('jonc_ar', [0.4,14.6,14.8], [15.6,15,15.6], c.OR);
  [[1,1],[12.5,1],[1,12.5],[12.5,12.5]].forEach(function(q,i){
    K('pied_'+i, [q[0],0,q[1]], [q[0]+2.5,11,q[1]+2.5], c.BS);
    K('chapiteau_'+i, [q[0]-0.4,9.6,q[1]-0.4], [q[0]+2.9,11,q[1]+2.9], c.BS);
    K('base_'+i, [q[0]-0.3,0,q[1]-0.3], [q[0]+2.8,1.2,q[1]+2.8], c.BC); });
  K('entretoise_av', [3.5,3,1.4], [12.5,4.4,2.4], c.BS); K('entretoise_ar', [3.5,3,13.6], [12.5,4.4,14.6], c.BS);
  K('entretoise_g', [1.4,3,3.5], [2.4,4.4,12.5], c.BS); K('entretoise_d', [13.6,3,3.5], [14.6,4.4,12.5], c.BS);
  K('jeton_a1', [3,13.8,4], [5,14.5,6], c.OR); K('jeton_a2', [3,14.5,4], [5,15.2,6], c.OR);
  K('jeton_b1', [5.6,13.8,4.4], [7.6,14.5,6.4], c.CU); K('jeton_b2', [5.6,14.5,4.4], [7.6,15.2,6.4], c.CU); K('jeton_b3', [5.6,15.2,4.4], [7.6,15.9,6.4], c.CU);
  K('carte_1', [9,13.8,8], [11.2,13.95,10.6], KB.tex('kit_etiquette'), {rot:[0,15,0]});
  K('carte_2', [10,13.95,8.6], [12.2,14.1,11.2], KB.tex('kit_etiquette'), {rot:[0,-10,0]});
  KB.setHit('table_jeu', [[0,0,0,16,15,16]]);
};
M.roue_roulette = function(){
  var c = tx(), ro = KB.tex('kit_roue', true);
  K('plateau', [0,11,0], [16,13.4,16], c.BS);
  K('bord_av', [0,13.4,0], [16,14.6,1.2], c.CU); K('bord_ar', [0,13.4,14.8], [16,14.6,16], c.CU);
  K('bord_g', [0,13.4,1.2], [1.2,14.6,14.8], c.CU); K('bord_d', [14.8,13.4,1.2], [16,14.6,14.8], c.CU);
  [[1,1],[12.5,1],[1,12.5],[12.5,12.5]].forEach(function(q,i){ K('pied_'+i, [q[0],0,q[1]], [q[0]+2.5,11,q[1]+2.5], c.BS); K('base_'+i, [q[0]-0.3,0,q[1]-0.3], [q[0]+2.8,1.2,q[1]+2.8], c.BC); });
  K('cuvette', [2.2,13.4,2.2], [13.8,14.2,13.8], c.BS);
  var uvf = function(){ return {up:{uv:[0,0,16,16]}}; };
  K('roue_c', [3,14.2,3], [13,15.2,13], ro, {faces:uvf()});
  K('roue_h', [4.5,14.2,2.2], [11.5,15.2,13.8], ro, {faces:uvf()});
  K('roue_l', [2.2,14.2,4.5], [13.8,15.2,11.5], ro, {faces:uvf()});
  K('moyeu', [6.2,15.2,6.2], [9.8,16,9.8], c.OR);
  K('cone', [7,16,7], [9,17.2,9], c.OR);
  K('croisillon_1', [7.5,15.4,4.4], [8.5,15.9,11.6], c.OR);
  K('croisillon_2', [4.4,15.4,7.5], [11.6,15.9,8.5], c.OR);
  K('bille', [10.6,15.2,5.4], [11.4,16,6.2], KB.tex('mat_cristal'));
  KB.setHit('roue_roulette', [[0,0,0,16,16,16]]);
};
M.lustre_dore = function(){
  var c = tx(), vr = KB.tex('mat_verre_lanterne'), fl = KB.tex('mat_flamme'), cr = KB.tex('mat_cristal');
  KB.tex('kit_or', true);
  K('chaine_1', [7.6,13,7.6], [8.4,16,8.4], c.FE); K('chaine_2', [7.2,12,7.2], [8.8,13.2,8.8], c.OR);
  K('colonne', [7,8,7], [9,12,9], c.OR);
  K('couronne_haut', [5.5,11.4,5.5], [10.5,12.4,10.5], c.OR);
  K('boule', [6,6.6,6], [10,8.6,10], c.OR);
  K('pendentif', [7,4.6,7], [9,6.6,9], cr);
  K('bras_x', [2.6,8.2,7.4], [13.4,9,8.6], c.OR); K('bras_z', [7.4,8.2,2.6], [8.6,9,13.4], c.OR);
  K('anneau_av', [3,8,2.6], [13,8.8,3.6], c.OR); K('anneau_ar', [3,8,12.4], [13,8.8,13.4], c.OR);
  K('anneau_g', [2.6,8,3.6], [3.6,8.8,12.4], c.OR); K('anneau_d', [12.4,8,3.6], [13.4,8.8,12.4], c.OR);
  var bs = [[2.2,2.2],[13.8-1.6,2.2],[2.2,13.8-1.6],[13.8-1.6,13.8-1.6],[7.2,1.6],[7.2,13.2],[1.6,7.2],[13.2,7.2]];
  bs.forEach(function(q,i){
    var x=q[0], z=q[1];
    K('bobeche_'+i, [x-0.1,8.8,z-0.1], [x+1.7,9.4,z+1.7], c.OR);
    K('bougie_'+i, [x+0.3,9.4,z+0.3], [x+1.3,11.4,z+1.3], c.PC);
    K('flamme_'+i, [x+0.4,11.4,z+0.4], [x+1.2,12.6,z+1.2], fl);
    K('goutte_'+i, [x+0.4,6.2,z+0.4], [x+1.2,8.2,z+1.2], cr); });
  KB.setHit('lustre_dore', [[2,4.5,2,14,16,14]]);
};
M.pas_de_tir = function(){
  var c = tx();
  KB.tex('mat_bois_clair', true);
  K('plancher', [0,0,0], [16,2,16], c.BC);
  K('lame_1', [0.3,2,2], [15.7,2.2,3.4], c.BC); K('lame_2', [0.3,2,6], [15.7,2.2,7.4], c.BC);
  K('ligne', [0,2,0], [16,2.4,1.6], c.OR);
  K('lisse_av', [0,2,1.6], [16,2.2,2], c.BS);
  K('poteau_g', [1,2,12], [2.6,11,13.6], c.BS); K('poteau_d', [13.4,2,12], [15,11,13.6], c.BS);
  K('barre_h', [1,9,12], [15,10.6,13.6], c.BS); K('barre_b', [1,5.6,12], [15,6.8,13.6], c.BS);
  K('arc_1', [3,5.4,11.4], [3.8,10.4,12], c.BC); K('arc_corde', [3.7,5.6,11.7], [4,10.2,12.1], c.CU);
  K('arc_2', [6.4,5.4,11.4], [7.2,10.4,12], c.BC); K('arc_corde_2', [7.1,5.6,11.7], [7.4,10.2,12.1], c.CU);
  K('carquois', [10,3.6,11.2], [12.6,7.8,13], c.CU); K('fleches', [10.6,7.8,11.6], [12,9.8,12.4], c.BS);
  K('plume_1', [10.6,9.4,11.4], [11.2,10.4,12.6], c.CU); K('plume_2', [11.2,9.4,11.4], [11.8,10.2,12.6], c.BS);
  K('coussin', [3,4.2,12], [13,5.4,13.2], c.CU, {faces:{}});
  KB.setHit('pas_de_tir', [[0,0,0,16,2,16],[1,2,12,15,11,13.6]]);
};
M.tableau_scores = function(){
  var c = tx(), sc = KB.tex('kit_scores', true);
  K('fond', [0,0,14.4], [16,16,16], c.BS);
  K('parchemin', [1.5,1.5,13.4], [14.5,12.5,14.4], c.BS, {faces:{north:{tex:sc, uv:[0,0,16,16]}}});
  K('plaque', [3,12.6,13.2], [13,15.2,14.4], c.OR);
  K('cadre_h', [0.6,12.5,13.6], [15.4,13.2,14.6], c.BS); K('cadre_b', [0.6,1,13.6], [15.4,1.6,14.6], c.BS);
  K('cadre_g', [0.6,1,13.6], [1.5,13.2,14.6], c.BS); K('cadre_d', [14.5,1,13.6], [15.4,13.2,14.6], c.BS);
  K('clou_1', [1.8,14,13.6], [2.8,15,14.4], c.OR); K('clou_2', [13.2,14,13.6], [14.2,15,14.4], c.OR);
  K('rebord', [1.5,0,12.6], [14.5,1,14.4], c.BS);
  KB.setHit('tableau_scores', [[0,0,13,16,16,16]]);
};
window.KB = KB;
return 'ok';
})()
