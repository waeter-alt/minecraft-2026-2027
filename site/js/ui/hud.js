// Interface posée sur la scène (DESIGN §1.7) : écran de chargement, compteur de curiosités,
// toasts de lore, bouton son, info-bulle d'objet, bulles ancrées sur un point 3D.
import { TOTAL } from '../lore.js';

const $ = (id) => document.getElementById(id);

export function createHud({ audio }) {
  const loader = $('loader');
  const loaderBar = $('loader-bar');
  const counter = $('curio');
  const counterNum = $('curio-num');
  const counterLabel = $('curio-label');
  const soundBtn = $('sound-btn');
  const toasts = $('toasts');
  const tip = $('tip');
  const tipName = $('tip-name');
  const tipHint = $('tip-hint');
  const bubbles = $('bubbles');

  /* ---------- Chargement ---------- */
  let loaderDone = false;
  function progress(done, total) {
    if (!loaderBar || loaderDone) return;
    const k = total ? Math.min(1, done / total) : 0;
    loaderBar.style.transform = `scaleX(${Math.max(0.04, k)})`;
  }
  function hideLoader() {
    if (!loader || loaderDone) return;
    loaderDone = true;
    loaderBar && (loaderBar.style.transform = 'scaleX(1)');
    loader.classList.add('is-done');
    setTimeout(() => loader.remove(), 900);
  }

  /* ---------- Son ---------- */
  function renderSound(on) {
    soundBtn.setAttribute('aria-pressed', on ? 'true' : 'false');
    soundBtn.setAttribute('aria-label', on ? 'Couper le son' : 'Activer le son');
    soundBtn.title = on ? 'Couper le son' : 'Activer le son';
  }
  if (soundBtn) {
    if (!audio.available) soundBtn.hidden = true;
    renderSound(audio.enabled);
    soundBtn.addEventListener('click', () => {
      const on = audio.toggle();
      renderSound(on);
      if (on) setTimeout(() => audio.play('chime', { peak: 0.1 }), 120);
    });
  }

  /* ---------- Compteur ---------- */
  function setCount(n, { bump = false, master = false } = {}) {
    if (!counter) return;
    counterNum.textContent = `${n}/${TOTAL}`;
    counter.setAttribute('aria-label', `Curiosités découvertes : ${n} sur ${TOTAL}`);
    counter.classList.toggle('is-master', master);
    counterLabel.textContent = master ? 'Maître des curiosités' : 'Curiosités';
    if (bump) {
      counter.classList.remove('is-bump');
      void counter.offsetWidth;
      counter.classList.add('is-bump');
    }
  }

  /* ---------- Toasts ---------- */
  function toast({ title, text, kind = 'lore', duration = 5200 }) {
    if (!toasts) return;
    const el = document.createElement('div');
    el.className = `toast toast--${kind}`;
    el.setAttribute('role', 'status');
    el.innerHTML = `<span class="toast__seal" aria-hidden="true"></span><span class="toast__body"><span class="toast__kicker"></span><strong class="toast__title"></strong><span class="toast__text"></span></span>`;
    el.querySelector('.toast__kicker').textContent = kind === 'secret' ? 'Secret' : kind === 'feat' ? 'Exploit' : 'Curiosité découverte';
    el.querySelector('.toast__title').textContent = title;
    el.querySelector('.toast__text').textContent = text;
    toasts.appendChild(el);
    while (toasts.children.length > 3) toasts.firstElementChild.remove();
    requestAnimationFrame(() => el.classList.add('is-in'));
    let gone = false;
    const close = () => {
      if (gone) return;
      gone = true;
      el.classList.remove('is-in');
      el.classList.add('is-out');
      setTimeout(() => el.remove(), 450);
    };
    el.addEventListener('click', close);
    setTimeout(close, duration);
    return close;
  }

  /* ---------- Info-bulle d'objet ---------- */
  let tipShown = false;
  let tipTimer = 0;
  let tipX = 0;
  let tipY = 0;
  function placeTip(x, y) {
    tipX = x;
    tipY = y;
    const w = tip.offsetWidth || 180;
    const h = tip.offsetHeight || 50;
    let left = x + 18;
    let top = y + 18;
    if (left + w > window.innerWidth - 8) left = x - w - 14;
    if (top + h > window.innerHeight - 8) top = y - h - 14;
    tip.style.transform = `translate(${Math.max(8, left)}px, ${Math.max(8, top)}px)`;
  }
  function showTip(info, x, y, { autoHide = 0 } = {}) {
    if (!tip || !info) return hideTip();
    tipName.textContent = info.label || '';
    tipHint.textContent = info.hint || '';
    tipHint.hidden = !info.hint;
    placeTip(x, y);
    if (!tipShown) {
      tipShown = true;
      tip.classList.add('is-in');
    }
    clearTimeout(tipTimer);
    if (autoHide) tipTimer = setTimeout(hideTip, autoHide);
  }
  function moveTip(x, y) {
    if (tipShown) placeTip(x, y);
  }
  function hideTip() {
    clearTimeout(tipTimer);
    if (!tip || !tipShown) return;
    tipShown = false;
    tip.classList.remove('is-in');
  }

  /* ---------- Bulles ancrées sur la scène ---------- */
  const live = new Set();
  function bubble(text, anchor, { kind = '', duration = 2.2, rise = 46, key = null } = {}) {
    if (!bubbles) return null;
    // Une bulle « clé » (ex. le blason) remplace la précédente au lieu de s'empiler.
    if (key) {
      for (const o of live) {
        if (o.key === key) {
          o.el.remove();
          live.delete(o);
        }
      }
    }
    const el = document.createElement('div');
    el.className = `bubble ${kind ? 'bubble--' + kind : ''}`;
    el.textContent = text;
    el.setAttribute('role', 'status');
    bubbles.appendChild(el);
    const b = { el, anchor, t: 0, duration, rise, key };
    live.add(b);
    return b;
  }
  // Appelé à chaque frame par app.js avec une fonction monde → écran.
  // Plancher des bulles : jamais par-dessus le titre ni le HUD tant qu'ils sont affichés.
  function bubbleFloor() {
    const body = document.body;
    if (body.classList.contains('is-opening') || body.classList.contains('is-open')) return 8;
    let f = 8;
    const sub = document.querySelector('.hero-sub');
    if (sub) {
      const r = document.createRange();
      r.selectNodeContents(sub);
      const rb = r.getBoundingClientRect();
      if (rb.height) f = Math.max(f, rb.bottom + 12);
    }
    const hudEl = document.getElementById('hud');
    if (hudEl) f = Math.max(f, hudEl.getBoundingClientRect().bottom + 12);
    return f;
  }
  function updateBubbles(dt, project) {
    if (!live.size) return;
    const floor = bubbleFloor();
    for (const b of live) {
      b.t += dt;
      const k = b.t / b.duration;
      if (k >= 1) {
        b.el.remove();
        live.delete(b);
        continue;
      }
      const p = project(typeof b.anchor === 'function' ? b.anchor() : b.anchor);
      if (!p) continue;
      const appear = Math.min(1, b.t / 0.18);
      const fade = k > 0.75 ? 1 - (k - 0.75) / 0.25 : 1;
      const y = p.y - 24 - b.rise * Math.min(1, b.t / 0.6);
      // Garde la bulle entière à l'écran (objets au bord, mobile en portrait).
      if (!b.w) {
        b.w = b.el.offsetWidth || 0;
        b.h = b.el.offsetHeight || 30;
      }
      const half = b.w / 2 + 8;
      const x = Math.min(window.innerWidth - half, Math.max(half, p.x));
      b.el.style.opacity = String(appear * fade);
      b.el.style.transform = `translate(${x}px, ${Math.max(floor + b.h, y)}px) translate(-50%, -100%) scale(${0.7 + 0.3 * appear})`;
    }
  }

  return { progress, hideLoader, setCount, toast, showTip, moveTip, hideTip, bubble, updateBubbles, get tipPos() { return { x: tipX, y: tipY }; } };
}
