(function(){
var M = KB.models;
var FACES = ['north','south','east','west','up','down'];

// cube qui peut sortir du bloc (coordonnées de -16 à 32) : les UV sont donnés par taille, jamais hors de la texture
var K3 = function(n, f, t, tx, o){
  o = o||{}; o.tex = tx; o.faces = o.faces||{};
  var inside = f.concat(t).every(function(v){ return v>=0 && v<=16; });
  var dx=Math.abs(t[0]-f[0]), dy=Math.abs(t[1]-f[1]), dz=Math.abs(t[2]-f[2]);
  FACES.forEach(function(fc){
    if(o.faces[fc] && o.faces[fc].uv) return;
    if(o.full){ o.faces[fc] = Object.assign({}, o.faces[fc]||{}, {uv:[0,0,16,16]}); return; }
    if(inside && !o.sized) return;
    var a, b;
    if(fc==='north'||fc==='south'){ a=dx; b=dy; } else if(fc==='east'||fc==='west'){ a=dz; b=dy; } else { a=dx; b=dz; }
    var s = Math.min(1, 16/Math.max(a,b,0.01));
    o.faces[fc] = Object.assign({}, o.faces[fc]||{}, {uv:[0,0,Math.min(16,a*s),Math.min(16,b*s)]});
  });
  return KB.cube(n, f, t, o);
};
KB.K3 = K3;

// octogone horizontal (axe vertical) ou vertical (axe z) par barres : seules les barres droites reçoivent la texture sans déformation visible
KB.oct3 = function(name, cx, cz, W, y1, y2, tex, o){
  o = o||{}; var s = W*(Math.SQRT2-1), h = W/2, sh2 = s/2;
  var mk = function(sfx, f, t, rot, k){ var op={}; Object.keys(o).forEach(function(kk){ op[kk]=o[kk]; }); op.sized = true; if(rot){ op.rot=rot; op.origin=[cx,(y1+y2)/2,cz]; } return K3(name+sfx, [f[0],y1+k,f[1]], [t[0],y2-k,t[1]], tex, op); };
  mk('_a',[cx-h,cz-sh2],[cx+h,cz+sh2],null,0);
  mk('_b',[cx-sh2,cz-h],[cx+sh2,cz+h],null,0.02);
  mk('_c',[cx-h,cz-sh2],[cx+h,cz+sh2],[0,45,0],0.04);
  mk('_d',[cx-h,cz-sh2],[cx+h,cz+sh2],[0,-45,0],0.06);
};

var T = function(n, p){ return KB.tex(n, p); };
function mats(){ return { FE:T('mat_fer'), BR:T('mat_bronze'), BS:T('mat_bois_sombre'), BC:T('mat_bois_clair'), OR:T('mat_or_poli'), P:T('mat_pierre') }; }

// --- supports -------------------------------------------------------------------------------
function chain(x, z, y1, y2, c){
  var i = 0;
  for(var y=y1; y<y2-0.2; y+=1.5, i++){
    var e = Math.min(y+1.9, y2);
    if(i%2===0) K3('maillon_'+x+'_'+i, [x-0.65,y,z-0.22], [x+0.65,e,z+0.22], c.FE);
    else K3('maillon_'+x+'_'+i, [x-0.22,y,z-0.65], [x+0.22,e,z+0.65], c.FE);
  }
}
function bracketTop(c, o){
  o = o||{};
  K3('plaque', [5.4,22,14.4], [10.6,30.4,16], c.FE);
  K3('plaque_clou_h', [7.4,28.4,14.1], [8.6,29.6,14.5], c.BR);
  K3('plaque_clou_b', [7.4,22.8,14.1], [8.6,24,14.5], c.BR);
  K3('bras', [7.1,26,2.4], [8.9,27.8,15], c.FE);
  K3('volute_1', [7.3,24.4,12.6], [8.7,26.2,14], c.FE);
  K3('volute_2', [7.3,22.8,14], [8.7,24.6,15], c.FE);
  K3('volute_3', [7.3,24.2,9.4], [8.7,26.2,11], c.FE);
  K3('fleuron', [6.6,25.6,1.4], [9.4,28.6,3.2], c.BR);
  if(o.cross){ // traverse pour suspendre un objet large par deux chaînes
    K3('anneau', [7.5,24,5.2], [8.5,26.2,6.8], c.FE);
    K3('traverse', [o.cross[0],23.2,5.2], [o.cross[1],24.6,6.8], c.BS);
    K3('embout_g', [o.cross[0]-1,22.8,4.8], [o.cross[0],25,7.2], c.BR);
    K3('embout_d', [o.cross[1],22.8,4.8], [o.cross[1]+1,25,7.2], c.BR);
  }
}
function shelf(c){
  K3('planche', [-2,-1.8,1], [18,0,15], c.BS);
  K3('planche_bord', [-2.6,-1.8,1], [-2,0,15], c.BS);
  K3('planche_bord_d', [18,-1.8,1], [18.6,0,15], c.BS);
  K3('equerre_g', [0.4,-9,14.6], [2.4,-1.8,16], c.FE);
  K3('equerre_d', [13.6,-9,14.6], [15.6,-1.8,16], c.FE);
  K3('console_g', [0.6,-5.4,11.4], [2.2,-3.8,14.6], c.FE);
  K3('console_g2', [0.6,-3.8,8.6], [2.2,-1.8,11.4], c.FE);
  K3('console_d', [13.8,-5.4,11.4], [15.4,-3.8,14.6], c.FE);
  K3('console_d2', [13.8,-3.8,8.6], [15.4,-1.8,11.4], c.FE);
}

// --- hit boxes ---------------------------------------------------------------------------------
var HIT_HANG = [[2,0,2,14,16,16]];
var HIT_SHELF = [[0,0,1,16,16,16]];

// --- 1. apothicaire : la fiole ---------------------------------------------------------------------
M.devanture_apothicaire = function(){
  var c = mats(), pv = T('mat_potion_bulles', true), vf = T('mat_verre_fiole'), lg = T('mat_liege'), co = T('mat_corde'), et = T('mat_etiquette_croix');
  bracketTop(c);
  KB.oct3('pied', 8, 7, 9, -3, 0, vf);
  KB.oct3('corps', 8, 7, 16, 0, 10.4, pv);
  KB.oct3('epaule', 8, 7, 12, 10.4, 13.4, vf);
  K3('col', [5,13.4,4], [11,20,10], vf);
  K3('levre', [4.2,20,3.2], [11.8,21.6,10.8], vf);
  K3('bouchon', [5,21.6,4], [11,24.4,10], lg);
  K3('bouchon_haut', [5.6,24.4,4.6], [10.4,25.2,9.4], lg);
  K3('ficelle', [7.2,25,6.2], [8.8,26.4,7.8], co);
  K3('cordon_g', [4.6,19,3.6], [5.2,20.4,10.4], co);
  K3('cordon_d', [10.8,19,3.6], [11.4,20.4,10.4], co);
  K3('etiquette', [4.4,2,-1.7], [11.6,9.2,-1.2], et, {full:true});
  K3('bulle_1', [10.4,25.6,2.6], [11.8,27,4], T('mat_cristal'));
  K3('bulle_2', [4.6,27.4,3.4], [5.6,28.4,4.4], T('mat_cristal'));
  KB.setHit('devanture_apothicaire', HIT_HANG);
};

// --- 2. forgeron : l'enclume ---------------------------------------------------------------------------
M.devanture_forgeron = function(){
  var c = mats(), en = T('mat_enclume', true), ed = T('mat_enclume_dessus'), bo = T('mat_marteau_bois'), fl = T('mat_flamme'), ac = T('mat_acier');
  shelf(c);
  K3('pied', [3,0,2.4], [13,2.2,12.6], en);
  K3('pied_bas', [2,0,1.6], [14,1,13.4], en);
  K3('taille', [5,2.2,3.6], [11,6.4,10.4], en);
  K3('table', [-1,6.4,2.4], [17,10.6,11.6], en);
  K3('plaque', [-1.4,10.6,2.8], [17.4,12,11.2], ed);
  K3('corne_1', [-6,7.6,3.6], [-1,10.6,10.4], en);
  K3('corne_2', [-10,8.8,4.6], [-6,10.6,9.4], en);
  K3('corne_3', [-12.6,9.6,5.4], [-10,10.8,8.6], en);
  K3('talon', [17,6.4,3.4], [21,10.6,10.6], en);
  K3('talon_2', [21,7.4,4], [22.4,10.6,10], en);
  K3('trou', [14,12,5.4], [16,12.2,8.6], T('mat_fer'));
  K3('barre', [-6,12,5.4], [6,13.6,7.6], fl);
  K3('barre_braise', [-4,13.6,5.8], [3,14.2,7.2], T('mat_flamme'));
  K3('manche', [9.6,12,6.2], [11.2,26,7.8], bo, {rot:[0,0,-32], origin:[10.4,12,7]});
  K3('tete', [6.4,23.2,4.4], [15,28,9.6], ac, {rot:[0,0,-32], origin:[10.4,12,7]});
  K3('tete_bande', [6.6,22.8,4.2], [8,28.4,9.8], c.FE, {rot:[0,0,-32], origin:[10.4,12,7]});
  K3('etincelle_1', [-7.4,14.4,4.4], [-6.2,15.6,5.6], fl); K3('etincelle_2', [2,16.4,6], [3.2,17.6,7.2], fl); K3('etincelle_3', [-2.4,18.4,5], [-1.4,19.4,6], fl);
  KB.setHit('devanture_forgeron', HIT_SHELF);
};

// --- 3. armurier : bouclier et épées croisées -------------------------------------------------------------
M.devanture_armurier = function(){
  var c = mats(), bl = T('mat_bouclier', true), lm = T('mat_lame'), ac = T('mat_acier'), cu = T('kit_cuir_rouge');
  bracketTop(c, {cross:[1,15]});
  chain(1, 6, 19, 23.2, c); chain(15, 6, 19, 23.2, c);
  [-38, 38].forEach(function(a, i){
    var o = [8, 8, 7.6];
    K3('lame_'+i, [6.8,7,7], [9.2,27,8.2], lm, {rot:[0,0,a], origin:o});
    K3('pointe_'+i, [7.4,27,7.2], [8.6,28.6,8], lm, {rot:[0,0,a], origin:o});
    K3('garde_'+i, [3.6,4.8,6.6], [12.4,6.6,8.6], c.OR, {rot:[0,0,a], origin:o});
    K3('poignee_'+i, [7.2,-0.6,7.2], [8.8,4.8,8], cu, {rot:[0,0,a], origin:o});
    K3('pommeau_'+i, [6.8,-2.2,6.8], [9.2,-0.6,8.4], c.OR, {rot:[0,0,a], origin:o});
  });
  var uvR = function(x1,x2,y1,y2){ return [(14.5-x2)/13*16, (19-y2)/20*16, (14.5-x1)/13*16, (19-y1)/20*16]; };
  [[1.5,14.5,14,19],[2,14,9,14],[3,13,5,9],[4.6,11.4,2,5],[6.4,9.6,-0.5,2]].forEach(function(r, i){
    K3('bouclier_'+i, [r[0],r[2],3], [r[1],r[3],5.2], bl, {faces:{north:{uv:uvR(r[0],r[1],r[2],r[3])}}});
  });
  K3('bossage', [6.4,10,2.4], [9.6,13,3.1], c.OR);
  K3('rivet_g', [3.6,16.4,2.7], [4.8,17.6,3.1], c.OR); K3('rivet_d', [11.2,16.4,2.7], [12.4,17.6,3.1], c.OR);
  KB.setHit('devanture_armurier', HIT_HANG);
};

// --- 4. joaillier : bague et gemme --------------------------------------------------------------------------
M.devanture_joaillier = function(){
  var c = mats(), sa = T('mat_saphir', true), or = T('mat_or_poli'), cr = T('mat_cristal');
  bracketTop(c);
  chain(8, 7, 21.6, 25, c);
  for(var k=0;k<8;k++){
    var a = k*45*Math.PI/180, px = 8+6*Math.cos(a), py = 5+6*Math.sin(a);
    K3('anneau_'+k, [px-2.7,py-1,5.8], [px+2.7,py+1,8.4], or, {rot:[0,0,k*45+90], origin:[px,py,7]});
  }
  K3('chaton', [5.4,10.6,5.2], [10.6,12.6,8.8], or);
  [[4.8,12.6],[10.2,12.6]].forEach(function(q,i){ K3('griffe_'+i, [q[0],12.6,5.4], [q[0]+1,15.4,6.4], or); K3('griffe_ar_'+i, [q[0],12.6,7.6], [q[0]+1,15.4,8.6], or); });
  var g = {rot:[0,45,0], origin:[8,16,7]};
  K3('pavillon_1', [6.4,12.6,5.4], [9.6,14,8.6], sa, Object.assign({full:true}, g));
  K3('pavillon_2', [5,14,4], [11,16,10], sa, Object.assign({full:true}, g));
  K3('ceinture', [3.6,16,2.6], [12.4,18,11.4], sa, Object.assign({full:true}, g));
  K3('couronne', [4.8,18,3.8], [11.2,20.4,10.2], sa, Object.assign({full:true}, g));
  K3('table', [6.4,20.4,5.4], [9.6,21.6,8.6], sa, Object.assign({full:true}, g));
  K3('eclat_1', [12.8,19,2.4], [14.2,20.4,3.8], cr); K3('eclat_2', [1.6,15,2.6], [2.8,16.2,3.8], cr); K3('eclat_3', [12.2,10.6,2.6], [13.2,11.6,3.6], cr);
  KB.setHit('devanture_joaillier', HIT_HANG);
};

// --- 5. enchanteur : le grimoire ----------------------------------------------------------------------------
M.devanture_enchanteur = function(){
  var c = mats(), lc = T('mat_livre_cuir', true), pg = T('mat_page_texte'), es = T('mat_etoile_or'), cr = T('mat_cristal');
  bracketTop(c, {cross:[0,16]});
  chain(0, 6, 17.8, 23.2, c); chain(16, 6, 17.8, 23.2, c);
  K3('couv_g', [-3,0,7.4], [8,18,8.8], lc, {full:true, rot:[0,-14,0], origin:[8,9,8.4]});
  K3('couv_d', [8,0,7.4], [19,18,8.8], lc, {full:true, rot:[0,14,0], origin:[8,9,8.4]});
  K3('pages_g', [-2.4,1,6.4], [7.8,17,7.6], pg, {full:true, rot:[0,-14,0], origin:[8,9,8.4]});
  K3('pages_d', [8.2,1,6.4], [18.4,17,7.6], pg, {full:true, rot:[0,14,0], origin:[8,9,8.4]});
  K3('dos', [7,-0.4,7.6], [9,18.4,9.2], lc);
  K3('signet', [8,-3,6.2], [8.6,1,6.8], T('kit_cuir_rouge'));
  K3('marque_page', [7.6,17,6.6], [8.4,19,7.2], T('kit_cuir_rouge'));
  var o = [8,21.4,5];
  for(var k=0;k<5;k++){ K3('etoile_'+k, [7.1,21.4,4.4], [8.9,25.6,5.6], es, {rot:[0,0,k*72], origin:o}); }
  K3('etoile_coeur', [6.6,20.4,4.2], [9.4,22.8,5.8], es);
  [[2,20,3],[13,22,3.4],[5.4,26.6,4],[11,26.2,3.4],[-1.4,12,2.6],[17,9,3]].forEach(function(q,i){ K3('eclat_'+i, [q[0],q[1],q[2]], [q[0]+1.3,q[1]+1.3,q[2]+1.3], i%2?cr:es); });
  KB.setHit('devanture_enchanteur', HIT_HANG);
};

// --- 6. mage : le chapeau pointu -----------------------------------------------------------------------------
M.devanture_mage = function(){
  var c = mats(), ch = T('mat_chapeau', true), br = T('mat_chapeau_bord'), or = T('mat_or_poli'), cu = T('kit_cuir_rouge'), es = T('mat_etoile_or');
  shelf(c);
  KB.oct3('bord', 8, 7, 18, 0, 1.8, br);
  KB.oct3('bord_haut', 8, 7, 15, 1.8, 2.6, br);
  KB.oct3('ruban', 8, 7, 12.8, 2.6, 4.8, T('mat_velours'));
  var L = [[12,4.8,9.4,8],[10,9.4,13.6,8],[8,13.6,17.2,8.6],[6.2,17.2,20.4,9.6],[4.6,20.4,23.2,11],[3.2,23.2,25.4,12.6],[2,25.4,27,14]];
  L.forEach(function(l,i){ KB.oct3('cone_'+i, l[3], 7, l[0], l[1], l[2], ch); });
  K3('boucle', [5.4,2.4,0.1], [10.6,5,0.8], or);
  K3('boucle_trou', [6.6,3,-0.1], [9.4,4.4,0.3], T('mat_enclume'));
  var o = [8,3.6,0];
  K3('etoile_bouc', [7.4,6,-0.4], [8.6,9.6,0.2], es);
  K3('etoile_h', [5.8,7,-0.4], [10.2,8.2,0.2], es);
  K3('lune', [1.6,10.6,0.6], [3.4,14.4,2], es);
  K3('lune_2', [3.4,12.8,0.6], [4.8,14.4,2], es);
  K3('eclat_a', [-1.2,20,2], [0,21.2,3.2], es); K3('eclat_b', [15.8,16,2.2], [17,17.2,3.4], es); K3('eclat_c', [11.6,29,5.4], [12.8,30.2,6.6], es);
  KB.setHit('devanture_mage', HIT_SHELF);
};

// --- 7. écuries : la tête de cheval ----------------------------------------------------------------------------
M.devanture_ecuries = function(){
  var c = mats(), ro = T('mat_cheval', true), cr = T('mat_crin'), mu = T('mat_museau'), fr = T('mat_cheval_front'), cu = T('kit_cuir_rouge'), ac = T('mat_acier');
  shelf(c);
  var D = -4;
  var B = function(n, x1, y1, z1, x2, y2, z2, tx, o){ return K3(n, [x1+D,y1,z1], [x2+D,y2,z2], tx, o); };
  B('socle', 1, 0, 3.6, 11, 4, 11.4, ro);
  B('encolure_1', 0.4, 4, 4.2, 10, 11, 10.6, ro);
  B('encolure_2', 1.4, 11, 4.4, 11, 16, 10.4, ro);
  B('nuque', 2.6, 16, 4.6, 11.4, 21, 10.2, ro);
  B('crane', 8.4, 14, 4.8, 13.4, 22.4, 10.2, ro);
  B('face', 13.4, 12.6, 5.2, 17.4, 21, 9.8, fr);
  B('chanfrein', 17.4, 10.6, 5.5, 21.2, 18.4, 9.5, fr);
  B('museau', 21.2, 8.8, 5.7, 24.2, 15.2, 9.3, mu);
  B('levre', 20.2, 6.8, 5.8, 23.8, 9.2, 9.2, mu);
  B('joue', 10.6, 9.6, 4.6, 16.6, 14.6, 10.4, ro);
  B('ganache', 13.6, 7.6, 5.2, 19.6, 11, 9.8, ro);
  B('oreille_1', 8.6, 22.4, 6, 11, 28.8, 8.8, ro);
  B('oreille_1b', 9.2, 28.8, 6.4, 10.6, 30.4, 8.4, ro);
  B('oreille_2', 11.4, 22, 6.4, 13.2, 27.4, 8.4, ro);
  B('oreille_int', 9.1, 23.2, 5.6, 10.5, 27.6, 6, cr);
  B('crinière_1', -1.4, 4, 4.4, 1, 12, 10.4, cr);
  B('crinière_2', -0.4, 12, 4.4, 2.4, 18, 10.4, cr);
  B('crinière_3', 1, 18, 4.6, 4, 22.4, 10.2, cr);
  B('toupet', 7, 21.6, 4.8, 12.4, 24.2, 10.2, cr);
  B('toupet_2', 12.4, 18.6, 5, 14, 22.4, 9.8, cr);
  B('oeil', 11.6, 17.4, 4.4, 13.6, 19.4, 4.9, T('mat_enclume'));
  B('oeil_reflet', 12.6, 18.6, 4.3, 13.2, 19.2, 4.6, T('mat_cristal'));
  B('naseau', 22.4, 12.2, 5.5, 23.8, 13.8, 5.9, T('mat_enclume'));
  B('bouche', 20, 8.8, 5.6, 23.4, 9.6, 5.9, T('mat_crin'));
  B('muserolle', 17.6, 11.4, 5.1, 21.4, 12.8, 5.5, cu);
  B('frontal', 13.2, 19.6, 5, 14.6, 20.8, 5.3, cu);
  B('montant_joue', 12.4, 11.4, 4.4, 13.6, 20.4, 4.8, cu);
  B('anneau_mors', 21.4, 8, 4.8, 22.8, 9.6, 5.4, c.OR);
  B('rene', 11, 9.4, 4.2, 22, 10.2, 4.7, cu);
  K3('fer_a_cheval_g', [14.6,-1.4,0.3], [15.6,-0.2,1.1], ac); K3('fer_a_cheval_d', [17,-1.4,0.3], [18,-0.2,1.1], ac); K3('fer_a_cheval_b', [14.6,-1.8,0.3], [18,-1.4,1.1], ac);
  KB.setHit('devanture_ecuries', HIT_SHELF);
};

// --- 8. taverne : la chope ------------------------------------------------------------------------------------
M.devanture_taverne = function(){
  var c = mats(), cb = T('mat_chope_bois', true), mo = T('mat_mousse'), be = T('mat_biere'), fe = T('mat_fer');
  shelf(c);
  KB.oct3('corps', 7, 7.2, 14, 0, 15, cb);
  KB.oct3('bord', 7, 7.2, 14.8, 14.6, 16, T('mat_fer'));
  KB.oct3('biere', 7, 7.2, 13, 15.6, 16.6, be);
  KB.oct3('mousse', 7, 7.2, 14, 16.6, 19.6, mo);
  KB.oct3('mousse_h', 7, 7.2, 10, 19.6, 21.6, mo);
  K3('mousse_g1', [-0.6,12.6,4.4], [1.4,17.6,8], mo); K3('mousse_g2', [11.6,10.8,6], [14.6,16.8,9.6], mo); K3('mousse_g3', [3.4,12,-0.4], [7.4,16.8,1.2], mo);
  K3('bulle_1', [2.4,21.6,5], [4.4,23.6,7], mo); K3('bulle_2', [9.6,21,4], [11.6,22.8,6], mo); K3('bulle_3', [5.6,23,7.4], [7.4,24.6,9.2], mo);
  K3('anse_h', [13.8,12.4,5.6], [18.4,14.4,8.8], cb);
  K3('anse_v', [17,4.6,5.6], [19,12.4,8.8], cb);
  K3('anse_b', [13.8,2.6,5.6], [18.4,4.6,8.8], cb);
  K3('anse_ferrure', [16.6,8.2,5.4], [19.4,9.4,9], fe);
  K3('couvercle_charniere', [12.4,15.6,6.4], [14.4,17,8.2], c.OR);
  K3('fond_dore', [1.6,-0.6,1.6], [12.4,0.4,12.8], T('mat_fer'));
  KB.setHit('devanture_taverne', HIT_SHELF);
};

// --- 9. bazar : le sac ----------------------------------------------------------------------------------------
M.devanture_bazar = function(){
  var c = mats(), to = T('mat_toile', true), co = T('mat_corde'), pa = T('mat_sac_pois'), cu = T('kit_cuir_rouge');
  bracketTop(c);
  KB.oct3('fond', 8, 7, 8, -3, 0, to);
  KB.oct3('corps', 8, 7, 17, 0, 9.6, to);
  KB.oct3('haut', 8, 7, 14, 9.6, 13.6, to);
  KB.oct3('epaule', 8, 7, 9.6, 13.6, 16.2, to);
  KB.oct3('col', 8, 7, 5.6, 16.2, 18, to);
  K3('lien', [5,17.6,4.2], [11,19.2,9.8], co);
  K3('fronce_1', [4,19.2,3.6], [12,21,10.4], to);
  K3('fronce_2', [4.6,21,4.2], [11.4,23,9.8], to);
  K3('fronce_3', [5.6,23,5.2], [10.4,24.2,8.8], to);
  K3('suspente', [7.2,24,6.2], [8.8,26.4,7.8], co);
  K3('rapiece', [4.4,2.4,-1.9], [11.6,9,-1.4], pa, {full:true});
  K3('couture', [7.6,9.8,-1.6], [8.4,15,-0.6], co);
  [[1,2],[12.8,4],[3,11],[11.6,8]].forEach(function(q,i){ K3('pomme_or_'+i, [q[0],q[1]+10,-1.2+ (i%2)*0.6], [q[0]+1.8,q[1]+11.8,0.6+(i%2)*0.6], c.OR); });
  K3('piece_1', [11,14.6,3.6], [13,16.6,4.2], c.OR); K3('piece_2', [2.6,14.2,3.2], [4.6,16.2,3.8], c.OR);
  K3('piece_3', [12.6,21,6], [14.4,22.8,6.6], c.OR);
  KB.setHit('devanture_bazar', HIT_HANG);
};

// --- 10. banque : la pièce de Couronne --------------------------------------------------------------------------
M.devanture_banque = function(){
  var c = mats(), pi = T('mat_piece', true), tr = T('mat_piece_tranche'), or = T('mat_or_poli');
  bracketTop(c);
  chain(8, 7, 20.8, 25, c);
  var uvC = function(x1,x2,y1,y2){ return {north:{uv:[(18-x2)/20*16,(18-y2)/20*16,(18-x1)/20*16,(18-y1)/20*16]}, south:{uv:[(x1+2)/20*16,(18-y2)/20*16,(x2+2)/20*16,(18-y1)/20*16]}}; };
  [[-2,18,6.2,9.8],[-1.4,17.4,4.2,11.8],[-0.2,16.2,2.2,13.8],[1.4,14.6,0.6,15.4],[3.4,12.6,-0.8,17],[5.6,10.4,-1.8,18]].forEach(function(r,i){
    var f = uvC(r[0],r[1],r[2],r[3]); f.north.tex = pi; f.south.tex = pi;
    K3('disque_'+i, [r[0],r[2],5.4], [r[1],r[3],8.6], tr, {faces:f});
  });
  [[-2,18,6.2,9.8],[-1.4,17.4,4.2,11.8],[-0.2,16.2,2.2,13.8],[1.4,14.6,0.6,15.4],[3.4,12.6,-0.8,17],[5.6,10.4,-1.8,18]].forEach(function(r,i){});
  K3('couronne_base', [5.6,18,5.8], [10.4,19.2,8.2], or);
  K3('couronne_g', [5.6,19.2,5.8], [7.2,21,8.2], or); K3('couronne_m', [7.4,19.2,5.8], [8.6,21.8,8.2], or); K3('couronne_d', [8.8,19.2,5.8], [10.4,21,8.2], or);
  K3('couronne_joyau', [7.4,18.2,5.2], [8.6,19.4,5.8], T('mat_rubis'));
  K3('petite_pile_1', [14,-4,2.4], [18,-2.8,6.4], or); K3('petite_pile_2', [14.4,-2.8,2.8], [18.4,-1.6,6.8], or);
  KB.setHit('devanture_banque', HIT_HANG);
};

// --- 11. Hôtel des Ventes : le marteau de commissaire-priseur ---------------------------------------------------------
M.devanture_hotel_des_ventes = function(){
  var c = mats(), bo = T('mat_marteau_bois', true), la = T('mat_laiton'), cb = T('mat_bois_sombre'), or = T('mat_or_poli');
  shelf(c);
  KB.oct3('billot', 8, 7, 14, 0, 4, T('mat_bois_clair'));
  KB.oct3('billot_cerclage', 8, 7, 15, 1.4, 2.6, la);
  KB.oct3('billot_haut', 8, 7, 13, 4, 5, la);
  var o = [8,5,7];
  K3('manche', [7,5,6.2], [8.8,22,7.8], bo, {rot:[0,0,-34], origin:o});
  K3('bout_manche', [6.6,4.4,5.8], [9.2,6,8.2], la, {rot:[0,0,-34], origin:o});
  K3('tete', [0,20,2.6], [16,27,11.4], bo, {rot:[0,0,-34], origin:o, sized:true});
  K3('frette_g', [1.4,19.6,2.2], [3.4,27.4,11.8], la, {rot:[0,0,-34], origin:o});
  K3('frette_d', [12.6,19.6,2.2], [14.6,27.4,11.8], la, {rot:[0,0,-34], origin:o});
  K3('frappe_g', [-1.2,21.2,3.6], [0,25.8,10.4], la, {rot:[0,0,-34], origin:o});
  K3('frappe_d', [16,21.2,3.6], [17.2,25.8,10.4], la, {rot:[0,0,-34], origin:o});
  K3('piece_1', [13.6,0,3], [17.6,1.2,7], or); K3('piece_2', [14,1.2,3.4], [18,2.4,7.4], or); K3('piece_3', [13.8,2.4,3.2], [17.8,3.6,7.2], or);
  K3('etiquette', [-1.8,0,2.2], [1.6,2.6,5], T('mat_page_texte'), {sized:true});
  KB.setHit('devanture_hotel_des_ventes', HIT_SHELF);
};

// --- 12. casino : les dés -------------------------------------------------------------------------------------
M.devanture_casino = function(){
  var c = mats(), d5 = T('mat_de', true), d2 = T('mat_de_deux'), d3 = T('mat_de_trois'), ca = T('mat_carte'), cu = T('kit_cuir_rouge'), or = T('mat_or_poli');
  shelf(c);
  var F = function(n){ return {north:{tex:d5, uv:[0,0,16,16]}, south:{tex:d2, uv:[0,0,16,16]}, east:{tex:d3, uv:[0,0,16,16]}, west:{tex:d5, uv:[0,0,16,16]}, up:{tex:d2, uv:[0,0,16,16]}, down:{tex:d3, uv:[0,0,16,16]}}; };
  K3('de_1', [0.6,0,0.6], [13.4,12.8,13.4], d5, {faces:F(), rot:[0,22,0], origin:[7,0,7]});
  K3('de_2', [3.4,12.8,3.4], [11.6,21,11.6], d3, {faces:Object.assign(F(), {north:{tex:d3,uv:[0,0,16,16]}, up:{tex:d5,uv:[0,0,16,16]}}), rot:[0,-28,0], origin:[7.5,12.8,7.5]});
  K3('carte_1', [14.4,0,5], [20,0.4,12.4], ca, {full:true, rot:[0,18,0], origin:[16,0,8]});
  K3('carte_2', [14.4,0.4,5.8], [20,0.8,13.2], ca, {full:true, rot:[0,-6,0], origin:[16,0.4,8]});
  K3('jeton_1', [13.4,0,0.6], [17,1.2,4.2], cu); K3('jeton_2', [13.4,1.2,0.6], [17,2.4,4.2], T('mat_enclume')); K3('jeton_3', [13.6,2.4,0.8], [17.2,3.6,4.4], cu);
  K3('jeton_4', [-3,0,2], [0.6,1.2,5.6], or); K3('jeton_5', [-2.8,1.2,2.2], [0.8,2.4,5.8], or);
  KB.setHit('devanture_casino', HIT_SHELF);
};

// --- 13. stand de tir : la cible ----------------------------------------------------------------------------------
M.devanture_stand_de_tir = function(){
  var c = mats(), ci = T('mat_cible_grand', true), pa = T('kit_paille'), cu = T('kit_cuir_rouge');
  bracketTop(c, {cross:[1,15]});
  chain(1, 6, 16.6, 23.2, c); chain(15, 6, 16.6, 23.2, c);
  var uvC = function(x1,x2,y1,y2){ return {north:{uv:[(18-x2)/20*16,(18-y2)/20*16,(18-x1)/20*16,(18-y1)/20*16]}}; };
  [[-2,18,6.2,9.8],[-1.4,17.4,4.2,11.8],[-0.2,16.2,2.2,13.8],[1.4,14.6,0.6,15.4],[3.4,12.6,-0.8,17],[5.6,10.4,-1.8,18]].forEach(function(r,i){
    K3('disque_'+i, [r[0],r[2],5.4], [r[1],r[3],8.6], ci, {faces:uvC(r[0],r[1],r[2],r[3])});
    K3('dos_'+i, [r[0],r[2],8.6], [r[1],r[3],10.8], pa, {sized:true});
  });
  K3('cerclage_h', [-0.8,17.6,5.2], [16.8,18.4,10.8], T('mat_bois_sombre'), {sized:true});
  [[2.4,12.6],[10.8,7.4],[6.2,4.4]].forEach(function(q,i){
    K3('fleche_'+i, [q[0],q[1],-3.4], [q[0]+1,q[1]+1,5.4], T('mat_cible_fleche'), {sized:true});
    K3('empennage_'+i, [q[0]-0.6,q[1]-0.6,-3.8], [q[0]+1.6,q[1]+1.6,-1.8], cu, {sized:true});
  });
  KB.setHit('devanture_stand_de_tir', HIT_HANG);
};

// --- énumération ---------------------------------------------------------------------------------------------------
KB.DEVANTURES = ['apothicaire','forgeron','armurier','joaillier','enchanteur','mage','ecuries','taverne','bazar','banque','hotel_des_ventes','casino','stand_de_tir'];
window.KB = KB;
return 'ok';
})()
