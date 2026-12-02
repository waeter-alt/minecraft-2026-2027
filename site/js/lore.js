// Textes du site (DESIGN §3.3). Ton : chaleureux, un peu mystérieux, au tutoiement.
// On évoque, on ne promet aucune fonctionnalité précise.

// Les 21 curiosités (ordre d'affichage). « name » sert au toast et à la liste clavier.
export const CURIOSITIES = [
  { id: 'chest', name: "Le coffre impérial", text: "Ce qu'il renferme ne t'attendra pas éternellement." },
  { id: 'map', name: 'La carte du royaume', text: "Les frontières se dessinent à l'encre fraîche. Personne ne sait encore qui les tiendra." },
  { id: 'pawns', name: 'Les figurines', text: 'Chaque colonie commence avec trois maisons et une ambition démesurée.' },
  { id: 'shield', name: "L'écu armorié", text: "Une alliance se scelle autour d'une chope. Elle se rompt parfois autour d'une autre." },
  { id: 'sword', name: "L'épée courte", text: 'Une muraille ne protège que ceux qui savent la défendre.' },
  { id: 'dagger', name: 'La dague', text: 'Toutes les lames ne se tirent pas au grand jour.' },
  { id: 'coins', name: 'Les Couronnes', text: "Ici, l'or se gagne, se prête, se perd… et se rend parfois à l'Empire." },
  { id: 'purse', name: 'La bourse', text: "Les marchands disent qu'une route bien tenue vaut dix coffres pleins." },
  { id: 'book', name: 'Le grimoire', text: "Quelqu'un a déjà écrit la fin de cette histoire. Les pages sont encore blanches." },
  { id: 'mushrooms', name: 'Les champignons luisants', text: "Dans les anciens donjons, il y a des lumières qui ne viennent pas du soleil." },
  { id: 'lantern', name: 'La lanterne', text: 'Les lucioles ne s’aventurent jamais seules dans les anciens donjons. Elles ont raison.' },
  { id: 'potions', name: "Les fioles de l'alchimiste", text: "L'alchimiste jure que la violette est sans danger. L'alchimiste a menti une fois." },
  { id: 'hourglass', name: 'Le sablier', text: "Les jours de l'Empereur sont comptés. Ce qu'on bâtit d'ici là doit lui survivre." },
  { id: 'candles', name: 'Le bougeoir', text: 'Éteins la lumière, et lis ce que la table cache.' },
  { id: 'mug', name: 'La chope', text: 'À la taverne, on ne parle pas de guerre. On la prépare.' },
  { id: 'dice', name: 'Les dés en os', text: 'Le hasard est le seul roi qui ne se renverse pas.' },
  { id: 'letter', name: 'La lettre scellée', text: "On t'attendait." },
  { id: 'key', name: 'La clé ouvragée', text: 'Certaines serrures attendent la bonne main plus que la bonne clé.' },
  { id: 'scrolls', name: 'Les proclamations', text: "L'Arène ne paie pas en or. Elle paie en influence, sous les yeux de l'Empereur." },
  { id: 'compass', name: 'La boussole', text: "Elle n'indique pas le nord. Elle indique ce que tu n'as pas encore vu." },
  { id: 'hearth', name: 'La cheminée', text: 'Les meilleures histoires se racontent près du feu, et finissent rarement près de lui.' },
];
export const CURIOSITY_IDS = CURIOSITIES.map((c) => c.id);
export const TOTAL = CURIOSITIES.length;

// Libellés de la liste clavier « Objets de la table » pour les objets hors manifeste.
export const EXTRA_LABELS = {
  hearth: { label: 'La cheminée', hint: 'Attiser le feu' },
  window: { label: 'La fenêtre', hint: 'Faire un vœu' },
};

// Succès et secrets (toasts dorés).
export const SECRETS = {
  candles: { name: 'Encre lunaire', text: "Dans le noir, la table se souvient de mots qu'aucune plume n'a tracés." },
  potions: { name: 'Feu follet', text: 'Rouge, bleue, violette. Certaines recettes ne s’écrivent nulle part.' },
  fireflies: { name: 'Chasseur de lucioles', text: 'Cinq lueurs dans le creux de ta main. Elles te rendent ta curiosité au centuple.' },
  kodistan: { name: 'Le nom murmuré', text: 'Les flammes ont reconnu le nom. Elles brûlent d’or, pour un temps.' },
  cat: { name: 'Le gardien', text: 'Le chat a choisi son trône. Personne ne discute avec le chat.' },
  crit: { name: 'Coup critique', text: 'Double six. Les dés ont parlé, et ils parlent fort.' },
  all: { name: 'Maître des curiosités', text: 'Tu as tout vu, tout touché, tout lu. Le sceau du coffre brillera d’or pour toi.' },
};

// Livre : 7 chapitres (60 à 100 mots chacun).
export const BOOK = [
  {
    num: 'I',
    title: 'La Couronne vacante',
    icon: 'crown',
    text: [
      "L'Empereur se meurt. Au sommet du palais, on parle bas, on tire les rideaux, et l'on compte les jours.",
      "Il n'a pas d'héritier. Alors il a convoqué les seigneurs de l'Empire et chargé ses Intendants de les observer : qui bâtit, qui commerce, qui combat, qui convainc.",
      "À sa mort, la Couronne ira au seigneur dont l'influence pèsera le plus. Une saison, une seule, pour faire ses preuves… à moins que les seigneurs ne s'unissent pour qu'elle n'aille à personne.",
    ],
  },
  {
    num: 'II',
    title: 'Les Fiefs',
    icon: 'house',
    text: [
      "Tout seigneur commence par un hôtel de ville et une poignée de villageois. Ce sont eux qui bâtissent, récoltent et forgent : toi, tu décides.",
      "Chaque niveau de l'hôtel de ville ouvre de nouveaux bâtiments. Puis viennent les murailles, les portes, la garnison qui veille sur les remparts.",
      "Un fief prospère se paie en Couronnes, l'or de l'Empire. Ce que tu bâtis, tu le paies de ta bourse ; ce que tu gardes à la banque impériale ne risque rien.",
    ],
  },
  {
    num: 'III',
    title: 'Routes et Couronnes',
    icon: 'coin',
    text: [
      "Entre deux fiefs qui s'entendent, une route se trace d'elle-même : elle contourne les collines, perce la montagne et enjambe les rivières.",
      "Sur ces routes passent les caravanes, chargées de caisses que l'on s'échange par contrat. Ce que ton fief produit en trop se vend aux marchés de la Cité impériale.",
      "Le commerce rapporte de l'or, jamais de l'influence. Pour faire impression sur l'Empereur, il faudra autre chose qu'une bourse bien remplie.",
    ],
  },
  {
    num: 'IV',
    title: 'La Diplomatie',
    icon: 'hands',
    text: [
      "On ne survit pas seul dans l'Empire. Une alliance signée fait parler de toi, et plus elle dure, plus ton influence grandit.",
      "Quand un allié est attaqué, tes soldats peuvent courir à son secours. On se souvient longtemps de ceux qui sont venus, et plus encore de ceux qui ne sont pas venus.",
      "Déclarer la guerre coûte de l'influence, et l'ennemi en est prévenu. Les serments sont faits pour être tenus ; on dit pourtant que les plus grandes trahisons ont commencé par un serment très sincère.",
    ],
  },
  {
    num: 'V',
    title: 'La Guerre',
    icon: 'swords',
    text: [
      "Quand les mots ne suffisent plus, tes troupes se mettent en marche : légionnaires, archères, béliers, en colonne sur la route jusqu'aux murs de l'ennemi.",
      "Les remparts tombent, les bâtiments s'effondrent, le trésor du vaincu se pille. Mais nul n'est rayé de la carte : le perdant rebâtit tout d'un ordre, contre de l'or, et sa revanche commence.",
      "Une guerre se finit par la paix, par une capitulation payée en tribut, ou par la chute de l'hôtel de ville. Le vainqueur en sort plus riche, et surtout plus influent.",
    ],
  },
  {
    num: 'VI',
    title: 'Les Anciens Donjons',
    icon: 'portal',
    text: [
      "Dans l'église de la Cité impériale, des portails mènent à trois anciens donjons. On y entre à trois au plus, et l'on n'en ressort pas les mains vides.",
      "Chacun garde un objet qui change la façon de parcourir le monde : un grappin pour monter, un paravoile pour planer, une cape lestée pour vivre sous l'eau.",
      "Et chaque objet ouvre la voie au donjon suivant. Ceux qui en reviennent le disent : les énigmes y comptent autant que l'épée.",
    ],
  },
  {
    num: 'VII',
    title: "L'Arène",
    icon: 'laurel',
    text: [
      "Par les portails de la Cité impériale, on gagne aussi l'Arène, le grand colisée de l'Empire.",
      "On n'y vient pas chercher de l'or : on y vient se montrer. Sous les yeux de l'Empereur et de la foule, chaque victoire fait grandir ton influence.",
      "Tomber dans l'Arène ne coûte rien, sauf un peu d'orgueil. On se relève, on y retourne, et l'on recommence à impressionner.",
    ],
  },
];

// Carte : 5 lieux + la brume. Les positions viennent du manifeste (map.hotspots_uv).
export const PLACES = [
  { id: 'cite_imperiale', name: 'La Cité impériale', text: "Le cœur de l'Empire. Des marchés où tout s'achète, des ruelles où tout se murmure, et des tours d'où les Intendants regardent le royaume entier." },
  { id: 'terres_libres', name: 'Les Terres libres', text: "Des prairies, des forêts et des rivières que personne n'a encore réclamées. C'est ici que naissent les colonies, avec trois maisons et beaucoup d'espoir." },
  { id: 'marches', name: 'Les Marches', text: "Des frontières disputées, hérissées de forteresses. Chaque colline y a changé de bannière au moins une fois." },
  { id: 'profondeurs', name: 'Les Profondeurs', text: "Des montagnes creuses où dorment des donjons. Ce qui s'y cache attend patiemment des visiteurs. Pas forcément pour les accueillir." },
  { id: 'arene', name: "L'Arène", text: 'Au bord de la mer, un cirque de pierre. La foule gronde, le sable brûle, et la gloire se gagne à la force du bras.' },
  { id: 'brumes', name: 'Les Brumes', text: 'Ici, la carte s’arrête. Pas le monde.', mist: true },
];

export const LETTER = {
  opening: 'Seigneur,',
  body: [
    "L'Empereur se meurt. Il n'a pas d'héritier, et la Couronne cherche déjà le front qui la portera après lui.",
    "Sur son ordre, nous, ses Intendants, réunissons les seigneurs de l'Empire. Tu es de ceux-là. Fais grandir ton fief, noue des alliances, mène tes guerres s'il le faut : nous observons tout. À la mort de l'Empereur, le seigneur qui aura fait la plus forte impression accédera au Trône.",
    "On murmure, bien sûr, que des seigneurs unis pourraient abattre la tyrannie plutôt que d'en hériter. Nous en prenons note.",
    "Tout ce qu'il te faut est dans le coffre, au milieu de la table. Ouvre-le. Le Trône n'attendra pas.",
  ],
  closing: "Au nom de l'Empereur, tant qu'il vit encore,",
  signature: 'Les Intendants',
};

// Avis (parchemins roulés) : trois affiches, choisies tour à tour.
export const NOTICES = [
  {
    kind: 'proclamation',
    kicker: "Par ordre de l'Empire",
    title: 'Proclamation',
    body: [
      "Qu'il soit su de tous, bourgeois, paysans, marchands et aventuriers : Sa Majesté l'Empereur est souffrante, et n'a désigné aucun héritier.",
      "En conséquence, les seigneurs de l'Empire sont convoqués. Tout fief fondé dans l'Empire sera reconnu, compté et observé par les Intendants. Le plus digne d'entre vous succédera au Trône.",
      'Que chacun bâtisse, commerce et prospère. Que nul n’oublie que l’Empire voit tout.',
    ],
    sign: 'Scellé à la Cité impériale',
  },
  {
    kind: 'wanted',
    kicker: 'Avis de recherche',
    title: 'Recherché',
    subtitle: 'Le voleur de la chope du tavernier',
    body: [
      'Signes distinctifs : moustache de mousse, démarche hésitante, sourire satisfait.',
      'Dernière fois aperçu en train de chanter faux près de la cheminée.',
    ],
    reward: 'Récompense : une tournée offerte (une seule).',
    sign: 'Le tavernier, très contrarié',
  },
  {
    kind: 'arena',
    kicker: 'Grand spectacle',
    title: "L'Arène",
    subtitle: 'Ouvre ses portes',
    body: [
      'Champions, bravaches et têtes brûlées : le colisée de l’Empire vous attend, par les portails de la Cité impériale.',
      "Sous les yeux de l'Empereur et de la foule, chaque victoire vous vaudra de l'influence, et le droit de vous en vanter à la taverne pendant des semaines.",
    ],
    reward: 'Tomber ne coûte rien · Gagner impressionne',
    sign: 'Les maîtres de l’Arène',
  },
];

// Blasons de l'écu (manifeste shield.blazons) : armoiries de seigneurs, décrites à la manière héraldique.
export const BLAZONS = [
  { cell: 'gueules_chevron', name: 'De gueules au chevron d’or' },
  { cell: 'azur_tour', name: 'D’azur à la tour d’argent' },
  { cell: 'parti_etoile', name: 'Parti, à l’étoile brochant' },
  { cell: 'pourpre_cle', name: 'De pourpre à la clé d’or' },
];
