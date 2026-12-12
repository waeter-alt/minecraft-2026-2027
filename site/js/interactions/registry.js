// Registre des interactions (DESIGN §3.1) : survol (rim + info-bulle), clic, toucher,
// glissé mobile, parallaxe, capture du pointeur (clé), liste clavier « Objets de la table »,
// curiosités découvertes (compteur + toasts, mémorisées dans localStorage).
import { CURIOSITIES, CURIOSITY_IDS, TOTAL, EXTRA_LABELS, SECRETS } from '../lore.js';

const STORE = 'couronne.curiosites';
function loadFound() {
  try {
    const raw = JSON.parse(localStorage.getItem(STORE) || '[]');
    return new Set(Array.isArray(raw) ? raw.filter((id) => CURIOSITY_IDS.includes(id)) : []);
  } catch {
    return new Set();
  }
}
function saveFound(set) {
  try {
    localStorage.setItem(STORE, JSON.stringify([...set]));
  } catch {
    // Sans stockage : la progression vaut pour cette visite seulement.
  }
}

export function createRegistry({ engine, kit, hud, audio, canvas, isBlocked }) {
  const props = new Map();
  const found = loadFound();
  const listeners = new Set();
  const pointer = { x: -1, y: -1, inside: false, type: 'mouse' };
  let hovered = null;
  let hoveredProp = null;
  let capture = null;
  let drag = null;
  let lastTap = 0;

  /* ---------- Curiosités ---------- */
  function count() {
    return found.size;
  }
  function discover(id) {
    if (!CURIOSITY_IDS.includes(id) || found.has(id)) return false;
    found.add(id);
    saveFound(found);
    const c = CURIOSITIES.find((x) => x.id === id);
    const n = found.size;
    hud.setCount(n, { bump: true, master: n >= TOTAL });
    hud.toast({ title: c.name, text: c.text });
    audio.play('discover');
    for (const cb of listeners) cb(id, n);
    if (n >= TOTAL) {
      setTimeout(() => {
        hud.toast({ title: SECRETS.all.name, text: SECRETS.all.text, kind: 'feat', duration: 8000 });
        audio.play('fanfare');
        engine.chest.setGolden(true);
        const s = engine.chest.sealWorld && engine.chest.sealWorld();
        if (s) engine.fx.emit('sparks', s, 90, { color: ['#ffd86b', '#fff3c4', '#f2b636'], speed: 2.4, up: 2 });
      }, 900);
    }
    return true;
  }
  hud.setCount(found.size, { master: found.size >= TOTAL });
  if (found.size >= TOTAL) engine.chest.setGolden(true);

  /* ---------- Props ---------- */
  function add(prop) {
    for (const id of prop.ids) props.set(id, prop);
  }
  function infoFor(hit) {
    const p = props.get(hit.id);
    const base = engine.info(hit.id) || EXTRA_LABELS[hit.id] || { label: '', hint: '' };
    const extra = p && p.info ? p.info(hit) : null;
    // Le nom de la curiosité (lore.js) fait foi : info-bulle, liste clavier et toast disent la même chose.
    const lore = CURIOSITIES.find((c) => c.id === hit.id);
    return { ...base, ...(lore ? { label: lore.name } : {}), ...(extra || {}) };
  }

  function setHovered(hit) {
    const id = hit ? hit.id : null;
    if (id !== hovered) {
      if (hoveredProp && hoveredProp.hover) hoveredProp.hover(false, null);
      hovered = id;
      hoveredProp = id ? props.get(id) || null : null;
      engine.setHover(id && id !== 'table' ? id : null);
      if (hoveredProp && hoveredProp.hover) hoveredProp.hover(true, hit);
    } else if (hoveredProp && hoveredProp.move && hit) {
      hoveredProp.move(hit);
    }
    canvas.classList.toggle('is-hover', !!id && id !== 'table');
  }

  function activate(hit, { x, y, touch = false, keyboard = false } = {}) {
    const p = props.get(hit.id);
    if (!p || !p.click) return;
    if (touch) hud.showTip(infoFor(hit), x, y, { autoHide: 2000 });
    try {
      p.click(hit, { x, y, touch, keyboard });
    } catch (err) {
      console.error(err);
    }
    const cur = p.curiosity === undefined ? hit.id : p.curiosity;
    if (cur && !p.manualDiscover) discover(cur);
    // L'indice peut changer après l'action (dague plantée, chope vide…) : on le relit une fois
    // l'animation finie si la souris n'a pas bougé de l'objet.
    if (!touch && !keyboard) {
      setTimeout(() => {
        if (hovered === hit.id && !isBlocked() && pointer.type === 'mouse') hud.showTip(infoFor(hit), pointer.x, pointer.y);
      }, 1400);
    }
  }

  /* ---------- Pointeur ---------- */
  function onMove(e) {
    pointer.x = e.clientX;
    pointer.y = e.clientY;
    pointer.inside = true;
    pointer.type = e.pointerType;
    if (!engine.reducedMotion && e.pointerType === 'mouse') {
      engine.camera.setPointer((e.clientX / window.innerWidth) * 2 - 1, (e.clientY / window.innerHeight) * 2 - 1);
    }
    if (capture && capture.move) {
      capture.move(e);
      return;
    }
    if (drag && e.pointerType !== 'mouse') {
      const dx = e.clientX - drag.x;
      if (Math.abs(dx) > 8) drag.moved = true;
      if (drag.moved) engine.camera.setPan(drag.pan - (dx / window.innerWidth) * 14);
      return;
    }
    if (e.pointerType !== 'mouse') return;
    if (isBlocked()) {
      setHovered(null);
      hud.hideTip();
      return;
    }
    const hit = engine.pick(e.clientX, e.clientY);
    setHovered(hit);
    if (hit) hud.showTip(infoFor(hit), e.clientX, e.clientY);
    else hud.hideTip();
  }

  canvas.addEventListener('pointermove', onMove);
  canvas.addEventListener('pointerleave', () => {
    pointer.inside = false;
    engine.camera.setPointer(0, 0);
    if (!capture) {
      setHovered(null);
      hud.hideTip();
    }
  });
  canvas.addEventListener('pointerdown', (e) => {
    pointer.x = e.clientX;
    pointer.y = e.clientY;
    pointer.type = e.pointerType;
    if (e.pointerType !== 'mouse') {
      drag = { x: e.clientX, pan: engine.camera.pan, moved: false };
      engine.camera.enableGyro();
    }
    if (capture || isBlocked()) return;
    if (e.pointerType === 'mouse' && e.button === 0) {
      const hit = engine.pick(e.clientX, e.clientY);
      const p = hit && props.get(hit.id);
      if (p && p.down) p.down(hit, e);
    }
  });
  canvas.addEventListener('pointerup', (e) => {
    if (capture && capture.up) capture.up(e);
    setTimeout(() => {
      drag = null;
    }, 0);
  });
  canvas.addEventListener('click', (e) => {
    if (drag && drag.moved) return;
    if (capture && capture.click) {
      capture.click(e);
      return;
    }
    if (isBlocked()) return;
    const touch = pointer.type !== 'mouse';
    const now = performance.now();
    if (touch && now - lastTap < 60) return;
    lastTap = now;
    const hit = engine.pick(e.clientX, e.clientY, { includeStatic: true });
    if (!hit) return;
    if (touch) {
      setHovered(hit);
      setTimeout(() => {
        if (hovered === hit.id && pointer.type !== 'mouse') setHovered(null);
      }, 2000);
    }
    activate(hit, { x: e.clientX, y: e.clientY, touch });
  });
  window.addEventListener('keydown', (e) => {
    if (e.key === 'Escape' && capture && capture.cancel) {
      capture.cancel();
    }
  });

  /* ---------- Liste clavier « Objets de la table » ---------- */
  function buildList(listEl) {
    if (!listEl) return;
    const ids = [...engine.list().filter((id) => props.has(id)), 'hearth', 'window'].filter((id, i, a) => a.indexOf(id) === i && props.has(id));
    listEl.innerHTML = '';
    for (const id of ids) {
      const info = infoFor({ id, node: null });
      const li = document.createElement('li');
      const b = document.createElement('button');
      b.type = 'button';
      b.className = 'objets__btn';
      b.dataset.id = id;
      b.innerHTML = `<span class="objets__name"></span><span class="objets__hint"></span>`;
      const lore = CURIOSITIES.find((c) => c.id === id);
      b.querySelector('.objets__name').textContent = (lore && lore.name) || info.label || id;
      b.querySelector('.objets__hint').textContent = (info.hint || '').replace(/^Clic\s*:\s*/i, '');
      li.appendChild(b);
      listEl.appendChild(li);
    }
    listEl.addEventListener('focusin', (e) => {
      const b = e.target.closest('[data-id]');
      if (!b || isBlocked()) return;
      setHovered({ id: b.dataset.id, node: null });
      const p = kit.toScreen(kit.world(b.dataset.id));
      if (p) hud.showTip(infoFor({ id: b.dataset.id }), p.x, p.y);
    });
    listEl.addEventListener('focusout', () => {
      setHovered(null);
      hud.hideTip();
    });
    listEl.addEventListener('click', (e) => {
      const b = e.target.closest('[data-id]');
      if (!b || isBlocked()) return;
      const id = b.dataset.id;
      const point = kit.world(id);
      const s = kit.toScreen(point) || { x: window.innerWidth / 2, y: window.innerHeight / 2 };
      activate({ id, node: null, point }, { x: s.x, y: s.y, keyboard: true });
    });
  }

  return {
    add,
    activate,
    discover,
    count,
    found,
    pointer,
    infoFor,
    setHovered,
    buildList,
    onDiscover(cb) {
      listeners.add(cb);
      return () => listeners.delete(cb);
    },
    capture(handler) {
      capture = handler;
      setHovered(null);
      hud.hideTip();
    },
    release() {
      capture = null;
    },
    get captured() {
      return !!capture;
    },
    get hovered() {
      return hovered;
    },
  };
}
