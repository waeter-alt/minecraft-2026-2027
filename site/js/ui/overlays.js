// Fenêtres de lecture (DESIGN §1.7, §3.3) : livre, carte, lettre, avis.
// Un seul composant parchemin ; plein écran sur mobile ; Échap, clic hors cadre ou « Refermer ».
import { BOOK, PLACES, PLACE_GROUPS, LETTER, NOTICES } from '../lore.js';
import { cityPlanSvg } from '../engine/city-plan.js';

const $ = (id) => document.getElementById(id);
const engineReduced = () => window.matchMedia('(prefers-reduced-motion: reduce)').matches;
const esc = (s) => String(s).replace(/[&<>"]/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' })[c]);

// Vignettes à l'encre (SVG inline, traits sépia et une touche de rouge).
const INK = '#4a2e14';
const RED = '#8e2a1d';
const ICONS = {
  crown: `<path d="M10 44 L14 20 L24 32 L32 14 L40 32 L50 20 L54 44 Z" fill="none" stroke="${INK}" stroke-width="2.4" stroke-linejoin="round"/><path d="M10 50 H54" stroke="${INK}" stroke-width="3" stroke-linecap="round"/><circle cx="32" cy="12" r="3" fill="${RED}"/><circle cx="14" cy="18" r="2.4" fill="${RED}"/><circle cx="50" cy="18" r="2.4" fill="${RED}"/><circle cx="32" cy="40" r="3.2" fill="none" stroke="${RED}" stroke-width="2"/>`,
  house: `<path d="M8 52 H56" stroke="${INK}" stroke-width="2.4" stroke-linecap="round"/><path d="M14 52 V30 L26 18 L38 30 V52" fill="none" stroke="${INK}" stroke-width="2.4" stroke-linejoin="round"/><path d="M36 52 V36 L46 27 L56 36 V52" fill="none" stroke="${INK}" stroke-width="2.4" stroke-linejoin="round"/><rect x="22" y="40" width="8" height="12" fill="${RED}" opacity=".85"/><path d="M44 18 q4 -6 0 -10" stroke="${INK}" stroke-width="1.6" fill="none" stroke-linecap="round"/><rect x="42" y="38" width="6" height="6" fill="none" stroke="${INK}" stroke-width="1.6"/>`,
  hands: `<path d="M6 38 L22 30 L34 34 L48 26 L58 30" fill="none" stroke="${INK}" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round"/><path d="M22 30 L30 40 Q34 44 38 40 L44 34" fill="none" stroke="${INK}" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round"/><circle cx="32" cy="16" r="7" fill="${RED}"/><path d="M28 16 h8 M32 12 v8" stroke="#f1dfb4" stroke-width="1.6"/><path d="M6 44 h12 M46 44 h12" stroke="${INK}" stroke-width="1.6" stroke-linecap="round"/>`,
  swords: `<path d="M12 12 L44 44 M52 12 L20 44" stroke="${INK}" stroke-width="3" stroke-linecap="round"/><path d="M38 46 L46 38 M18 38 L26 46" stroke="${RED}" stroke-width="3.4" stroke-linecap="round"/><path d="M44 44 L52 52 M20 44 L12 52" stroke="${INK}" stroke-width="3.4" stroke-linecap="round"/><path d="M32 6 l3 6 6 1 -4.5 4 1 6 -5.5 -3 -5.5 3 1 -6 -4.5 -4 6 -1z" fill="${RED}" opacity=".9" transform="translate(0 30) scale(1 .9)"/>`,
  mountain: `<path d="M4 52 L22 22 L30 34 L40 16 L60 52 Z" fill="none" stroke="${INK}" stroke-width="2.4" stroke-linejoin="round"/><path d="M36 52 V42 Q40 36 44 42 V52" fill="${RED}" opacity=".85"/><path d="M36 23 L40 16 L44 23" fill="none" stroke="${INK}" stroke-width="1.6"/><circle cx="16" cy="40" r="1.6" fill="${RED}"/><circle cx="50" cy="34" r="1.4" fill="${RED}"/>`,
  coin: `<ellipse cx="32" cy="46" rx="20" ry="7" fill="none" stroke="${INK}" stroke-width="2.4"/><path d="M12 46 V40 M52 46 V40" stroke="${INK}" stroke-width="2.4"/><ellipse cx="32" cy="40" rx="20" ry="7" fill="none" stroke="${INK}" stroke-width="2.4"/><circle cx="34" cy="22" r="13" fill="none" stroke="${INK}" stroke-width="2.4"/><path d="M28 27 L29.5 18 L34 22.5 L38.5 18 L40 27 Z" fill="none" stroke="${INK}" stroke-width="1.8" stroke-linejoin="round"/>`,
  portal: `<path d="M16 56 V28 C16 14 48 14 48 28 V56" fill="none" stroke="${INK}" stroke-width="2.6"/><path d="M22 56 V30 C22 20 42 20 42 30 V56" fill="none" stroke="${INK}" stroke-width="1.6" stroke-dasharray="3 3"/><path d="M8 56 H56" stroke="${INK}" stroke-width="2.4" stroke-linecap="round"/><circle cx="32" cy="38" r="5" fill="none" stroke="${INK}" stroke-width="1.8"/>`,
  laurel: `<path d="M32 56 C14 50 10 30 18 12" fill="none" stroke="${INK}" stroke-width="2.2" stroke-linecap="round"/><path d="M32 56 C50 50 54 30 46 12" fill="none" stroke="${INK}" stroke-width="2.2" stroke-linecap="round"/><g fill="${INK}"><ellipse cx="14" cy="44" rx="5" ry="2.4" transform="rotate(-30 14 44)"/><ellipse cx="12" cy="32" rx="5" ry="2.4" transform="rotate(-60 12 32)"/><ellipse cx="15" cy="21" rx="5" ry="2.4" transform="rotate(-80 15 21)"/><ellipse cx="50" cy="44" rx="5" ry="2.4" transform="rotate(30 50 44)"/><ellipse cx="52" cy="32" rx="5" ry="2.4" transform="rotate(60 52 32)"/><ellipse cx="49" cy="21" rx="5" ry="2.4" transform="rotate(80 49 21)"/></g><path d="M26 30 L38 42 M38 30 L26 42" stroke="${RED}" stroke-width="3" stroke-linecap="round"/>`,
};
const icon = (name, size = 64) => `<svg class="vignette-ink" viewBox="0 0 64 64" width="${size}" height="${size}" aria-hidden="true">${ICONS[name] || ''}</svg>`;

// Portrait de l'avis de recherche : une chope moustachue, croquée à l'encre.
const WANTED_SVG = `<svg viewBox="0 0 120 110" width="120" height="110" aria-hidden="true" class="vignette-ink"><rect x="6" y="6" width="108" height="98" fill="none" stroke="${INK}" stroke-width="2" stroke-dasharray="4 3"/><path d="M36 34 h40 v52 a6 6 0 0 1 -6 6 h-28 a6 6 0 0 1 -6 -6z" fill="none" stroke="${INK}" stroke-width="2.6"/><path d="M76 44 h8 a8 8 0 0 1 8 8 v14 a8 8 0 0 1 -8 8 h-8" fill="none" stroke="${INK}" stroke-width="2.6"/><path d="M32 34 q6 -12 16 -6 q6 -10 16 -2 q10 -6 16 6" fill="#f6ecd0" stroke="${INK}" stroke-width="2.2"/><path d="M42 62 q8 8 14 0 q6 8 14 0" fill="none" stroke="${RED}" stroke-width="3.2" stroke-linecap="round"/><circle cx="48" cy="52" r="2.4" fill="${INK}"/><circle cx="64" cy="52" r="2.4" fill="${INK}"/><path d="M44 50 l8 -3 M60 47 l8 3" stroke="${INK}" stroke-width="1.8" stroke-linecap="round"/></svg>`;


export function createOverlays({ audio, onOpenChest, getMapImage, mapHotspots, onToggle }) {
  const root = $('lecture');
  const card = $('lecture-card');
  const content = $('lecture-content');
  const closeBtn = $('lecture-close');
  let current = null;
  let resolver = null;
  let lastFocus = null;
  let keyHandler = null;
  let bookPage = 0;

  function close() {
    if (!current) return;
    const kind = current;
    current = null;
    root.classList.remove('is-open');
    document.body.classList.remove('has-lecture');
    keyHandler = null;
    if (onToggle) onToggle(false);
    setTimeout(() => {
      if (!current) {
        root.hidden = true;
        content.innerHTML = '';
      }
    }, 320);
    if (lastFocus && lastFocus.focus) lastFocus.focus({ preventScroll: true });
    const r = resolver;
    resolver = null;
    if (r) r(kind);
  }

  function open(kind, html, { label, onKey } = {}) {
    if (current) close();
    current = kind;
    lastFocus = document.activeElement;
    content.innerHTML = html;
    card.dataset.kind = kind;
    card.setAttribute('aria-label', label || '');
    root.hidden = false;
    document.body.classList.add('has-lecture');
    requestAnimationFrame(() => root.classList.add('is-open'));
    if (onToggle) onToggle(true);
    keyHandler = onKey || null;
    card.scrollTop = 0;
    setTimeout(() => {
      const t = content.querySelector('[data-autofocus]') || card;
      t.focus({ preventScroll: true });
    }, 40);
    audio.play('page');
    return new Promise((res) => {
      resolver = res;
    });
  }

  root.addEventListener('click', (e) => {
    if (e.target === root || e.target.closest('[data-close]')) close();
  });
  closeBtn.addEventListener('click', close);
  document.addEventListener(
    'keydown',
    (e) => {
      if (!current) return;
      if (e.key === 'Escape') {
        e.preventDefault();
        e.stopImmediatePropagation();
        close();
        return;
      }
      if (e.key === 'Tab') {
        const f = [...card.querySelectorAll('button, a[href], [tabindex="0"]')].filter((el) => !el.disabled && el.tabIndex >= 0 && el.offsetParent !== null);
        if (!f.length) return;
        const first = f[0];
        const last = f[f.length - 1];
        if (e.shiftKey && (document.activeElement === first || document.activeElement === card)) {
          e.preventDefault();
          last.focus();
        } else if (!e.shiftKey && document.activeElement === last) {
          e.preventDefault();
          first.focus();
        }
        return;
      }
      if (keyHandler) keyHandler(e);
    },
    true,
  );

  /* ---------- Livre ---------- */
  function bookHtml(i) {
    const ch = BOOK[i];
    const [first, ...rest] = ch.text;
    return `
      <div class="book-page" data-page="${i}">
        <p class="lecture__kicker">Chapitre ${ch.num}</p>
        <h2 class="lecture__title" id="lecture-title" tabindex="-1" data-autofocus>${esc(ch.title)}</h2>
        <div class="book-vignette">${icon(ch.icon, 72)}</div>
        <p class="lettrine">${esc(first)}</p>
        ${rest.map((p) => `<p>${esc(p)}</p>`).join('')}
      </div>`;
  }
  function openBook(start = 0) {
    bookPage = start;
    const tabs = BOOK.map((c, i) => `<button type="button" class="book-tab" data-ch="${i}" aria-label="Chapitre ${c.num} : ${esc(c.title)}">${c.num}</button>`).join('');
    const html = `
      <nav class="book-tabs" aria-label="Chapitres">${tabs}</nav>
      <div class="book-body" id="book-body">${bookHtml(bookPage)}</div>
      <div class="book-nav">
        <button type="button" class="btn-orne btn-orne--petit" data-dir="-1"><span class="btn-orne__shine" aria-hidden="true"></span>‹ Précédent</button>
        <span class="book-folio" id="book-folio"></span>
        <button type="button" class="btn-orne btn-orne--petit" data-dir="1"><span class="btn-orne__shine" aria-hidden="true"></span>Suivant ›</button>
      </div>`;
    const p = open('book', html, {
      label: "Chroniques de l'Empire",
      onKey: (e) => {
        if (e.key === 'ArrowRight') go(bookPage + 1);
        if (e.key === 'ArrowLeft') go(bookPage - 1);
      },
    });
    const body = $('book-body');
    const folio = $('book-folio');
    function sync() {
      content.querySelectorAll('.book-tab').forEach((b, i) => b.setAttribute('aria-current', i === bookPage ? 'page' : 'false'));
      content.querySelector('[data-dir="-1"]').disabled = bookPage === 0;
      content.querySelector('[data-dir="1"]').disabled = bookPage === BOOK.length - 1;
      folio.textContent = `${bookPage + 1} / ${BOOK.length}`;
    }
    function go(i) {
      if (i < 0 || i >= BOOK.length || i === bookPage) return;
      const dir = i > bookPage ? 1 : -1;
      bookPage = i;
      body.classList.remove('turn-next', 'turn-prev');
      void body.offsetWidth;
      body.innerHTML = bookHtml(i);
      body.classList.add(dir > 0 ? 'turn-next' : 'turn-prev');
      audio.play('page');
      sync();
    }
    content.querySelector('.book-tabs').addEventListener('click', (e) => {
      const b = e.target.closest('[data-ch]');
      if (b) go(+b.dataset.ch);
    });
    content.querySelector('.book-nav').addEventListener('click', (e) => {
      const b = e.target.closest('[data-dir]');
      if (b) go(bookPage + +b.dataset.dir);
    });
    sync();
    return p;
  }

  /* ---------- Plan de la Cité impériale ---------- */
  // Un sceau numéroté par lieu (nom au survol, au focus et à la sélection) et une liste par
  // quartier qui sélectionne le même lieu : c'est elle qui sert au clavier et au doigt.
  function openMap() {
    const img = getMapImage && getMapImage();
    const hs = mapHotspots || {};
    const places = PLACE_GROUPS.flatMap((gr) => PLACES.filter((pl) => pl.group === gr.id && hs[pl.id]));
    const num = new Map(places.map((pl, i) => [pl.id, i + 1]));
    const pins = places.map((pl) => {
      const uv = hs[pl.id];
      return `<button type="button" class="map-pin" tabindex="-1" data-place="${pl.id}" style="left:${(uv[0] * 100).toFixed(2)}%;top:${((1 - uv[1]) * 100).toFixed(2)}%" aria-label="${num.get(pl.id)}. ${esc(pl.name)}"><span class="map-pin__dot" aria-hidden="true">${num.get(pl.id)}</span><span class="map-pin__name" aria-hidden="true">${esc(pl.name)}</span></button>`;
    }).join('');
    const index = PLACE_GROUPS.map((gr) => {
      const items = places.filter((pl) => pl.group === gr.id);
      if (!items.length) return '';
      return `<div class="map-index__group"><p class="map-index__title">${esc(gr.name)}</p><ul class="map-index__list">${items
        .map((pl) => `<li><button type="button" class="map-index__item" data-place="${pl.id}" aria-pressed="false"><span class="map-index__num" aria-hidden="true">${num.get(pl.id)}</span>${esc(pl.name)}</button></li>`)
        .join('')}</ul></div>`;
    }).join('');
    const pic = img ? `<img class="map-picture" src="${img}" alt="" draggable="false">` : `<div class="map-picture map-picture--svg">${cityPlanSvg()}</div>`;
    const html = `
      <p class="lecture__kicker">Plan de la capitale</p>
      <h2 class="lecture__title" id="lecture-title" tabindex="-1" data-autofocus>La Cité impériale</h2>
      <div class="citymap">
        <div class="citymap__view" id="citymap-view">
          <div class="map-frame" role="img" aria-label="Plan de la Cité impériale vu de dessus, nord en haut">${pic}${pins}</div>
        </div>
        <div class="citymap__side"><div class="citymap__side-in">
          <div class="map-legend" id="map-legend" aria-live="polite">
            <strong class="map-legend__name">Choisis un lieu</strong>
            <span class="map-legend__text">Touche un sceau sur le plan, ou un nom dans la liste, pour savoir ce qu'on y trouve.</span>
          </div>
          <nav class="map-index" aria-label="Lieux de la Cité impériale">${index}</nav>
        </div></div>
      </div>`;
    const p = open('map', html, { label: 'Plan de la Cité impériale' });
    const legend = $('map-legend');
    const view = $('citymap-view');
    const frame = content.querySelector('.map-frame');
    const pinOf = (id) => frame.querySelector(`.map-pin[data-place="${id}"]`);
    // Sur un écran étroit, le plan se fait glisser à l'horizontale : on part du centre de la ville.
    requestAnimationFrame(() => {
      if (view.scrollWidth > view.clientWidth) view.scrollLeft = (view.scrollWidth - view.clientWidth) / 2;
    });
    function select(id, fromList) {
      const pl = PLACES.find((x) => x.id === id);
      if (!pl) return;
      frame.querySelectorAll('.map-pin').forEach((x) => x.classList.toggle('is-active', x.dataset.place === id));
      content.querySelectorAll('.map-index__item').forEach((x) => x.setAttribute('aria-pressed', String(x.dataset.place === id)));
      const pin = pinOf(id);
      if (pin) pin.classList.add('is-seen');
      legend.classList.remove('is-in');
      void legend.offsetWidth;
      legend.innerHTML = `<strong class="map-legend__name"><span class="map-index__num" aria-hidden="true">${num.get(id)}</span>${esc(pl.name)}</strong><span class="map-legend__text">${esc(pl.text)}</span>`;
      legend.classList.add('is-in');
      if (fromList && pin && view.scrollWidth > view.clientWidth) {
        const left = pin.offsetLeft - view.clientWidth / 2;
        view.scrollTo({ left, behavior: engineReduced() ? 'auto' : 'smooth' });
      }
      if (fromList && window.matchMedia('(max-width: 760px)').matches) {
        view.scrollIntoView({ block: 'start', behavior: engineReduced() ? 'auto' : 'smooth' });
      }
      audio.play('page');
    }
    frame.addEventListener('click', (e) => {
      const b = e.target.closest('[data-place]');
      if (b) select(b.dataset.place, false);
    });
    const list = content.querySelector('.map-index');
    list.addEventListener('click', (e) => {
      const b = e.target.closest('[data-place]');
      if (b) select(b.dataset.place, true);
    });
    // Survol ou focus d'un nom de la liste : son sceau s'allume sur le plan.
    const hot = (e, on) => {
      const b = e.target.closest && e.target.closest('[data-place]');
      if (!b) return;
      const pin = pinOf(b.dataset.place);
      if (pin) pin.classList.toggle('is-hot', on);
    };
    list.addEventListener('pointerover', (e) => hot(e, true));
    list.addEventListener('pointerout', (e) => hot(e, false));
    list.addEventListener('focusin', (e) => hot(e, true));
    list.addEventListener('focusout', (e) => hot(e, false));
    return p;
  }

  /* ---------- Lettre ---------- */
  function openLetter() {
    const html = `
      <div class="letter">
        <p class="lecture__kicker">Lettre scellée</p>
        <h2 class="letter__opening" id="lecture-title" tabindex="-1" data-autofocus>${esc(LETTER.opening)}</h2>
        ${LETTER.body.map((p) => `<p>${esc(p)}</p>`).join('')}
        <p class="letter__closing">${esc(LETTER.closing)}</p>
        <p class="letter__signature">${esc(LETTER.signature)}</p>
        <span class="letter__wax" aria-hidden="true"></span>
      </div>
      <div class="lecture__actions">
        <button type="button" class="btn-orne btn-orne--or" id="letter-open"><span class="btn-orne__shine" aria-hidden="true"></span>Ouvrir le coffre</button>
      </div>`;
    const p = open('letter', html, { label: "Lettre d'invitation" });
    $('letter-open').addEventListener('click', () => {
      close();
      onOpenChest && onOpenChest();
    });
    return p;
  }

  /* ---------- Avis ---------- */
  function openNotice(i) {
    const n = NOTICES[i % NOTICES.length];
    const art = n.kind === 'wanted' ? WANTED_SVG : n.kind === 'arena' ? icon('laurel', 84) : icon('crown', 84);
    const html = `
      <div class="notice notice--${n.kind}">
        <p class="lecture__kicker">${esc(n.kicker)}</p>
        <h2 class="notice__title" id="lecture-title" tabindex="-1" data-autofocus>${esc(n.title)}</h2>
        ${n.subtitle ? `<p class="notice__subtitle">${esc(n.subtitle)}</p>` : ''}
        <div class="notice__art">${art}</div>
        ${n.body.map((p) => `<p>${esc(p)}</p>`).join('')}
        ${n.reward ? `<p class="notice__reward">${esc(n.reward)}</p>` : ''}
        <p class="notice__sign">${esc(n.sign)}</p>
      </div>`;
    return open('notice', html, { label: n.title });
  }

  return {
    get current() {
      return current;
    },
    close,
    openBook,
    openMap,
    openLetter,
    openNotice,
  };
}
