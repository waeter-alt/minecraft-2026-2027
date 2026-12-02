// Textes du site (DESIGN §3.3). Ton : chaleureux, un peu mystérieux, au tutoiement.
// On évoque, on ne promet aucune fonctionnalité précise.

// Les 21 curiosités (ordre d'affichage). « name » sert au toast et à la liste clavier.
export const CURIOSITIES = [
  { id: 'chest', name: "Le coffre impérial", text: "Ce qu'il renferme ne t'attendra pas éternellement." },
  { id: 'map', name: 'La carte du royaume', text: "Les frontières se dessinent à l'encre fraîche. Personne ne sait encore qui les tiendra." },
  { id: 'pawns', name: 'Les figurines', text: 'Chaque colonie commence avec trois maisons et une ambition démesurée.' },
  { id: 'shield', name: "L'écu armorié", text: "Une alliance se scelle autour d'une chope. Elle se rompt parfois autour d'une autre." },
  { id: 'sword', name: "L'épée courte", text: 'Aux Marches, on raconte que les murailles ne protègent que ceux qui savent les défendre.' },
  { id: 'dagger', name: 'La dague', text: 'Toutes les lames ne se tirent pas au grand jour.' },
  { id: 'coins', name: 'Les Couronnes', text: "Ici, l'or se gagne, se prête, se perd… et se rend parfois à l'Empire." },
  { id: 'purse', name: 'La bourse', text: "Les marchands disent qu'une route bien tenue vaut dix coffres pleins." },
  { id: 'book', name: 'Le grimoire', text: "Quelqu'un a déjà écrit la fin de cette histoire. Les pages sont encore blanches." },
  { id: 'mushrooms', name: 'Les champignons des Profondeurs', text: "Sous les montagnes, il y a des lumières qui ne viennent pas du soleil." },
  { id: 'lantern', name: 'La lanterne', text: 'Les lucioles ne s’aventurent jamais seules dans les Profondeurs. Elles ont raison.' },
  { id: 'potions', name: "Les fioles de l'alchimiste", text: "L'alchimiste jure que la violette est sans danger. L'alchimiste a menti une fois." },
  { id: 'hourglass', name: 'Le sablier', text: "Les jours de l'Empereur sont comptés. Ce qu'on bâtit d'ici là doit lui survivre." },
  { id: 'candles', name: 'Le bougeoir', text: 'Éteins la lumière, et lis ce que la table cache.' },
  { id: 'mug', name: 'La chope', text: 'À la taverne, on ne parle pas de guerre. On la prépare.' },
  { id: 'dice', name: 'Les dés en os', text: 'Le hasard est le seul roi qui ne se renverse pas.' },
  { id: 'letter', name: 'La lettre scellée', text: "On t'attendait." },
  { id: 'key', name: 'La clé ouvragée', text: 'Certaines serrures attendent la bonne main plus que la bonne clé.' },
  { id: 'scrolls', name: 'Les proclamations', text: "L'Arène paie en gloire. Le sable, lui, ne rend rien." },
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

// Livre : 6 chapitres (60 à 100 mots chacun).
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
    title: 'Les Colonies',
    icon: 'house',
    text: [
      "Tout commence par une poignée de maisons au bord d'une rivière, un feu de camp et quelques visages qui ont décidé de rester.",
      "Puis viennent les ateliers, les champs, les marchés, les remparts. Un peuple grandit comme un arbre : lentement, puis d'un coup.",
      "Chaque colonie porte la marque de ceux qui l'ont fondée. Certaines deviennent des cités dont on parle jusqu'à la capitale. D'autres ne laissent qu'une ligne dans un registre.",
    ],
  },
  {
    num: 'III',
    title: 'La Diplomatie',
    icon: 'hands',
    text: [
      "On ne survit pas seul dans l'Empire. Il faut des voisins, des routes, des promesses échangées par-dessus une table de taverne.",
      "Une alliance se scelle d'une poignée de main, se célèbre d'une chope, et se mesure le jour où l'on frappe à ta porte pour demander de l'aide.",
      "Les serments sont faits pour être tenus. On dit pourtant que les plus grandes trahisons de l'histoire ont commencé par un serment très sincère.",
    ],
  },
  {
    num: 'IV',
    title: 'La Guerre',
    icon: 'swords',
    text: [
      "Quand les mots ne suffisent plus, les étendards se lèvent. Les cors sonnent dans les vallées, et les routes se remplissent de pas lourds.",
      "Une muraille dressée en une nuit peut changer le cours d'une saison. Une porte mal gardée aussi.",
      "La guerre coûte cher : en or, en pierre, en patience. Ceux qui la gagnent ne sont pas toujours les plus forts. Ce sont souvent ceux qui s'y étaient préparés pendant que les autres buvaient.",
    ],
  },
  {
    num: 'V',
    title: 'Les Profondeurs',
    icon: 'mountain',
    text: [
      "Sous les montagnes, la pierre est creuse. Des salles oubliées, des escaliers qui descendent plus loin qu'ils ne devraient, des portes que personne n'a refermées.",
      "Ceux qui en reviennent rapportent des reliques étranges, des histoires qu'on ne croit qu'à moitié, et parfois quelques cicatrices.",
      "Ceux qui n'en reviennent pas ne racontent rien. Les lucioles, elles, connaissent le chemin. Il suffit de savoir les suivre.",
    ],
  },
  {
    num: 'VI',
    title: "L'Arène",
    icon: 'laurel',
    text: [
      "Au bord de la mer, il existe un cirque de pierre où le vent sent le sel et la sueur. La foule y gronde comme une marée.",
      "Là-bas, peu importent ton or, ta colonie ou tes alliances. Il n'y a que toi, le sable, et celui qui te fait face.",
      "L'Arène ne paie qu'en gloire. Mais la gloire, à la taverne, se raconte longtemps, et elle se boit à volonté.",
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
      "En conséquence, les seigneurs de l'Empire sont convoqués. Tout fief fondé dans les Terres libres sera reconnu, compté et observé par les Intendants. Le plus digne d'entre vous succédera au Trône.",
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
      'Champions, bravaches et têtes brûlées : le sable vous attend.',
      "Venez y gagner la gloire, l'admiration de la foule, et le droit de vous en vanter à la taverne pendant des semaines.",
    ],
    reward: 'Entrée libre · Sortie non garantie',
    sign: 'Les maîtres de l’Arène',
  },
];

// Blasons de l'écu (manifeste shield.blazons) : royaumes imaginaires.
export const BLAZONS = [
  { cell: 'gueules_chevron', name: 'Les Marches de Gueules' },
  { cell: 'azur_tour', name: "La Tour d'Azur" },
  { cell: 'parti_etoile', name: "L'Étoile partagée" },
  { cell: 'pourpre_cle', name: 'La Clé pourpre' },
];
