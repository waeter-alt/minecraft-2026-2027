(function(){
var M = KB.models, K3 = KB.K3;
var T = function(n, p){ return KB.tex(n, p); };
function mats(){ return { FE:T('mat_fer'), BR:T('mat_bronze'), BS:T('mat_bois_sombre'), BC:T('mat_bois_clair'), OR:T('kit_or'), PC:T('mat_pierre_claire') }; }

M.cadran_horloge = function(){
  var c = mats(), cd = T('eglise_cadran', true);
  K3('dos', [0,0,13], [16,16,16], c.PC);
  K3('lunette_b', [0,0,12], [16,1.6,13.6], c.OR);
  K3('lunette_h', [0,14.4,12], [16,16,13.6], c.OR);
  K3('lunette_g', [0,1.6,12], [1.6,14.4,13.6], c.OR);
  K3('lunette_d', [14.4,1.6,12], [16,14.4,13.6], c.OR);
  K3('cadran', [1.6,1.6,12.8], [14.4,14.4,13.6], cd, {faces:{north:{uv:[0,0,16,16]}, south:{off:true}, east:{off:true}, west:{off:true}, up:{off:true}, down:{off:true}}});
  K3('moyeu', [7,7,12.2], [9,9,12.9], c.OR);
  [[0.2,0.2],[13.6,0.2],[0.2,13.6],[13.6,13.6]].forEach(function(q,i){ K3('clou_'+i, [q[0],q[1],11.6], [q[0]+2.2,q[1]+2.2,12], c.OR); });
  KB.setHit('cadran_horloge', [[0,0,11.6,16,16,16]]);
};

M.tableau_groupes = function(){
  var c = mats(), tb = T('eglise_tableau', true);
  K3('dos', [0,0,14], [16,16,16], c.BS);
  K3('panneau', [1,1,13], [15,15,14.1], tb, {faces:{north:{uv:[0,0,16,16]}}});
  K3('cadre_b', [0,0,12.4], [16,1.2,14.2], c.BS);
  K3('cadre_h', [0,14.8,12.4], [16,16,14.2], c.BS);
  K3('cadre_g', [0,1.2,12.4], [1.2,14.8,14.2], c.BS);
  K3('cadre_d', [14.8,1.2,12.4], [16,14.8,14.2], c.BS);
  K3('auvent', [-1,16,10.6], [17,17.2,15.6], c.BS);
  K3('auvent_bord', [-1,16.2,10.2], [17,17,10.8], c.BC);
  K3('equerre_g', [1.4,13.4,11.4], [2.6,16,12.6], c.FE); K3('equerre_d', [13.4,13.4,11.4], [14.6,16,12.6], c.FE);
  K3('clou_1', [2,13,12.2], [3.2,14.2,12.6], c.OR); K3('clou_2', [12.8,13,12.2], [14,14.2,12.6], c.OR);
  KB.setHit('tableau_groupes', [[0,0,11,16,16,16]]);
};

M.tableau_intendants = function(){
  var c = mats(), po = T('guichet_pourpre', true), so = T('guichet_sombre'), ma = T('guichet_marbre'), or = T('guichet_or'), tr = T('trone_imperial');
  K3('socle', [0.5,0,0.5], [15.5,1.8,15.5], so);
  K3('socle_or', [1,1.8,1], [15,2.6,15], or, {sized:true});
  K3('fut', [2.6,2.6,2.6], [13.4,10,13.4], po);
  K3('fut_marbre_h', [2.2,9,2.2], [13.8,10.4,13.8], ma);
  K3('fut_marbre_b', [2.2,2.6,2.2], [13.8,3.6,13.8], ma);
  K3('blason', [4.6,3.8,2.1], [11.4,9,2.7], tr, {faces:{north:{uv:[0,0,16,16]}}});
  K3('blason_cadre_h', [4.2,9,2], [11.8,9.8,2.8], or); K3('blason_cadre_b', [4.2,3.2,2], [11.8,3.8,2.8], or);
  K3('pupitre', [0,11,0.4], [16,12.6,15], ma, {rot:[-22.5,0,0], origin:[8,11.8,8]});
  K3('pupitre_bord_h', [0,12.2,13.6], [16,14.6,15.6], po);
  K3('pupitre_or_h', [0,14.6,13.4], [16,15.4,15.8], or);
  K3('tablette', [0,8.2,0.2], [16,10.6,1.6], so);
  K3('tablette_or', [0,10.6,0.2], [16,11.2,1.8], or);
  K3('carte', [2.4,12.1,3.4], [13.6,12.7,12.6], T('mat_page_texte'), {rot:[-22.5,0,0], origin:[8,11.8,8], full:true});
  K3('plume_pot', [12.6,12.4,2.2], [14.2,14,3.8], or);
  K3('plume', [13.1,13.8,2.7], [13.7,17.6,3.3], T('kit_cuir_rouge'));
  K3('sceau', [3,12.8,11.2], [5.4,13.6,13.6], T('kit_cuir_rouge'));
  KB.setHit('tableau_intendants', [[0,0,0,16,16,16]]);
};

M.guichet_imperial = function(){
  var c = mats(), po = T('guichet_pourpre', true), so = T('guichet_sombre'), ma = T('guichet_marbre'), or = T('guichet_or'), cr = T('mat_cristal');
  K3('socle', [0,0,0], [16,2,16], so);
  K3('socle_or', [0.4,2,0.4], [15.6,2.7,15.6], or);
  K3('comptoir', [0.8,2.7,0.8], [15.2,8,15.2], po);
  K3('plan', [0,8,0], [16,9.6,16], ma);
  K3('plan_filet', [0,9.6,0], [16,10.3,16], or);
  [[0,0],[14,0],[0,14],[14,14]].forEach(function(q,i){
    K3('colonne_'+i, [q[0],10.3,q[1]], [q[0]+2,15,q[1]+2], or);
    K3('base_col_'+i, [q[0]-0.2,10.3,q[1]-0.2], [q[0]+2.2,11,q[1]+2.2], c.OR);
    K3('chapiteau_'+i, [q[0]-0.3,14.6,q[1]-0.3], [q[0]+2.3,15.4,q[1]+2.3], c.OR);
  });
  var sides = [
    function(x,y,z,w,h,d){ return [[x,y,z],[x+w,y+h,z+d]]; }
  ];
  // quatre faces : arc de barreaux et fond sombre
  var faces = [
    {fond:[2,10.3,0.5,14,14.4,0.9], bars:function(i){ var x=3+i*2; return [[x,10.3,0.1],[x+0.6,14.4,0.9]]; }, lin:[[2,14.4,0.1],[14,15.2,1]], app:[[2,10.3,0.1],[14,10.9,1]]},
    {fond:[2,10.3,15.1,14,14.4,15.5], bars:function(i){ var x=3+i*2; return [[x,10.3,15.1],[x+0.6,14.4,15.9]]; }, lin:[[2,14.4,15],[14,15.2,15.9]], app:[[2,10.3,15],[14,10.9,15.9]]},
    {fond:[0.5,10.3,2,0.9,14.4,14], bars:function(i){ var z=3+i*2; return [[0.1,10.3,z],[0.9,14.4,z+0.6]]; }, lin:[[0.1,14.4,2],[1,15.2,14]], app:[[0.1,10.3,2],[1,10.9,14]]},
    {fond:[15.1,10.3,2,15.5,14.4,14], bars:function(i){ var z=3+i*2; return [[15.1,10.3,z],[15.9,14.4,z+0.6]]; }, lin:[[15,14.4,2],[15.9,15.2,14]], app:[[15,10.3,2],[15.9,10.9,14]]}
  ];
  faces.forEach(function(f,fi){
    K3('fond_'+fi, [f.fond[0],f.fond[1],f.fond[2]], [f.fond[3],f.fond[4],f.fond[5]], so);
    for(var i=0;i<6;i++){ var b=f.bars(i); K3('barreau_'+fi+'_'+i, b[0], b[1], or); }
    K3('linteau_'+fi, f.lin[0], f.lin[1], or); K3('appui_'+fi, f.app[0], f.app[1], or);
  });
  K3('toit', [0,15.4,0], [16,16,16], po);
  K3('toit_marbre', [1.6,15.4,1.6], [14.4,16,14.4], ma, {sized:true});
  K3('toit_or', [0,15,0], [16,15.4,16], or, {sized:true});
  K3('pile_1', [5.4,10.9,5.4], [10.6,12.1,10.6], or); K3('pile_2', [6.2,12.1,6.2], [9.8,13.3,9.8], or); K3('pile_3', [7,13.3,7], [9,14,9], or);
  K3('piece_a', [4,10.9,10.6], [6.4,11.5,13], or); K3('piece_b', [10,10.9,3.4], [12.4,11.5,5.8], or);
  KB.setHit('guichet_imperial', [[0,0,0,16,16,16]]);
};
window.KB = KB;
return 'ok';
})()
