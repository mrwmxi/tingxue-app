// 多源公开接口（免登录搜索；只播公开可播内容，不解锁 VIP）
// 实测 2026-12-20（VM curl）：网易云 cloudsearch/歌词yrc/扫码unikey/外链 通；
// 酷狗搜索(http)通、播放 getdata 返回 err 30020/tracker pkg 失败（风控/付费，如实标灰）；
// 酷我搜索+anti.s 播放 通；B站 search/all/v2(需 buvid3)+view+playurl dash 通；
// QQ 歌曲搜索空/500、smartbox 仅歌手/MV——保留代码路径，失败只标该源。
import { httpRequest, neteasePcCookie, isNative } from './native.js';

const DEV = import.meta.env.DEV && !isNative();
// dev 浏览器走 vite 代理绕 CORS；Capacitor/生产直连（原生 CapacitorHttp 可设头）
const U = (proxy, direct) => (DEV ? proxy : direct);
const B = {
 163: U('/px163', 'https://music.163.com'),
  kugou: U('/pxkugou', 'http://mobilecdn.kugou.com'),
  kugouApi: U('/pxkugouapi', 'https://wwwapi.kugou.com'),
  kuwo: U('/pxkuwo', 'http://search.kuwo.cn'),
  kuwoAnti: U('/pxkuwoanti', 'http://antiserver.kuwo.cn'),
  bili: U('/pxbili', 'https://api.bilibili.com'),
  qq: U('/pxqq', 'https://c.y.qq.com'),
};
export const SOURCES = [
  { id: 'netease', name: '网易云' }, { id: 'kugou', name: '酷狗' },
  { id: 'kuwo', name: '酷我' }, { id: 'bilibili', name: 'B站' }, { id: 'qq', name: 'QQ' },
];
const strip = (s = '') => String(s).replace(/<[^>]+>/g, '');
let musicU = '';
export const setMusicU = (v) => { musicU = v || ''; };
const nHeaders = () => ({ Referer: 'https://music.163.com/', Cookie: neteasePcCookie(musicU) });

async function searchNetease(kw) {
  const { data } = await httpRequest({
    url: `${B[163]}/api/cloudsearch/pc?s=${encodeURIComponent(kw)}&type=1&offset=0&limit=30`,
    headers: nHeaders(),
  });
  const songs = data?.result?.songs || [];
  return songs.map((s) => ({
    id: `netease:${s.id}`, source: 'netease', sid: s.id, title: s.name,
    artist: (s.ar || s.artists || []).map((a) => a.name).join(' / '),
    album: s.al?.name || s.album?.name || '', cover: s.al?.picUrl || s.album?.picUrl || '',
    duration: Math.round((s.dt || s.duration || 0) / 1000),
    playable: s.fee !== 1 && s.privilege?.st !== -100,
    reason: s.fee === 1 ? 'VIP/付费歌曲，公开接口不可播' : (s.privilege?.st === -100 ? '无版权/已下架' : ''),
  }));
}
async function searchKugou(kw) {
  const { data } = await httpRequest({
    url: `${B.kugou}/api/v3/search/song?format=json&keyword=${encodeURIComponent(kw)}&page=1&pagesize=30&showtype=1`,
  });
  return (data?.data?.info || []).map((s) => ({
    id: `kugou:${s.hash}`, source: 'kugou', sid: s.hash, title: strip(s.songname),
    artist: s.singername || '', album: s.album_name || '',
    cover: (s.imgurl || '').replace('{size}', '400'), duration: s.duration || 0,
    playable: true, reason: '', raw: { album_id: s.album_id, album_audio_id: s.album_audio_id, pay_type: s.pay_type },
  }));
}
async function searchKuwo(kw) {
  const { data } = await httpRequest({
    url: `${B.kuwo}/r.s?all=${encodeURIComponent(kw)}&ft=music&itemset=web_2013&client=kt&pn=0&rn=30&rformat=json&encoding=utf8`,
  });
  // 酷我返回单引号伪 JSON
  const d = typeof data === 'string' ? JSON.parse(data.replace(/'/g, '"')) : data;
  return (d?.abslist || []).map((s) => ({
    id: `kuwo:${s.MUSICRID?.replace('MUSIC_', '') || s.DC_TARGETID}`, source: 'kuwo',
    sid: String(s.MUSICRID || '').replace('MUSIC_', '') || s.DC_TARGETID,
    title: strip(s.SONGNAME || s.NAME || ''), artist: s.ARTIST || '', album: s.ALBUM || '',
    cover: s.hts_MVPIC || s.web_albumpic_short ? `https://img1.kuwo.cn/star/albumcover/${s.web_albumpic_short || ''}` : '',
    duration: Number(s.DURATION) || 0, playable: true, reason: '',
  }));
}
async function searchBilibili(kw) {
  const { data } = await httpRequest({
    url: `${B.bili}/x/web-interface/search/all/v2?keyword=${encodeURIComponent(kw)}&page=1`,
    headers: { Referer: 'https://www.bilibili.com/', Cookie: 'buvid3=tingxue-web-client' },
  });
  const vids = data?.data?.result?.find((r) => r.result_type === 'video')?.data || [];
  return vids.map((v) => ({
    id: `bilibili:${v.bvid}`, source: 'bilibili', sid: v.bvid, title: strip(v.title),
    artist: v.author || '', album: 'B站视频音频',
    cover: v.pic ? (v.pic.startsWith('//') ? 'https:' + v.pic : v.pic) : '',
    duration: 0, playable: true, reason: '', raw: { bvid: v.bvid },
  }));
}
async function searchQQ(kw) {
  const { data } = await httpRequest({
    url: `${B.qq}/soso/fcgi-bin/client_search_cp?ct=24&qqmusic_ver=1298&new_json=1&remoteplace=txt.yqq.song&t=0&aggr=1&cr=1&p=1&n=30&w=${encodeURIComponent(kw)}&format=json`,
    headers: { Referer: 'https://y.qq.com/' },
  });
  const list = data?.data?.song?.list || [];
  if (!list.length) throw new Error('QQ 公开搜索无结果/接口受限');
  return list.map((s) => ({
    id: `qq:${s.mid}`, source: 'qq', sid: s.mid, title: s.name || s.songname,
    artist: (s.singer || []).map((a) => a.name).join(' / '), album: s.album?.name || '',
    cover: s.album?.mid ? `https://y.gtimg.cn/music/photo_new/T002R300x300M000${s.album.mid}.jpg` : '',
    duration: s.interval || 0, playable: false, reason: 'QQ 播放需 vkey，公开接口暂不可播', raw: { mid: s.mid },
  }));
}
const SEARCHERS = { netease: searchNetease, kugou: searchKugou, kuwo: searchKuwo, bilibili: searchBilibili, qq: searchQQ };

// 逐源并行，单源失败只标该源
export async function searchAll(kw, onSource) {
  const results = {};
  await Promise.all(SOURCES.map(async ({ id }) => {
    try { results[id] = { ok: true, tracks: await SEARCHERS[id](kw) }; }
    catch (e) { results[id] = { ok: false, tracks: [], error: e.message || '请求失败' }; }
    onSource?.(id, results[id]);
  }));
  return results;
}

export async function resolvePlayUrl(track) {
  if (track.source === 'netease') {
    if (!track.playable) throw new Error(track.reason || '不可播');
    return `https://music.163.com/song/media/outer/url?id=${track.sid}.mp3`;
  }
  if (track.source === 'kuwo') {
    const { data } = await httpRequest({ url: `${B.kuwoAnti}/anti.s?type=convert_url&rid=${track.sid}&format=mp3&response=url` });
    const url = typeof data === 'string' ? data.trim() : '';
    if (!url.startsWith('http')) throw new Error('酷我未返回播放地址');
    return url;
  }
  if (track.source === 'kugou') {
    const mid = 'tingxue' + Math.random().toString(36).slice(2, 10);
    const { data } = await httpRequest({
      url: `${B.kugouApi}/yy/index.php?r=play/getdata&hash=${track.sid}&album_id=${track.raw?.album_id || 0}&album_audio_id=${track.raw?.album_audio_id || 0}&mid=${mid}&platid=4`,
      headers: { Referer: 'https://www.kugou.com/', Cookie: `kg_mid=${mid}` },
    });
    const url = data?.data?.play_url || data?.data?.play_backup_url;
    if (!url) throw new Error(`酷狗不可播（err ${data?.err_code || data?.status || '未知'}，多为付费/风控）`);
    return url;
  }
  if (track.source === 'bilibili') {
    const hd = { Referer: 'https://www.bilibili.com/', Cookie: 'buvid3=tingxue-web-client' };
    const view = (await httpRequest({ url: `${B.bili}/x/web-interface/view?bvid=${track.sid}`, headers: hd })).data;
    const cid = view?.data?.cid;
    if (!cid) throw new Error('B站视频信息获取失败');
    const play = (await httpRequest({
      url: `${B.bili}/x/player/playurl?bvid=${track.sid}&cid=${cid}&qn=16&fnval=16&fourk=1`, headers: hd,
    })).data;
    const audio = play?.data?.dash?.audio?.[0]?.baseUrl || play?.data?.durl?.[0]?.url;
    if (!audio) throw new Error('B站未返回音频流');
    // 注：B站流需 Referer，浏览器 <audio> 无法设头可能 403；App 内下一步用原生层代理/设头
    return audio;
  }
  throw new Error(track.reason || '该源暂不可播');
}

// 歌词：网易云逐字 yrc 优先，其余源暂无公开歌词（优雅空状态）
export async function fetchLyrics(track) {
  if (track.source !== 'netease') return null;
  const { data } = await httpRequest({
    url: `${B[163]}/api/song/lyric/v1?id=${track.sid}&cp=false&tv=0&lv=0&rv=0&kv=0&yv=0&ytv=0&yrv=0`,
    headers: nHeaders(),
  });
  return { yrc: data?.yrc?.lyric || '', lrc: data?.lrc?.lyric || '', tlyric: data?.tlyric?.lyric || '' };
}

// ---- 网易云账号（扫码登录后）----
export async function qrUnikey() {
  const { data } = await httpRequest({
    url: `${B[163]}/api/login/qrcode/unikey`, method: 'POST', data: { type: 1 }, headers: nHeaders(),
  });
  if (!data?.unikey) throw new Error('二维码 key 获取失败');
  return data.unikey; // 二维码在本地生成（auth.js），unikey 不发第三方
}
export async function qrCheck(key) {
  const { data, headers } = await httpRequest({
    url: `${B[163]}/api/login/qrcode/client/login`, method: 'POST',
    data: { type: 1, key }, headers: nHeaders(),
  });
  // 800 过期 / 801 等待扫码 / 802 已扫待确认 / 803 成功（cookie 在 Set-Cookie 或 body）
  let cookie = data?.cookie || '';
  const sc = headers?.['set-cookie'] || headers?.['Set-Cookie'] || '';
  if (!cookie && sc) cookie = Array.isArray(sc) ? sc.join(';') : sc;
  const m = String(cookie).match(/MUSIC_U=([^;]+)/);
  return { code: data?.code, message: data?.message || '', musicU: m?.[1] || '', profile: data?.profile || null };
}
export async function fetchProfile() {
  const { data } = await httpRequest({ url: `${B[163]}/api/nuser/account/get`, headers: nHeaders() });
  return data?.profile || null;
}
export async function fetchUserPlaylists(uid) {
  const { data } = await httpRequest({
    url: `${B[163]}/api/user/playlist/?offset=0&limit=100&uid=${uid}`, headers: nHeaders(),
  });
  return data?.playlist || [];
}
export async function fetchPlaylistTracks(id) {
  const { data } = await httpRequest({
    url: `${B[163]}/api/v6/playlist/detail?id=${id}&n=1000`, headers: nHeaders(),
  });
  const tracks = data?.playlist?.tracks || [];
  return tracks.map((s) => ({
    id: `netease:${s.id}`, source: 'netease', sid: s.id, title: s.name,
    artist: (s.ar || []).map((a) => a.name).join(' / '), album: s.al?.name || '',
    cover: s.al?.picUrl || '', duration: Math.round((s.dt || 0) / 1000),
    playable: s.fee !== 1, reason: s.fee === 1 ? 'VIP/付费歌曲，公开接口不可播' : '',
  }));
}
export async function fetchDailyRecommend() {
  const { data } = await httpRequest({ url: `${B[163]}/api/v1/discovery/recommend/songs`, headers: nHeaders() });
  return (data?.recommend || []).map((s) => ({
    id: `netease:${s.id}`, source: 'netease', sid: s.id, title: s.name,
    artist: (s.artists || []).map((a) => a.name).join(' / '), album: s.album?.name || '',
    cover: s.album?.picUrl || '', duration: Math.round((s.duration || 0) / 1000),
    playable: s.fee !== 1, reason: s.fee === 1 ? 'VIP/付费歌曲，公开接口不可播' : '',
  }));
}
// 红心：写操作带 PC cookie 防风控，错误显形（不吞）
export async function likeSong(songId, like = true) {
  const { data } = await httpRequest({
    url: `${B[163]}/api/song/like?alg=itembased&trackId=${songId}&like=${like}&time=3`,
    method: 'POST', data: {}, headers: nHeaders(),
  });
  if (data?.code !== 200) throw new Error(data?.message || `红心失败 code=${data?.code}`);
  return data;
}
export async function fetchLikedIds(uid) {
  const { data } = await httpRequest({ url: `${B[163]}/api/song/like/get?uid=${uid}`, headers: nHeaders() });
  return new Set(data?.ids || []);
}
