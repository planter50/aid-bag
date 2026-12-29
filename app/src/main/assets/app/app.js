'use strict';
// Aid Bag: every screen of the app. All data comes from /api and /wiki, which the phone answers from the APK.
const $ = (s, r) => (r || document).querySelector(s), $$ = (s, r) => [...(r || document).querySelectorAll(s)];
function h(tag, props, ...kids) {
  const [t, ...cls] = tag.split('.'), e = document.createElement(t); if (cls.length) e.className = cls.join(' ');
  for (const [k, v] of Object.entries(props || {})) { if (v == null || v === false) continue; if (k.startsWith('on')) e.addEventListener(k.slice(2), v); else if (k === 'html') e.innerHTML = v; else e.setAttribute(k, v === true ? '' : v); }
  e.append(...kids.flat(9).filter(x => x != null && x !== false)); return e;
}
const ICON = {
  search: '<circle cx="10.5" cy="10.5" r="6.5"/><path d="M15.5 15.5L21 21"/>', back: '<path d="M20 12H4M11 5l-7 7 7 7"/>', x: '<path d="M5 5l14 14M19 5L5 19"/>', star: '<path d="M6 3h12v18l-6-5-6 5z"/>', list: '<path d="M4 6h16M4 12h16M4 18h10"/>', clock: '<circle cx="12" cy="12" r="8.5"/><path d="M12 7v5.4l3.6 2"/>', home: '<path d="M3 11l9-7.5L21 11M5.5 9.5V20h13V9.5"/>', grid: '<path d="M4 4h6.5v6.5H4zM13.5 4H20v6.5h-6.5zM4 13.5h6.5V20H4zM13.5 13.5H20V20h-6.5z"/>', find: '<path d="M4 5h16M4 10h7M4 15h5"/><circle cx="15.5" cy="14.5" r="4"/><path d="M18.5 17.5L21 20"/>', text: '<path d="M3 19l5.5-14L14 19M5 14.5h7M15 19l3.2-8 3.3 8M16.2 16.3h4.2"/>', up: '<path d="M5 15l7-7 7 7"/>', down: '<path d="M5 9l7 7 7-7"/>', dice: '<path d="M4 4h16v16H4z"/><path d="M8.5 8.5h.01M15.5 15.5h.01M12 12h.01"/>', go: '<path d="M9 5l7 7-7 7"/>', info: '<circle cx="12" cy="12" r="8.5"/><path d="M12 11v5M12 7.8h.01"/>', bin: '<path d="M5 7h14M10 7V4h4v3M7 7l1 13h8l1-13"/>', share: '<path d="M12 15V3M8 7l4-4 4 4M5 12v8h14v-8"/>' };
if (!Element.prototype.replaceChildren) Element.prototype.replaceChildren = function (...n) { while (this.lastChild) this.lastChild.remove(); this.append(...n); }; // older phones
const icon = n => { const d = document.createElement('span'); d.innerHTML = `<svg class="i" viewBox="0 0 24 24" aria-hidden="true">${ICON[n]}</svg>`; return d.firstChild; };
const P = window.Phone || { open: u => window.open(u), share() {}, bars() {}, tick() {}, version: () => 'preview', night: () => matchMedia('(prefers-color-scheme: dark)').matches };

// --- what the app remembers, on this phone only ---
const KEY = 'aid-bag-v1', S = Object.assign({ theme: 'auto', size: 100, saved: [], seen: [], words: [], pos: {} }, (() => { try { return JSON.parse(localStorage.getItem(KEY)) || {}; } catch (e) { return {}; } })());
const keep = () => { try { localStorage.setItem(KEY, JSON.stringify(S)); } catch (e) { /* storage is full or off */ } };
const isSaved = p => S.saved.some(x => x.path === p);
const night = () => S.theme === 'dark' || (S.theme === 'auto' && P.night());
const get = async (u, q) => { const r = await fetch('/api/' + u + (q ? '?' + new URLSearchParams(q) : '')); const j = await r.json(); if (!r.ok) throw new Error(j.error || 'Error'); return j; };
const num = n => Number(n).toLocaleString('en-US');

// --- moving around ---
const app = $('#app'), over = $('#over'), tabs = $('#tabs'); let T, turn = 0;
const link = (p, s) => '#/a/' + encodeURIComponent(p) + (s ? '?s=' + encodeURIComponent(s) : '');
const go = u => { location.hash = u; };
const openArticle = (p, s) => go(link(p, s));
const TABS = [['#/', 'home', 'Home'], ['#/topics', 'grid', 'Topics'], ['#/saved', 'star', 'Saved'], ['#/history', 'clock', 'History']];
let depth = 0;
const back = () => { if (closeTop()) return; if (depth > 0) history.back(); else location.replace('#/'); };
function show(tab, ...nodes) { document.body.className = ''; app.replaceChildren(...nodes); tabs.hidden = !tab; tabs.replaceChildren(...TABS.map(([u, i, n]) => h('a', { href: u, 'aria-current': u === tab ? 'page' : null }, icon(i), n))); }
const bar = (title, ...more) => h('div.bar', null, h('button.round', { 'aria-label': 'Back', onclick: back }, icon('back')), h('h1', null, title), more);

const layers = [];
function closeTop() { const l = layers.pop(); if (!l) return false; l(); return true; }
window.goBack = () => { if (closeTop()) return true; if (depth > 0) { history.back(); return true; } if (location.hash && location.hash !== '#/') { location.replace('#/'); return true; } return false; };
function sheet(title, body, cls) {
  while (closeTop()); const was = document.activeElement; const off = () => { over.replaceChildren(); if (was && was.focus) was.focus({ preventScroll: true }); };
  const x = h('button.round', { 'aria-label': 'Close', onclick: () => closeTop() }, icon('x'));
  over.replaceChildren(h('div.shade', { onclick: () => closeTop() }), h('div.sheet', { role: 'dialog', 'aria-label': title }, h('header', null, h('h2', null, title), x), h('div.body' + (cls ? '.' + cls : ''), null, body))); layers.push(off); x.focus({ preventScroll: true });
}

const row = (a, more) => h('button.row', { onclick: () => openArticle(a.path) }, h('b', null, a.title), a.also && h('span.also', null, 'Also called ' + a.also), a.snippet ? h('p', { html: a.snippet }) : a.about && h('p', null, a.about), more);
const none = (t, s) => h('div.none', null, h('b', null, t), s);
const field = () => h('button.field', { onclick: () => go('#/search') }, icon('search'), h('span', null, 'Search conditions, drugs, injuries'));

let group = 0;
function home() {
  const cells = h('div.cells'), seg = h('div.seg', { role: 'group', 'aria-label': 'First aid' });
  const draw = () => { seg.replaceChildren(...T.firstaid.map((g, i) => h('button', { 'aria-pressed': String(i === group), onclick: () => { group = i; draw(); } }, g.name))); cells.replaceChildren(...T.firstaid[group].items.map(([p, n]) => h('button', { onclick: () => openArticle(p) }, n))); }; draw();
  const last = S.seen[0];
  show('#/', h('div.scroll', null, h('div.bag.home1', null, h('div.in', null, h('div.brand', null, h('h1.tape', null, 'Aid Bag'), h('button.round', { 'aria-label': 'About this app', onclick: () => go('#/about') }, icon('info'))), field())),
    h('div.in', null,
      last && h('section', null, h('button.resume', { onclick: () => openArticle(last.path, '~') }, h('div', null, h('span', null, 'Continue reading'), h('b', null, last.title)), icon('go'))),
      h('section', null, h('h2', null, 'First aid'), seg, cells),
      h('section', null, h('h2', null, 'Topics'), h('div.cells', { style: 'margin-top:0' }, T.topics.slice(0, 8).map(topicCell)), h('button.go', { onclick: () => go('#/topics') }, 'All topics', icon('go'))),
      h('section', null, h('button.go', { onclick: async () => openArticle((await get('random')).path) }, icon('dice'), 'Read something new')),
      h('p.fine', null, 'In an emergency, call 911 or your local number first. These are Wikipedia articles. They can be wrong or out of date, and they do not replace training or a doctor. ', h('a', { href: '#/about' }, 'About this app')))));
}
const topicCell = t => h('button', { onclick: () => go('#/topic/' + t.id) }, t.name);
function topics() { show('#/topics', h('div.bag.home1', null, h('div.in', null, h('h1.tape', { style: 'display:inline-block;margin-bottom:1rem' }, 'Topics'), field())), h('div.scroll', null, h('div.in', null, h('section', null, h('p', { style: 'color:var(--soft);margin-bottom:.9rem' }, 'The most important articles of each topic come first.'), h('div.cells', { style: 'margin:0 0 1.5rem' }, T.topics.map(topicCell)))))); }
async function topic(id) {
  const n = T.topics.findIndex(t => t.id === id), t = T.topics[n]; if (!t) return go('#/topics'); const list = h('div'), more = h('button.go', { hidden: true }, 'Show more'), c = h('span.count'); let at = 0, me = turn;
  show('#/topics', bar(t.name, c), h('div.scroll', null, h('div.in', null, list, more)));
  const load = async () => { const r = await get('topic', { t: n, from: at }); if (me !== turn) return; at += r.items.length; c.textContent = num(r.total) + ' articles'; list.append(...r.items.map(a => row(a))); more.hidden = at >= r.total; }; more.onclick = load; await load(); return () => at;
}
function kept(which) {
  const list = S[which], saved = which === 'saved', tab = saved ? 'saved' : 'history', box = h('div');
  const draw = () => box.replaceChildren(...(list.length ? list.map(a => h('div.item', null, row(a), h('button.round', { 'aria-label': 'Remove ' + a.title, onclick: () => { list.splice(list.indexOf(a), 1); keep(); draw(); } }, icon(saved ? 'bin' : 'x')))) : [saved ? none('No saved articles yet', 'Open an article and tap Save at the bottom to keep it here.') : none('Nothing read yet', 'Articles that you open show up here.')])); draw();
  show('#/' + tab, h('div.bag.home1', null, h('div.in', null, h('h1.tape', { style: 'display:inline-block;margin-bottom:1rem' }, saved ? 'Saved' : 'History'), field())), h('div.scroll', null, h('div.in', { style: 'padding-bottom:1.5rem' }, box, !saved && list.length > 0 && h('button.go', { onclick: () => sheet('Clear the history?', [h('p', null, 'This removes the list of articles that you have read. Saved articles stay.'), h('div.btns', null, h('button.btn', { onclick: () => { list.length = 0; S.pos = {}; keep(); closeTop(); kept('seen'); } }, 'Clear history'), h('button.btn.plain', { onclick: () => closeTop() }, 'Keep it'))]) }, icon('bin'), 'Clear history'))));
}

// --- search ---
function search(q0, full) {
  const inp = h('input', { type: 'search', placeholder: 'Search', value: q0 || '', 'aria-label': 'Search', autocomplete: 'off', autocapitalize: 'off', spellcheck: 'false', enterkeyhint: 'search' }), clear = h('button', { 'aria-label': 'Clear', hidden: !q0, onclick: () => { inp.value = ''; inp.focus(); typed(); } }, icon('x')), out = h('div.in', { style: 'padding-bottom:1.5rem' }), me = turn; let n = 0, timer;
  show('', h('div.bar', null, h('button.round', { 'aria-label': 'Back', onclick: back }, icon('back')), h('div.field', null, icon('search'), inp, clear)), h('div.scroll', null, out));
  const start = () => out.replaceChildren(S.words.length ? h('div', null, h('p.label', { style: 'padding-bottom:.7rem' }, 'Recent searches'), h('div.chips', null, S.words.map(w => h('button', { onclick: () => run(w) }, w))), h('button.go', { onclick: () => { S.words = []; keep(); start(); } }, 'Clear recent searches')) : none('Search every article', 'Type a condition, a drug, an injury or a symptom. Common names and small typing mistakes work too.'));
  const set = u => { if (location.hash !== u) { history.replaceState(history.state, '', u); here = u; } };
  const typed = async () => {
    const q = inp.value.trim(), k = ++n; clear.hidden = !inp.value; set('#/search' + (q ? '?q=' + encodeURIComponent(q) : '')); if (!q) return start();
    const r = await get('suggest', { q }); if (k !== n || me !== turn) return; out.replaceChildren(...r.map(a => row(a)), h('button.go', { onclick: () => run(q) }, icon('search'), `Search inside all articles for "${q}"`));
  };
  const run = async q => {
    q = q.trim(); if (!q) return; const k = ++n; clearTimeout(timer); inp.value = q; clear.hidden = false; inp.blur(); S.words = [q, ...S.words.filter(w => w.toLowerCase() !== q.toLowerCase())].slice(0, 12); keep(); set('#/search?q=' + encodeURIComponent(q) + '&all=1');
    const slow = setTimeout(() => { if (k === n) out.replaceChildren(h('p.wait', { role: 'status' }, 'Searching...')); }, 250); const r = await get('search', { q }); clearTimeout(slow); if (k !== n || me !== turn) return;
    out.replaceChildren(...[r.guess && h('p.label', null, `Nothing is called "${q}". Showing results for "${r.guess}".`), r.names.length && !r.guess && h('p.label', null, 'By name'), ...r.names.map(a => row(a)), r.text.length && h('p.label', null, 'Found in the text'), ...r.text.map(a => row(a)), r.slow && none('The full text took too long to search', 'Showing articles by name only. Search again to retry.'), !r.slow && !r.names.length && !r.text.length && none(`No article has "${q}"`, 'Try fewer or simpler words.')].filter(Boolean));
    $('.scroll').scrollTop = 0; restore();
  };
  inp.addEventListener('input', () => { clearTimeout(timer); timer = setTimeout(typed, 70); }); inp.addEventListener('keydown', e => { if (e.key === 'Enter') run(inp.value); });
  if (full && q0) return run(q0); if (q0) return typed(); start(); inp.focus();
}

// --- an article ---
let A = null; // the open article
async function article(path, sec) {
  const me = turn, frame = h('iframe', { sandbox: 'allow-same-origin', title: 'Article' }), prog = h('div.prog'), ttl = h('h1', null, path.replace(/_/g, ' ')), slot = h('div'); const f = A = { path, title: '', about: '', frame, slot };
  const save = h('button', { onclick: () => toggleSave(f, save) }), paint = () => { const on = isSaved(f.path); save.setAttribute('aria-pressed', String(on)); save.replaceChildren(icon('star'), on ? 'Saved' : 'Save'); }; f.paint = paint; paint();
  show('', h('div.bar', null, h('button.round', { 'aria-label': 'Back', onclick: back }, icon('back')), ttl, h('button.round', { 'aria-label': 'Home', onclick: () => go('#/') }, icon('home')), h('button.round', { 'aria-label': 'Search', onclick: () => go('#/search') }, icon('search'))), slot, h('div.art', null, prog, frame), h('div.tools', null, h('button', { onclick: contents }, icon('list'), 'Contents'), h('button', { onclick: finder }, icon('find'), 'Find'), h('button', { onclick: textSheet }, icon('text'), 'Text'), save));
  const info = await get('about', { path }); if (me !== turn) return;
  if (info.missing) { $('.art').replaceChildren(h('div.in', null, none(`"${info.title}" is not in Aid Bag`, 'It is not one of the medical articles.'), h('button.btn', { onclick: () => go('#/search?q=' + encodeURIComponent(info.title) + '&all=1') }, 'Search for it'))); $('.tools').remove(); return; }
  f.path = info.path; f.title = info.title; f.about = info.about || ''; ttl.textContent = info.title; paint();
  const at = here; frame.addEventListener('load', () => { if (me !== turn) return; const d = f.doc = frame.contentDocument, w = f.win = frame.contentWindow; if (!d || !d.body) return; dress(f); fit(f);
    S.seen = [{ path: f.path, title: f.title, about: f.about }, ...S.seen.filter(x => x.path !== f.path)].slice(0, 200); keep();
    const y = coming ? spots[at] : sec === '~' ? (S.pos[f.path] || 0) * d.documentElement.scrollHeight : 0; if (sec && sec !== '~' && !coming) jump(sec); else if (y) w.scrollTo(0, y);
    frame.classList.add('on'); let tick = 0; w.addEventListener('scroll', () => { if (tick) return; tick = requestAnimationFrame(() => { tick = 0; if (me !== turn) return; const e = d.documentElement, m = e.scrollHeight - e.clientHeight; prog.style.width = m > 0 ? w.scrollY / m * 100 + '%' : 0; spots[at] = w.scrollY; f.y = w.scrollY / e.scrollHeight; }); }, { passive: true });
    d.addEventListener('click', e => tap(f, e));
  });
  frame.src = '/wiki/' + info.path.split('/').map(encodeURIComponent).join('/');
}
const remember = () => { if (A && A.y != null) { S.pos[A.path] = +A.y.toFixed(4); const k = Object.keys(S.pos); if (k.length > 150) delete S.pos[k[0]]; keep(); } };
addEventListener('visibilitychange', remember); addEventListener('pagehide', remember);
function look(f) { const r = f.doc.documentElement; r.classList.remove('skin-theme-clientpref-os', 'skin-theme-clientpref-night', 'skin-theme-clientpref-day'); r.classList.add(night() ? 'skin-theme-clientpref-night' : 'skin-theme-clientpref-day'); r.classList.toggle('aid-night', night()); r.style.setProperty('--aid', S.size / 100); }
/** Makes a web page comfortable on a phone: wide tables scroll, side boxes fold. */
function dress(f) {
  const d = f.doc; look(f); d.documentElement.classList.add('aid');
  $$('table', d).forEach(t => { if (t.closest('.aid-wide, .navbox, .infobox') || t.matches('.infobox, .navbox, .sidebar, .ambox, .mbox-small, [role=presentation]')) return; const b = d.createElement('div'); b.className = 'aid-wide'; t.replaceWith(b); b.append(t); });
  $$('.navbox, .sidebar, .navbox-styles + .navbox', d).forEach(t => { if (t.closest('details')) return; const x = d.createElement('details'), s = d.createElement('summary'); const name = $('.navbox-title [id], .sidebar-title, .sidebar-title-with-pretitle, .navbox-title', t); s.textContent = (name ? name.textContent.replace(/\s+/g, ' ').replace(/^ ?v ?t ?e ?/i, '').trim() : '') || 'Related articles'; x.className = 'aid-more'; t.replaceWith(x); x.append(s, t); });
}
/** Anything that is still wider than the screen gets its own sideways scroll. */
function fit(f) { const d = f.doc, m = d.documentElement.clientWidth; if (d.documentElement.scrollWidth <= m + 1) return; $$('.mw-parser-output > *, .mw-parser-output > section > *, .mw-parser-output section section > *', d).forEach(x => { if (x.tagName !== 'SECTION' && (x.scrollWidth > x.clientWidth + 1 || x.getBoundingClientRect().right > m + 1)) x.classList.add('aid-scroll'); });
  $$('table', d).forEach(t => { if (t.getBoundingClientRect().right <= m + 1 || t.closest('.aid-wide') || t.parentElement.closest('table')) return; const b = d.createElement('div'); b.className = 'aid-wide'; t.replaceWith(b); b.append(t); });
  if (d.documentElement.scrollWidth > m + 1) $('.mw-parser-output', d).classList.add('aid-scroll'); }
const heads = d => $$('#mw-content-text h2, #mw-content-text h3', d).filter(x => !x.closest('details, table') && x.textContent.trim());
function jump(id) { const e = A.doc.getElementById(id) || A.doc.getElementsByName(id)[0]; if (!e) return; let p = e; while ((p = p.parentElement)) if (p.tagName === 'DETAILS') p.open = true; e.scrollIntoView(); }
function toggleSave(f, b) { if (!f.title) return; if (isSaved(f.path)) S.saved = S.saved.filter(x => x.path !== f.path); else S.saved.unshift({ path: f.path, title: f.title, about: f.about }); keep(); P.tick(); f.paint(); }
function contents() {
  if (!A.doc) return; const hs = heads(A.doc), y = A.win.scrollY + 90; let now = -1; hs.forEach((x, i) => { if (x.getBoundingClientRect().top + A.win.scrollY <= y) now = i; });
  sheet(A.title, [h('button', { class: now < 0 ? 'now' : '', onclick: () => { closeTop(); A.win.scrollTo(0, 0); } }, 'Introduction'), ...hs.map((x, i) => h('button', { class: (x.tagName === 'H3' ? 'l3' : '') + (i === now ? ' now' : ''), onclick: () => { closeTop(); x.scrollIntoView(); } }, x.textContent.trim()))], 'toc'); const n = $('.toc .now'); if (n) n.scrollIntoView({ block: 'center' });
}
function textSheet() {
  const out = h('span', { style: 'min-width:3.4em;text-align:right' }, S.size + '%'), themes = h('div.seg', { style: 'margin:0;padding:2px' }); const seg = () => themes.replaceChildren(...[['auto', 'Same as phone'], ['light', 'Light'], ['dark', 'Dark']].map(([k, n]) => h('button', { 'aria-pressed': String(S.theme === k), onclick: () => { S.theme = k; keep(); theme(); seg(); } }, n))); seg();
  sheet('Text and colors', [h('h3', null, 'Text size'), h('div.size', null, h('input', { type: 'range', min: 80, max: 200, step: 10, value: S.size, 'aria-label': 'Text size', oninput: e => { S.size = +e.target.value; out.textContent = S.size + '%'; keep(); if (A && A.doc) { const r = A.win.scrollY / A.doc.documentElement.scrollHeight; look(A); A.win.scrollTo(0, r * A.doc.documentElement.scrollHeight); } } }), out), h('h3', null, 'Colors'), themes, A && A.title && h('div.btns', null, h('button.btn.plain', { onclick: () => P.share(A.title, `${A.title}\n${A.about}\nhttps://en.wikipedia.org/wiki/${encodeURIComponent(A.path)}`) }, 'Share this article'))]);
}

// Find in the article
function finder() {
  if (!A.doc) return; const f = A; while (closeTop()); let hits = [], at = -1, timer; const c = h('span.count', { role: 'status' }), inp = h('input', { type: 'search', placeholder: 'Find in this article', 'aria-label': 'Find in this article', autocomplete: 'off', autocapitalize: 'off', spellcheck: 'false', enterkeyhint: 'search' });
  const wipe = () => { $$('mark.aid', f.doc).forEach(m => { const p = m.parentNode; m.replaceWith(...m.childNodes); p.normalize(); }); hits = []; };
  const move = d => { if (!hits.length) return; if (hits[at]) hits[at].classList.remove('on'); at = (at + d + hits.length) % hits.length; const m = hits[at]; let p = m; while ((p = p.parentElement)) if (p.tagName === 'DETAILS') p.open = true; m.classList.add('on'); m.scrollIntoView({ block: 'center' }); c.textContent = `${at + 1} of ${hits.length}`; };
  const run = () => {
    wipe(); const q = inp.value.trim().toLowerCase(); at = -1; c.textContent = ''; if (q.length < 2) return; const w = f.doc.createTreeWalker(f.doc.getElementById('mw-content-text') || f.doc.body, 4), todo = []; let n;
    while ((n = w.nextNode()) && todo.length < 600) if (n.data.toLowerCase().includes(q) && !n.parentElement.closest('style, script') && n.parentElement.getClientRects().length) todo.push(n);
    for (const t of todo) { let x = t, i; while (hits.length < 999 && (i = x.data.toLowerCase().indexOf(q)) >= 0) { const m = x.splitText(i), rest = m.splitText(q.length), k = f.doc.createElement('mark'); k.className = 'aid'; m.replaceWith(k); k.append(m); hits.push(k); x = rest; } }
    if (!hits.length) c.textContent = 'None'; else { const y = hits.findIndex(m => m.getBoundingClientRect().top > 0); at = (y < 0 ? 0 : y) - 1; move(1); }
  };
  const off = () => { wipe(); f.slot.replaceChildren(); };
  inp.addEventListener('input', () => { clearTimeout(timer); timer = setTimeout(run, 180); }); inp.addEventListener('keydown', e => { if (e.key === 'Enter') { if (hits.length) move(e.shiftKey ? -1 : 1); else run(); } });
  f.slot.replaceChildren(h('div.finder', null, h('div.field', null, inp, c), h('button.round', { 'aria-label': 'Previous', onclick: () => move(-1) }, icon('up')), h('button.round', { 'aria-label': 'Next', onclick: () => move(1) }, icon('down')), h('button.round', { 'aria-label': 'Close find', onclick: () => closeTop() }, icon('x')))); layers.push(off); inp.focus();
}

// Taps inside an article
const inside = u => u.origin === location.origin && u.pathname.startsWith('/wiki/');
function tap(f, e) {
  const img = e.target.closest && e.target.closest('img'), a = e.target.closest && e.target.closest('a[href]');
  if (img && img.naturalWidth > 60 && (!a || a.closest('figure, .thumb, .infobox, .gallery, .mw-file-description') || a.querySelector('img') === img)) { e.preventDefault(); return picture(f, img); }
  if (!a) return; e.preventDefault(); let u; try { u = new URL(a.getAttribute('href'), f.doc.baseURI); } catch (x) { return; }
  if (inside(u)) {
    const p = decodeURIComponent(u.pathname.slice(6)), id = decodeURIComponent(u.hash.slice(1));
    if (p === decodeURIComponent(f.win.location.pathname.slice(6))) return /^cite_note|^CITEREF/.test(id) ? note(f, id) : id && jump(id);
    return openArticle(p, id);
  }
  web(u.href);
}
function web(url) { if (!/^https?:/.test(url)) return; sheet('This link is on the web', [h('p', null, 'Aid Bag has no internet access. Your browser can open the link if your phone is online.'), h('p', { style: 'color:var(--soft);font-size:.93rem' }, url), h('div.btns', null, h('button.btn', { onclick: () => { closeTop(); P.open(url); } }, 'Open in browser'), h('button.btn.plain', { onclick: () => closeTop() }, 'Stay here'))]); }
function note(f, id) {
  const li = f.doc.getElementById(id); if (!li) return; const c = li.cloneNode(true); $$('.mw-cite-backlink, .mw-linkback-text, [rel~="mw:referencedBy"], style, .Z3988', c).forEach(x => x.remove()); const box = h('div'); $$('a[href]', c).forEach(a => { const u = new URL(a.getAttribute('href'), f.doc.baseURI); a.setAttribute('href', u.href); a.removeAttribute('target'); }); box.append(...[...c.childNodes].map(x => document.importNode(x, true)));
  box.addEventListener('click', e => { const a = e.target.closest('a[href]'); if (!a) return; e.preventDefault(); const u = new URL(a.href); if (inside(u)) { const h2 = decodeURIComponent(u.hash.slice(1)), p = decodeURIComponent(u.pathname.slice(6)); closeTop(); if (p === decodeURIComponent(f.win.location.pathname.slice(6))) note(f, h2); else openArticle(p, h2); } else web(u.href); }); sheet('Source', box);
}
function picture(f, img) {
  const cap = img.closest('figure, .thumb, .gallerybox, td'), c = cap && (cap.querySelector('figcaption, .thumbcaption, .gallerytext, .infobox-caption')), big = h('img', { src: img.src, alt: img.alt }); let z = 1, x = 0, y = 0; const pts = new Map(); let d0 = 0, z0 = 1, moved = 0;
  const put = () => { z = Math.max(1, Math.min(6, z)); if (z === 1) x = y = 0; big.style.transform = `translate(${x}px,${y}px) scale(${z})`; }, box = h('div.pic', null, big), dist = () => { const [a, b] = [...pts.values()]; return Math.hypot(a.x - b.x, a.y - b.y); };
  box.addEventListener('pointerdown', e => { pts.set(e.pointerId, { x: e.clientX, y: e.clientY }); moved = 0; if (pts.size === 2) { d0 = dist(); z0 = z; } });
  box.addEventListener('pointermove', e => { const p = pts.get(e.pointerId); if (!p) return; const dx = e.clientX - p.x, dy = e.clientY - p.y; moved += Math.abs(dx) + Math.abs(dy); p.x = e.clientX; p.y = e.clientY; if (pts.size === 2) z = z0 * dist() / d0; else if (z > 1) { x += dx; y += dy; } put(); });
  const up = e => { pts.delete(e.pointerId); }; box.addEventListener('pointerup', up); box.addEventListener('pointercancel', up); box.addEventListener('click', () => { if (moved > 8) return; z = z > 1 ? 1 : 2.5; put(); });
  while (closeTop()); over.replaceChildren(h('div.view', { role: 'dialog', 'aria-label': 'Picture' }, h('button.round', { 'aria-label': 'Close', onclick: () => closeTop() }, icon('x')), box, h('p', null, c ? c.textContent.trim() : img.alt || 'Tap the picture to enlarge it.'))); layers.push(() => over.replaceChildren()); P.bars('#0b0f0b'); layers[layers.length - 1] = () => { over.replaceChildren(); theme(); };
}

async function about() {
  const i = await get('info'); show('#/', bar('About'), h('div.scroll', null, h('div.in.about', { style: 'padding-bottom:2rem' },
    h('section', null, h('p.warn', null, 'In an emergency, call 911 or your local number first. Aid Bag is a reference, not medical advice. Its articles are written by volunteers and can be wrong or out of date. No doctor has checked this app. For your own health, and before you take or give a drug, ask a doctor or a pharmacist.')),
    h('h2', null, 'What is inside'), h('p', null, `${num(i.articles)} medical articles from the English Wikipedia with their pictures, as of October 10, 2026. You can find them by ${num(i.names)} names, or by any word in their text.`), h('p', null, 'Everything is stored in the app. It has no internet permission, so it cannot send or load anything. Your searches, history and saved articles stay on this phone.'), h('p', null, 'Links to other websites, and videos, are not included.'),
    h('h2', null, 'Credits'), h('p', null, 'The text is from Wikipedia and its editors, under the ', h('a.text', { href: '#', onclick: e => { e.preventDefault(); web('https://creativecommons.org/licenses/by-sa/4.0/'); } }, 'Creative Commons Attribution-ShareAlike 4.0 license'), '. The foot of each article links to its original and its authors. Pictures have their own free licenses, which are listed on Wikipedia.'), h('p', null, 'The offline copy was packed by openZIM and Kiwix. Aid Bag reads it with their libzim and changes the layout for phones. Aid Bag is not affiliated with or endorsed by Wikipedia, the Wikimedia Foundation or Kiwix. Wikipedia is a trademark of the Wikimedia Foundation.'), h('p', null, 'The app is free software under the GNU General Public License 3. ', h('a.text', { href: '#', onclick: e => { e.preventDefault(); web('https://github.com/planter50/aid-bag'); } }, 'See the code')),
    h('h2', null, 'Text and colors'), h('button.btn.plain', { onclick: textSheet }, 'Change text size and colors'), h('p.fine', null, 'Version ' + P.version()))));
}

// --- the router ---
let here = '', coming = false; const spots = {};
const restore = () => { const y = spots[here], s = $('.scroll'); if (coming && y && s) s.scrollTop = y; };
app.addEventListener('scroll', e => { if (e.target.classList && e.target.classList.contains('scroll')) spots[here] = e.target.scrollTop; }, true);
async function route() {
  while (closeTop()); remember(); A = null; turn++; const st = history.state; coming = !!(st && st.d != null); if (coming) depth = st.d; else { depth = here ? depth + 1 : 0; history.replaceState({ d: depth }, ''); }
  here = location.hash || '#/'; const [p, qs] = here.slice(1).split(/\?(.*)/s), q = new URLSearchParams(qs || ''), [, page, arg] = p.split('/'); const y = spots[here];
  try {
    if (page === 'a') await article(decodeURIComponent(arg), q.get('s')); else if (page === 'search') await search(q.get('q'), q.get('all')); else if (page === 'topics') topics(); else if (page === 'topic') await topic(arg); else if (page === 'saved' || page === 'history') kept(page === 'history' ? 'seen' : 'saved'); else if (page === 'about') await about(); else home();
    if (coming && y && page !== 'a') { const s = $('.scroll'); if (s) s.scrollTop = y; } else if (!coming) delete spots[here];
  } catch (e) { console.error(e); app.replaceChildren(bar('Aid Bag'), h('div.in', null, none('This could not be opened', String(e.message || e)), h('button.btn', { onclick: () => location.reload() }, 'Try again'))); }
}
function theme() { const n = night(); document.documentElement.classList.toggle('night', n); P.bars(n ? '#1f261f' : '#333d33'); if (A && A.doc) look(A); }
addEventListener('themechange', theme); addEventListener('hashchange', route); matchMedia('(prefers-color-scheme: dark)').addEventListener('change', theme);
theme(); fetch('topics.json').then(r => r.json()).then(t => { T = t; route(); });
