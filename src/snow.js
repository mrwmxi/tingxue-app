// 飘雪氛围：canvas 粒子，可关；prefers-reduced-motion 自动降级关闭
export function initSnow(canvas) {
  const reduced = matchMedia('(prefers-reduced-motion: reduce)').matches;
  let enabled = !reduced && localStorage.getItem('tx-snow') !== 'off';
  const ctx = canvas.getContext('2d');
  let flakes = [], raf = null;
  const resize = () => {
    canvas.width = innerWidth; canvas.height = innerHeight;
    flakes = Array.from({ length: Math.min(90, innerWidth / 12) }, () => ({
      x: Math.random() * canvas.width, y: Math.random() * canvas.height,
      r: 1 + Math.random() * 2.4, s: 0.4 + Math.random() * 1.1, p: Math.random() * Math.PI * 2,
    }));
  };
  const tick = () => {
    ctx.clearRect(0, 0, canvas.width, canvas.height);
    ctx.fillStyle = 'rgba(255,255,255,0.75)';
    for (const f of flakes) {
      f.y += f.s; f.p += 0.01; f.x += Math.sin(f.p) * 0.4;
      if (f.y > canvas.height) { f.y = -4; f.x = Math.random() * canvas.width; }
      ctx.beginPath(); ctx.arc(f.x, f.y, f.r, 0, Math.PI * 2); ctx.fill();
    }
    raf = requestAnimationFrame(tick);
  };
  const apply = () => {
    canvas.style.display = enabled ? 'block' : 'none';
    cancelAnimationFrame(raf);
    if (enabled) { resize(); tick(); }
  };
  addEventListener('resize', () => enabled && resize());
  apply();
  return {
    get enabled() { return enabled; },
    toggle() { enabled = !enabled; localStorage.setItem('tx-snow', enabled ? 'on' : 'off'); apply(); return enabled; },
  };
}

// 节日文案：2026 冬至 12/21、平安夜 12/24、圣诞 12/25（按当年日期通用计算）
export function festivalBanner(now = new Date()) {
  const y = now.getFullYear();
  const events = [
    { name: '冬至', date: new Date(y, 11, 21), text: '冬至大如年，听首暖的' },
    { name: '平安夜', date: new Date(y, 11, 24), text: '平安夜，愿你平安' },
    { name: '圣诞节', date: new Date(y, 11, 25), text: '圣诞快乐，雪落有声' },
  ];
  const today = new Date(y, now.getMonth(), now.getDate());
  for (const e of events) {
    const diff = Math.round((e.date - today) / 86400000);
    if (diff === 0) return { title: `今天${e.name}`, text: e.text, countdown: 0 };
    if (diff > 0 && diff <= 14) return { title: `距${e.name}还有 ${diff} 天`, text: e.text, countdown: diff };
  }
  return { title: '听雪', text: '雪落的时候，歌声最清楚', countdown: null };
}
