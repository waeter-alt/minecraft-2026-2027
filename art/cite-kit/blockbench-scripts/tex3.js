(function(){
var H = KB.hex;
function sh(c,k){ return [Math.max(0,Math.min(255,Math.round(c[0]*k))),Math.max(0,Math.min(255,Math.round(c[1]*k))),Math.max(0,Math.min(255,Math.round(c[2]*k))),255]; }
function rn(x,y,s){ var n=Math.sin((x+16)*127.1+(y+16)*311.7+(s||0)*74.7)*43758.5453; return n-Math.floor(n); }
var T = window.KBT;

// matière lisse à grain léger et reflet diagonal (verre, métal poli, émail)
function poli(base, hi, dk, seed, streak){
  return function(p){
    var b=H(base), h=H(hi), d=H(dk);
    for(var y=0;y<16;y++){ for(var x=0;x<16;x++){
      var c=b; var n=rn(x,y,seed||1);
      if(n>0.86) c=sh(b,1.07); else if(n<0.1) c=sh(b,0.92);
      if(streak!==false){ var dd=(x+y)%16; if(dd>=3&&dd<=4) c=h; else if(dd===5) c=sh(h,0.9); }
      if(x===0||y===15) c=sh(c,0.88); if(x===15||y===0) c=sh(c,1.05);
      p.px(x,y,c);
    }}
  };
}
function grain(base, lt, dk, seed, horizontal){
  return function(p){
    var b=H(base), l=H(lt), d=H(dk);
    for(var y=0;y<16;y++){ for(var x=0;x<16;x++){
      var c=b; var n=rn(horizontal?Math.floor(x/4):x, horizontal?y:Math.floor(y/4), seed||1);
      if(n>0.78) c=l; else if(n<0.2) c=d;
      var m=rn(x,y,(seed||1)+7); if(m>0.93) c=sh(c,1.1); else if(m<0.05) c=sh(c,0.9);
      p.px(x,y,c);
    }}
  };
}
T.mat_potion_verte = poli('#38c060','#b8ffc8','#1c7c3c',3);
T.mat_verre_fiole = poli('#9ad8d0','#f0ffff','#5aa8a8',4);
T.mat_potion_bulles = function(p){
  T.mat_potion_verte(p);
  [[3,4],[10,3],[6,9],[12,11],[4,13]].forEach(function(q){ p.px(q[0],q[1],'#e8ffe8'); p.px(q[0]+1,q[1],'#a8f0b8'); p.px(q[0],q[1]+1,'#a8f0b8'); });
};
T.mat_liege = grain('#c49a68','#d8b482','#9c7448',5);
T.mat_etiquette_croix = function(p){
  p.rect(0,0,16,16,'#f2e6c2');
  for(var i=0;i<16;i++){ p.px(i,0,'#a88a58'); p.px(i,15,'#a88a58'); p.px(0,i,'#a88a58'); p.px(15,i,'#a88a58'); }
  p.rect(6,3,4,10,'#b8302c'); p.rect(3,6,10,4,'#b8302c');
  p.rect(7,4,2,8,'#d84844'); p.rect(4,7,8,2,'#d84844');
  for(var k=0;k<16;k++){ if(k%3===0){ p.px(k,1,'#c8b078'); p.px(k,14,'#c8b078'); } }
};
T.mat_enclume = poli('#3c4048','#7c828e','#24272c',6,false);
T.mat_enclume_dessus = poli('#868c98','#c4cad4','#5c626e',7);
T.mat_acier = poli('#a8b0bc','#f2f6fa','#6c7482',8);
T.mat_lame = function(p){
  for(var y=0;y<16;y++){ for(var x=0;x<16;x++){ var c=H('#c4ccd6'); if(x===7||x===8) c=H('#8a93a2'); else if(x<7) c=H('#e4eaf2'); if(y===0) c=H('#f6fafe'); p.px(x,y,c);} }
};
T.mat_bouclier = function(p){
  var red=H('#b02830'), dr=H('#7e1a20'), gold=H('#e8b83c'), dg=H('#b88a24');
  for(var y=0;y<16;y++){ for(var x=0;x<16;x++){
    var c=red; var n=rn(x,y,9); if(n>0.9) c=sh(red,1.1); else if(n<0.08) c=dr;
    if(x<=1||x>=14||y<=1) c=(x%2===y%2)?gold:dg;
    p.px(x,y,c);
  }}
  var cx=7.5;
  for(var y2=3;y2<=11;y2++){ var w=Math.max(0,4-Math.abs(y2-6)*0.7); for(var x2=0;x2<16;x2++){ if(Math.abs(x2-cx)<=w*0.6) p.px(x2,y2,gold); } }
  p.rect(5,3,6,2,'#e8b83c'); p.rect(6,2,1,1,'#e8b83c'); p.rect(9,2,1,1,'#e8b83c'); p.rect(7,1,2,1,'#fff2a8');
  p.rect(6,6,4,3,'#e8b83c'); p.rect(7,12,2,2,'#e8b83c');
};
T.mat_saphir = function(p){
  for(var y=0;y<16;y++){ for(var x=0;x<16;x++){
    var f=((x+y)%8<4)?1:0.86; var c=sh(H('#2c6ad8'),f);
    if((x-y+16)%8===0) c=H('#9cc4ff');
    if(x<2||y<2) c=H('#6aa0f4'); if(x>13||y>13) c=H('#1c3c98');
    p.px(x,y,c);
  }}
};
T.mat_rubis = function(p){
  for(var y=0;y<16;y++){ for(var x=0;x<16;x++){
    var f=((x+y)%8<4)?1:0.84; var c=sh(H('#d02848'),f);
    if((x-y+16)%8===0) c=H('#ff9cb0');
    if(x<2||y<2) c=H('#f46888'); if(x>13||y>13) c=H('#7c1028');
    p.px(x,y,c);
  }}
};
T.mat_velours = grain('#6a2c8c','#7e3ca4','#4c1e66',10,true);
T.mat_or_poli = poli('#e8b83c','#fff0a0','#b8861c',11);
T.mat_livre_cuir = function(p){
  for(var y=0;y<16;y++){ for(var x=0;x<16;x++){
    var c=H('#2c4c9c'); var n=rn(x,y,12); if(n>0.88) c=H('#3a5cb0'); else if(n<0.1) c=H('#223a7c');
    if(x<=1||x>=14||y<=1||y>=14) c=((x+y)%2===0)?H('#e8b83c'):H('#b88a24');
    p.px(x,y,c);
  }}
  p.rect(6,6,4,4,'#e8b83c'); p.rect(7,5,2,6,'#e8b83c'); p.rect(5,7,6,2,'#e8b83c'); p.rect(7,7,2,2,'#2c4c9c');
};
T.mat_page_texte = function(p){
  p.rect(0,0,16,16,'#f2e8c8');
  for(var y=2;y<15;y+=3){ for(var x=2;x<14;x++){ if(rn(x,y,13)>0.18) p.px(x,y,'#6a5a3a'); } }
  p.px(2,0,'#d8c898'); for(var i=0;i<16;i++){ p.px(i,15,'#d8c898'); }
  p.rect(2,5,3,2,'#b8302c');
};
T.mat_etoile_or = poli('#ffd84a','#fffbc4','#d89c1c',14);
T.mat_chapeau = function(p){
  for(var y=0;y<16;y++){ for(var x=0;x<16;x++){
    var c=H('#4a2c8c'); var n=rn(x,y,15); if(n>0.9) c=H('#5c3ca4'); else if(n<0.1) c=H('#38206c');
    p.px(x,y,c);
  }}
  [[3,3],[11,5],[6,10],[13,12],[2,13],[9,1]].forEach(function(q){ p.px(q[0],q[1],'#ffe46a'); p.px(q[0]+1,q[1],'#ffe46a'); p.px(q[0],q[1]+1,'#fff4b0'); if(q[0]%2===1){ p.px(q[0]-1,q[1],'#ffe46a'); p.px(q[0],q[1]-1,'#ffe46a'); } });
  p.px(8,7,'#d8c0f8'); p.px(9,7,'#d8c0f8'); p.px(8,8,'#d8c0f8');
};
T.mat_chapeau_bord = grain('#3c2278','#4c3290','#2c1858',16,true);
T.mat_cheval = function(p){
  for(var y=0;y<16;y++){ for(var x=0;x<16;x++){
    var c=H('#9c5a2c'); var n=rn(x,y,17); if(y<5) c=H('#b46c38'); if(y>11) c=H('#7c4420'); if(n>0.85) c=sh(c,1.1); else if(n<0.12) c=sh(c,0.88);
    p.px(x,y,c);
  }}
};
T.mat_crin = grain('#2c1c14','#40281c','#1a100c',18,false);
T.mat_museau = grain('#d8c4a4','#ecdcc0','#b8a07c',19,true);
T.mat_cheval_front = function(p){
  for(var y=0;y<16;y++){ for(var x=0;x<16;x++){
    var c=H('#9c5a2c'); var n=rn(x,y,20); if(n>0.85) c=sh(c,1.1); else if(n<0.12) c=sh(c,0.88);
    if(x>=6&&x<=9) c=H('#ecdcc0');
    p.px(x,y,c);
  }}
};
T.mat_biere = poli('#e8a028','#ffd878','#a8680c',21);
T.mat_mousse = function(p){
  for(var y=0;y<16;y++){ for(var x=0;x<16;x++){ var c=H('#fbf6e8'); var n=rn(x,y,22); if(n<0.2) c=H('#e4dcc4'); else if(n>0.9) c=H('#ffffff'); p.px(x,y,c);} }
};
T.mat_chope_bois = function(p){
  for(var y=0;y<16;y++){ for(var x=0;x<16;x++){
    var c=H('#a87a44'); if(x%4===0) c=H('#6c4a28'); else if(x%4===1) c=H('#c09058'); var n=rn(x,y,23); if(n>0.9) c=sh(c,1.1);
    if(y<=1||y>=14) c=((x%4===0)?H('#44464c'):H('#7a7e88'));
    if(y>=6&&y<=7) c=((x%4===0)?H('#44464c'):H('#7a7e88'));
    p.px(x,y,c);
  }}
};
T.mat_toile = grain('#c8a468','#dcbc82','#a08044',24,true);
T.mat_corde = function(p){
  for(var y=0;y<16;y++){ for(var x=0;x<16;x++){ var c=((x+y)%4<2)?H('#b08c54'):H('#8c6a38'); p.px(x,y,c);} }
};
T.mat_piece = function(p){
  var g=H('#ecbc3c'), dg=H('#b8861c'), lg=H('#fff0a0');
  for(var y=0;y<16;y++){ for(var x=0;x<16;x++){
    var d=Math.sqrt((x-7.5)*(x-7.5)+(y-7.5)*(y-7.5)); var c=g;
    if(d>6.8) c=dg; else if(d>5.6) c=lg; else if(d>4.6) c=dg;
    p.px(x,y,c);
  }}
  p.rect(5,9,6,2,'#c89824'); p.rect(5,6,1,3,'#c89824'); p.rect(7,5,2,4,'#c89824'); p.rect(10,6,1,3,'#c89824');
  p.rect(6,7,4,1,'#fff0a0'); p.px(5,5,'#c89824'); p.px(10,5,'#c89824'); p.px(7,4,'#c89824'); p.px(8,4,'#c89824');
};
T.mat_piece_tranche = function(p){
  for(var y=0;y<16;y++){ for(var x=0;x<16;x++){ var c=(y%2===0)?H('#d8a830'):H('#f2cc54'); if(x===0) c=sh(c,0.85); p.px(x,y,c);} }
};
T.mat_de = function(p){
  p.rect(0,0,16,16,'#f4efe0');
  for(var i=0;i<16;i++){ p.px(i,0,'#cfc6aa'); p.px(i,15,'#cfc6aa'); p.px(0,i,'#cfc6aa'); p.px(15,i,'#cfc6aa'); }
  [[4,4],[11,4],[4,11],[11,11],[7,7]].forEach(function(q){ p.rect(q[0]-1,q[1]-1,3,3,'#b02830'); p.px(q[0]-1,q[1]-1,'#d84848'); });
};
T.mat_de_deux = function(p){
  p.rect(0,0,16,16,'#f4efe0');
  for(var i=0;i<16;i++){ p.px(i,0,'#cfc6aa'); p.px(i,15,'#cfc6aa'); p.px(0,i,'#cfc6aa'); p.px(15,i,'#cfc6aa'); }
  [[4,11],[11,4]].forEach(function(q){ p.rect(q[0]-1,q[1]-1,3,3,'#1c1c24'); });
};
T.mat_de_trois = function(p){
  p.rect(0,0,16,16,'#f4efe0');
  for(var i=0;i<16;i++){ p.px(i,0,'#cfc6aa'); p.px(i,15,'#cfc6aa'); p.px(0,i,'#cfc6aa'); p.px(15,i,'#cfc6aa'); }
  [[3,12],[7,7],[12,3]].forEach(function(q){ p.rect(q[0]-1,q[1]-1,3,3,'#1c1c24'); });
};
T.mat_marteau_bois = grain('#7a4c28','#946236','#58361c',25,true);
T.mat_laiton = poli('#c8963c','#f4d078','#946c24',26);
T.mat_carte = function(p){
  p.rect(0,0,16,16,'#f6f0de');
  for(var i=0;i<16;i++){ p.px(i,0,'#b8a888'); p.px(i,15,'#b8a888'); p.px(0,i,'#b8a888'); p.px(15,i,'#b8a888'); }
  p.rect(6,5,4,2,'#b02830'); p.rect(5,6,6,3,'#b02830'); p.rect(6,9,4,1,'#b02830'); p.rect(7,10,2,1,'#b02830');
};
T.mat_sac_rouge = grain('#9a3a30','#b24c3c','#742420',27,true);
T.mat_sac_pois = function(p){
  grain('#c8a468','#dcbc82','#a08044',24,true)(p);
  p.rect(4,5,3,3,'#e8b83c'); p.rect(5,4,1,5,'#e8b83c'); p.rect(3,6,5,1,'#e8b83c');
  p.rect(9,9,4,4,'#e8b83c'); p.px(9,9,'#c89824'); p.px(12,12,'#c89824');
};
T.mat_blason = function(p){
  for(var y=0;y<16;y++){ for(var x=0;x<16;x++){ p.px(x,y,((x+y)%2===0)?'#d8c8a4':'#e6d8b6'); } }
};
T.mat_cible_fleche = poli('#7a4c28','#946236','#58361c',28,false);
T.mat_cible_grand = function(p){
  var cx=7.5, cy=7.5;
  var gold=H('#e8c040'), red=H('#c8302c'), white=H('#f0e8d0'), blue=H('#2c4c9c'), edge=H('#5a3a28');
  for(var y=0;y<16;y++){ for(var x=0;x<16;x++){
    var d=Math.sqrt((x-cx)*(x-cx)+(y-cy)*(y-cy)); var c;
    if(d<1.5) c=gold; else if(d<2.6) c=red; else if(d<3.7) c=white; else if(d<4.8) c=blue; else if(d<5.9) c=white; else if(d<7) c=red; else c=edge;
    var n=rn(x,y,9); if(n>0.93) c=sh(c,1.1); else if(n<0.05) c=sh(c,0.9);
    p.px(x,y,c);
  }}
};
return 'ok';
})()
