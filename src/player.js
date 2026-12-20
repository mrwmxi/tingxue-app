// 播放器核心：混源队列、模式、进度、音量；不可播如实报错并跳过（不静默）
import { resolvePlayUrl } from './api.js';
import { mediaBridge } from './native.js';

export const MODES = ['sequence', 'shuffle', 'repeat-one'];
export const MODE_LABEL = { sequence: '顺序', shuffle: '随机', 'repeat-one': '单曲循环' };

export class Player {
  constructor(audio, onChange) {
    this.audio = audio; this.onChange = onChange;
    this.queue = []; this.index = -1; this.mode = 'sequence';
    this.audio.volume = Number(localStorage.getItem('tx-volume') ?? 0.8);
    let lastPosReport = 0;
    audio.addEventListener('timeupdate', () => {
      this.emit('time');
      const now = Date.now();
      if (now - lastPosReport > 5000) { // 节流上报锁屏进度
        lastPosReport = now;
        mediaBridge.setPosition?.(audio.currentTime, audio.duration);
      }
    });
    audio.addEventListener('play', () => {
      mediaBridge.setPlaybackState('playing', { position: audio.currentTime, duration: audio.duration });
      this.emit('state');
    });
    audio.addEventListener('pause', () => {
      mediaBridge.setPlaybackState('paused', { position: audio.currentTime, duration: audio.duration });
      this.emit('state');
    });
    audio.addEventListener('ended', () => this.next(true));
    audio.addEventListener('error', () => {
      if (this.current) this.emit('error', `播放失败：${this.current.title}（流地址失效或需登录/VIP）`);
    });
    mediaBridge.setHandlers({
      play: () => this.toggle(true), pause: () => this.toggle(false),
      next: () => this.next(), prev: () => this.prev(),
      seek: (t) => this.seek(t),
    });
  }
  get current() { return this.queue[this.index] || null; }
  get playing() { return !this.audio.paused; }
  emit(type, msg) { this.onChange?.(type, msg, this); }

  async playQueue(tracks, start = 0) {
    this.queue = tracks; this.index = start;
    await this.playCurrent();
  }
  async playCurrent() {
    const track = this.current;
    if (!track) return;
    this.emit('loading');
    try {
      const url = await resolvePlayUrl(track);
      this.audio.src = url;
      await this.audio.play();
      mediaBridge.setMetadata(track);
      this.emit('track');
    } catch (e) {
      this.emit('error', e.message || '不可播');
      this.emit('track');
    }
  }
  async toggle(force) {
    if (!this.current) return;
    if (force === true || (force === undefined && this.audio.paused)) {
      if (!this.audio.src) return this.playCurrent();
      await this.audio.play().catch((e) => this.emit('error', e.message));
    } else this.audio.pause();
    this.emit('state');
  }
  next(auto = false) {
    if (!this.queue.length) return;
    if (auto && this.mode === 'repeat-one') { this.audio.currentTime = 0; this.audio.play(); return; }
    this.index = this.mode === 'shuffle'
      ? Math.floor(Math.random() * this.queue.length)
      : (this.index + 1) % this.queue.length;
    this.playCurrent();
  }
  prev() {
    if (!this.queue.length) return;
    if (this.audio.currentTime > 3) { this.audio.currentTime = 0; return; }
    this.index = (this.index - 1 + this.queue.length) % this.queue.length;
    this.playCurrent();
  }
  seek(t) { if (Number.isFinite(t)) this.audio.currentTime = t; }
  setVolume(v) { this.audio.volume = v; localStorage.setItem('tx-volume', String(v)); }
  cycleMode() {
    this.mode = MODES[(MODES.indexOf(this.mode) + 1) % MODES.length];
    this.emit('state'); return this.mode;
  }
  removeAt(i) {
    this.queue.splice(i, 1);
    if (i < this.index) this.index--;
    else if (i === this.index) { this.index = Math.min(this.index, this.queue.length - 1); this.playCurrent(); }
    this.emit('queue');
  }
}
export const fmtTime = (s) => {
  if (!Number.isFinite(s) || s < 0) return '0:00';
  return `${Math.floor(s / 60)}:${String(Math.floor(s % 60)).padStart(2, '0')}`;
};
