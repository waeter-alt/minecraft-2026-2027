// Réglages globaux du site et lecture des paramètres d'URL.
//
// Outils de polish (voir README) :
//   ?t=1.8         fige la chronologie du coffre à cet instant (0 → 3.7 s)
//   ?open          ouvre directement le coffre, parchemin déplié
//   ?q=low|high    force un niveau de qualité (sinon détection + déclassement automatique)
//   ?assets=all    tente de charger toutes les entrées du manifeste, même en statut « todo »
//   ?debug         affiche fps, draw calls et triangles en bas à gauche

// Lien du zip du launcher. Vide tant qu'aucune release publique n'existe :
// le bouton affiche alors un message au lieu de télécharger.
export const DOWNLOAD_URL = '';

export const MANIFEST_URL = 'assets/manifest.json';

const params = new URLSearchParams(location.search);

const tParam = params.has('t') ? parseFloat(params.get('t')) : NaN;
const qParam = params.get('q');

export const URL_OPTS = {
  t: Number.isFinite(tParam) ? tParam : null,
  open: params.has('open'),
  quality: qParam === 'low' || qParam === 'high' ? qParam : null,
  allAssets: params.get('assets') === 'all',
  debug: params.has('debug'),
};

export const REDUCED_MOTION = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
