// Branchement de la page : moteur 3D, interface (titre, chargement, compteur, son), interactions
// des objets, parchemin de téléchargement et replis (sans WebGL, sans JS, reduced-motion).
import * as THREE from 'three';
import { DOWNLOAD_URL, URL_OPTS } from './config.js';
import { createEngine } from './engine/index.js';
import { createAudio } from './audio.js';
import { createHud } from './ui/hud.js';
import { createOverlays } from './ui/overlays.js';
import { createKit } from './interactions/kit.js';
import { createRegistry } from './interactions/registry.js';
import { createProps } from './interactions/props/index.js';
import { readMapImage } from './interactions/props/map.js';
import { setupEasterEggs } from './interactions/easter-eggs.js';

const $ = (id) => document.getElementById(id);
const body = document.body;

const audio = createAudio();
const hud = createHud({ audio });

/* ---------- Téléchargement ---------- */
const dlBtn = $('download-btn');
if (DOWNLOAD_URL) {
  dlBtn.href = DOWNLOAD_URL;
} else {
  dlBtn.addEventListener('click', (e) => {
    e.preventDefault();
    $('dl-pending').hidden = false;
  });
}

/* ---------- Parchemin ---------- */
const scrollLayer = $('parchemin');
const openBtn = $('open-btn');
let engine = null;
let overlays = null;

function showScroll() {
  body.classList.remove('is-opening');
  body.classList.add('is-open');
  scrollLayer.classList.add('is-open');
  setTimeout(() => $('scroll-title').focus({ preventScroll: true }), 60);
}
function hideScroll() {
  scrollLayer.classList.remove('is-open');
  body.classList.remove('is-open', 'is-opening');
  scrollLayer.scrollTop = 0;
}

function openChest(opts) {
  if (!engine) {
    showScroll();
    return;
  }
  if (overlays && overlays.current) overlays.close();
  engine.chest.open(opts);
}
function closeChest() {
  if (!engine) return;
  if (engine.chest.close()) openBtn.focus({ preventScroll: true });
}

openBtn.addEventListener('click', () => openChest());
$('close-btn').addEventListener('click', closeChest);
$('skip-link').addEventListener('click', (e) => {
  e.preventDefault();
  openChest({ instant: true });
});
window.addEventListener('keydown', (e) => {
  if (e.key === 'Escape' && engine && (engine.chest.state === 'open' || engine.chest.state === 'opening')) closeChest();
});

/* ---------- Sons du mécanisme du coffre ---------- */
function chestSounds(state) {
  if (state !== 'opening' || !audio.enabled) return;
  for (let t = 0; t < 1.3; t += 0.11) setTimeout(() => audio.play('click'), t * 1000);
  setTimeout(() => audio.play('chtonk'), 1450);
  setTimeout(() => audio.play(engine.chest.special ? 'fanfare' : 'chime'), 1550);
}

/* ---------- Moteur ---------- */
const canvas = $('scene');

async function start() {
  try {
    engine = await createEngine({ canvas });
  } catch (err) {
    body.classList.add('no-webgl');
    hud.hideLoader();
    if (URL_OPTS.debug) console.info('[app] pas de WebGL : parchemin direct', err && err.message);
    return;
  }
  window.__engine = engine; // outils de test (Playwright) et console
  window.__THREE = THREE;

  engine.onProgress((done, total) => hud.progress(done, total));
  const safety = setTimeout(() => hud.hideLoader(), 20000);

  const kit = createKit(engine);
  overlays = createOverlays({
    audio,
    onOpenChest: () => openChest(),
    getMapImage: () => readMapImage(engine),
    mapHotspots: (engine.manifest.models.find((m) => m.id === 'map') || {}).hotspots_uv,
    onToggle: (open) => engine.setLowPower && engine.setLowPower(open),
  });
  const reg = createRegistry({
    engine,
    kit,
    hud,
    audio,
    canvas,
    isBlocked: () => engine.chest.state !== 'closed' || !!overlays.current,
  });
  const ctx = { engine, kit, hud, audio, overlays, reg, openChest };
  const props = createProps(ctx);
  Object.values(props).forEach((p) => p && reg.add(p));
  const eggs = setupEasterEggs({ engine, audio, hud });
  engine.onTick((dt) => hud.updateBubbles(dt, kit.toScreen));

  engine.chest.onChange((state) => {
    if (state === 'opening') {
      body.classList.add('is-opening');
      reg.discover('chest');
      hud.hideTip();
    } else if (state === 'open') {
      showScroll();
      reg.discover('chest');
    } else if (state === 'closing' || state === 'closed') hideScroll();
    chestSounds(state);
  });

  // Outils de polish (README) : ?open ouvre directement, ?t=1.8 fige la chronologie.
  if (URL_OPTS.open) engine.chest.open({ instant: true });
  else if (URL_OPTS.t !== null) engine.chest.freeze(URL_OPTS.t);

  window.__app = { reg, props, overlays, hud, audio, kit, eggs };

  await engine.ready;
  clearTimeout(safety);
  reg.buildList($('objets-list'));
  hud.hideLoader();
  showSwipeHint();
  window.__ready = true;
}

// En portrait, la table se parcourt au doigt : deux chevrons pulsent quelques secondes, puis
// disparaissent (ou dès le premier glissé).
function showSwipeHint() {
  const el = $('swipe-hint');
  if (!el || innerWidth / innerHeight >= 0.9) return;
  el.hidden = false;
  const hide = () => {
    el.classList.add('is-out');
    setTimeout(() => { el.hidden = true; }, 500);
    window.removeEventListener('touchmove', hide);
  };
  window.addEventListener('touchmove', hide, { passive: true });
  setTimeout(hide, 3200);
}

start();
