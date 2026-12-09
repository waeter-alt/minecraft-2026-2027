(function(){
var H = KB.hex;
function sh(c,k){ return [Math.max(0,Math.min(255,Math.round(c[0]*k))),Math.max(0,Math.min(255,Math.round(c[1]*k))),Math.max(0,Math.min(255,Math.round(c[2]*k))),255]; }
function rn(x,y,s){ var n=Math.sin((x+16)*127.1+(y+16)*311.7+(s||0)*74.7)*43758.5453; return n-Math.floor(n); }
var T = window.KBT;

function auvent(col, lt, dk){
  return function(p){
    var c=H(col), l=H(lt), d=H(dk), cream=H('#f1e6c8'), creamD=H('#d9cba6');
    for(var y=0;y<16;y++){ for(var x=0;x<16;x++){
      var stripe = (Math.floor(x/4)%2===0);
      var base = stripe ? c : cream;
      var k = 1;
      if(y===0) k=0.82; else if(y>=14) k=0.88; else if(y===15) k=0.8;
      var col2 = (stripe? (y%5===1?l:c) : (y%5===1?H('#fbf3dc'):cream));
      var out = sh(col2,k);
      if(x%4===0 && x>0) out = sh(out,0.86);
      var n = rn(x,y,col.length+x);
      if(n>0.92) out = sh(out,1.07); else if(n<0.06) out = sh(out,0.93);
      p.px(x,y,out);
    }}
  };
}
T.mat_auvent_rouge = auvent('#b8302c','#d4483c','#7a1e1c');
T.mat_auvent_bleu = auvent('#2c58a8','#4878c4','#1c3a74');
T.mat_auvent_vert = auvent('#3c8048','#58a064','#285430');

T.mat_cible = function(p){
  var cx=7.5, cy=6.5;
  var gold=H('#e8c040'), red=H('#c8302c'), white=H('#f0e8d0'), blue=H('#2c4c9c'), straw=H('#c8a458'), strawD=H('#a07c38'), edge=H('#5a3a28');
  for(var y=0;y<16;y++){ for(var x=0;x<16;x++){
    var dx=x-cx, dy=y-cy, r=Math.sqrt(dx*dx+dy*dy);
    var c;
    if(r<1.4) c=gold;
    else if(r<2.4) c=red;
    else if(r<3.4) c=white;
    else if(r<4.4) c=blue;
    else if(r<5.4) c=white;
    else if(r<6.4) c=red;
    else if(r<7.3) c=edge;
    else c=((x+y)%3===0)?strawD:straw;
    var n=rn(x,y,9); if(n>0.93) c=sh(c,1.1); else if(n<0.05) c=sh(c,0.9);
    p.px(x,y,c);
  }}
};

T.mat_flamme = function(p){
  p.rect(0,0,16,16,'#ffd24a');
  for(var y=0;y<16;y++){ for(var x=0;x<16;x++){ if((x+y)%5===0) p.px(x,y,'#fff0a0'); else if(y>11) p.px(x,y,'#ffb02c'); } }
};
T.mat_cristal = function(p){
  p.rect(0,0,16,16,'#dcefff');
  for(var y=0;y<16;y++){ for(var x=0;x<16;x++){ var n=rn(x,y,4); if(n>0.8) p.px(x,y,'#ffffff'); else if(n<0.25) p.px(x,y,'#a8cdea'); if((x+y)%7===0) p.px(x,y,'#bfe0f6'); } }
};

function ball(base, hi, dk, stem){ return function(p){
  for(var y=0;y<16;y++){ for(var x=0;x<16;x++){
    var c=H(base); var dx=x-7, dy=y-8; var d=Math.sqrt(dx*dx*0.8+dy*dy*0.8);
    if(d>7.2) c=H(dk); else if(d>5.8) c=sh(H(base),0.8);
    if(x>=4&&x<=6&&y>=3&&y<=5) c=H(hi);
    if(x===7&&y<=2) c=H(stem||'#4a7a2c');
    if(x>=8&&x<=9&&y===1) c=H('#4a7a2c');
    var n=rn(x,y,2); if(n>0.9) c=sh(c,1.1); else if(n<0.06) c=sh(c,0.88);
    p.px(x,y,c);
  }}
}; }
T.mat_pomme = ball('#c42a26','#ef6a54','#7a1816');
T.mat_pomme_verte = ball('#8cb83c','#c4e064','#4e7a22','#5a3a28');
T.mat_chou = function(p){
  for(var y=0;y<16;y++){ for(var x=0;x<16;x++){
    var d=Math.sqrt((x-7.5)*(x-7.5)+(y-7.5)*(y-7.5));
    var c=H('#7cb050'); if(d>7) c=H('#4a7a30'); else if(((x+y)%5)===0) c=H('#a8d476'); else if(((x*2+y)%7)===0) c=H('#5e9440');
    if(d>5.6 && d<=7) c=sh(c,0.88);
    p.px(x,y,c);
  }}
};
T.mat_carotte = function(p){
  for(var y=0;y<16;y++){ for(var x=0;x<16;x++){
    var c=H('#e8802c'); if(y<3) c=H('#4c8a34'); else if(y%4===2) c=H('#c86418'); else if(x%5===1) c=H('#f4a050');
    var n=rn(x,y,3); if(n>0.9) c=sh(c,1.1);
    p.px(x,y,c);
  }}
};
T.mat_poisson = function(p){
  for(var y=0;y<16;y++){ for(var x=0;x<16;x++){
    var c=H('#9fb4c4'); if(y<4) c=H('#5e7488'); else if(y>11) c=H('#dfe8ee'); else if((x+Math.floor(y/2))%3===0) c=H('#b8cad8');
    if(y===8) c=H('#7f93a4');
    if(x>=1&&x<=3&&y>=6&&y<=8) c=(x===2&&y===7)?H('#1c1c1c'):H('#f4f4f0');
    if(x>12) c=H('#6a8298');
    p.px(x,y,c);
  }}
};
function tissu(a,b){ return function(p){
  for(var y=0;y<16;y++){ for(var x=0;x<16;x++){
    var c=H(((Math.floor(y/4))%2===0)?a:b); if(y%4===0) c=sh(c,0.85); if(((x+y)%6)===0) c=sh(c,1.08);
    p.px(x,y,c);
  }}
}; }
T.mat_tissu_bleu = tissu('#3a58a8','#5a7acb');
T.mat_tissu_rouge = tissu('#b02c34','#d04c4c');
T.mat_tissu_jaune = tissu('#e0b838','#f0d060');
T.mat_tissu_vert = tissu('#3e8a4c','#5ab06a');
T.mat_etal_paille = function(p){
  for(var y=0;y<16;y++){ for(var x=0;x<16;x++){ var c=H('#d8b866'); var n=rn(x,y,5); if(n>0.7) c=H('#e8cc82'); else if(n<0.25) c=H('#b8964a'); p.px(x,y,c);} }
};
return 'ok';
})()
