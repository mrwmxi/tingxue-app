// 歌词解析：yrc 逐字优先，lrc 逐行兜底
// yrc 行: [startMs,durMs](wordStart,wordDur,0)词...
// lrc 行: [mm:ss.xx]文本（头部 JSON 行 {t,c} 跳过/作词作曲保留为普通行）
export function parseLyrics({ yrc = '', lrc = '' } = {}) {
  const lines = [];
  if (yrc && /\[\d+,\d+\]\(/.test(yrc)) {
    for (const raw of yrc.split('\n')) {
      const head = raw.match(/^\[(\d+),(\d+)\](.*)$/);
      if (head) {
        const words = [];
        const re = /\((\d+),(\d+),\d+\)([^()]*)/g; let m;
        while ((m = re.exec(head[3]))) words.push({ t: +m[1] / 1000, d: +m[2] / 1000, text: m[3] });
        if (words.length) lines.push({ t: +head[1] / 1000, words, text: words.map((w) => w.text).join('') });
      } else {
        const j = raw.match(/^\{"t":(\d+),"c":\[(.*)\]\}$/);
        if (j) { try { lines.push({ t: +j[1] / 1000, words: null, text: JSON.parse(`[${j[2]}]`).map((c) => c.tx).join('') }); } catch { /* ignore */ } }
      }
    }
    if (lines.length) return { lines: lines.sort((a, b) => a.t - b.t), wordByWord: true };
  }
  for (const raw of (lrc || '').split('\n')) {
    const j = raw.match(/^\{"t":(\d+),"c":\[(.*)\]\}$/);
    if (j) { try { lines.push({ t: +j[1] / 1000, words: null, text: JSON.parse(`[${j[2]}]`).map((c) => c.tx).join('') }); } catch { /* ignore */ } continue; }
    const m = raw.match(/^\[(\d+):(\d+(?:\.\d+)?)\](.*)$/);
    if (m && m[3].trim()) lines.push({ t: +m[1] * 60 + parseFloat(m[2]), words: null, text: m[3].trim() });
  }
  return { lines: lines.sort((a, b) => a.t - b.t), wordByWord: false };
}

export function currentLineIndex(lines, time) {
  let lo = 0, hi = lines.length - 1, ans = -1;
  while (lo <= hi) { const mid = (lo + hi) >> 1; if (lines[mid].t <= time) { ans = mid; lo = mid + 1; } else hi = mid - 1; }
  return ans;
}

// 歌词视图：当前行平滑居中不抖（仅行变化时 scrollTo smooth）、手动滚动不抢、
// 停手 2.5s 回位、点行跳转
export class LyricsView {
  constructor(el, onSeek) {
    this.el = el; this.onSeek = onSeek; this.lines = []; this.idx = -1;
    this.userHoldUntil = 0;
    el.addEventListener('wheel', () => { this.userHoldUntil = Date.now() + 2500; }, { passive: true });
    el.addEventListener('touchmove', () => { this.userHoldUntil = Date.now() + 2500; }, { passive: true });
  }
  set(lines) {
    this.lines = lines; this.idx = -1;
    this.el.innerHTML = lines.length
      ? lines.map((l, i) => `<div class="ly-line" data-i="${i}">${l.words
          ? l.words.map((w) => `<span class="ly-word" data-t="${w.t}" data-d="${w.d}">${escapeHtml(w.text)}</span>`).join('')
          : escapeHtml(l.text)}</div>`).join('')
      : '<div class="ly-empty">暂无歌词<br><small>这首歌还没有歌词，听个纯享版</small></div>';
    this.el.querySelectorAll('.ly-line').forEach((node) => {
      node.addEventListener('click', () => this.onSeek(this.lines[+node.dataset.i].t));
    });
  }
  update(time) {
    if (!this.lines.length) return;
    const i = currentLineIndex(this.lines, time);
    if (i !== this.idx) {
      this.idx = i;
      this.el.querySelectorAll('.ly-line.active').forEach((n) => n.classList.remove('active'));
      const node = this.el.querySelector(`.ly-line[data-i="${i}"]`);
      if (node) {
        node.classList.add('active');
        if (Date.now() > this.userHoldUntil) {
          // 平滑居中：只在行切换时滚动，避免每帧抖动
          this.el.scrollTo({ top: node.offsetTop - this.el.clientHeight / 2 + node.clientHeight / 2, behavior: 'smooth' });
        }
      }
    }
    // 逐字高亮
    const line = this.lines[i];
    if (line?.words) {
      const node = this.el.querySelector(`.ly-line[data-i="${i}"]`);
      node?.querySelectorAll('.ly-word').forEach((w) => {
        w.classList.toggle('sung', time >= +w.dataset.t);
      });
    }
  }
}
const escapeHtml = (s) => String(s).replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
