// Cité, retouches n° 1 : les deux nouveaux PNJ du stand de tir fermé et des Entrepôts de la Couronne. Exécuté DANS Blockbench
// (risky_eval) après kb.js, peintre.js et vendeurs.js. Chaque peau part du projet « Minecraft Skin » du maître archer (même patron,
// mêmes réglages), reçoit les pixels de PEINTRE et est enregistrée en .bbmodel + PNG ici et dans textures/entity/vendeur/.
(function () {
  var fs = require('fs');
  var r = PEINTRE.rgb;
  var CLAIRE = r('#f0c7a3'), HALEE = r('#d9a477'), OR = r('#e3c05a');
  var V = {};
  // Maître du jeu de tir : forain jovial, gilet rouge et chemise crème, aux couleurs de la cible du stand.
  V.maitre_du_tir = { peau: HALEE, joues: r('#e08a7a'), cheveux: r('#c8622a'), coiffure: 'court', barbe: [r('#c8622a'), 'moustache'],
    yeux: r('#3a5a8a'), tunique: r('#f2ead6'), gilet: r('#c8302c'), boutons_gilet: OR, pantalon: r('#3a2e26'), bottes: r('#2a1d14'),
    ceinture: r('#5b3b22'), boucle: OR, col: r('#c8302c'), poignets: r('#c8302c'), coiffe: ['plume', r('#c8302c'), r('#8a1e1a')] };
  // Commis des Entrepôts : tunique bleu royal et col d'or comme l'enseigne, tablier de cuir de manutentionnaire.
  V.commis_entrepots = { peau: CLAIRE, cheveux: r('#3a2a1e'), coiffure: 'court', yeux: r('#4a3a2a'), tunique: r('#2a4a7a'),
    pantalon: r('#4a3a2a'), bottes: r('#2a1d14'), tablier: r('#8a6a42'), poches: true, manches_roulees: true, ceinture: r('#3a2a1a'),
    col: r('#e3c05a'), coiffe: ['casquette', r('#2a4a7a'), r('#e3c05a')] };

  var D = KB.ROOT + '/art/cite-vendeurs/', SKINS = KB.ASSETS + '/textures/entity/vendeur/';
  window.PEAUX_RETOUCHES = function () {
    var out = [];
    Object.keys(V).forEach(function (id) {
      var buf = new PEINTRE.Perso(V[id]).dessiner();
      var c = document.createElement('canvas'); c.width = 64; c.height = 64;
      c.getContext('2d').putImageData(new ImageData(buf, 64, 64), 0, 0);
      var url = c.toDataURL('image/png');
      var bb = JSON.parse(fs.readFileSync(D + 'maitre_archer.bbmodel', 'utf8'));
      bb.name = id;
      bb.textures[0].name = id + '.png';
      bb.textures[0].uuid = guid();
      bb.textures[0].source = url;
      fs.writeFileSync(D + id + '.bbmodel', JSON.stringify(bb));
      var png = Buffer.from(url.split(',')[1], 'base64');
      fs.writeFileSync(D + id + '.png', png);
      fs.writeFileSync(SKINS + id + '.png', png);
      Codecs.project.load(bb, {path: D + id + '.bbmodel'});
      out.push(id);
    });
    return out;
  };
  return Object.keys(V);
})();
