// 原生层接口预留（第1步只做 JS 侧声明与降级，原生工程下一步生成）
// - Capacitor 环境：CapacitorHttp 直连（绕 CORS、可设 Referer/Cookie）；Preferences 存登录态
// - 浏览器环境：fetch + localStorage + MediaSession API 降级
// - 后台播放/锁屏控制：下一步接原生插件（Android MediaSession 前台服务 / iOS AVAudioSession
//   background audio），本文件 mediaSession 桥接点保持不变，插件只需实现同名方法。
import { Capacitor, CapacitorHttp, registerPlugin } from '@capacitor/core';

export const isNative = () => Capacitor.isNativePlatform();

const PC_UA = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36';
// 网易云写操作防风控：带 PC 客户端 cookie 字段（appver/os/channel），登录 cookie 由 auth.js 注入
export const neteasePcCookie = (musicU = '') =>
  `appver=2.9.7; os=pc; channel=netease; osver=Microsoft-Windows-10-Professional-build-19045-64bit${musicU ? `; MUSIC_U=${musicU}` : ''}`;

export async function httpRequest({ url, method = 'GET', headers = {}, data = null }) {
  const h = { 'User-Agent': PC_UA, ...headers };
  if (isNative()) {
    const res = await CapacitorHttp.request({ url, method, headers: h, data: data ?? undefined });
    return { status: res.status, data: res.data, headers: res.headers || {} };
  }
  // 浏览器：Referer/Cookie/User-Agent 为禁止头，自动剔除；dev 走 vite 代理（见 api.js 的 devUrl）
  const fh = { ...h };
  delete fh['User-Agent']; delete fh.Referer; delete fh.Cookie;
  let body = null;
  if (data != null) {
    if (typeof data === 'object' && fh['Content-Type']?.includes('json')) body = JSON.stringify(data);
    else if (typeof data === 'object') { body = new URLSearchParams(data).toString(); fh['Content-Type'] = 'application/x-www-form-urlencoded'; }
    else body = data;
  }
  const res = await fetch(url, { method, headers: fh, body });
  const text = await res.text();
  let parsed; try { parsed = JSON.parse(text); } catch { parsed = text; }
  return { status: res.status, data: parsed, headers: {} };
}

// 存储：原生 Preferences / 浏览器 localStorage，统一 async 接口
export const store = {
  async get(k) {
    if (isNative()) { const { Preferences } = await import('@capacitor/preferences'); return (await Preferences.get({ key: k })).value; }
    return localStorage.getItem(k);
  },
  async set(k, v) {
    if (isNative()) { const { Preferences } = await import('@capacitor/preferences'); await Preferences.set({ key: k, value: v }); return; }
    localStorage.setItem(k, v);
  },
  async remove(k) {
    if (isNative()) { const { Preferences } = await import('@capacitor/preferences'); await Preferences.remove({ key: k }); return; }
    localStorage.removeItem(k);
  },
};

// 媒体会话桥：浏览器用 MediaSession API；Android 由原生插件 MediaPlayback 接管
// （前台服务 mediaPlayback 保活 + 锁屏/通知栏/耳机键控制，见 android/.../MediaPlayback*.java）。
// iOS 暂无同名插件时自动降级为 WebView MediaSession，不报错。
const MediaPlayback = isNative() && Capacitor.getPlatform() === 'android'
  ? registerPlugin('MediaPlayback') : null;
let nativeHandlers = null;
let nativeListenerReady = false;
function ensureNativeListener() {
  if (!MediaPlayback || nativeListenerReady) return;
  nativeListenerReady = true;
  MediaPlayback.addListener('mediaControl', ({ action, position }) => {
    if (!nativeHandlers) return;
    if (action === 'seek') nativeHandlers.seek?.(position);
    else nativeHandlers[action]?.();
  }).catch(() => { nativeListenerReady = false; });
}
const nativeCall = (fn) => { try { fn()?.catch?.(() => {}); } catch { /* 插件不可用时静默降级 */ } };

export const mediaBridge = {
  setMetadata({ title, artist, album, cover }) {
    if ('mediaSession' in navigator) {
      navigator.mediaSession.metadata = new MediaMetadata({
        title, artist, album,
        artwork: cover ? [{ src: cover, sizes: '512x512' }] : [],
      });
    }
    if (MediaPlayback) {
      ensureNativeListener();
      nativeCall(() => MediaPlayback.setMetadata({
        title: title || '', artist: artist || '', album: album || '', cover: cover || '',
      }));
    }
  },
  setHandlers(handlers) {
    nativeHandlers = handlers;
    const { play, pause, next, prev, seek } = handlers;
    if ('mediaSession' in navigator) {
      const ms = navigator.mediaSession;
      ms.setActionHandler('play', play); ms.setActionHandler('pause', pause);
      ms.setActionHandler('nexttrack', next); ms.setActionHandler('previoustrack', prev);
      try { ms.setActionHandler('seekto', (d) => seek(d.seekTime)); } catch { /* 老 WebView 不支持 */ }
    }
    ensureNativeListener();
  },
  setPlaybackState(state, { position, duration } = {}) {
    if ('mediaSession' in navigator) navigator.mediaSession.playbackState = state;
    if (MediaPlayback) {
      ensureNativeListener();
      nativeCall(() => MediaPlayback.setPlaybackState({ state, position, duration }));
    }
  },
  // 周期上报进度，供锁屏/通知栏进度条（player.js 节流调用）
  setPosition(position, duration) {
    if (MediaPlayback) nativeCall(() => MediaPlayback.setPosition({ position, duration }));
  },
};
