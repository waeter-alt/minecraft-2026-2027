(function(){
var fs = require('fs');
var KB = {};
KB.ROOT = window.KB && window.KB.ROOT;
if(!KB.ROOT) throw new Error("kb.js : KB.ROOT manquant. Avant de charger kb.js, régler window.KB = {ROOT: '<dossier du dépôt ou du worktree>'}.");
KB.ASSETS = KB.ROOT + '/mod/src/main/resources/assets/interregne';
KB.BBDIR = KB.ROOT + '/art/cite-kit';
KB.hex = function(h){ h=h.replace('#',''); return [parseInt(h.substr(0,2),16),parseInt(h.substr(2,2),16),parseInt(h.substr(4,2),16),255]; };
KB.canvas = function(w,h){ var c=document.createElement('canvas'); c.width=w||16; c.height=h||16; var ctx=c.getContext('2d'); ctx.imageSmoothingEnabled=false; return c; };
KB.P = function(c){
  var ctx=c.getContext('2d');
  var api = {};
  api.px = function(x,y,col){ if(x<0||y<0||x>=c.width||y>=c.height) return; var v=(typeof col==='string')?KB.hex(col):col; ctx.fillStyle='rgba('+v[0]+','+v[1]+','+v[2]+','+(v[3]===undefined?1:v[3]/255)+')'; ctx.clearRect(x,y,1,1); ctx.fillRect(x,y,1,1); };
  api.rect = function(x,y,w,h,col){ for(var j=0;j<h;j++){for(var i=0;i<w;i++){api.px(x+i,y+j,col);}} };
  api.get = function(x,y){ var d=ctx.getImageData(x,y,1,1).data; return [d[0],d[1],d[2],d[3]]; };
  api.shade = function(col,k){ var v=(typeof col==='string')?KB.hex(col):col; return [Math.max(0,Math.min(255,Math.round(v[0]*k))),Math.max(0,Math.min(255,Math.round(v[1]*k))),Math.max(0,Math.min(255,Math.round(v[2]*k))),255]; };
  api.noise = function(x,y,s){ var n=Math.sin(x*127.1+y*311.7+(s||0)*74.7)*43758.5453; return n-Math.floor(n); };
  return api;
};
KB.start = function(id){
  var p = ModelProject.all.filter(function(m){return m.name===id;})[0];
  if(p){ p.select(); return p; }
  Formats.java_block.new();
  Project.name = id;
  return Project;
};
KB.addTex = function(name, painter, w, h){
  var c = KB.canvas(w||16,h||16);
  painter(KB.P(c), c);
  KB.lastCanvas = c;
  var t = new Texture({name:name+'.png', folder:'block', namespace:'interregne'});
  t.fromDataURL(c.toDataURL('image/png'));
  t.add(false);
  t.namespace='interregne'; t.folder='block';
  return t;
};
KB.cube = function(name, from, to, opts){
  opts = opts||{};
  var cb = new Cube({name:name, from:from, to:to, autouv:0, box_uv:false});
  cb.origin = opts.origin || [8,8,8];
  if(opts.rot){ cb.rotation = opts.rot; }
  cb.addTo ? 0 : 0;
  cb.init();
  var tex = opts.tex;
  var faces = ['north','east','south','west','up','down'];
  faces.forEach(function(f){
    var fo = (opts.faces && opts.faces[f]) || {};
    var t = fo.tex || tex;
    var face = cb.faces[f];
    if(fo.off === true){ face.texture = null; face.uv=[0,0,0,0]; return; }
    if(t){ face.texture = t.uuid; }
    var uv;
    if(fo.uv){ uv = fo.uv; }
    else {
      var x1=from[0],y1=from[1],z1=from[2],x2=to[0],y2=to[1],z2=to[2];
      if(f==='north') uv=[16-x2,16-y2,16-x1,16-y1];
      else if(f==='south') uv=[x1,16-y2,x2,16-y1];
      else if(f==='east') uv=[16-z2,16-y2,16-z1,16-y1];
      else if(f==='west') uv=[z1,16-y2,z2,16-y1];
      else if(f==='up') uv=[x1,z1,x2,z2];
      else uv=[x1,16-z2,x2,16-z1];
    }
    face.uv = uv;
    if(fo.rotation!==undefined) face.rotation = fo.rotation;
  });
  return cb;
};
// Le mod tourne en 1.21.1 : un modèle Java n'y accepte qu'une rotation par élément, sur un seul axe, parmi -45/-22.5/0/22.5/45.
// Blockbench exporte par défaut pour la dernière version (angles libres) : 15 blocs du kit sont sortis en cube violet et noir.
// On cible donc 1.9-1.21.5 et on ramène chaque rotation à un angle permis (les quarts de tour sont reportés dans la géométrie).
KB.legalize = function(){
  Project.java_block_version = '1.9.0';
  var ALLOWED=[-45,-22.5,0,22.5,45], changed=[];
  function snap(v){ var b=0,d=1e9; ALLOWED.forEach(function(a){ var e=Math.abs(a-v); if(e<d-1e-9){d=e;b=a;} }); return b; }
  Cube.all.forEach(function(cb){
    var r=cb.rotation, axes=[0,1,2].filter(function(i){return Math.abs(r[i])>1e-9;});
    if(axes.length>1) throw new Error(cb.name+' : rotation sur plusieurs axes, interdite en 1.21.1');
    if(!axes.length) return;
    var i=axes[0], a=r[i], k=(Math.abs(a)<=45?0:Math.round(a/90)), steps=((k%4)+4)%4;
    // roll() tourne en sens inverse de la rotation d'élément sur Y (vérifié sur le maillage rendu)
    if(steps){ r[i]=0; cb.roll(i, i===1 ? (4-steps)%4 : steps, cb.origin.slice()); }
    r[i]=snap(a-90*k);
    if(r[i]!==a) changed.push(cb.name);
  });
  Canvas.updateAll();
  return changed;
};
KB.save = function(id, opts){
  opts = opts||{};
  KB.legalize();
  var json = Codecs.java_block.compile({});
  var outModel = KB.ASSETS + '/models/block/' + (opts.modelName||id) + '.json';
  fs.mkdirSync(KB.ASSETS + '/models/block', {recursive:true});
  fs.writeFileSync(outModel, typeof json==='string'?json:JSON.stringify(json,null,2));
  var bb = Codecs.project.compile({editor:true, history:false});
  fs.mkdirSync(KB.BBDIR + '/bbmodel', {recursive:true});
  fs.writeFileSync(KB.BBDIR + '/bbmodel/' + id + '.bbmodel', typeof bb==='string'?bb:JSON.stringify(bb));
  var done = [];
  Texture.all.forEach(function(t){
    var buf = Buffer.from(t.canvas.toDataURL('image/png').split(',')[1], 'base64');
    var nm = t.name.replace(/\.png$/,'');
    fs.writeFileSync(KB.ASSETS + '/textures/block/' + nm + '.png', buf);
    done.push(nm);
  });
  return {model: outModel, textures: done};
};
window.KB = KB;
return 'ok';
})()
