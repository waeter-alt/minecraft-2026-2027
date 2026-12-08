// Pinceau des skins de la cité, exécuté DANS Blockbench (risky_eval) : il pose les pixels sur le canevas d'une texture
// Blockbench, un personnage à la fois, à partir des fiches de vendeurs.js. Rien n'est écrit hors de Blockbench par ce
// fichier : les PNG exportés et les .bbmodel sont produits par Blockbench lui-même.
// Patron : joueur à bras larges, 64 x 64. Chaque boîte a six faces (haut, bas, droite, face, gauche, dos).
(function () {
  function rgb(h) {
    h = h.replace('#', '');
    return [parseInt(h.slice(0, 2), 16), parseInt(h.slice(2, 4), 16), parseInt(h.slice(4, 6), 16), 255];
  }
  function ombre(c, f) {
    var cl = function (v) { return Math.max(0, Math.min(255, Math.floor(v * f))); };
    return [cl(c[0]), cl(c[1]), cl(c[2]), 255];
  }
  var OR = rgb('#e3c05a');

  function Boite(buf, u, v, w, h, d) {
    this.buf = buf; this.w = w; this.h = h; this.d = d;
    this.faces = {
      haut: [u + d, v, w, d], bas: [u + d + w, v, w, d],
      droite: [u, v + d, d, h], face: [u + d, v + d, w, h],
      gauche: [u + d + w, v + d, d, h], dos: [u + 2 * d + w, v + d, w, h]
    };
  }
  Boite.prototype.pose = function (face, x, y, c) {
    var f = this.faces[face];
    if (!c || x < 0 || y < 0 || x >= f[2] || y >= f[3]) return;
    var i = ((f[1] + y) * 64 + (f[0] + x)) * 4;
    this.buf[i] = c[0]; this.buf[i + 1] = c[1]; this.buf[i + 2] = c[2]; this.buf[i + 3] = c[3];
  };
  Boite.prototype.rect = function (face, xa, ya, xb, yb, c) {
    for (var y = ya; y <= yb; y++) for (var x = xa; x <= xb; x++) this.pose(face, x, y, c);
  };
  Boite.prototype.tout = function (c) {
    for (var f in this.faces) this.rect(f, 0, 0, this.faces[f][2] - 1, this.faces[f][3] - 1, c);
  };
  var COTES = ['droite', 'face', 'gauche', 'dos'];

  var EMBLEMES = {
    croissant: function (p) {
      var c = p.corps, j = rgb('#f2cb4a');
      [[2,4],[3,3],[4,3],[5,4],[2,5],[2,6],[3,7],[4,7],[5,6]].forEach(function (q) { c.pose('face', q[0], q[1], j); });
    },
    etoiles: function (p) {
      var c = p.corps, o = rgb('#ffe27a');
      [[2,3],[5,5],[3,8],[4,2],[1,6]].forEach(function (q) { c.pose('face', q[0], q[1], o); });
      [[2,2],[1,3],[3,3],[2,4]].forEach(function (q) { c.pose('face', q[0], q[1], ombre(o, 0.75)); });
    },
    runes: function (p) {
      var c = p.corps, cy = rgb('#7fe8f2');
      [[2,3],[2,4],[3,4],[5,3],[5,5],[4,6],[3,7],[3,8],[5,8],[2,9]].forEach(function (q) { c.pose('face', q[0], q[1], cy); });
      for (var x = 1; x < 7; x++) if (x % 2) c.pose('face', x, 11, cy);
    },
    balance: function (p) {
      var c = p.corps;
      [[3,3],[4,3],[3,4],[4,4],[1,5],[2,5],[5,5],[6,5],[1,6],[6,6],[1,7],[6,7]].forEach(function (q) { c.pose('face', q[0], q[1], OR); });
    },
    enclume: function (p) {
      var c = p.corps, a = rgb('#9aa3ad');
      [[2,5],[3,5],[4,5],[5,5],[3,6],[4,6],[3,7],[4,7],[2,8],[3,8],[4,8],[5,8]].forEach(function (q) { c.pose('face', q[0], q[1], a); });
    },
    rayures: function (p) {
      var c = p.corps;
      for (var y = 1; y < 12; y++) [1, 3, 5].forEach(function (x) { c.pose('face', x, y, rgb('#f6efe0')); });
    },
    vestes: function (p) {
      var c = p.corps;
      [3, 4].forEach(function (x) { c.rect('face', x, 2, x, 7, rgb('#f6efe0')); });
      [2, 4, 6].forEach(function (y) { c.pose('face', 2, y, OR); c.pose('face', 5, y, OR); });
    },
    tabard: function (p) {
      var c = p.corps, rouge = rgb('#b5322e'), bleu = rgb('#2c4a8a');
      for (var y = 0; y < 12; y++) for (var x = 0; x < 8; x++) c.pose('face', x, y, x < 4 ? rouge : bleu);
      [0, 7].forEach(function (x) { c.rect('face', x, 0, x, 11, ombre(x < 4 ? rouge : bleu, 0.78)); });
      for (var y2 = 0; y2 < 12; y2++) { c.pose('face', 3, y2, ombre(rouge, 0.9)); c.pose('face', 4, y2, ombre(bleu, 0.9)); }
      [[2,4],[3,3],[4,3],[5,4],[2,5],[2,6],[3,7],[4,7],[5,6]].forEach(function (q) { c.pose('face', q[0], q[1], rgb('#f2cb4a')); });
      c.rect('face', 0, 11, 7, 11, rgb('#f2cb4a'));
    },
    cartes: function (p) {
      var c = p.corps, bl = rgb('#f6efe0'), ro = rgb('#c9252f');
      [[2,3],[3,3],[2,4],[3,4]].forEach(function (q) { c.pose('face', q[0], q[1], bl); });
      [[4,5],[5,5],[4,6],[5,6]].forEach(function (q) { c.pose('face', q[0], q[1], bl); });
      c.pose('face', 2, 3, ro); c.pose('face', 5, 6, rgb('#15110e'));
      [[2,9],[3,9],[4,9],[5,9]].forEach(function (q) { c.pose('face', q[0], q[1], OR); });
    },
    marteau: function (p) {
      var c = p.corps, a = rgb('#cfd3da'), b = rgb('#8a5a2a');
      [[2,3],[3,3],[4,3],[5,3],[2,4],[3,4],[4,4],[5,4]].forEach(function (q) { c.pose('face', q[0], q[1], a); });
      [[3,5],[4,5],[3,6],[4,6],[3,7],[4,7],[3,8],[4,8]].forEach(function (q) { c.pose('face', q[0], q[1], b); });
    },
    fer_cheval: function (p) {
      var c = p.corps, a = rgb('#cfd3da');
      [[2,3],[2,4],[2,5],[3,6],[4,6],[5,5],[5,4],[5,3]].forEach(function (q) { c.pose('face', q[0], q[1], a); });
    },
    arc: function (p) {
      var c = p.corps, b = rgb('#8a5a2a'), f = rgb('#f6efe0');
      [[2,2],[3,3],[3,4],[3,5],[3,6],[2,7],[2,8]].forEach(function (q) { c.pose('face', q[0], q[1], b); });
      for (var y = 2; y < 9; y++) c.pose('face', 4, y, f);
    },
    portail: function (p) {
      var c = p.corps, v = rgb('#a77be8'), v2 = rgb('#d9c4ff');
      [[2,3],[3,2],[4,2],[5,3],[2,4],[5,4],[2,5],[5,5],[2,6],[5,6],[2,7],[5,7]].forEach(function (q) { c.pose('face', q[0], q[1], v); });
      c.pose('face', 3, 5, v2); c.pose('face', 4, 4, v2); c.pose('face', 3, 6, v2); c.pose('face', 4, 7, v2);
    },
    marteau_vente: function (p) {
      var c = p.corps, b = rgb('#8a5a2a'), t = rgb('#c9a43f');
      [[2,3],[3,3],[4,3],[2,4],[3,4],[4,4]].forEach(function (q) { c.pose('face', q[0], q[1], t); });
      [[4,5],[5,6],[5,7],[6,8]].forEach(function (q) { c.pose('face', q[0], q[1], b); });
    },
    croix: function (p) {
      var c = p.corps, o = rgb('#e3c05a');
      c.rect('face', 3, 2, 4, 9, o); c.rect('face', 1, 4, 6, 5, o);
    },
    losanges: function (p) {
      var c = p.corps, a = rgb('#e8c860');
      [[3,3],[4,3],[2,4],[5,4],[3,5],[4,5],[3,8],[4,8],[2,9],[5,9],[3,10],[4,10]].forEach(function (q) { c.pose('face', q[0], q[1], a); });
    },
    lyre: function (p) {
      var c = p.corps, a = rgb('#f0d34a');
      [[2,3],[2,4],[2,5],[3,6],[4,6],[5,5],[5,4],[5,3],[3,7],[4,7]].forEach(function (q) { c.pose('face', q[0], q[1], a); });
      c.rect('face', 3, 3, 4, 5, rgb('#7a2a1a'));
    },
    heraut: function (p) {
      var c = p.corps, rouge = rgb('#a01c1c'), o = rgb('#e3c05a');
      c.rect('face', 1, 1, 6, 11, rouge);
      c.rect('face', 0, 0, 0, 11, ombre(rouge, 0.78)); c.rect('face', 7, 0, 7, 11, ombre(rouge, 0.78));
      [[3,3],[4,3],[2,4],[5,4],[2,5],[2,6],[3,7],[4,7],[5,6]].forEach(function (q) { c.pose('face', q[0], q[1], o); });
      c.rect('face', 0, 11, 7, 11, o);
    },
    cotte: function (p) {
      var c = p.corps, m = rgb('#aeb4be'), m2 = rgb('#8c929c');
      for (var y = 1; y < 12; y++) for (var x = 1; x < 7; x++) c.pose('face', x, y, ((x + y) % 2) ? m : m2);
      c.rect('face', 0, 1, 0, 11, rgb('#7b818b')); c.rect('face', 7, 1, 7, 11, rgb('#7b818b'));
    }
  };

  function Perso(spec) {
    this.s = spec;
    this.buf = new Uint8ClampedArray(64 * 64 * 4);
    var b = this.buf;
    this.tete = new Boite(b, 0, 0, 8, 8, 8);
    this.chapeau = new Boite(b, 32, 0, 8, 8, 8);
    this.corps = new Boite(b, 16, 16, 8, 12, 4);
    this.veste = new Boite(b, 16, 32, 8, 12, 4);
    this.bras_d = new Boite(b, 40, 16, 4, 12, 4);
    this.manche_d = new Boite(b, 40, 32, 4, 12, 4);
    this.bras_g = new Boite(b, 32, 48, 4, 12, 4);
    this.manche_g = new Boite(b, 48, 48, 4, 12, 4);
    this.jambe_d = new Boite(b, 0, 16, 4, 12, 4);
    this.pantalon_d = new Boite(b, 0, 32, 4, 12, 4);
    this.jambe_g = new Boite(b, 16, 48, 4, 12, 4);
    this.pantalon_g = new Boite(b, 0, 48, 4, 12, 4);
  }

  Perso.prototype.visage = function () {
    var s = this.s, peau = s.peau, t = this.tete;
    t.tout(peau);
    t.rect('bas', 0, 0, 7, 7, ombre(peau, 0.8));
    t.pose('face', 3, 4, ombre(peau, 0.92)); t.pose('face', 4, 4, ombre(peau, 0.92));
    if (s.joues) [1, 6].forEach(function (x) { t.pose('face', x, 5, s.joues); });
    var iris = s.yeux || rgb('#3b5b8c');
    [1, 5].forEach(function (x) {
      t.pose('face', x, 3, rgb('#f4f4f4')); t.pose('face', x + 1, 3, iris);
      t.pose('face', x, 4, ombre(peau, 0.85)); t.pose('face', x + 1, 4, ombre(peau, 0.85));
    });
    var brow = s.sourcils || s.cheveux;
    [1, 2, 5, 6].forEach(function (x) { t.pose('face', x, 2, brow); });
    t.pose('face', 3, 6, ombre(peau, 0.62)); t.pose('face', 4, 6, ombre(peau, 0.62));
    t.pose('droite', 3, 4, ombre(peau, 0.88)); t.pose('gauche', 0, 4, ombre(peau, 0.88));
    this.cheveux(); this.barbe(); this.lunettes();
  };

  Perso.prototype.cheveux = function () {
    var s = this.s, c = s.cheveux, style = s.coiffure || 'court', t = this.tete, c2 = ombre(c, 0.8), i;
    if (style === 'chauve') {
      ['droite', 'gauche', 'dos'].forEach(function (f) {
        t.rect(f, 0, 0, t.faces[f][2] - 1, f !== 'dos' ? 1 : 2, s.peau);
        t.rect(f, 0, 2, t.faces[f][2] - 1, 3, c);
      });
      t.rect('haut', 0, 0, 7, 7, ombre(s.peau, 1.05));
      [[1,1],[3,2],[6,2],[5,5]].forEach(function (q) { t.pose('haut', q[0], q[1], ombre(s.peau, 0.95)); });
      return;
    }
    if (style === 'long') {
      t.rect('haut', 0, 0, 7, 7, c); t.rect('face', 0, 0, 7, 1, c);
      t.rect('face', 0, 2, 0, 5, c); t.rect('face', 7, 2, 7, 5, c);
      ['droite', 'gauche', 'dos'].forEach(function (f) { t.rect(f, 0, 0, t.faces[f][2] - 1, 7, c); });
      [[2,0],[5,1],[3,1]].forEach(function (q) { t.pose('face', q[0], q[1], c2); });
      return;
    }
    if (style === 'mi_long') {
      t.rect('haut', 0, 0, 7, 7, c); t.rect('face', 0, 0, 7, 1, c);
      t.pose('face', 0, 2, c); t.pose('face', 7, 2, c);
      ['droite', 'gauche', 'dos'].forEach(function (f) { t.rect(f, 0, 0, t.faces[f][2] - 1, 5, c); });
      t.pose('face', 3, 1, c2);
      return;
    }
    if (style === 'gomina') {
      t.rect('haut', 0, 0, 7, 7, c); t.rect('face', 0, 0, 7, 1, c);
      t.rect('face', 0, 2, 0, 3, c); t.rect('face', 7, 2, 7, 3, c);
      ['droite', 'gauche', 'dos'].forEach(function (f) { t.rect(f, 0, 0, t.faces[f][2] - 1, 3, c); });
      for (i = 1; i < 7; i++) t.pose('face', i, 1, i % 2 ? ombre(c, 1.5) : c);
      return;
    }
    if (style === 'queue') {
      t.rect('haut', 0, 0, 7, 7, c); t.rect('face', 0, 0, 7, 1, c);
      t.pose('face', 0, 2, c); t.pose('face', 7, 2, c);
      ['droite', 'gauche'].forEach(function (f) { t.rect(f, 0, 0, t.faces[f][2] - 1, 3, c); });
      t.rect('dos', 0, 0, 7, 9, c);
      for (i = 0; i < 8; i += 2) t.pose('dos', i, 6, c2);
      return;
    }
    t.rect('haut', 0, 0, 7, 7, c); t.rect('face', 0, 0, 7, 1, c);
    t.pose('face', 0, 2, c); t.pose('face', 7, 2, c);
    ['droite', 'gauche', 'dos'].forEach(function (f) { t.rect(f, 0, 0, t.faces[f][2] - 1, 3, c); });
    t.rect('dos', 0, 4, 7, 4, c);
    [[1,0],[4,1],[6,0]].forEach(function (q) { t.pose('face', q[0], q[1], c2); });
    if (style === 'ebouriffe') {
      [[2,2],[5,2]].forEach(function (q) { t.pose('face', q[0], q[1], c); });
      t.pose('haut', 2, 3, ombre(c, 1.25)); t.pose('haut', 5, 5, ombre(c, 1.25));
    }
  };

  Perso.prototype.barbe = function () {
    var s = this.s;
    if (!s.barbe) return;
    var c = s.barbe[0], forme = s.barbe[1], t = this.tete, c2 = ombre(c, 0.8), bouche = ombre(s.peau, 0.62);
    if (forme === 'moustache' || forme === 'moustache_fine') {
      t.rect('face', 2, 5, 5, 5, c);
      if (forme === 'moustache') { t.pose('face', 1, 5, c); t.pose('face', 6, 5, c); t.pose('face', 1, 6, c); t.pose('face', 6, 6, c); }
      t.pose('face', 3, 6, bouche); t.pose('face', 4, 6, bouche);
    } else if (forme === 'bouc') {
      t.rect('face', 2, 5, 5, 5, c); t.rect('face', 3, 6, 4, 7, c);
      t.pose('face', 3, 6, bouche); t.pose('face', 4, 6, bouche);
    } else {
      t.rect('face', 0, 4, 0, 7, c); t.rect('face', 7, 4, 7, 7, c);
      t.rect('face', 1, 5, 6, 5, c); t.rect('face', 1, 7, 6, 7, c);
      [1, 2, 5, 6].forEach(function (x) { t.pose('face', x, 6, c); });
      t.pose('face', 3, 6, bouche); t.pose('face', 4, 6, bouche);
      t.rect('droite', 0, 4, t.faces.droite[2] - 1, 7, c); t.rect('gauche', 0, 4, t.faces.gauche[2] - 1, 7, c);
      t.rect('bas', 0, 0, 7, 3, c);
      if (forme === 'longue') { t.pose('face', 3, 7, c2); t.pose('face', 4, 7, c2); }
    }
  };

  Perso.prototype.lunettes = function () {
    var g = this.s.lunettes, t = this.tete, x, x0;
    if (!g) return;
    var kind = g[0], color = g[1];
    if (kind === 'rondes') {
      [1, 5].forEach(function (a) {
        [a, a + 1].forEach(function (xx) { t.pose('face', xx, 2, color); t.pose('face', xx, 5, color); });
        var lat = a === 1 ? 0 : a + 2;
        t.pose('face', lat, 3, color); t.pose('face', lat, 4, color);
      });
      t.pose('face', 3, 3, color); t.pose('face', 4, 3, color);
    } else if (kind === 'monocle') {
      for (x = 4; x < 8; x++) { t.pose('face', x, 2, color); t.pose('face', x, 5, color); }
      t.pose('face', 4, 3, color); t.pose('face', 4, 4, color); t.pose('face', 7, 3, color); t.pose('face', 7, 4, color);
      t.pose('gauche', 0, 5, color); t.pose('gauche', 0, 6, color);
    }
  };

  Perso.prototype.coiffe = function () {
    var h = this.s.coiffe;
    if (!h) return;
    var kind = h[0], c = h[1], c2 = h[2], o = this.chapeau, i;
    function tour(f, ya, yb, col) { o.rect(f, 0, ya, o.faces[f][2] - 1, yb, col); }
    if (kind === 'sorcier') {
      o.rect('haut', 0, 0, 7, 7, c);
      COTES.forEach(function (f) { tour(f, 0, 1, c); });
      o.rect('face', 0, 2, 7, 2, c2); o.rect('droite', 0, 2, 7, 2, c2); o.rect('gauche', 0, 2, 7, 2, c2); o.rect('dos', 0, 2, 7, 2, c2);
      o.pose('face', 3, 1, rgb('#ffe27a')); o.pose('face', 4, 0, rgb('#ffe27a')); o.pose('face', 2, 0, ombre(c, 1.4));
      o.rect('dos', 1, 3, 6, 4, c);
    } else if (kind === 'capuche') {
      o.rect('haut', 0, 0, 7, 7, c);
      ['droite', 'gauche'].forEach(function (f) { tour(f, 0, 7, c); });
      o.rect('dos', 0, 0, 7, 7, c); o.rect('face', 0, 0, 7, 1, c);
      o.rect('face', 0, 2, 0, 5, c); o.rect('face', 7, 2, 7, 5, c);
      o.pose('face', 0, 1, ombre(c, 0.8)); o.pose('face', 7, 1, ombre(c, 0.8));
      if (c2) o.rect('face', 1, 1, 6, 1, c2);
    } else if (kind === 'casquette') {
      o.rect('haut', 0, 0, 7, 7, c);
      ['droite', 'gauche', 'dos'].forEach(function (f) { tour(f, 0, 2, c); });
      o.rect('face', 0, 0, 7, 1, c); o.rect('face', 0, 2, 7, 2, c2); o.rect('bas', 1, 7, 6, 7, c2);
    } else if (kind === 'turban') {
      o.rect('haut', 0, 0, 7, 7, c);
      COTES.forEach(function (f) {
        tour(f, 0, 2, c);
        for (var x = 0; x < o.faces[f][2]; x++) o.pose(f, x, (x + ((f === 'face' || f === 'dos') ? 0 : 1)) % 2 === 0 ? 1 : 2, c2);
      });
      var t = rgb('#2fb4a8');
      o.pose('face', 3, 2, t); o.pose('face', 4, 2, t); o.pose('face', 3, 3, t); o.pose('face', 4, 3, t);
      o.pose('face', 3, 1, rgb('#ffe27a')); o.pose('face', 4, 1, rgb('#ffe27a'));
    } else if (kind === 'tricorne') {
      o.rect('haut', 0, 0, 7, 7, c); o.rect('haut', 0, 0, 7, 0, c2); o.rect('haut', 0, 7, 7, 7, c2);
      COTES.forEach(function (f) { tour(f, 0, 1, c); tour(f, 2, 2, c2); });
      [[1,0],[2,0],[3,0],[2,1]].forEach(function (q) { o.pose('gauche', q[0], q[1], q[0] === 3 ? rgb('#f26a6a') : rgb('#d83a3a')); });
      o.pose('face', 0, 3, c2); o.pose('face', 7, 3, c2);
    } else if (kind === 'melon') {
      o.rect('haut', 0, 0, 7, 7, c);
      COTES.forEach(function (f) { tour(f, 0, 1, c); tour(f, 2, 2, c2); });
    } else if (kind === 'large') {
      o.rect('haut', 0, 0, 7, 7, c);
      COTES.forEach(function (f) { tour(f, 0, 1, c); tour(f, 2, 2, c2); });
      o.pose('face', 6, 0, rgb('#d83a3a')); o.pose('face', 6, 1, rgb('#f0d34a'));
      o.rect('bas', 0, 0, 7, 0, ombre(c, 0.7));
    } else if (kind === 'paille') {
      o.rect('haut', 0, 0, 7, 7, c);
      COTES.forEach(function (f) { tour(f, 0, 2, c); tour(f, 2, 2, c2); });
      for (i = 0; i < 8; i += 2) o.pose('haut', i, 3, ombre(c, 0.88));
      o.rect('bas', 0, 0, 7, 0, ombre(c, 0.7));
    } else if (kind === 'bandeau') {
      COTES.forEach(function (f) { tour(f, 1, 1, c); });
      o.pose('dos', 6, 2, c); o.pose('dos', 6, 3, c); o.pose('dos', 7, 3, c2);
    } else if (kind === 'heaume') {
      o.rect('haut', 0, 0, 7, 7, c);
      COTES.forEach(function (f) { tour(f, 0, 3, c); tour(f, 3, 3, c2); });
      o.rect('face', 3, 4, 4, 6, c);
      o.rect('haut', 3, 0, 4, 7, c2);
      o.pose('face', 3, 7, ombre(c, 0.8)); o.pose('face', 4, 7, ombre(c, 0.8));
      for (i = 0; i < 8; i += 2) { o.pose('face', i, 2, ombre(c, 1.3)); }
    } else if (kind === 'bonnet') {
      o.rect('haut', 0, 0, 7, 7, c);
      COTES.forEach(function (f) { tour(f, 0, 1, c); tour(f, 2, 2, c2); });
    } else if (kind === 'plume') {
      o.rect('haut', 0, 0, 7, 7, c);
      COTES.forEach(function (f) { tour(f, 0, 1, c); tour(f, 2, 2, c2); });
      [[5,0],[6,0],[6,1],[7,1]].forEach(function (q) { o.pose('droite', q[0], q[1], rgb('#e8e8ee')); });
      o.pose('face', 6, 0, rgb('#d83a3a')); o.pose('face', 7, 0, rgb('#f26a6a'));
    } else if (kind === 'perruque') {
      o.rect('haut', 0, 0, 7, 7, c);
      COTES.forEach(function (f) { tour(f, 0, 3, c); });
      ['droite', 'gauche'].forEach(function (f) { tour(f, 4, 6, c); });
      for (i = 0; i < 8; i += 2) { o.pose('face', i, 3, ombre(c, 0.88)); o.pose('dos', i, 4, ombre(c, 0.88)); }
      o.rect('dos', 0, 4, 7, 7, c);
      o.pose('dos', 3, 8, c2); o.pose('dos', 4, 8, c2);
    } else if (kind === 'calotte') {
      o.rect('haut', 2, 2, 5, 5, c);
      o.rect('face', 2, 0, 5, 0, c); o.rect('dos', 2, 0, 5, 0, c);
      o.rect('droite', 2, 0, 5, 0, c); o.rect('gauche', 2, 0, 5, 0, c);
      o.pose('haut', 3, 3, c2); o.pose('haut', 4, 3, c2); o.pose('haut', 3, 4, c2); o.pose('haut', 4, 4, c2);
    } else if (kind === 'visiere') {
      o.rect('haut', 0, 0, 7, 7, c);
      o.rect('face', 0, 1, 7, 2, c); o.rect('droite', 0, 1, 7, 1, c); o.rect('gauche', 0, 1, 7, 1, c);
      o.rect('dos', 0, 1, 7, 1, c2);
      o.rect('face', 0, 3, 7, 3, ombre(c, 0.75));
    } else if (kind === 'foulard') {
      o.rect('haut', 0, 0, 7, 7, c);
      COTES.forEach(function (f) { tour(f, 0, 1, c); });
      o.rect('dos', 0, 2, 7, 4, c);
      for (i = 0; i < 8; i += 2) { o.pose('face', i, 1, c2); o.pose('dos', i, 3, c2); }
      o.pose('dos', 3, 5, c); o.pose('dos', 4, 5, c);
    }
  };

  Perso.prototype.tenue = function () {
    var s = this.s, peau = s.peau, t = s.tunique, t2 = ombre(t, 0.78), t3 = ombre(t, 1.18), c = this.corps, self = this;
    c.tout(t);
    ['face', 'dos'].forEach(function (f) { c.rect(f, 0, 0, 0, 11, t2); c.rect(f, 7, 0, 7, 11, t2); });
    c.rect('droite', 3, 0, 3, 11, t2); c.rect('gauche', 0, 0, 0, 11, t2);
    c.rect('dos', 3, 0, 4, 11, ombre(t, 0.9));
    if (!s.plastron) c.rect('face', 3, 2, 4, 8, ombre(t, 0.93));
    var col = s.col || ombre(t, 1.3);
    c.rect('face', 2, 0, 5, 0, ombre(peau, 0.95)); c.rect('face', 3, 1, 4, 1, ombre(peau, 0.9));
    [2, 5, 1, 6].forEach(function (x) { c.pose('face', x, 0, col); });
    c.pose('face', 2, 1, col); c.pose('face', 5, 1, col);
    c.rect('dos', 2, 0, 5, 0, col);
    if (s.ceinture) {
      var b = s.ceinture;
      c.rect('face', 0, 8, 7, 8, b); c.rect('dos', 0, 8, 7, 8, b);
      c.rect('droite', 0, 8, 3, 8, b); c.rect('gauche', 0, 8, 3, 8, b);
      var boucle = s.boucle || OR;
      c.pose('face', 3, 8, boucle); c.pose('face', 4, 8, boucle);
      c.pose('face', 3, 9, ombre(boucle, 0.8)); c.pose('face', 4, 9, ombre(boucle, 0.8));
    }
    if (s.tablier) {
      var a = s.tablier, a2 = ombre(a, 0.85);
      c.rect('face', 1, 3, 6, 11, a); c.rect('face', 1, 3, 1, 11, a2); c.rect('face', 6, 3, 6, 11, a2);
      c.rect('face', 2, 2, 5, 2, a); c.pose('face', 2, 1, a); c.pose('face', 5, 1, a);
      [[2,6],[5,7],[3,10],[4,5]].forEach(function (q) { c.pose('face', q[0], q[1], ombre(a, 0.7)); });
      if (s.poches) { c.rect('face', 2, 8, 5, 9, ombre(a, 0.88)); c.rect('face', 2, 8, 5, 8, ombre(a, 0.7)); }
    }
    if (s.bande) {
      var xs = s.bande[1] === 2 ? [3, 4] : [3];
      xs.forEach(function (x) { c.rect('face', x, 1, x, 11, s.bande[0]); });
    }
    if (s.embleme) EMBLEMES[s.embleme](this);
    var gant = s.gants || peau;
    [[this.bras_d, this.manche_d], [this.bras_g, this.manche_g]].forEach(function (pair) {
      var bras = pair[0];
      bras.tout(t);
      ['face', 'dos'].forEach(function (f) { bras.rect(f, 0, 0, 0, 11, t2); });
      bras.rect('droite', 0, 0, 0, 11, t2);
      if (s.manches_roulees) {
        bras.rect('face', 0, 6, 3, 11, peau); bras.rect('dos', 0, 6, 3, 11, peau);
        bras.rect('droite', 0, 6, 3, 11, ombre(peau, 0.9)); bras.rect('gauche', 0, 6, 3, 11, ombre(peau, 0.9));
        bras.rect('bas', 0, 0, 3, 3, peau);
        ['face', 'dos', 'droite', 'gauche'].forEach(function (f) { bras.rect(f, 0, 5, 3, 5, ombre(t, 1.15)); });
      } else {
        bras.rect('bas', 0, 0, 3, 3, gant);
        var pg = s.poignets || gant;
        ['face', 'dos', 'droite', 'gauche'].forEach(function (f) { bras.rect(f, 0, 10, 3, 11, pg); });
      }
      bras.rect('haut', 0, 0, 3, 3, t3);
      bras.rect('face', 0, 0, 3, 0, ombre(t, 1.12));
    });
    (s.bagues || []).forEach(function (q) { self.bras_d.pose('face', q[1], q[2], q[0]); self.bras_g.pose('face', q[1], q[2], q[0]); });
    var p = s.pantalon, p2 = ombre(p, 0.82), bt = s.bottes;
    [this.jambe_d, this.jambe_g].forEach(function (j) {
      j.tout(p);
      ['face', 'dos'].forEach(function (f) { j.rect(f, 0, 0, 0, 11, p2); });
      j.rect('droite', 0, 0, 0, 11, p2);
      j.rect('bas', 0, 0, 3, 3, ombre(bt, 0.8));
      ['face', 'dos', 'droite', 'gauche'].forEach(function (f) { j.rect(f, 0, 9, 3, 11, bt); j.rect(f, 0, 9, 3, 9, ombre(bt, 1.35)); });
      j.pose('face', 1, 11, ombre(bt, 0.7)); j.pose('face', 2, 11, ombre(bt, 0.7));
    });
    if (s.robe) {
      var r = s.robe, r2 = ombre(r, 0.8), ou = s.ourlet || ombre(r, 1.35);
      [this.pantalon_d, this.pantalon_g].forEach(function (pant) {
        COTES.forEach(function (f) { pant.rect(f, 0, 0, 3, 8, r); pant.rect(f, 0, 0, 0, 8, r2); pant.rect(f, 0, 8, 3, 8, ou); });
        pant.rect('haut', 0, 0, 3, 3, r);
      });
      var vest = this.veste;
      COTES.forEach(function (f) { vest.rect(f, 0, 9, vest.faces[f][2] - 1, 11, r); vest.rect(f, 0, 11, vest.faces[f][2] - 1, 11, ou); });
    }
    if (s.manteau_dos) {
      var sac = s.manteau_dos[0], sac2 = s.manteau_dos[1], v = this.veste;
      v.rect('dos', 0, 1, 7, 9, sac); v.rect('dos', 0, 1, 7, 1, sac2); v.rect('dos', 3, 3, 4, 4, sac2); v.rect('dos', 0, 9, 7, 9, sac2);
      v.rect('droite', 0, 1, 3, 9, sac); v.rect('gauche', 0, 1, 3, 9, sac); v.rect('bas', 0, 0, 7, 3, sac2); v.rect('haut', 0, 0, 7, 3, sac2);
    }
    if (s.bandouliere) {
      var bd = s.bandouliere[0], fi = s.bandouliere[1], i;
      for (i = 0; i < 10; i++) {
        var x = 1 + Math.floor(i * 6 / 9);
        this.veste.pose('face', x, 1 + i, bd);
        if (i % 2 === 0) this.veste.pose('face', x + 1, 1 + i, bd);
      }
      fi.forEach(function (col2, k) {
        var xx = 1 + Math.floor((3 + 2 * k) * 6 / 9);
        self.veste.pose('face', Math.min(6, xx + 1), 4 + 2 * k, col2);
        self.veste.pose('face', Math.min(6, xx + 1), 5 + 2 * k, ombre(col2, 0.8));
      });
    }
    if (s.chaine) {
      [[1,2],[6,2],[2,3],[5,3],[3,4],[4,4],[3,5],[4,5]].forEach(function (q) { self.veste.pose('face', q[0], q[1], s.chaine); });
    }
    if (s.cape) {
      var cp = s.cape, cp2 = ombre(cp, 0.82);
      this.veste.rect('dos', 0, 0, 7, 11, cp);
      this.veste.rect('dos', 0, 0, 0, 11, cp2); this.veste.rect('dos', 7, 0, 7, 11, cp2);
      this.veste.rect('dos', 0, 11, 7, 11, ombre(cp, 0.65));
      this.veste.rect('droite', 0, 0, 3, 2, cp); this.veste.rect('gauche', 0, 0, 3, 2, cp);
      this.veste.rect('haut', 0, 0, 7, 3, cp);
    }
    if (s.bandoulier_carquois) {
      var q1 = s.bandoulier_carquois;
      for (var k = 0; k < 10; k++) this.veste.pose('face', 1 + Math.floor(k * 5 / 9), 1 + k, q1);
      this.veste.rect('dos', 4, 0, 6, 8, ombre(q1, 0.85));
      [[4,0],[5,0],[6,0]].forEach(function (q) { self.veste.pose('dos', q[0], q[1], rgb('#f6efe0')); });
    }
    if (s.plastron_acier) {
      var pl = s.plastron_acier, pl2 = ombre(pl, 0.8);
      this.veste.rect('face', 0, 1, 7, 9, pl); this.veste.rect('face', 0, 1, 0, 9, pl2); this.veste.rect('face', 7, 1, 7, 9, pl2);
      this.veste.rect('face', 3, 1, 4, 9, ombre(pl, 1.15));
      this.veste.rect('dos', 0, 1, 7, 9, pl); this.veste.rect('dos', 0, 1, 0, 9, pl2); this.veste.rect('dos', 7, 1, 7, 9, pl2);
      this.veste.rect('droite', 0, 1, 3, 9, pl2); this.veste.rect('gauche', 0, 1, 3, 9, pl2);
      this.veste.rect('face', 0, 9, 7, 9, ombre(pl, 0.65));
      if (s.plastron_embleme) { this.veste.pose('face', 3, 4, s.plastron_embleme); this.veste.pose('face', 4, 4, s.plastron_embleme); this.veste.pose('face', 3, 5, s.plastron_embleme); this.veste.pose('face', 4, 5, s.plastron_embleme); }
      [this.manche_d, this.manche_g].forEach(function (m) {
        m.rect('haut', 0, 0, 3, 3, pl); ['face', 'dos', 'droite', 'gauche'].forEach(function (f) { m.rect(f, 0, 0, 3, 2, pl); m.rect(f, 0, 2, 3, 2, pl2); });
      });
    }
    if (s.gilet) {
      var g = s.gilet, g2 = ombre(g, 0.8);
      this.veste.rect('face', 0, 1, 2, 9, g); this.veste.rect('face', 5, 1, 7, 9, g);
      this.veste.rect('face', 0, 1, 0, 9, g2); this.veste.rect('face', 7, 1, 7, 9, g2);
      this.veste.rect('dos', 0, 1, 7, 9, g); this.veste.rect('dos', 0, 1, 0, 9, g2); this.veste.rect('dos', 7, 1, 7, 9, g2);
      this.veste.rect('droite', 0, 1, 3, 9, g); this.veste.rect('gauche', 0, 1, 3, 9, g);
      var bt2 = s.boutons_gilet || OR;
      [2, 4, 6, 8].forEach(function (y) { self.veste.pose('face', 2, y, bt2); });
    }
    if (s.noeud) {
      this.corps.pose('face', 3, 1, s.noeud); this.corps.pose('face', 4, 1, s.noeud); this.corps.pose('face', 3, 2, ombre(s.noeud, 0.8)); this.corps.pose('face', 4, 2, ombre(s.noeud, 0.8));
    }
  };

  Perso.prototype.dessiner = function () {
    this.tenue(); this.visage(); this.coiffe();
    return this.buf;
  };

  window.PEINTRE = { rgb: rgb, ombre: ombre, Perso: Perso, EMBLEMES: EMBLEMES };
  return 'peintre ok';
})();
