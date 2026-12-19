'use strict';
// Teks lagu selalu masuk lewat textContent, tidak pernah innerHTML.
const $ = (id) => document.getElementById(id);
const key = new URLSearchParams(location.search).get('k') || '';
const STYLES = ['FADE', 'SLIDE', 'ZOOM', 'BOUNCE', 'KARAOKE', 'TYPE', 'WAVE', 'GLOW',
  'HIT', 'FLIP', 'GLITCH', 'DOMINO', 'SPLIT']; // urutan = Settings.kt
const mod = (a, n) => ((a % n) + n) % n;

let st = null, lines = [], rows = [], active = -2, basePos = 0, baseAt = 0, dotSec = 0, last = 0, fails = 0;

async function poll() {
  try {
    const sent = performance.now();
    const rev = st ? st.rev : '';
    const r = await fetch(`/state?k=${encodeURIComponent(key)}&rev=${rev}`, { cache: 'no-store', signal: AbortSignal.timeout(3000) });
    if (!r.ok) throw new Error(`HTTP ${r.status}`);
    apply(await r.json(), sent, performance.now());
    fails = 0;
  } catch (e) {
    fails++;
  }
  // Satu-dua kali gagal itu wajar di Wi-Fi. Benar-benar putus: sembunyikan daripada menyiarkan lirik basi.
  document.body.style.visibility = fails < 4 ? 'visible' : 'hidden';
  setTimeout(poll, 1000);
}

function apply(next, sent, got) {
  const pos = next.pos + (next.playing ? (got - sent) / 2 * next.speed : 0);
  const jumped = !st || st.playing !== next.playing || st.rev !== next.rev || Math.abs(pos - now()) > 200;
  const restyle = !st || JSON.stringify(st.cfg) !== JSON.stringify(next.cfg);
  if (next.lines) lines = next.lines;
  st = next;
  if (jumped) { basePos = pos; baseAt = got; }
  const c = st.cfg, root = document.documentElement.style;
  root.setProperty('--text', c.text);
  root.setProperty('--line', c.rest);
  root.setProperty('--ghost', c.rest + '33'); // 20%
  root.setProperty('--accent', c.accent);
  root.setProperty('--on-accent', c.onAccent);
  root.setProperty('--card', c.bg + 'db'); // 86%, tanpa color-mix() supaya jalan di OBS lama
  document.body.classList.toggle('bare', c.bare);
  root.setProperty('--font', `${c.font * 2}px`);
  root.setProperty('--align', c.align);
  $('card').hidden = !c.card || !st.title;
  $('brand').hidden = !c.brand;
  $('title').textContent = st.title;
  $('artist').textContent = st.artist;
  if (next.lines || restyle || !lines.length) build();
}

const now = () => {
  if (!st) return 0;
  const p = basePos + (st.playing ? (performance.now() - baseAt) * st.speed : 0);
  return st.dur > 0 ? Math.min(p, st.dur) : p;
};

function build() {
  const box = $('lines');
  const texts = lines.length ? lines.map((l) => l[1] || (l[0] >= 0 ? '♪' : ' ')) : [st.message];
  box.replaceChildren(...texts.map((t) => {
    const d = document.createElement('div');
    d.textContent = t;
    d.dir = 'auto';
    return d;
  }));
  rows = [...box.children];
  box.className = st.status === 'SYNCED' ? '' : 'plain';
  active = -2;
}

function activeIndex(pos) {
  if (st.status !== 'SYNCED') return -1;
  let i = -1;
  while (i + 1 < lines.length && lines[i + 1][0] <= pos) i++;
  return i;
}

function styleFor(i) {
  return st.cfg.style === 'RANDOM' ? STYLES[(i * 5 + mod(st.seed, STYLES.length)) % STYLES.length] : st.cfg.style;
}

function enter(i) {
  const prev = rows[active];
  if (prev) { prev.className = ''; prev.textContent = lines[active][1] || '♪'; }
  active = i;
  const row = rows[i];
  if (!row) return;
  const style = styleFor(i), text = row.textContent;
  const gap = (i + 1 < lines.length ? lines[i + 1][0] : lines[i][0] + 4000) - lines[i][0];
  const sing = Math.min(7000, Math.max(200, gap * 0.9));
  row.style.setProperty('--sing', `${sing}ms`);
  row.style.setProperty('--type', `${Math.min(2500, Math.max(200, text.length * 45))}ms`);
  row.style.setProperty('--side', i % 2 ? -1 : 1);
  if (style === 'WAVE' || style === 'DOMINO') {
    row.style.setProperty('--gap', `${Math.min(80, Math.min(1200, sing * 0.6) / text.split(/\s+/).length) / 6}ms`);
    row.replaceChildren(...text.split(/(\s+)/).map((w, n) => {
      const s = document.createElement('span');
      s.textContent = w;
      s.style.setProperty('--i', n * 3);
      return s;
    }));
  } else if (style === 'KARAOKE' || style === 'TYPE' || style === 'HIT') {
    const s = document.createElement('i');
    s.textContent = text;
    row.replaceChildren(s);
  }
  row.dataset.t = text;
  row.className = `on ${style}`;
}

function frame(t) {
  requestAnimationFrame(frame);
  const dt = Math.min(t - last, 100) / 1000;
  last = t;
  if (!st || !rows.length) return;
  const pos = now();
  const i = activeIndex(pos);
  if (i !== active) enter(i);
  const box = $('lines');
  const row = rows[Math.max(i, 0)];
  const y = st.status === 'PLAIN' && st.dur > 0 ? box.scrollHeight * pos / st.dur : row.offsetTop + row.offsetHeight / 2;
  box.style.transform = `translateY(${-y}px)`;
  $('bar').firstElementChild.style.transform = `scaleX(${st.dur > 0 ? pos / st.dur : 0})`;
  if (st.playing) dotSec += dt;
  dots(dotSec);
}

// Rumus sama dengan Effects.kt
const frac = (v) => v - Math.floor(v);
const hash = (i, s) => frac(Math.sin((i + 1) * 12.9898 + s * 78.233) * 437.5453);

function dots(sec) {
  const cv = $('dots'), g = cv.getContext('2d'), kind = st.cfg.particles;
  if (cv.width !== innerWidth || cv.height !== innerHeight) { cv.width = innerWidth; cv.height = innerHeight; }
  g.clearRect(0, 0, cv.width, cv.height);
  if (kind === 'NONE') return;
  g.fillStyle = kind === 'SNOW' ? '#fff' : st.cfg.accent;
  g.textAlign = 'center';
  for (let i = 0; i < 28; i++) {
    const travel = frac(hash(i, 2) + sec * (0.04 + 0.06 * hash(i, 3)));
    const x = frac(hash(i, 1) + Math.sin(sec * (0.4 + hash(i, 4)) + i) * 0.04) * cv.width;
    const y = (kind === 'SNOW' ? travel : 1 - travel) * cv.height;
    const size = 3 + 5 * hash(i, 5);
    const blink = kind === 'FIREFLY' ? 0.5 + 0.5 * Math.sin(sec * (1.5 + 2 * hash(i, 6)) + i) : 0.8;
    g.globalAlpha = 0.67 * Math.sin(travel * Math.PI) * blink;
    if (kind === 'HEART' || kind === 'NOTE') {
      g.font = `${size * 4}px sans-serif`;
      g.fillText(kind === 'HEART' ? '♥' : '♪', x, y);
    } else {
      g.beginPath();
      g.arc(x, y, size, 0, Math.PI * 2);
      g.fill();
    }
  }
}

poll();
requestAnimationFrame(frame);
