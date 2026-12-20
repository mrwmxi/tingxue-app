import { defineConfig } from 'vite';

// Web 调试代理：浏览器 CORS 下直连各源会被拦，dev 时走本地代理转发。
// Capacitor App 内不走这里：src/native.js 用 CapacitorHttp 直连（可设 Referer/Cookie，绕 CORS）。
const px = (target) => ({
  target, changeOrigin: true,
  rewrite: (p) => p.replace(/^\/px[^/]+/, ''),
  headers: { Referer: target + '/', 'User-Agent': 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/120 Safari/537.36' },
});
export default defineConfig({
  base: './',
  build: { outDir: 'dist', assetsInlineLimit: 4096 },
  server: {
    proxy: {
      '/px163': px('https://music.163.com'),
      '/pxkugou': px('http://mobilecdn.kugou.com'),
      '/pxkugouapi': px('https://wwwapi.kugou.com'),
      '/pxkuwo': px('http://search.kuwo.cn'),
      '/pxkuwoanti': px('http://antiserver.kuwo.cn'),
      '/pxbili': px('https://api.bilibili.com'),
      '/pxqq': px('https://c.y.qq.com'),
    },
  },
});
