(function(){
var fs = require('fs');
var KB = {};
// Racine du dépôt (ou du worktree) où écrire : à donner dans window.KB.ROOT avant le premier chargement, puis modifiable par KB.setRoot(...)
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
  // fromDataURL charge l'image en différé : écrire depuis la toile peinte, pas depuis t.canvas encore vide
  t.kb_canvas = c;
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
// --- B2b : projets neufs, variantes par état, pièces géantes en tuiles, modèles GeckoLib ---------------------------
KB.DATA = KB.ROOT + '/mod/src/main/resources/data/interregne/cite_kit';
KB.setRoot = function(root){
  KB.ROOT = root;
  KB.ASSETS = root + '/mod/src/main/resources/assets/interregne';
  KB.BBDIR = root + '/art/cite-kit';
  KB.DATA = root + '/mod/src/main/resources/data/interregne/cite_kit';
  return root;
};
// Projet vide nommé id : 'java_block' (modèle de bloc) ou 'bedrock' (géométrie GeckoLib).
KB.fresh = function(id, format){
  format = format || 'java_block';
  // pas de close() : il rend la main avant de finir et resélectionne ensuite un autre projet, où le script continuerait d'écrire
  ModelProject.all.filter(function(p){ return p.name === id; }).forEach(function(p){ p.name = id + '_ancien'; });
  Formats[format].new();
  Project.name = id;
  if(format === 'java_block'){ Project.parent = 'minecraft:block/block'; }
  else { Project.geometry_name = id; }
  return Project;
};
// Texture déjà dans assets (faite dans Blockbench par une tâche précédente) : importée telle quelle, jamais réécrite.
KB.useTex = function(name, folder){
  var t = Texture.all.filter(function(x){ return x.name === name + '.png'; })[0];
  if(t) return t;
  t = new Texture({name:name+'.png', folder:folder||'block', namespace:'interregne'}).fromPath(KB.ASSETS + '/textures/' + (folder||'block') + '/' + name + '.png');
  t.add(false);
  // fromPath ne retrouve pas le dossier : sans lui le modèle exporté pointerait vers interregne:<nom> au lieu de interregne:block/<nom>
  t.folder = folder || 'block'; t.namespace = 'interregne';
  t.kb_imported = true;
  return t;
};
KB.writeTextures = function(){
  var out = [];
  Texture.all.forEach(function(t){
    if(t.kb_imported) return;
    var nm = t.name.replace(/\.png$/, '');
    var dir = KB.ASSETS + '/textures/' + (t.kb_folder || 'block');
    fs.mkdirSync(dir, {recursive:true});
    fs.writeFileSync(dir + '/' + nm + '.png', Buffer.from((t.kb_canvas || t.canvas).toDataURL('image/png').split(',')[1], 'base64'));
    out.push(nm);
  });
  return out;
};
KB.saveSource = function(name){
  var bb = Codecs.project.compile({editor:true, history:false});
  fs.mkdirSync(KB.BBDIR + '/bbmodel', {recursive:true});
  fs.writeFileSync(KB.BBDIR + '/bbmodel/' + name + '.bbmodel', typeof bb === 'string' ? bb : JSON.stringify(bb));
};
KB.writeModel = function(name, obj, folder){
  var dir = KB.ASSETS + '/models/' + (folder || 'block');
  fs.mkdirSync(dir, {recursive:true});
  fs.writeFileSync(dir + '/' + name + '.json', JSON.stringify(obj, null, 2));
};
// Ne garde dans "textures" que celles qu'une face utilise (et la particule, ramenée sur une texture utilisée).
KB.prune = function(o){
  var used = {};
  (o.elements || []).forEach(function(e){ Object.keys(e.faces || {}).forEach(function(f){ var t = e.faces[f].texture; if(t) used[t.replace('#','')] = 1; }); });
  var tx = {};
  Object.keys(o.textures || {}).forEach(function(k){ if(used[k]) tx[k] = o.textures[k]; });
  var p = o.textures && o.textures.particle;
  if(p && (p.charAt(0) !== '#' || used[p.substr(1)])) tx.particle = p;
  else { var first = Object.keys(tx)[0]; if(first) tx.particle = tx[first]; }
  o.textures = tx;
  return o;
};
KB.compileJava = function(){
  var j = Codecs.java_block.compile({});
  return KB.prune(typeof j === 'string' ? JSON.parse(j) : JSON.parse(JSON.stringify(j)));
};
KB.shiftModel = function(o, d){
  (o.elements || []).forEach(function(e){
    for(var i = 0; i < 3; i++){ e.from[i] += d[i]; e.to[i] += d[i]; if(e.rotation) e.rotation.origin[i] += d[i]; }
  });
  return o;
};
// Plusieurs modèles tirés d'un seul .bbmodel (états d'une porte, raccords d'une vitre ou d'une rambarde) :
// specs = [{name, cubes: function(cube) -> exporté ?, shift: [dx,dy,dz], post: function(json)}].
KB.saveSet = function(id, specs, opts){
  opts = opts || {};
  KB.legalize();
  var written = [];
  try {
    specs.forEach(function(sp){
      Cube.all.forEach(function(c){ c.export = !!sp.cubes(c); });
      var o = KB.compileJava();
      if(sp.shift) KB.shiftModel(o, sp.shift);
      if(opts.render_type) o.render_type = opts.render_type;
      if(sp.post) sp.post(o);
      KB.writeModel(sp.name, o);
      written.push(sp.name);
    });
  } finally {
    Cube.all.forEach(function(c){ c.export = true; });
  }
  KB.saveSource(id);
  return {models: written, textures: KB.writeTextures()};
};
// Modèle simple (un seul modèle de bloc), avec render_type facultatif.
KB.saveOne = function(id, opts){
  opts = opts || {};
  return KB.saveSet(id, [{name: opts.modelName || id, cubes: function(){ return true; }, post: opts.post}], opts);
};

// Pièces géantes : la pièce est modélisée entière (cellule [x, y, z] du modèle = pixels x*16..x*16+16, devant en z = 0, vers le nord),
// puis découpée en tuiles (tuile de geants.json) : un modèle <id>_t<part> par tuile dessinée, relatif à la cellule d'ancrage de la tuile.
// Un cube dont le nom commence par « # » garde ses uv (découpées en proportion) ; les autres sont recoupés à chaque bloc et reçoivent
// les uv du bloc où ils tombent (la texture se répète bloc par bloc, comme un mur). Un cube tourné ne doit pas déborder de sa tuile.
KB.FACE_SIDE = {north:[2,0], south:[2,1], east:[0,1], west:[0,0], up:[1,1], down:[1,0]};
KB.FACE_AXES = {north:[[0,-1],[1,-1]], south:[[0,1],[1,-1]], east:[[2,-1],[1,-1]], west:[[2,1],[1,-1]], up:[[0,1],[2,1]], down:[[0,1],[2,-1]]};
KB.autoUV = function(dir, f, t){
  if(dir === 'north') return [16-t[0], 16-t[1], 16-f[0], 16-f[1]];
  if(dir === 'south') return [f[0], 16-t[1], t[0], 16-f[1]];
  if(dir === 'east') return [16-t[2], 16-t[1], 16-f[2], 16-f[1]];
  if(dir === 'west') return [f[2], 16-t[1], t[2], 16-f[1]];
  if(dir === 'up') return [f[0], f[2], t[0], t[2]];
  return [f[0], 16-t[2], t[0], 16-f[2]];
};
KB.geantPiece = function(id){
  var d = JSON.parse(fs.readFileSync(KB.DATA + '/geants.json', 'utf8'));
  var p = d.pieces.filter(function(x){ return x.id === id; })[0];
  if(!p) throw new Error('pièce inconnue ' + id);
  p.tuile = p.tuile || 3;
  p.nx = Math.ceil(p.taille[0] / p.tuile); p.ny = Math.ceil(p.taille[1] / p.tuile); p.nz = Math.ceil(p.taille[2] / p.tuile);
  p.part = function(x, y, z){ return Math.floor(x / p.tuile) + p.nx * (Math.floor(y / p.tuile) + p.ny * Math.floor(z / p.tuile)); };
  p.ancre = function(part){
    var tx = part % p.nx, ty = Math.floor(part / p.nx) % p.ny, tz = Math.floor(part / (p.nx * p.ny)), a = Math.floor((p.tuile - 1) / 2);
    return [Math.min(tx * p.tuile + a, p.taille[0] - 1), Math.min(ty * p.tuile + a, p.taille[1] - 1), Math.min(tz * p.tuile + a, p.taille[2] - 1)];
  };
  return p;
};
KB.cubeData = function(cb){
  var r = cb.rotation, axes = [0,1,2].filter(function(i){ return Math.abs(r[i]) > 1e-9; });
  var faces = {};
  Object.keys(cb.faces).forEach(function(dir){
    var fc = cb.faces[dir];
    if(!fc.texture) return;
    var tex = Texture.all.filter(function(t){ return t.uuid === fc.texture; })[0];
    if(!tex) return;
    faces[dir] = {uv: fc.uv.slice(), tex: tex, rotation: fc.rotation || 0};
  });
  return {name: cb.name, from: cb.from.slice(), to: cb.to.slice(), faces: faces, own: cb.name.charAt(0) === '#', light: cb.light_emission || 0,
          rot: axes.length ? {axis: 'xyz'.charAt(axes[0]), angle: r[axes[0]], origin: cb.origin.slice()} : null};
};
KB.clip = function(cd, lo, hi, grid){
  var f = [], t = [];
  for(var i = 0; i < 3; i++){ f[i] = Math.max(cd.from[i], lo[i]); t[i] = Math.min(cd.to[i], hi[i]); if(t[i] - f[i] <= 1e-6) return null; }
  var faces = {};
  Object.keys(cd.faces).forEach(function(dir){
    var fc = cd.faces[dir], side = KB.FACE_SIDE[dir], ax = side[0];
    if(Math.abs((side[1] ? t[ax] : f[ax]) - (side[1] ? cd.to[ax] : cd.from[ax])) > 1e-6) return;
    var uv;
    if(grid){
      var base = [0,1,2].map(function(i){ return Math.floor((f[i] + t[i]) / 32) * 16; });
      uv = KB.autoUV(dir, [f[0]-base[0], f[1]-base[1], f[2]-base[2]], [t[0]-base[0], t[1]-base[1], t[2]-base[2]]);
    } else {
      uv = fc.uv.slice();
      [[0,0,2],[1,1,3]].forEach(function(k){
        var a = KB.FACE_AXES[dir][k[0]], axis = a[0], A = cd.from[axis], B = cd.to[axis], L = B - A, u1 = fc.uv[k[1]], u2 = fc.uv[k[2]];
        if(a[1] > 0){ uv[k[1]] = u1 + (u2-u1)*(f[axis]-A)/L; uv[k[2]] = u1 + (u2-u1)*(t[axis]-A)/L; }
        else { uv[k[1]] = u1 + (u2-u1)*(B-t[axis])/L; uv[k[2]] = u1 + (u2-u1)*(B-f[axis])/L; }
      });
    }
    faces[dir] = {uv: uv, tex: fc.tex, rotation: fc.rotation};
  });
  return {name: cd.name, from: f, to: t, faces: faces, rot: cd.rot, own: cd.own, light: cd.light};
};
KB.inside = function(cd, p){
  var q = p;
  if(cd.rot){
    var a = -cd.rot.angle * Math.PI / 180, o = cd.rot.origin, d = [p[0]-o[0], p[1]-o[1], p[2]-o[2]], c = Math.cos(a), s = Math.sin(a);
    if(cd.rot.axis === 'x') d = [d[0], d[1]*c - d[2]*s, d[1]*s + d[2]*c];
    else if(cd.rot.axis === 'y') d = [d[0]*c + d[2]*s, d[1], -d[0]*s + d[2]*c];
    else d = [d[0]*c - d[1]*s, d[0]*s + d[1]*c, d[2]];
    q = [d[0]+o[0], d[1]+o[1], d[2]+o[2]];
  }
  return q[0] >= cd.from[0] && q[0] <= cd.to[0] && q[1] >= cd.from[1] && q[1] <= cd.to[1] && q[2] >= cd.from[2] && q[2] <= cd.to[2];
};
KB.rotBox = function(cd){
  if(!cd.rot) return [cd.from.slice(), cd.to.slice()];
  var lo = [1e9,1e9,1e9], hi = [-1e9,-1e9,-1e9], a = cd.rot.angle * Math.PI / 180, o = cd.rot.origin, c = Math.cos(a), s = Math.sin(a);
  [0,1].forEach(function(i){ [0,1].forEach(function(j){ [0,1].forEach(function(k){
    var d = [(i?cd.to:cd.from)[0]-o[0], (j?cd.to:cd.from)[1]-o[1], (k?cd.to:cd.from)[2]-o[2]];
    if(cd.rot.axis === 'x') d = [d[0], d[1]*c - d[2]*s, d[1]*s + d[2]*c];
    else if(cd.rot.axis === 'y') d = [d[0]*c + d[2]*s, d[1], -d[0]*s + d[2]*c];
    else d = [d[0]*c - d[1]*s, d[0]*s + d[1]*c, d[2]];
    for(var m = 0; m < 3; m++){ lo[m] = Math.min(lo[m], d[m]+o[m]); hi[m] = Math.max(hi[m], d[m]+o[m]); }
  }); }); });
  return [lo, hi];
};
KB.elementJson = function(cd, d, keys){
  var r4 = function(v){ return Math.round(v * 10000) / 10000; };
  var e = {from: cd.from.map(function(v, i){ return r4(v - d[i]); }), to: cd.to.map(function(v, i){ return r4(v - d[i]); }), faces: {}};
  if(cd.rot) e.rotation = {angle: cd.rot.angle, axis: cd.rot.axis, origin: cd.rot.origin.map(function(v, i){ return r4(v - d[i]); })};
  // « Émission de lumière » du cube dans Blockbench : faces éclairées par elles-mêmes (NeoForge 21.1 lit neoforge_data, pas light_emission)
  if(cd.light > 0) e.neoforge_data = {block_light: cd.light, sky_light: cd.light, ambient_occlusion: false};
  Object.keys(cd.faces).forEach(function(dir){
    var fc = cd.faces[dir], nm = fc.tex.name.replace(/\.png$/, '');
    if(!(nm in keys)) keys[nm] = String(Object.keys(keys).length);
    e.faces[dir] = {uv: fc.uv.map(r4), texture: '#' + keys[nm]};
    if(fc.rotation) e.faces[dir].rotation = fc.rotation;
  });
  return Object.keys(e.faces).length ? e : null;
};
KB.texturesJson = function(keys){
  var tx = {};
  Object.keys(keys).forEach(function(nm){ var t = Texture.all.filter(function(x){ return x.name === nm + '.png'; })[0]; tx[keys[nm]] = 'interregne:' + (t && t.kb_folder || 'block') + '/' + nm; });
  var first = Object.keys(keys)[0];
  if(first !== undefined) tx.particle = tx[keys[first]];
  return tx;
};
KB.saveGeant = function(id, opts){
  opts = opts || {};
  KB.legalize();
  var p = KB.geantPiece(id), L = p.taille[0], H = p.taille[1], D = p.taille[2], T = p.tuile;
  var cubes = Cube.all.filter(function(c){ return c.export !== false; }).map(KB.cubeData);
  var warn = [];
  cubes.forEach(function(cd){
    var b = KB.rotBox(cd);
    if(b[0][0] < -0.01 || b[0][1] < -0.01 || b[0][2] < -0.01 || b[1][0] > L*16+0.01 || b[1][1] > H*16+0.01 || b[1][2] > D*16+0.01) warn.push(cd.name + ' sort de la boîte de la pièce');
  });
  // cellules occupées : au moins un quart du volume couvert (échantillons tous les 2 px)
  var cells = [], occ = {};
  for(var z = 0; z < D; z++) for(var y = 0; y < H; y++) for(var x = 0; x < L; x++){
    var nearby = cubes.filter(function(cd){ var b = KB.rotBox(cd); return b[1][0] > x*16 && b[0][0] < x*16+16 && b[1][1] > y*16 && b[0][1] < y*16+16 && b[1][2] > z*16 && b[0][2] < z*16+16; });
    if(!nearby.length) continue;
    var n = 0;
    for(var i = 1; i < 16; i += 2) for(var j = 1; j < 16; j += 2) for(var k = 1; k < 16; k += 2){
      var pt = [x*16+i, y*16+j, z*16+k];
      for(var m = 0; m < nearby.length; m++){ if(KB.inside(nearby[m], pt)){ n++; break; } }
    }
    if(n >= 128){ cells.push([x, y, z]); occ[x+','+y+','+z] = 1; }
  }
  var used = {};
  cells.forEach(function(c){ used[p.part(c[0], c[1], c[2])] = 1; });
  // morceaux : recoupés à chaque bloc (uv du bloc) ou à chaque tuile (uv gardées) ; les cubes tournés restent entiers
  var pieces = [];
  cubes.forEach(function(cd){
    if(cd.rot){ pieces.push(cd); return; }
    var step = cd.own ? T * 16 : 16;
    for(var x0 = Math.floor(cd.from[0] / step) * step; x0 < cd.to[0]; x0 += step)
      for(var y0 = Math.floor(cd.from[1] / step) * step; y0 < cd.to[1]; y0 += step)
        for(var z0 = Math.floor(cd.from[2] / step) * step; z0 < cd.to[2]; z0 += step){
          var c = KB.clip(cd, [x0, y0, z0], [x0+step, y0+step, z0+step], !cd.own);
          if(c) pieces.push(c);
        }
  });
  var tiles = {}, lost = {};
  pieces.forEach(function(pc){
    var b = KB.rotBox(pc), cell = [0,1,2].map(function(i){ return Math.min(Math.max(Math.floor((b[0][i] + b[1][i]) / 32), 0), p.taille[i] - 1); });
    var part = p.part(cell[0], cell[1], cell[2]);
    if(!used[part]){ lost[part] = 1; return; }
    (tiles[part] = tiles[part] || []).push(pc);
  });
  fs.readdirSync(KB.ASSETS + '/models/block').filter(function(f){ return f.indexOf(id + '_t') === 0 && /_t\d+\.json$/.test(f); })
    .forEach(function(f){ fs.unlinkSync(KB.ASSETS + '/models/block/' + f); });
  var formes = {}, parts = Object.keys(used).map(Number).sort(function(a, b){ return a - b; });
  parts.forEach(function(part){
    var a = p.ancre(part), d = [a[0]*16, a[1]*16, a[2]*16], keys = {}, els = [];
    (tiles[part] || []).forEach(function(pc){
      var e = KB.elementJson(pc, d, keys);
      if(!e) return;
      e.from.concat(e.to).forEach(function(v){ if(v < -16 || v > 32) throw new Error(id + ' tuile ' + part + ' : ' + pc.name + ' sort de -16..32'); });
      els.push(e);
    });
    var m = {textures: KB.texturesJson(keys), elements: els};
    if(opts.render_type) m.render_type = opts.render_type;
    KB.writeModel(id + '_t' + part, m);
    if(occ[a.join(',')]){
      var lo = [16,16,16], hi = [0,0,0];
      (tiles[part] || []).forEach(function(pc){
        var b = KB.rotBox(pc);
        for(var i = 0; i < 3; i++){ lo[i] = Math.min(lo[i], Math.max(0, b[0][i] - d[i])); hi[i] = Math.max(hi[i], Math.min(16, b[1][i] - d[i])); }
      });
      var box = [Math.floor(lo[0]), Math.floor(lo[1]), Math.floor(lo[2]), Math.ceil(hi[0]), Math.ceil(hi[1]), Math.ceil(hi[2])];
      formes[part] = (box[0] < box[3] && box[1] < box[4] && box[2] < box[5]) ? box : [0,0,0,16,16,16];
    }
  });
  // modèle d'item : la pièce entière réduite à un bloc, centrée
  var s = 1 / Math.max(L, H, D), keys = {}, els = [], off = [(16 - L*16*s) / 2, 0, (16 - D*16*s) / 2];
  cubes.forEach(function(cd){
    var sc = {name: cd.name, from: cd.from.map(function(v, i){ return v*s + off[i]; }), to: cd.to.map(function(v, i){ return v*s + off[i]; }), faces: {}, rot: null, light: cd.light};
    if(cd.rot) sc.rot = {axis: cd.rot.axis, angle: cd.rot.angle, origin: cd.rot.origin.map(function(v, i){ return v*s + off[i]; })};
    Object.keys(cd.faces).forEach(function(dir){ sc.faces[dir] = {uv: cd.own ? cd.faces[dir].uv : [0,0,16,16], tex: cd.faces[dir].tex, rotation: cd.faces[dir].rotation}; });
    var e = KB.elementJson(sc, [0,0,0], keys);
    if(e) els.push(e);
  });
  var item = {parent: 'minecraft:block/block', textures: KB.texturesJson(keys), elements: els};
  if(opts.render_type) item.render_type = opts.render_type;
  KB.writeModel(id + '_objet', item);
  // geants_cellules.json : une ligne par pièce
  var file = KB.DATA + '/geants_cellules.json', all = {};
  try { all = JSON.parse(fs.readFileSync(file, 'utf8')).pieces || {}; } catch(e){}
  all[id] = {cellules: cells, tuiles: parts, formes: formes};
  var ids = Object.keys(all).sort();
  var txt = '{\n  "_doc": "Écrit par kb.js (KB.saveGeant) à l\'export de chaque pièce géante, ne pas retoucher à la main. cellules : cellules [x, y, z] du modèle couvertes au moins au quart par ses cubes ; tuiles : parts dessinées (modèles <id>_t<part>) ; formes : boîte de collision de la tuile dans sa cellule d\'ancrage, en pixels, repère du modèle (absente si l\'ancre est vide).",\n  "pieces": {\n'
    + ids.map(function(k){ return '    ' + JSON.stringify(k) + ': ' + JSON.stringify(all[k]); }).join(',\n') + '\n  }\n}\n';
  fs.writeFileSync(file, txt);
  KB.saveSource(id);
  return {id: id, cellules: cells.length, tuiles: parts.length, morceaux: pieces.length, perdues: Object.keys(lost), avertissements: warn, textures: KB.writeTextures()};
};

// Modèle GeckoLib d'un bloc (projet au format bedrock) : géo, animations (fichier vide si aucune), source <id>_geo.bbmodel.
KB.saveGeo = function(id){
  var geo = Codecs.bedrock.compile({raw:true});
  geo = typeof geo === 'string' ? JSON.parse(geo) : geo;
  (geo['minecraft:geometry'] || []).forEach(function(g){ g.description.identifier = 'geometry.' + id; });
  fs.mkdirSync(KB.ASSETS + '/geo/block', {recursive:true});
  fs.writeFileSync(KB.ASSETS + '/geo/block/' + id + '.geo.json', JSON.stringify(geo, null, 2));
  var anim = (Animation.all && Animation.all.length) ? Animator.buildFile() : {format_version: '1.8.0', animations: {}};
  fs.mkdirSync(KB.ASSETS + '/animations/block', {recursive:true});
  fs.writeFileSync(KB.ASSETS + '/animations/block/' + id + '.animation.json', JSON.stringify(anim, null, 2));
  KB.saveSource(id + '_geo');
  return {geo: id, animations: Object.keys(anim.animations || {}), textures: KB.writeTextures()};
};
window.KB = KB;
return 'ok';
})()
