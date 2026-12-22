// Fiches des personnages de la cité (vendeurs puis figurants), lues par peintre.js dans Blockbench.
(function () {
  var r = PEINTRE.rgb;
  var CLAIRE = r('#f0c7a3'), HALEE = r('#d9a477'), BRUNE = r('#a86f47'), PALE = r('#f5d9c2');
  var OR = r('#e3c05a');
  var V = {};
  V.armurier = { peau: HALEE, cheveux: r('#2c211b'), coiffure: 'court', barbe: [r('#2c211b'), 'pleine'],
    tunique: r('#6c7482'), pantalon: r('#3b3b44'), bottes: r('#2a1d14'), tablier: r('#5b3b22'), poches: true,
    ceinture: r('#2a1d14'), manches_roulees: true, col: r('#8d95a3'), chaine: r('#aeb4be') };
  V.mage = { peau: PALE, cheveux: r('#e8e8ee'), coiffure: 'long', barbe: [r('#e8e8ee'), 'longue'], yeux: r('#6a4bd1'),
    tunique: r('#4a2b86'), pantalon: r('#2f1a5a'), bottes: r('#2a1a3d'), robe: r('#4a2b86'), ourlet: r('#e8c35a'),
    ceinture: r('#e8c35a'), boucle: r('#8fe5ff'), poignets: r('#e8c35a'), col: r('#7a55c4'), embleme: 'etoiles',
    coiffe: ['sorcier', r('#4a2b86'), r('#e8c35a')] };
  V.enchanteur = { peau: CLAIRE, cheveux: r('#f0f0f0'), coiffure: 'mi_long', sourcils: r('#bdbdc8'), yeux: r('#2fb4a8'),
    barbe: [r('#f0f0f0'), 'moustache_fine'], tunique: r('#1f5f6b'), pantalon: r('#173f47'), bottes: r('#2a1d14'),
    robe: r('#1f5f6b'), ourlet: r('#7fe8f2'), ceinture: r('#c9a43f'), boucle: r('#7fe8f2'), poignets: r('#c9a43f'),
    col: r('#2f8a99'), embleme: 'runes', coiffe: ['capuche', r('#1f5f6b'), r('#7fe8f2')] };
  V.apothicaire = { peau: CLAIRE, joues: r('#e69a8a'), cheveux: r('#b5532a'), coiffure: 'ebouriffe', yeux: r('#4f8a3a'),
    barbe: [r('#b5532a'), 'moustache_fine'], lunettes: ['rondes', r('#c9a43f')], tunique: r('#8a5a34'), pantalon: r('#4a3a2a'),
    bottes: r('#2a1d14'), tablier: r('#4f7d3a'), poches: true, ceinture: r('#2a1d14'),
    bandouliere: [r('#5b3b22'), [r('#d8453a'), r('#4aa8e8'), r('#8fd14f')]], manches_roulees: true,
    coiffe: ['casquette', r('#6b8f3a'), r('#4f7d3a')], col: r('#a87445') };
  V.marchand_bazar = { peau: BRUNE, cheveux: r('#1a1410'), coiffure: 'court', barbe: [r('#1a1410'), 'moustache'], yeux: r('#3a2a1a'),
    sourcils: r('#1a1410'), tunique: r('#d9822b'), pantalon: r('#2b6a8c'), bottes: r('#5b3b22'), ceinture: r('#2b6a8c'),
    boucle: OR, poignets: r('#f0d34a'), embleme: 'rayures', col: r('#f0d34a'),
    coiffe: ['turban', r('#e8d9b8'), r('#c9a43f')], manteau_dos: [r('#6b4a2b'), r('#8a6238')] };
  V.joaillier = { peau: CLAIRE, cheveux: r('#15110e'), coiffure: 'gomina', yeux: r('#3a5a3a'), barbe: [r('#15110e'), 'moustache_fine'],
    lunettes: ['monocle', OR], tunique: r('#6b1f2e'), pantalon: r('#1d1a22'), bottes: r('#15110e'), ceinture: r('#15110e'), boucle: OR,
    poignets: r('#f6efe0'), col: r('#f6efe0'), embleme: 'vestes', chaine: OR,
    bagues: [[r('#d83a5a'), 0, 11], [r('#4aa8e8'), 2, 11], [r('#6be08f'), 1, 11]], coiffe: ['melon', r('#15110e'), r('#c9a43f')] };
  V.aubergiste = { peau: HALEE, joues: r('#e08a7a'), cheveux: r('#9a5a2a'), coiffure: 'chauve', barbe: [r('#9a5a2a'), 'moustache'],
    yeux: r('#6b4a2b'), tunique: r('#efe6d2'), pantalon: r('#5b3b22'), bottes: r('#2a1d14'), tablier: r('#f6f1e4'), poches: true,
    ceinture: r('#5b3b22'), manches_roulees: true, col: r('#f6f1e4') };
  V.banquier = { peau: PALE, cheveux: r('#b9b9c4'), coiffure: 'gomina', sourcils: r('#8a8a96'), yeux: r('#5a6a8a'),
    barbe: [r('#b9b9c4'), 'moustache_fine'], lunettes: ['rondes', r('#c9a43f')], tunique: r('#1c2740'), pantalon: r('#14192b'),
    bottes: r('#0f0f14'), ceinture: r('#c9a43f'), boucle: OR, poignets: r('#f6efe0'), col: r('#f6efe0'), embleme: 'balance',
    chaine: OR, bande: [r('#c9a43f'), 1], coiffe: ['melon', r('#14192b'), r('#c9a43f')] };
  V.crieur_marche = { peau: CLAIRE, joues: r('#e69a8a'), cheveux: r('#c8742a'), coiffure: 'court', barbe: [r('#c8742a'), 'pleine'],
    yeux: r('#3b5b8c'), tunique: r('#b5322e'), pantalon: r('#2c4a8a'), bottes: r('#2a1d14'), ceinture: r('#2a1d14'), boucle: OR,
    poignets: r('#f2cb4a'), embleme: 'tabard', col: r('#f6efe0'), coiffe: ['tricorne', r('#2c4a8a'), r('#f2cb4a')] };
  V.colporteur = { peau: HALEE, cheveux: r('#5b4a3a'), coiffure: 'ebouriffe', barbe: [r('#5b4a3a'), 'moustache'], yeux: r('#4f6a3a'),
    tunique: r('#6b5a3a'), pantalon: r('#3b4a3a'), bottes: r('#2a1d14'), ceinture: r('#2a1d14'), poignets: r('#8a7248'), col: r('#8a7248'),
    coiffe: ['large', r('#4f6a3a'), r('#3a4f2a')], manteau_dos: [r('#8a6238'), r('#5b3b22')] };

  V.forgeron = { peau: BRUNE, cheveux: r('#2a1810'), coiffure: 'court', barbe: [r('#2a1810'), 'pleine'], yeux: r('#5a3a1a'),
    tunique: r('#4a4540'), pantalon: r('#3a2e26'), bottes: r('#1f1a14'), tablier: r('#2a2724'), poches: true,
    ceinture: r('#5b3b22'), manches_roulees: true, col: r('#6a645c'), embleme: 'enclume', coiffe: ['bandeau', r('#a02a2a'), r('#7a1f1f')] };
  V.palefrenier = { peau: HALEE, joues: r('#e08a7a'), cheveux: r('#6a4a22'), coiffure: 'ebouriffe', yeux: r('#4a6a3a'),
    tunique: r('#4a6a3a'), pantalon: r('#6a5238'), bottes: r('#3a2412'), tablier: r('#7a5232'), ceinture: r('#5b3b22'),
    manches_roulees: true, col: r('#6f8f55'), embleme: 'fer_cheval', coiffe: ['paille', r('#d8c070'), r('#b89c48')] };
  V.maitre_archer = { peau: CLAIRE, cheveux: r('#8a5a2a'), coiffure: 'court', barbe: [r('#8a5a2a'), 'bouc'], yeux: r('#3a6a4f'),
    tunique: r('#2f5a34'), pantalon: r('#4a3a22'), bottes: r('#3a2a16'), ceinture: r('#6a4a22'), gants: r('#6a4a22'),
    poignets: r('#6a4a22'), col: r('#4f7d55'), bandoulier_carquois: r('#6a4a22'), embleme: 'arc',
    coiffe: ['capuche', r('#2f5a34'), r('#4f7d55')] };
  V.croupier = { peau: CLAIRE, cheveux: r('#15110f'), coiffure: 'gomina', barbe: [r('#15110f'), 'moustache_fine'], yeux: r('#2a2a2a'),
    tunique: r('#f0ecdc'), pantalon: r('#15110f'), bottes: r('#0c0a09'), ceinture: r('#15110f'), boucle: OR, col: r('#f6f1e4'),
    gilet: r('#7a1020'), boutons_gilet: OR, noeud: r('#15110f'), poignets: r('#f6efe0'), embleme: 'cartes',
    coiffe: ['visiere', r('#2f7a45'), r('#256236')] };
  V.commissaire_priseur = { peau: HALEE, cheveux: r('#8a8a90'), coiffure: 'mi_long', sourcils: r('#6e6e76'), yeux: r('#4a4a6a'),
    barbe: [r('#8a8a90'), 'moustache'], lunettes: ['rondes', r('#c9a43f')], tunique: r('#3a2a4a'), pantalon: r('#2a2030'),
    bottes: r('#1c1420'), ceinture: r('#d6b24a'), boucle: OR, col: r('#f6efe0'), poignets: r('#f6efe0'),
    embleme: 'marteau_vente', chaine: OR, coiffe: ['melon', r('#2a2030'), r('#d6b24a')] };
  V.portier_portails = { peau: PALE, cheveux: r('#1f1a2e'), coiffure: 'long', yeux: r('#a77be8'), tunique: r('#2c2a4a'),
    pantalon: r('#1d1b34'), bottes: r('#15131f'), robe: r('#35306b'), ourlet: r('#a77be8'), ceinture: r('#a77be8'), boucle: r('#d9c4ff'),
    poignets: r('#a77be8'), col: r('#6d5fc4'), embleme: 'portail', coiffe: ['capuche', r('#35306b'), r('#a77be8')] };

  // Marchands de la place du marché (chantier B2a) : un métier de bouche chacun, reconnaissable de loin à sa couleur.
  V.fruitier = { peau: HALEE, joues: r('#e08a7a'), cheveux: r('#5a3a1e'), coiffure: 'court', barbe: [r('#5a3a1e'), 'moustache'],
    yeux: r('#4f7a3a'), tunique: r('#efe3c4'), pantalon: r('#5a4a30'), bottes: r('#3a2414'), tablier: r('#4f8a3a'), poches: true,
    ceinture: r('#5b3b22'), manches_roulees: true, col: r('#d8463a'), coiffe: ['large', r('#7a9a3a'), r('#4f7a2a')] };
  V.poissonnier = { peau: CLAIRE, joues: r('#e69a8a'), cheveux: r('#8a8a8a'), coiffure: 'court', barbe: [r('#8a8a8a'), 'pleine'],
    yeux: r('#3b5b8c'), tunique: r('#2c5a8a'), pantalon: r('#2a3446'), bottes: r('#1a1e26'), ceinture: r('#2a1d14'),
    embleme: 'rayures', col: r('#f6efe0'), poignets: r('#f6efe0'), coiffe: ['bonnet', r('#2c3a5a'), r('#1e2a44')] };
  V.boucher = { peau: BRUNE, cheveux: r('#1f1712'), coiffure: 'court', barbe: [r('#1f1712'), 'moustache'], yeux: r('#4a2a1a'),
    tunique: r('#7a2a2a'), pantalon: r('#3a2e26'), bottes: r('#1f1a14'), tablier: r('#f2eee6'), poches: true, ceinture: r('#5b3b22'),
    manches_roulees: true, col: r('#a03a3a'), coiffe: ['bonnet', r('#f2eee6'), r('#d8d0c0')] };
  V.fromager = { peau: CLAIRE, joues: r('#e69a8a'), cheveux: r('#b5622a'), coiffure: 'mi_long', barbe: [r('#b5622a'), 'bouc'],
    yeux: r('#4a6a3a'), tunique: r('#e8d9a8'), pantalon: r('#4a3a2a'), bottes: r('#2a1d14'), gilet: r('#3a5a7a'), boutons_gilet: r('#e8c35a'),
    ceinture: r('#2a1d14'), col: r('#f6efe0'), poignets: r('#e8d9a8'), coiffe: ['melon', r('#5a4a2a'), r('#e8b53a')] };
  V.boulanger = { peau: PALE, joues: r('#eaa090'), cheveux: r('#d8b46a'), coiffure: 'court', yeux: r('#5a7aa8'),
    tunique: r('#f4f0e6'), pantalon: r('#8a7a62'), bottes: r('#4a3626'), tablier: r('#e6d6b0'), poches: true, ceinture: r('#8a6a42'),
    manches_roulees: true, col: r('#f4f0e6'), coiffe: ['calotte', r('#fbf8f0'), r('#e6d6b0')] };
  V.maraicher = { peau: BRUNE, cheveux: r('#3a2a1a'), coiffure: 'ebouriffe', barbe: [r('#3a2a1a'), 'bouc'], yeux: r('#4a3a2a'),
    tunique: r('#6a7a3a'), pantalon: r('#5a4630'), bottes: r('#3a2412'), tablier: r('#8a6a3a'), poches: true, ceinture: r('#3a2a1a'),
    manches_roulees: true, col: r('#8a9a52'), coiffe: ['paille', r('#e0c878'), r('#4f7a2a')] };
  V.volailler = { peau: HALEE, joues: r('#e08a7a'), cheveux: r('#7a4a22'), coiffure: 'queue', barbe: [r('#7a4a22'), 'moustache_fine'],
    yeux: r('#6b4a2b'), tunique: r('#c8823a'), pantalon: r('#4a3a2a'), bottes: r('#2a1d14'), gilet: r('#5a3a22'), boutons_gilet: r('#e3c05a'),
    ceinture: r('#2a1d14'), col: r('#f0e4d0'), poignets: r('#f0e4d0'), coiffe: ['plume', r('#6a4a2a'), r('#4a321a')] };
  V.epicier = { peau: BRUNE, cheveux: r('#15110e'), coiffure: 'gomina', barbe: [r('#15110e'), 'pleine'], yeux: r('#3a2a1a'),
    tunique: r('#7a2a4a'), pantalon: r('#3a1a2a'), bottes: r('#1c1214'), ceinture: r('#e3c05a'), boucle: OR, poignets: r('#e3c05a'),
    col: r('#e3c05a'), bandouliere: [r('#5b3b22'), [r('#d8462a'), r('#e8a02a'), r('#7a4a2a')]],
    coiffe: ['large', r('#4a1a32'), r('#e3c05a')] };

  V.garde_imperial = { peau: HALEE, cheveux: r('#2a1c12'), coiffure: 'court', barbe: [r('#2a1c12'), 'moustache'], yeux: r('#3a3a3a'),
    tunique: r('#a01c1c'), pantalon: r('#3a3a44'), bottes: r('#25252a'), ceinture: r('#25252a'), boucle: OR, gants: r('#5a5f68'),
    poignets: r('#8c929c'), col: r('#c9a43f'), plastron_acier: r('#aeb4be'), plastron_embleme: r('#e3c05a'),
    coiffe: ['heaume', r('#aeb4be'), r('#8c929c')], cape: r('#a01c1c') };
  V.passant = { peau: HALEE, cheveux: r('#4a3220'), coiffure: 'court', yeux: r('#3a5a8a'), tunique: r('#7a6a4a'),
    pantalon: r('#5a4a36'), bottes: r('#3a2a1a'), ceinture: r('#4a3a22'), col: r('#a08c62'), coiffe: ['bonnet', r('#7a4a2a'), r('#5a361e')] };
  V.passante = { peau: CLAIRE, joues: r('#e69a8a'), cheveux: r('#8a4a22'), coiffure: 'long', yeux: r('#3a7a5a'), tunique: r('#b0486a'),
    pantalon: r('#7a2a44'), bottes: r('#3a2a1a'), robe: r('#c45a7a'), ourlet: r('#f0e4d0'), ceinture: r('#f0e4d0'), col: r('#f0e4d0'),
    tablier: r('#f0e4d0'), coiffe: ['foulard', r('#f0e4d0'), r('#d8c8b0')] };
  V.bourgeois = { peau: CLAIRE, cheveux: r('#2a2622'), coiffure: 'court', barbe: [r('#2a2622'), 'bouc'], yeux: r('#4a3a2a'),
    tunique: r('#2a4a7a'), pantalon: r('#22222a'), bottes: r('#14141a'), ceinture: r('#d6b24a'), boucle: OR, col: r('#f6efe0'),
    gilet: r('#7a4a2a'), boutons_gilet: OR, poignets: r('#f6efe0'), coiffe: ['plume', r('#2a4a7a'), r('#1c3556')] };
  V.ouvrier = { peau: BRUNE, cheveux: r('#5a4a3a'), coiffure: 'court', barbe: [r('#5a4a3a'), 'moustache'], yeux: r('#4a3a2a'),
    tunique: r('#8a7a5a'), pantalon: r('#4a4238'), bottes: r('#2a2218'), tablier: r('#6a5a40'), poches: true, ceinture: r('#3a2a1a'),
    manches_roulees: true, col: r('#a89870'), coiffe: ['paille', r('#c8b068'), r('#a8924c')] };
  V.courtisan = { peau: PALE, cheveux: r('#d8d0c0'), coiffure: 'court', yeux: r('#6a3a9a'), tunique: r('#5a1a6a'),
    pantalon: r('#2a1a3a'), bottes: r('#14101c'), ceinture: r('#e8c860'), boucle: OR, gants: r('#f4f4f4'), poignets: r('#f4f4f4'),
    col: r('#f4f4f4'), bande: [r('#e8c860'), 1], embleme: 'losanges', coiffe: ['perruque', r('#e8e4dc'), r('#c8c2b6')] };
  V.menestrel = { peau: CLAIRE, joues: r('#e69a8a'), cheveux: r('#7a3a1a'), coiffure: 'queue', yeux: r('#3a5a3a'), tunique: r('#2a7a6a'),
    pantalon: r('#a03a2a'), bottes: r('#3a2412'), ceinture: r('#e0b040'), boucle: OR, poignets: r('#e0b040'), col: r('#f0d34a'),
    embleme: 'lyre', coiffe: ['plume', r('#a03a2a'), r('#7a2a1e')] };
  V.pretre = { peau: PALE, cheveux: r('#9a9a9a'), coiffure: 'chauve', yeux: r('#4a6a9a'), tunique: r('#e8e4d8'),
    pantalon: r('#d8d4c8'), bottes: r('#6a5a4a'), robe: r('#f0ece0'), ourlet: r('#c8a040'), ceinture: r('#c8a040'), boucle: OR,
    poignets: r('#f0ece0'), col: r('#c8a040'), embleme: 'croix', bande: [r('#c8a040'), 1], coiffe: ['calotte', r('#f0ece0'), r('#c8a040')] };
  window.VENDEURS = V;
  return Object.keys(V).length;
})();
