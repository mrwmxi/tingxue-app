// 网易云扫码登录：二维码本地生成（qrcode 包），unikey 不发第三方；
// 登录态只存本地（Preferences/localStorage），不上传任何服务器。
import QRCode from 'qrcode';
import { qrUnikey, qrCheck, fetchProfile, setMusicU } from './api.js';
import { store } from './native.js';

const KEY = 'tx-netease-session';
export let session = null; // { musicU, profile }

export async function restoreSession() {
  try {
    const raw = await store.get(KEY);
    if (!raw) return null;
    session = JSON.parse(raw);
    setMusicU(session.musicU);
    return session;
  } catch { return null; }
}
export async function logout() {
  session = null; setMusicU('');
  await store.remove(KEY);
}

// onStatus(text) 汇报 801/802/803/800；返回 profile 或抛错（过期/失败显形）
export async function qrLogin(canvas, onStatus, shouldStop = () => false) {
  const key = await qrUnikey();
  const url = `https://music.163.com/login?codekey=${key}`;
  await QRCode.toCanvas(canvas, url, { width: 220, margin: 2, color: { dark: '#1a1218', light: '#ffffff' } });
  onStatus('请用网易云音乐 App 扫码');
  for (let i = 0; i < 90 && !shouldStop(); i++) {
    await new Promise((r) => setTimeout(r, 2000));
    const { code, message, musicU, profile } = await qrCheck(key);
    if (code === 800) throw new Error('二维码已过期，请重新生成');
    if (code === 801) onStatus('等待扫码…');
    if (code === 802) onStatus('已扫码，请在手机上确认');
    if (code === 803) {
      if (!musicU) throw new Error('授权成功但未拿到登录凭证，请重新扫码');
      setMusicU(musicU);
      const prof = profile || await fetchProfile().catch(() => null);
      session = { musicU, profile: prof };
      await store.set(KEY, JSON.stringify(session));
      onStatus('登录成功');
      return prof;
    }
    if (code && ![800, 801, 802, 803].includes(code)) onStatus(message || `状态 ${code}`);
  }
  throw new Error('扫码超时，请重试');
}
