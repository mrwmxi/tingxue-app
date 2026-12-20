import './style.css';
import { SOURCES, searchAll, fetchLyrics, fetchUserPlaylists, fetchPlaylistTracks, fetchDailyRecommend, likeSong, fetchLikedIds } from './api.js';
import { Player, MODE_LABEL, fmtTime } from './player.js';
import { parseLyrics, LyricsView } from './lyrics.js';
import { restoreSession, qrLogin, logout, session } from './auth.js';
import { initSnow, festivalBanner } from './snow.js';

const $ = (id) => document.getElementById(id);
const esc = (s = '') => String(s).replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
let toastTimer;
function toast(msg) {
  $('toast').textContent = msg; $('toast').classList.add('show');
  clearTimeout(toastTimer); toastTimer = setTimeout(() => $('toast').classList.remove('show'), 3200);
}
// 封面策略：绝不用 loading=lazy（iPhone WebView lazy 外链实测全灭）；直连 + 失败占位图标
function coverImg(track, cls = '') {
  const src = track?.cover ? esc(track.cover) : './icon.svg';
  return `<img class="${cls}" src="${src}" alt="" referrerpolicy="no-referrer" onerror="this.onerror=null;this.src='./icon.svg'" />`;
}
function setCover(el, track) {
  el.referrerPolicy = 'no-referrer';
  el.onerror = () => { el.onerror = null; el.src = './icon.svg'; };
  el.src = track?.cover || './icon.svg';
}

// 主题（记住选择）
const savedTheme = localStorage.getItem('tx-theme');
if (savedTheme) document.documentElement.dataset.theme = savedTheme;
$('theme-toggle').onclick = () => {
  const next = document.documentElement.dataset.theme === 'dark' ? 'light' : 'dark';
  document.documentElement.dataset.theme = next;
  localStorage.setItem('tx-theme', next);
};
const snow = initSnow($('snow'));
$('snow-toggle').onclick = () => toast(snow.toggle() ? '飘雪开' : '飘雪关');

// 节日横幅
const fest = festivalBanner();
$('fest-title').textContent = fest.title;
$('fest-text').textContent = fest.text;

// 视图切换
let lastView = 'home';
function showView(name) {
  document.querySelectorAll('.view').forEach((v) => v.classList.toggle('on', v.id === `view-${name}`));
  document.querySelectorAll('#tabs button').forEach((b) => b.classList.toggle('on', b.dataset.view === name));
  if (name !== 'lyrics') lastView = name;
}
document.querySelectorAll('#tabs button').forEach((b) => { b.onclick = () => showView(b.dataset.view); });
$('lyrics-back').onclick = () => showView(lastView);
$('lyrics-btn').onclick = () => showView('lyrics');

// 播放器
const lyricsView = new LyricsView($('lyrics'), (t) => player.seek(t));
let likedIds = new Set();
const player = new Player($('audio'), async (type, msg) => {
  if (type === 'error') toast(msg);
  if (type === 'track' || type === 'state' || type === 'queue') renderPlayer();
  if (type === 'track') {
    const track = player.current;
    if (track) {
      try {
        const raw = await fetchLyrics(track);
        lyricsView.set(raw ? parseLyrics(raw).lines : []);
      } catch { lyricsView.set([]); }
    }
  }
});
function renderPlayer() {
  const t = player.current;
  $('play-btn').textContent = player.playing ? '⏸' : '▶';
  $('vinyl').classList.toggle('spinning', player.playing);
  $('mode-btn').textContent = MODE_LABEL[player.mode];
  if (t) {
    $('bar-title').textContent = t.title; $('bar-artist').textContent = t.artist;
    $('now-title').textContent = t.title; $('now-artist').textContent = `${t.artist} · ${t.album || ''}`;
    $('ly-title').textContent = t.title; $('ly-artist').textContent = t.artist;
    setCover($('bar-cover'), t); setCover($('vinyl-cover'), t); setCover($('ly-cover'), t);
    const liked = t.source === 'netease' && likedIds.has(Number(t.sid));
    $('like-btn').textContent = liked ? '♥' : '♡';
    $('like-btn').classList.toggle('liked', liked);
  }
  renderQueue();
  document.querySelectorAll('.track').forEach((n) => n.classList.toggle('playing', n.dataset.id === t?.id));
}
setInterval(() => {
  const a = $('audio');
  $('cur-time').textContent = fmtTime(a.currentTime);
  $('dur-time').textContent = fmtTime(a.duration);
  if (document.activeElement !== $('progress') && a.duration) {
    $('progress').value = Math.round((a.currentTime / a.duration) * 1000);
  }
  if ($('view-lyrics').classList.contains('on')) lyricsView.update(a.currentTime);
}, 250);
$('play-btn').onclick = () => player.toggle();
$('next-btn').onclick = () => player.next();
$('prev-btn').onclick = () => player.prev();
$('mode-btn').onclick = () => toast(`播放模式：${MODE_LABEL[player.cycleMode()]}`);
$('progress').oninput = (e) => { const a = $('audio'); if (a.duration) player.seek((e.target.value / 1000) * a.duration); };
$('volume').value = Math.round($('audio').volume * 100);
$('volume').oninput = (e) => player.setVolume(e.target.value / 100);
$('queue-btn').onclick = () => $('queue-drawer').classList.add('open');
$('queue-close').onclick = () => $('queue-drawer').classList.remove('open');
$('like-btn').onclick = async () => {
  const t = player.current;
  if (!t || t.source !== 'netease') return toast('红心只支持网易云歌曲');
  if (!session) return toast('先扫码登录网易云');
  const like = !likedIds.has(Number(t.sid));
  try {
    await likeSong(t.sid, like);
    like ? likedIds.add(Number(t.sid)) : likedIds.delete(Number(t.sid));
    toast(like ? '已红心 ♥' : '已取消红心'); renderPlayer();
  } catch (e) { toast(e.message); }
};

function trackRow(t, i, list) {
  const li = document.createElement('li');
  li.className = `track${t.playable ? '' : ' disabled'}`;
  li.dataset.id = t.id;
  li.innerHTML = `${coverImg(t)}<div class="meta"><div class="title">${esc(t.title)}</div>
    <div class="muted small">${esc(t.artist)}${t.album ? ' · ' + esc(t.album) : ''}${t.reason ? ' · ' + esc(t.reason) : ''}</div></div>
    <span class="badge ${t.source}">${SOURCES.find((s) => s.id === t.source)?.name || t.source}</span>
    <span class="muted small">${t.duration ? fmtTime(t.duration) : ''}</span>`;
  li.onclick = () => {
    if (!t.playable) return toast(t.reason || '不可播');
    player.playQueue(list.filter((x) => x.playable), list.filter((x) => x.playable).indexOf(t));
  };
  return li;
}
function renderList(el, tracks) {
  el.innerHTML = '';
  tracks.forEach((t, i) => el.appendChild(trackRow(t, i, tracks)));
  if (!tracks.length) el.innerHTML = '<li class="muted" style="padding:16px">没有结果</li>';
}
function renderQueue() {
  const el = $('queue-list'); el.innerHTML = '';
  player.queue.forEach((t, i) => {
    const li = trackRow(t, i, player.queue);
    li.classList.toggle('playing', i === player.index);
    const del = document.createElement('button'); del.textContent = '✕'; del.title = '移出队列';
    del.onclick = (e) => { e.stopPropagation(); player.removeAt(i); };
    li.appendChild(del); el.appendChild(li);
  });
  if (!player.queue.length) el.innerHTML = '<li class="muted" style="padding:16px">队列是空的</li>';
}

// 搜索：逐源状态 + 来源徽章 + 按源筛选
let searchResults = {}, activeFilter = 'all';
function renderFilters() {
  const el = $('source-filters'); el.innerHTML = '';
  [{ id: 'all', name: '全部' }, ...SOURCES].forEach((s) => {
    const b = document.createElement('button');
    b.textContent = s.name; b.classList.toggle('on', activeFilter === s.id);
    b.onclick = () => { activeFilter = s.id; renderFilters(); renderSearch(); };
    el.appendChild(b);
  });
}
function renderSearch() {
  const tracks = SOURCES.flatMap(({ id }) =>
    (activeFilter === 'all' || activeFilter === id) ? (searchResults[id]?.tracks || []) : []);
  renderList($('results'), tracks);
  $('source-status').textContent = SOURCES.map(({ id, name }) => {
    const r = searchResults[id];
    if (!r) return `${name}…`;
    return r.ok ? `${name} ${r.tracks.length} 首` : `${name} 失败（${r.error}）`;
  }).join(' · ');
}
async function doSearch(kw) {
  if (!kw.trim()) return;
  showView('search'); $('q').value = kw;
  searchResults = {}; renderFilters(); renderSearch();
  await searchAll(kw.trim(), (id, r) => { searchResults[id] = r; renderSearch(); });
}
$('go').onclick = () => doSearch($('q').value);
$('q').onkeydown = (e) => e.key === 'Enter' && doSearch($('q').value);
$('home-go').onclick = () => doSearch($('home-q').value);
$('home-q').onkeydown = (e) => e.key === 'Enter' && doSearch($('home-q').value);
renderFilters();

// 登录 / 歌单 / 每日推荐
let qrStop = false;
async function startQr() {
  qrStop = false;
  try {
    await qrLogin($('qr-canvas'), (s) => { $('qr-status').textContent = s; }, () => qrStop);
    $('login-modal').classList.remove('open');
    toast('登录成功'); await afterLogin();
  } catch (e) { if (!qrStop) $('qr-status').textContent = e.message; }
}
$('login-btn').onclick = async () => {
  if (session) {
    if (confirm(`已登录：${session.profile?.nickname || '网易云用户'}，退出登录？`)) {
      await logout(); location.reload();
    }
    return;
  }
  $('login-modal').classList.add('open'); startQr();
};
$('qr-refresh').onclick = startQr;
$('login-close').onclick = () => { qrStop = true; $('login-modal').classList.remove('open'); };

async function afterLogin() {
  const prof = session?.profile;
  if (!prof) return;
  $('login-btn').textContent = prof.nickname || '已登录';
  likedIds = await fetchLikedIds(prof.userId).catch(() => new Set());
  try {
    const playlists = await fetchUserPlaylists(prof.userId);
    const area = $('playlist-area');
    area.innerHTML = '<div class="playlist-grid"></div>';
    const grid = area.querySelector('.playlist-grid');
    playlists.forEach((p) => {
      const card = document.createElement('button');
      card.className = 'playlist-card';
      const isLiked = p.specialType === 5;
      card.innerHTML = `${coverImg({ cover: p.coverImgUrl })}<div>${isLiked ? '♥ ' : ''}${esc(p.name)}</div>
        <div class="muted small">${p.trackCount ?? ''} 首</div>`;
      card.onclick = async () => {
        $('playlist-tracks').innerHTML = '<li class="muted" style="padding:16px">加载中…</li>';
        try { renderList($('playlist-tracks'), await fetchPlaylistTracks(p.id)); }
        catch (e) { toast(`歌单加载失败：${e.message}`); }
      };
      grid.appendChild(card);
    });
  } catch (e) { toast(`歌单同步失败：${e.message}`); }
  try {
    const daily = await fetchDailyRecommend();
    $('daily-area').innerHTML = `<p class="muted">${daily.length ? '今天为你推荐' : '暂无推荐（可能需要登录态刷新）'}</p>`;
    renderList($('daily-tracks'), daily);
  } catch (e) { toast(`每日推荐失败：${e.message}`); }
  renderPlayer();
}
restoreSession().then((s) => { if (s) afterLogin(); });
renderPlayer();
