(function(){
var T = {};
var H = KB.hex;
function sh(c,k){ return [Math.max(0,Math.min(255,Math.round(c[0]*k))),Math.max(0,Math.min(255,Math.round(c[1]*k))),Math.max(0,Math.min(255,Math.round(c[2]*k))),255]; }
function rn(x,y,s){ var n=Math.sin((x+16)*127.1+(y+16)*311.7+(s||0)*74.7)*43758.5453; return n-Math.floor(n); }

function tuile(pal, round){
  return function(p){
    var base=H(pal.base), alt=H(pal.alt), hi=H(pal.hi), sd=H(pal.shade), gap=H(pal.gap);
    for(var r=0;r<4;r++){
      var y0=r*4, off=(r%2===0)?0:4;
      for(var k=-1;k<3;k++){
        var sx=off+k*8;
        var col=(((k+r)%2+2)%2===0)?base:alt;
        for(var yy=0;yy<4;yy++){
          for(var xx=0;xx<8;xx++){
            var x=sx+xx; if(x<0||x>15) continue;
            var c;
            if(xx===0) c=gap;
            else if(yy===0) c=sd;
            else if(yy===3) c=hi;
            else c=col;
            if(round && yy===3 && (xx===1||xx===7)) c=gap;
            if(round && yy===2 && xx===1) c=sd;
            if(!round && yy===3) c=sh(col,0.8);
            if(yy===1 && xx===1) c=sh(c,1.08);
            var n=rn(x,y0+yy,pal.seed||1);
            if(n>0.9 && c===col) c=sh(c,1.12);
            if(n<0.07 && c===col) c=sh(c,0.88);
            p.px(x,y0+yy,c);
          }
        }
      }
    }
  };
}
T.tuile_rouge = tuile({base:'#b83a2c',alt:'#c4452f',hi:'#dc6340',shade:'#8c2820',gap:'#6a1c1a',seed:1}, true);
T.tuile_rouge_sombre = tuile({base:'#8f2a24',alt:'#9c322a',hi:'#bb4a3a',shade:'#681e1a',gap:'#4a1414',seed:2}, true);
T.tuile_brune = tuile({base:'#8a5a3a',alt:'#97663f',hi:'#b6805a',shade:'#66402a',gap:'#47291a',seed:3}, true);
T.tuile_ardoise = tuile({base:'#586270',alt:'#626d7c',hi:'#7f8b9c',shade:'#414a58',gap:'#2c333e',seed:4}, false);
T.tuile_violette = tuile({base:'#70468a',alt:'#7b5097',hi:'#9a6db6',shade:'#5a3870',gap:'#3e2650',seed:5}, true);

function crepi(base,dk,lt,seed){
  return function(p){
    p.rect(0,0,16,16,base);
    var d=H(dk), l=H(lt);
    for(var y=0;y<16;y++){ for(var x=0;x<16;x++){
      var n=rn(x,y,seed);
      if(n<0.07) p.px(x,y,d);
      else if(n>0.94) p.px(x,y,l);
    }}
    var streaks=[[2,3,3],[9,6,2],[5,11,3],[12,14,2],[13,1,2],[1,8,2]];
    streaks.forEach(function(s,i){ var c=(i%2===0)?d:l; for(var k=0;k<s[2];k++) p.px(s[0]+k,s[1],c); });
  };
}
T.crepi_creme = crepi('#ecdeba','#e0cda6','#f6ecd0',11);
T.crepi_blanc = crepi('#f0ece0','#e0dacb','#fbf9f1',12);
T.crepi_ocre = crepi('#dcb66e','#c9a05a','#ebcc88',13);

var BEAM='#5a3a28', BEAM_L='#7a5238', BEAM_D='#3e281a', SHADOW='#d3bf94';
function beamV(p,x,w){
  for(var y=0;y<16;y++){
    for(var i=0;i<w;i++){
      var c= i===0?BEAM_L:(i===w-1?BEAM_D:BEAM);
      var n=rn(x+i,y,21);
      if(n>0.85) c=sh(H(c),0.85);
      p.px(x+i,y,c);
    }
    p.px(x+w,y,SHADOW);
  }
}
function beamH(p,y,w){
  for(var x=0;x<16;x++){
    for(var i=0;i<w;i++){
      var c= i===0?BEAM_L:(i===w-1?BEAM_D:BEAM);
      var n=rn(x,y+i,22);
      if(n>0.85) c=sh(H(c),0.85);
      p.px(x,y+i,c);
    }
    p.px(x,y+w,SHADOW);
  }
}
function crepiBase(p){ T.crepi_creme(p); }
T.colombage_droit = function(p){ crepiBase(p); beamV(p,7,2); };
T.colombage_croix = function(p){ crepiBase(p); beamV(p,7,2); beamH(p,7,2); };
function diag(p,mirror){
  crepiBase(p);
  for(var i=0;i<16;i++){
    var x= mirror? i : 15-i;
    var s= mirror? 1 : -1;
    p.px(x+3*s,i,SHADOW);
    p.px(x+2*s,i,BEAM_D);
    p.px(x+s,i,BEAM);
    p.px(x,i,BEAM_L);
  }
}
T.colombage_diagonale = function(p){ diag(p,false); };
T.colombage_diagonale_miroir = function(p){ diag(p,true); };
T.colombage_losange = function(p){
  crepiBase(p);
  for(var i=0;i<8;i++){
    var pts=[[8+i,i],[7-i,i],[8+i,15-i],[7-i,15-i]];
    pts.forEach(function(q){ var right=q[0]>=8; p.px(right?q[0]+1:q[0]-1,q[1],SHADOW); p.px(q[0],q[1],BEAM); p.px(right?q[0]-1:q[0]+1,q[1],BEAM_L); });
  }
};
T.colombage_fenetre = function(p){
  crepiBase(p);
  p.rect(1,1,14,14,BEAM);
  p.rect(1,1,14,1,BEAM_L); p.rect(1,1,1,14,BEAM_L);
  p.rect(1,14,14,1,BEAM_D); p.rect(14,1,1,14,BEAM_D);
  var glass='#8fb9cf', gl='#d6edf6', gd='#628aa4', gm='#a9cfe1';
  [[2,2],[9,2],[2,9],[9,9]].forEach(function(g){
    p.rect(g[0],g[1],5,5,glass);
    p.px(g[0],g[1],gl); p.px(g[0]+1,g[1],gl); p.px(g[0],g[1]+1,gl);
    p.px(g[0]+2,g[1]+2,gm); p.px(g[0]+3,g[1]+1,gm);
    p.px(g[0]+4,g[1]+4,gd); p.px(g[0]+3,g[1]+4,gd); p.px(g[0]+4,g[1]+3,gd);
  });
  p.rect(7,2,2,12,BEAM); p.rect(2,7,12,2,BEAM);
  p.px(7,2,BEAM_L); p.px(2,7,BEAM_L);
  p.rect(0,15,16,1,'#b9a57c');
};
T.colombage_brun = function(p){
  for(var x=0;x<16;x++){
    var c = (x%5===0)? '#4e321f' : ((x%5===2)? '#835a3a' : '#6e4a30');
    for(var y=0;y<16;y++){
      var cc=H(c);
      var n=rn(x,y,31);
      if(n>0.88) cc=sh(cc,1.15);
      if(n<0.08) cc=sh(cc,0.8);
      p.px(x,y,cc);
    }
  }
  p.px(6,5,'#3e281a'); p.px(7,5,'#3e281a'); p.px(6,6,'#4e321f');
  p.px(11,11,'#3e281a'); p.px(11,12,'#4e321f');
  p.rect(0,0,1,16,'#92684a'); p.rect(15,0,1,16,'#4a2e1c');
};
T.colombage_brun_haut = function(p){
  for(var y=0;y<16;y++){ for(var x=0;x<16;x++){
    var d=Math.max(Math.abs(x-7.5),Math.abs(y-7.5));
    var r=Math.floor(d);
    var c = (r%2===0)? '#9a6f46' : '#82593a';
    if(d>6.6) c='#6a4630';
    var n=rn(x,y,33); var cc=H(c); if(n>0.9) cc=sh(cc,1.1);
    p.px(x,y,cc);
  }}
  p.px(7,7,'#5a3a24'); p.px(8,8,'#5a3a24');
};

function stoneRows(rows,tones,mortar,seed){
  return function(p){
    p.rect(0,0,16,16,mortar);
    rows.forEach(function(row,ri){
      row[2].forEach(function(st,si){
        var x0=st[0], w=st[1], y0=row[0], h=row[1];
        var base=H(tones[(ri*2+si)%tones.length]);
        for(var yy=1;yy<h;yy++){ for(var xx=1;xx<w;xx++){
          var c=base;
          if(yy===1) c=sh(base,1.14);
          else if(xx===1) c=sh(base,1.07);
          else if(yy===h-1) c=sh(base,0.86);
          var n=rn(x0+xx,y0+yy,seed);
          if(n>0.88) c=sh(c,1.08); else if(n<0.1) c=sh(c,0.9);
          p.px((x0+xx)%16,y0+yy,c);
        }}
      });
    });
  };
}
var STONE_ROWS=[[0,5,[[0,7],[7,9]]],[5,5,[[0,10],[10,6]]],[10,6,[[0,5],[5,7],[12,4]]]];
var baseSouba = stoneRows(STONE_ROWS,['#98968f','#8a8883','#a6a49c','#9d9a92'],'#5e5d58',41);
T.soubassement_pierre_moussue = function(p){
  baseSouba(p);
  var moss=['#4f7a34','#69953f','#3c6428'];
  var blobs=[[0,10,4,4],[2,14,5,2],[9,0,4,2],[6,4,3,2],[12,9,4,5],[13,4,2,2],[9,15,3,1]];
  blobs.forEach(function(b){ for(var yy=0;yy<b[3];yy++){ for(var xx=0;xx<b[2];xx++){
    var n=rn(b[0]+xx,b[1]+yy,47);
    if(n>0.25) p.px((b[0]+xx)%16,(b[1]+yy)%16,moss[Math.floor(n*7)%3]);
  }}});
};
T.mat_pierre = stoneRows([[0,5,[[0,8],[8,8]]],[5,5,[[0,5],[5,8],[13,3]]],[10,6,[[0,9],[9,7]]]],['#9a9892','#8c8a85','#a8a69e'],'#5f5e5a',81);

function cobbles(lay,tones,gap,seedBase){
  return function(p){
    p.rect(0,0,16,16,gap);
    lay.forEach(function(s,i){
      var x0=s[0],y0=s[1],w=s[2]-1,h=s[3]-1;
      if(x0+s[2]>=16) w=s[2];
      if(y0+s[3]>=16) h=s[3];
      var base=H(tones[i%tones.length]);
      for(var yy=0;yy<h;yy++){ for(var xx=0;xx<w;xx++){
        var c=base;
        var corner=(xx===0||xx===w-1)&&(yy===0||yy===h-1);
        if(corner && w>3 && h>3){ c=H(gap); }
        else if(yy===0||xx===0) c=sh(base,1.16);
        else if(yy===h-1||xx===w-1) c=sh(base,0.84);
        var n=rn(x0+xx,y0+yy,i+seedBase);
        if(c===base){ if(n>0.88) c=sh(c,1.08); else if(n<0.1) c=sh(c,0.92); }
        p.px((x0+xx)%16,(y0+yy)%16,c);
      }}
    });
  };
}
T.pave_cite_a = (function(){
  var f=cobbles([[0,0,5,4],[5,0,6,3],[11,0,5,4],[0,4,4,5],[4,3,5,5],[9,3,7,4],[0,9,6,3],[4,8,4,4],[8,7,4,5],[12,7,4,5],[0,12,5,4],[5,12,6,4],[11,12,5,4]],
    ['#a39e92','#8f8a7e','#b0aa9a','#9a9486'],'#66625a',51);
  return function(p){ f(p); p.px(4,10,'#5a7a3c'); p.px(10,3,'#5a7a3c'); };
})();
T.pave_cite_b = (function(){
  var f=cobbles([[0,0,8,5],[8,0,8,4],[0,5,6,5],[6,4,5,5],[11,4,5,6],[0,10,5,6],[5,9,7,3],[12,10,4,6],[5,12,7,4]],
    ['#9d988c','#b3ad9c','#8a857a'],'#66625a',151);
  return function(p){ f(p); p.px(5,9,'#5a7a3c'); };
})();
T.pave_place = function(p){
  p.rect(0,0,16,16,'#7c766a');
  for(var ty=0;ty<2;ty++){ for(var tx=0;tx<2;tx++){
    var light=((tx+ty)%2===0);
    var base=light?'#bcb39e':'#a59c88', hi=light?'#d6cdb4':'#c0b69e', lo=light?'#9e957f':'#8a8270';
    p.rect(tx*8+1,ty*8+1,7,7,base);
    p.rect(tx*8+1,ty*8+1,7,1,hi); p.rect(tx*8+1,ty*8+1,1,7,hi);
    p.rect(tx*8+1,ty*8+7,7,1,lo); p.rect(tx*8+7,ty*8+1,1,7,lo);
    var cx=tx*8+4, cy=ty*8+4;
    p.px(cx,cy-2,hi); p.px(cx-1,cy-1,hi); p.px(cx+1,cy-1,hi); p.px(cx-2,cy,hi); p.px(cx+2,cy,hi);
    p.px(cx-1,cy+1,hi); p.px(cx+1,cy+1,hi); p.px(cx,cy+2,hi); p.px(cx,cy,lo);
  }}
};
T.dalle_quai = function(p){
  p.rect(0,0,16,16,'#4f5967');
  var slabs=[[0,0,16,7,'#7d8898'],[0,8,7,8,'#6f7a8a'],[8,8,8,8,'#85909f']];
  slabs.forEach(function(s){
    var b=H(s[4]);
    for(var y=0;y<s[3]-1;y++){ for(var x=0;x<s[2]-((s[0]+s[2]<16)?1:0);x++){
      var c=b;
      if(y===0) c=sh(b,1.14); else if(y===s[3]-2) c=sh(b,0.88);
      var n=rn(s[0]+x,s[1]+y,61);
      if(n>0.9) c=sh(c,1.1); else if(n<0.08) c=sh(c,0.9);
      p.px(s[0]+x,s[1]+y,c);
    }}
  });
  [[3,2],[4,2],[11,4],[2,12],[12,13],[13,13]].forEach(function(q){ p.px(q[0],q[1],'#a6b2c2'); });
  p.px(6,5,'#5a6474'); p.px(9,11,'#5a6474'); p.px(10,12,'#5a6474');
};

function planks(base,lt,dk,seed){
  return function(p){
    var b=H(base), l=H(lt), d=H(dk);
    for(var r=0;r<4;r++){
      var y0=r*4;
      for(var yy=0;yy<4;yy++){ for(var x=0;x<16;x++){
        var c=b;
        if(yy===0) c=l; else if(yy===3) c=d; else if(yy===1) c=sh(b,1.05);
        var n=rn(x+r*5,y0+yy,seed);
        if(yy>0&&yy<3&&n>0.82) c=sh(c,0.9);
        if(yy>0&&yy<3&&n<0.07) c=sh(c,1.12);
        p.px(x,y0+yy,c);
      }}
      var j=(r*7+3)%16; p.px(j,y0+1,d); p.px(j,y0+2,d);
    }
    p.px(2,1,d); p.px(13,6,d); p.px(2,9,d); p.px(13,14,d);
  };
}
T.mat_bois_clair = planks('#b08454','#c89c68','#82603a',71);
T.mat_bois_sombre = planks('#60402a','#785238','#46301e',72);
T.mat_pierre_claire = function(p){
  p.rect(0,0,16,16,'#7a7973');
  [[0,0],[8,0],[0,8],[8,8]].forEach(function(s,i){
    var base=H(['#c4c1b6','#b9b6ab','#bebbaf','#c9c6bb'][i]);
    for(var y=0;y<7;y++){ for(var x=0;x<7;x++){
      var c=base; if(y===0||x===0) c=sh(base,1.1); else if(y===6||x===6) c=sh(base,0.88);
      var n=rn(s[0]+x,s[1]+y,82); if(n>0.9) c=sh(c,1.06); else if(n<0.08) c=sh(c,0.93);
      p.px(s[0]+x,s[1]+y,c);
    }}
  });
};
T.mat_fer = function(p){
  for(var x=0;x<16;x++){ for(var y=0;y<16;y++){
    var c='#4a4c54';
    if(x%4===0) c='#6c6e78'; else if(x%4===3) c='#34363c';
    var n=rn(x,y,91); if(n>0.9) c='#80828c'; else if(n<0.07) c='#2a2c32';
    p.px(x,y,c);
  }}
};
T.mat_bronze = function(p){
  for(var y=0;y<16;y++){ for(var x=0;x<16;x++){
    var c='#9a6a30';
    if(y%5===0) c='#c08a40'; else if(y%5===4) c='#6e4a22';
    var n=rn(x,y,92); if(n>0.9) c='#d8a458'; else if(n<0.08) c='#5a3c1a';
    if((x+y)%7===0 && y%5>0 && y%5<4) c='#7a9a68';
    p.px(x,y,c);
  }}
};
T.mat_feuillage = function(p){
  var cols=['#366a2c','#468236','#609c46','#2b5524'];
  for(var y=0;y<16;y++){ for(var x=0;x<16;x++){
    var n=rn(x,y,95), m=rn(x>>1,y>>1,96);
    var c=cols[Math.floor(m*3)];
    if(n>0.85) c=cols[2]; else if(n<0.1) c=cols[3];
    p.px(x,y,c);
  }}
};
function bloom(c1,c2){ return function(p){
  T.mat_feuillage(p);
  for(var y=0;y<16;y+=3){ for(var x=((y/3)%2?1:0);x<16;x+=3){
    var n=rn(x,y,97);
    p.px(x,y,n>0.5?c1:c2); p.px(x+1,y,c1); p.px(x,y+1,c1);
  }}
};}
T.mat_bloom_rouge = bloom('#d8343c','#f4d040');
T.mat_bloom_jaune = bloom('#f0cc34','#d8802c');
T.mat_bloom_rose = bloom('#e87cae','#f4e8f0');
T.mat_bloom_violet = bloom('#8c5cc8','#f4e8f0');
T.mat_verre_lanterne = function(p){
  for(var y=0;y<16;y++){ for(var x=0;x<16;x++){
    var d=Math.max(Math.abs(x-7.5),Math.abs(y-7.5));
    var c = d<3? '#fff2b0' : (d<5.5? '#fbd96a' : (d<7? '#f0b438' : '#c8801e'));
    p.px(x,y,c);
  }}
};
T.mat_eau = function(p){
  for(var y=0;y<16;y++){ for(var x=0;x<16;x++){
    var n=rn(x>>1,y,98), c='#3f7fc0';
    if((x+y*2)%9===0) c='#7cb4e8'; else if(n>0.8) c='#5a98d4'; else if(n<0.12) c='#2f68a6';
    p.px(x,y,c);
  }}
};
T.mat_terre = function(p){
  for(var y=0;y<16;y++){ for(var x=0;x<16;x++){
    var n=rn(x,y,99), c='#6a4a2c';
    if(n>0.8) c='#7e5a38'; else if(n<0.2) c='#523820';
    p.px(x,y,c);
  }}
};
function volet(col,lt,dk){ return function(p){
  var b=H(col);
  for(var y=0;y<16;y++){ for(var x=0;x<16;x++){
    var c=b;
    if(y%4===0) c=H(lt); else if(y%4===3) c=H(dk); else if(y%4===1) c=sh(b,1.06);
    var n=rn(x,y,101); if(n>0.9&&y%4>0&&y%4<3) c=sh(c,0.9);
    p.px(x,y,c);
  }}
  p.rect(0,0,2,16,dk); p.rect(14,0,2,16,dk); p.rect(0,0,1,16,lt);
};}
T.mat_volet_bois = volet('#9c6e42','#bb8c58','#6c4a2a');
T.mat_volet_vert = volet('#3c7a50','#58a06c','#285638');
T.mat_volet_rouge = volet('#a83a32','#cc5a46','#782620');
T.mat_volet_bleu = volet('#3a5f9c','#5c82c0','#26416e');
window.KBT = T;
return 'ok';
})()
