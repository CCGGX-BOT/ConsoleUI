/* ============================================
   ConsoleUI · 前端逻辑 (无框架, 无 CDN 依赖)
   ============================================ */
'use strict';

/* ---------- 状态 ---------- */
const state = {
  token: localStorage.getItem('consoleui.token') || '',
  view: 'console',
  filter: '',
  levelMode: 'ALL',          // ALL | INFO | WARN | ERROR | DEBUG
  paused: false,
  autoScroll: true,
  scrolledUp: false,
  cmdHistory: JSON.parse(localStorage.getItem('consoleui.history') || '[]'),
  cmdIndex: -1,
  stats: null,
  logs: [],                  // LogEntry 数组 (上限 3000)
  tpsHistory: [],
  memHistory: [],
  statusTimer: null,
  sse: null,
  sseDown: false,
};

const $ = (sel) => document.querySelector(sel);
const $$ = (sel) => Array.from(document.querySelectorAll(sel));

/* ---------- 工具函数 ---------- */

function esc(s) {
  return String(s).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;');
}

/* ANSI 24色 映射 (深色主题) */
const ANSI_COLORS = {
  30: '#3d4454', 31: '#ff5c5c', 32: '#7dffa0', 33: '#ffc75f', 34: '#7aa2ff',
  35: '#c792ea', 36: '#4dd8ff', 37: '#e6ebf5',
  90: '#5c6475', 91: '#ff7b72', 92: '#9cffb0', 93: '#ffd48a', 94: '#9db6ff',
  95: '#d8b0f0', 96: '#7de6ff', 97: '#ffffff',
};

/* 把 ANSI 转义序列解析为 span (用零宽标记 span 携带当前样式) */
function ansiToHtml(text) {
  const re = /\x1b\[([0-9;]*)m/g;
  let html = '';
  let last = 0;
  let fg = null, bold = false;
  let m;
  while ((m = re.exec(text)) !== null) {
    html += text.slice(last, m.index);
    const codes = m[1] ? m[1].split(';').map(Number) : [];
    for (const c of codes) {
      if (c === 0) { fg = null; bold = false; }
      else if (c === 1) { bold = true; }
      else if (c === 22) { bold = false; }
      else if (c >= 30 && c <= 37) { fg = c; }
      else if (c >= 90 && c <= 97) { fg = c; }
      else if (c === 39) { fg = null; }
    }
    const style = (fg !== null ? 'color:' + (ANSI_COLORS[fg] || '#e6ebf5') + ';' : '') + (bold ? 'font-weight:bold;' : '');
    html += '<span class="an" style="' + style + '"></span>';
    last = re.lastIndex;
  }
  html += text.slice(last);
  return html;
}

function levelGroup(level) {
  const l = String(level).toUpperCase();
  if (l === 'WARN' || l === 'WARNING') return 'WARN';
  if (l === 'ERROR' || l === 'SEVERE' || l === 'FATAL') return 'ERROR';
  if (l === 'DEBUG' || l === 'TRACE') return 'DEBUG';
  return 'INFO';
}

function fmtTime(ms) {
  const d = new Date(ms);
  return [d.getHours(), d.getMinutes(), d.getSeconds()]
    .map((x) => String(x).padStart(2, '0')).join(':');
}

function fmtUptime(sec) {
  sec = Math.max(0, sec | 0);
  const d = Math.floor(sec / 86400), h = Math.floor((sec % 86400) / 3600),
        m = Math.floor((sec % 3600) / 60), s = sec % 60;
  let out = '';
  if (d) out += d + '天 ';
  if (h) out += h + '时 ';
  if (m) out += m + '分 ';
  out += s + '秒';
  return out;
}

let toastTimer;
function toast(msg) {
  const t = $('#toast');
  t.textContent = msg;
  t.classList.remove('hidden');
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => t.classList.add('hidden'), 2200);
}

function setStatus(cls, text) {
  $('#statusDot').className = 'dot ' + cls;
  $('#statusText').textContent = text;
  if (cls === 'online' && state.stats) {
    $('#statusSub').textContent = 'HTTP 正常 · ' + state.stats.players.online + ' 人在线';
  }
}

function copyText(txt) {
  if (navigator.clipboard && navigator.clipboard.writeText) {
    navigator.clipboard.writeText(txt).then(() => toast('已复制到剪贴板')).catch(() => toast('复制失败'));
  } else {
    toast('浏览器不支持自动复制');
  }
}

/* ---------- API 封装 ---------- */

function api(url, opts = {}) {
  const headers = Object.assign({}, opts.headers || {});
  if (state.token) headers['Authorization'] = 'Bearer ' + state.token;
  const sep = url.includes('?') ? '&' : '?';
  const u = state.token ? url + sep + 'token=' + encodeURIComponent(state.token) : url;
  return fetch(u, Object.assign({}, opts, { headers }));
}

/* ---------- 日志渲染 ---------- */

/* 日志类别徽标 (与后端 LogCategory 对应) */
const CAT_LABELS = {
  ERROR: '错误', WARN: '警告', JOIN: '加入', QUIT: '离开', CHAT: '聊天',
  COMMAND: '命令', DEATH: '死亡', ACHIEVE: '成就', SAVE: '存档', SYSTEM: '系统', INFO: '信息',
};

function renderLogLine(entry) {
  const line = document.createElement('div');
  line.className = 'log-line lv-' + levelGroup(entry.level);
  const cat = entry.category || 'INFO';
  line.innerHTML =
    '<span class="log-time">[' + fmtTime(entry.time) + ']</span>' +
    '<span class="log-level">' + esc(entry.level) + '</span>' +
    '<span class="log-cat cat-' + esc(cat) + '">' + (CAT_LABELS[cat] || esc(cat)) + '</span>' +
    '<span class="log-msg">' + ansiToHtml(esc(entry.message)) + '</span>';
  return line;
}

function lineVisible(entry) {
  if (state.levelMode !== 'ALL' && levelGroup(entry.level) !== state.levelMode) return false;
  if (state.filter && entry.message.toLowerCase().indexOf(state.filter) === -1) return false;
  return true;
}

const MAX_LOG_ENTRIES = 3000;  // 内存中的日志条数
const MAX_RENDERED = 1500;     // DOM 中最多渲染的条数

function refreshLogs() {
  // 收集最近可见的日志, 保证渲染的是最新部分
  const visible = [];
  for (let i = state.logs.length - 1; i >= 0 && visible.length < MAX_RENDERED; i--) {
    if (lineVisible(state.logs[i])) visible.push(state.logs[i]);
  }
  visible.reverse();
  const view = $('#consoleView');
  view.innerHTML = '';
  const frag = document.createDocumentFragment();
  for (const e of visible) frag.appendChild(renderLogLine(e));
  view.appendChild(frag);
  scrollIfNeeded();
}

function onLog(entry) {
  state.logs.push(entry);
  if (state.logs.length > MAX_LOG_ENTRIES) state.logs.splice(0, state.logs.length - MAX_LOG_ENTRIES);
  if (!lineVisible(entry)) return;
  const view = $('#consoleView');
  view.appendChild(renderLogLine(entry));
  while (view.children.length > MAX_RENDERED) view.removeChild(view.firstChild);
  scrollIfNeeded();
}

function scrollIfNeeded() {
  if (state.paused || state.scrolledUp) return;
  const view = $('#consoleView');
  view.scrollTop = view.scrollHeight;
}

function clearConsole() {
  state.logs = [];
  refreshLogs();
  toast('已清空显示');
}

/* ---------- 后端交互 ---------- */

async function loadBacklog() {
  try {
    const r = await api('/api/logs?since=0&limit=' + MAX_LOG_ENTRIES);
    if (!r.ok) return;
    const data = await r.json();
    state.logs = data.logs || [];
    state.lastSeq = data.seq || 0;
    refreshLogs();
  } catch (e) { /* 忽略 */ }
}

function connectSSE() {
  if (state.sse) state.sse.close();
  const es = new EventSource('/api/logs/stream?token=' + encodeURIComponent(state.token));
  state.sse = es;
  es.onopen = () => {
    setStatus('online', '已连接');
    // 断线重连后补拉缺失的日志
    if (state.sseDown) {
      state.sseDown = false;
      loadBacklog();
    }
  };
  es.onmessage = (e) => {
    try { onLog(JSON.parse(e.data)); } catch (_) { /* 忽略坏帧 */ }
  };
  es.onerror = () => {
    state.sseDown = true;
    setStatus('offline', '连接断开, 自动重连中…');
    // EventSource 会自动重连
  };
}

async function fetchStatus() {
  try {
    const r = await api('/api/status');
    if (r.status === 401) { showTokenModal(); return; }
    if (!r.ok) return;
    const data = await r.json();
    state.stats = data;
    renderBadges(data);
    renderStats(data);
    renderPlayers(data);
    renderPlugins(data);
    updateSettingsInfo(data);
    $('#infoLogCount').textContent = state.logs.length;
    if (state.view === 'stats') {
      if (data.tps && data.tps[0] != null) {
        state.tpsHistory.push(data.tps[0]);
        if (state.tpsHistory.length > 60) state.tpsHistory.shift();
      }
      if (data.memory && data.memory.maxMb > 0) {
        state.memHistory.push(Math.round((data.memory.usedMb / data.memory.maxMb) * 100));
        if (state.memHistory.length > 60) state.memHistory.shift();
      }
      drawCharts();
    }
  } catch (e) {
    setStatus('offline', '无法连接服务器');
  }
}

async function sendCommand(cmd) {
  if (!cmd.trim()) return;
  try {
    const r = await api('/api/command', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ command: cmd }),
    });
    if (r.status === 401) { showTokenModal(); return; }
    const d = await r.json().catch(() => ({}));
    if (d.ok) {
      toast('命令已执行: ' + cmd);
      pushHistory(cmd);
    } else {
      toast('命令执行失败: ' + (d.error || '未知错误'));
    }
  } catch (e) {
    toast('发送失败: ' + e.message);
  }
}

function pushHistory(cmd) {
  state.cmdHistory = state.cmdHistory.filter((c) => c !== cmd);
  state.cmdHistory.push(cmd);
  if (state.cmdHistory.length > 50) state.cmdHistory.shift();
  localStorage.setItem('consoleui.history', JSON.stringify(state.cmdHistory));
}

/* ---------- 各视图渲染 ---------- */

function renderBadges(s) {
  const tps = s.tps ? s.tps[0] : null;
  const b1 = $('#badgeTps');
  b1.textContent = 'TPS ' + (tps == null ? '--' : tps.toFixed(1));
  b1.className = 'badge ' + (tps >= 18 ? 'good' : tps >= 15 ? 'mid' : 'bad');

  const mspt = s.mspt == null ? null : s.mspt;
  const b2 = $('#badgeMspt');
  b2.textContent = 'MSPT ' + (mspt == null ? '--' : mspt);
  b2.className = 'badge ' + (mspt < 50 ? 'good' : mspt < 100 ? 'mid' : 'bad');

  $('#badgePlayers').textContent = '👥 ' + s.players.online + '/' + s.players.max;
  $('#badgeMem').textContent = '内存 ' + s.memory.usedMb + 'MB/' + s.memory.maxMb + 'MB';
}

function renderStats(s) {
  const tps = s.tps || [];
  $('#statTps').textContent = tps.length ? tps.map((x) => x.toFixed(1)).join(' / ') : '--';
  $('#statMspt').textContent = s.mspt == null ? '--' : s.mspt + ' ms';
  const pct = s.memory.maxMb > 0 ? Math.round((s.memory.usedMb / s.memory.maxMb) * 100) : 0;
  $('#statMem').textContent = s.memory.usedMb + ' MB / ' + s.memory.maxMb + ' MB (' + pct + '%)';
  $('#statPlayers').textContent = s.players.online + ' / ' + s.players.max;
  $('#statUptime').textContent = fmtUptime(s.server.uptimeSeconds);
  $('#statOnlineMode').textContent = s.server.onlineMode ? '正版验证' : '离线模式';

  const tbody = $('#worldTable tbody');
  tbody.innerHTML = '';
  for (const w of s.worlds || []) {
    const tr = document.createElement('tr');
    tr.innerHTML =
      '<td>' + esc(w.name) + '</td>' +
      '<td class="mono">' + w.players + '</td>' +
      '<td class="mono">' + w.entities + '</td>' +
      '<td class="mono">' + w.chunks + '</td>' +
      '<td class="mono">' + Math.floor(w.time / 1000) + ':00</td>';
    tbody.appendChild(tr);
  }
}

function renderPlayers(s) {
  $('#playerCount').textContent = '(' + s.players.online + '/' + s.players.max + ')';
  const tbody = $('#playerTable tbody');
  tbody.innerHTML = '';
  if (!s.players.list.length) {
    tbody.innerHTML = '<tr><td colspan="7" class="muted center">暂无玩家在线</td></tr>';
    return;
  }
  for (const p of s.players.list) {
    const tr = document.createElement('tr');
    tr.innerHTML =
      '<td><img class="head" src="https://mc-heads.net/avatar/' + esc(p.uuid) + '/32" alt="" loading="lazy" onerror="this.style.visibility=\'hidden\'"/></td>' +
      '<td class="pname">' + esc(p.name) + '</td>' +
      '<td class="mono ' + (p.ping < 80 ? 'good' : p.ping < 150 ? 'mid' : 'bad') + '">' + p.ping + 'ms</td>' +
      '<td class="mono">' + p.health + '</td>' +
      '<td>' + esc(p.gamemode) + '</td>' +
      '<td>' + esc(p.world) + '</td>' +
      '<td class="ops">' +
        '<button class="btn ghost sm" data-act="kick" data-name="' + esc(p.name) + '">踢出</button>' +
        '<button class="btn ghost sm" data-act="ban" data-name="' + esc(p.name) + '">封禁</button>' +
        '<button class="btn ghost sm" data-act="op" data-name="' + esc(p.name) + '">OP</button>' +
        '<button class="btn ghost sm" data-act="deop" data-name="' + esc(p.name) + '">DeOP</button>' +
      '</td>';
    tbody.appendChild(tr);
  }
}

function renderPlugins(s) {
  $('#pluginCount').textContent = '(' + s.plugins.length + ')';
  const list = $('#pluginList');
  list.innerHTML = '';
  for (const p of s.plugins) {
    const el = document.createElement('div');
    el.className = 'plugin-item' + (p.enabled ? ' on' : ' off');
    el.innerHTML =
      '<div class="plugin-name">' + esc(p.name) +
        '<span class="pver">v' + esc(p.version || '?') + '</span></div>' +
      '<div class="plugin-status ' + (p.enabled ? 'good' : 'muted') + '">' + (p.enabled ? '● 已启用' : '○ 已禁用') + '</div>' +
      '<button class="btn ' + (p.enabled ? 'ghost' : 'accent') + ' sm" data-act="' + (p.enabled ? 'disable' : 'enable') + '" data-name="' + esc(p.name) + '">' +
        (p.enabled ? '禁用' : '启用') + '</button>';
    list.appendChild(el);
  }
}

function updateSettingsInfo(s) {
  $('#infoUrl').textContent = location.origin + '/';
  $('#infoToken').textContent = state.token || '无';
}

/* ---------- 图表 (原生 Canvas) ---------- */

function drawCharts() {
  const accent = getComputedStyle(document.documentElement).getPropertyValue('--accent').trim() || '#00e5a0';
  drawChart($('#tpsChart'), state.tpsHistory, { max: 20, color: accent, label: 'TPS' });
  drawChart($('#memChart'), state.memHistory, { max: 100, color: '#00b3ff', label: '内存%' });
}

function drawChart(canvas, data, opts) {
  if (!canvas || canvas.clientWidth === 0) return;
  const ctx = canvas.getContext('2d');
  const dpr = window.devicePixelRatio || 1;
  const w = canvas.clientWidth;
  const h = canvas.height;
  canvas.width = w * dpr;
  canvas.height = h * dpr;
  ctx.scale(dpr, dpr);
  ctx.clearRect(0, 0, w, h);

  // 网格
  ctx.strokeStyle = 'rgba(255,255,255,0.06)';
  ctx.lineWidth = 1;
  for (let i = 0; i <= 4; i++) {
    const y = h - (h * i / 4) - 0.5;
    ctx.beginPath(); ctx.moveTo(0, y); ctx.lineTo(w, y); ctx.stroke();
  }
  // 标签
  ctx.fillStyle = 'rgba(255,255,255,0.35)';
  ctx.font = '10px Consolas, monospace';
  ctx.fillText(String(opts.max), 4, 12);
  ctx.fillText('0', 4, h - 4);

  if (data.length > 1) {
    const step = w / (opts.points || 60);
    ctx.beginPath();
    data.forEach((v, i) => {
      const x = w - (data.length - 1 - i) * step;
      const y = h - (Math.min(v, opts.max) / opts.max) * (h - 20) - 10;
      if (i === 0) ctx.moveTo(x, y); else ctx.lineTo(x, y);
    });
    ctx.strokeStyle = opts.color;
    ctx.lineWidth = 2;
    ctx.shadowColor = opts.color;
    ctx.shadowBlur = 6;
    ctx.stroke();
    ctx.shadowBlur = 0;
  }
}

/* ---------- 视图切换 ---------- */

const VIEW_TITLES = { console: '控制台', stats: '状态监控', players: '玩家', plugins: '插件', settings: '设置' };

function switchView(view) {
  state.view = view;
  $$('.view').forEach((v) => v.classList.toggle('hidden', v.id !== 'view-' + view));
  $$('.nav-btn').forEach((b) => b.classList.toggle('active', b.dataset.view === view));
  $('#viewTitle').textContent = VIEW_TITLES[view] || view;
  if (view === 'stats') {
    setTimeout(drawCharts, 30); // 等待布局完成
  }
  if (view === 'players' || view === 'plugins') fetchStatus();
}

/* ---------- 令牌弹窗 ---------- */

function showTokenModal() {
  $('#tokenModal').classList.remove('hidden');
  $('#tokenInput').focus();
}

/* ---------- 界面设置 ---------- */

function applySettings() {
  const root = document.documentElement.style;
  root.setProperty('--accent', $('#setAccent').value);
  root.setProperty('--font-size', $('#setFontSize').value + 'px');
  root.setProperty('--term-font', $('#setFontFamily').value);
  localStorage.setItem('consoleui.accent', $('#setAccent').value);
  localStorage.setItem('consoleui.fontsize', $('#setFontSize').value);
  localStorage.setItem('consoleui.font', $('#setFontFamily').value);
}

function loadSettings() {
  if (localStorage.getItem('consoleui.accent')) $('#setAccent').value = localStorage.getItem('consoleui.accent');
  if (localStorage.getItem('consoleui.fontsize')) $('#setFontSize').value = localStorage.getItem('consoleui.fontsize');
  if (localStorage.getItem('consoleui.font')) $('#setFontFamily').value = localStorage.getItem('consoleui.font');
  $('#fontSizeVal').textContent = $('#setFontSize').value + 'px';
  applySettings();
}

/* ---------- 初始化 ---------- */

async function init() {
  if (state.statusTimer) clearInterval(state.statusTimer);
  if (state.sse) state.sse.close();
  state.logs = [];
  state.tpsHistory = [];
  state.memHistory = [];
  refreshLogs();

  try {
    const r = await api('/api/status');
    if (r.status === 401) { showTokenModal(); return; }
    if (!r.ok) { setStatus('offline', '无法连接'); return; }
    const data = await r.json();
    state.stats = data;
    renderBadges(data);
    renderStats(data);
    $('#serverName').textContent = data.server.motd || data.server.version || '';
    setStatus('online', '已连接');
  } catch (e) {
    setStatus('offline', '无法连接服务器');
  }

  await loadBacklog();
  connectSSE();
  state.statusTimer = setInterval(fetchStatus, 2000);
}

/* ---------- 事件绑定 ---------- */

function bindEvents() {
  // 导航
  $$('.nav-btn').forEach((b) => b.onclick = () => switchView(b.dataset.view));

  // 控制台: 级别筛选
  $$('#levelChips .chip').forEach((chip) => chip.onclick = () => {
    state.levelMode = chip.dataset.level;
    $$('#levelChips .chip').forEach((c) => c.classList.toggle('active', c === chip));
    refreshLogs();
  });

  // 控制台: 文本筛选
  $('#filterInput').addEventListener('input', (e) => {
    state.filter = e.target.value.toLowerCase().trim();
    refreshLogs();
  });

  // 控制台: 自动滚动
  const view = $('#consoleView');
  view.addEventListener('scroll', () => {
    const near = view.scrollHeight - view.scrollTop - view.clientHeight < 40;
    state.scrolledUp = !near;
  });

  // 控制台: 清空 / 暂停
  $('#btnClear').onclick = clearConsole;
  $('#btnPause').onclick = () => {
    state.paused = !state.paused;
    $('#btnPause').textContent = state.paused ? '继续' : '暂停';
    if (!state.paused) scrollIfNeeded();
  };

  // 命令输入
  const cmdInput = $('#cmdInput');
  $('#btnSend').onclick = () => doSend();
  cmdInput.addEventListener('keydown', (e) => {
    if (e.key === 'Enter') {
      doSend();
    } else if (e.key === 'ArrowUp') {
      e.preventDefault();
      if (state.cmdIndex < 0) state.cmdIndex = state.cmdHistory.length;
      if (state.cmdIndex > 0) { state.cmdIndex--; cmdInput.value = state.cmdHistory[state.cmdIndex]; }
    } else if (e.key === 'ArrowDown') {
      e.preventDefault();
      if (state.cmdIndex >= 0) {
        state.cmdIndex++;
        cmdInput.value = state.cmdIndex < state.cmdHistory.length ? state.cmdHistory[state.cmdIndex] : '';
      }
    }
  });
  $$('.quick button').forEach((b) => b.onclick = () => sendCommand(b.dataset.cmd));

  // 全局快捷键
  document.addEventListener('keydown', (e) => {
    if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 'f') {
      e.preventDefault();
      $('#filterInput').focus();
      $('#filterInput').select();
    }
    if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 'l') {
      e.preventDefault();
      clearConsole();
    }
  });

  // 玩家操作
  $('#playerTable tbody').addEventListener('click', (e) => {
    const btn = e.target.closest('button[data-act]');
    if (!btn) return;
    const act = btn.dataset.act, name = btn.dataset.name;
    if (act === 'kick') {
      const reason = prompt('踢出 ' + name + ' 的原因 (可留空):');
      if (reason === null) return;
      sendCommand('kick ' + name + (reason ? ' ' + reason : ''));
    } else if (act === 'ban') {
      const reason = prompt('封禁 ' + name + ' 的原因 (可留空):');
      if (reason === null) return;
      sendCommand('ban ' + name + (reason ? ' ' + reason : ''));
    } else if (act === 'op') {
      sendCommand('op ' + name);
    } else if (act === 'deop') {
      sendCommand('deop ' + name);
    }
  });

  // 插件操作 (Paper 的 /paper plugin enable|disable 命令)
  $('#pluginList').addEventListener('click', (e) => {
    const btn = e.target.closest('button[data-act]');
    if (!btn) return;
    sendCommand('paper plugin ' + btn.dataset.act + ' ' + btn.dataset.name);
    setTimeout(fetchStatus, 800);
  });

  // 刷新按钮
  $('#btnRefreshPlayers').onclick = fetchStatus;
  $('#btnRefreshPlugins').onclick = fetchStatus;

  // 设置
  $('#setAccent').oninput = applySettings;
  $('#setFontSize').oninput = () => {
    $('#fontSizeVal').textContent = $('#setFontSize').value + 'px';
    applySettings();
  };
  $('#setFontFamily').onchange = applySettings;
  $('#btnCopyUrl').onclick = () => copyText(location.origin + '/');
  $('#btnCopyToken').onclick = () => copyText(state.token || '无');
  $('#btnReloadCfg').onclick = () => {
    sendCommand('consoleui reload');
    toast('已发送重载指令');
  };
  $('#btnReconnect').onclick = () => { toast('正在重连…'); init(); };
  $('#btnResetUi').onclick = () => {
    ['consoleui.accent', 'consoleui.fontsize', 'consoleui.font'].forEach((k) => localStorage.removeItem(k));
    location.reload();
  };

  // 令牌弹窗
  $('#btnTokenOk').onclick = () => {
    const t = $('#tokenInput').value.trim();
    if (!t) { $('#tokenErr').textContent = '请输入令牌'; return; }
    state.token = t;
    localStorage.setItem('consoleui.token', t);
    $('#tokenModal').classList.add('hidden');
    $('#tokenErr').textContent = '';
    $('#tokenInput').value = '';
    init();
  };
  $('#tokenInput').addEventListener('keydown', (e) => {
    if (e.key === 'Enter') $('#btnTokenOk').click();
  });

  // 窗口尺寸变化时重绘图表
  window.addEventListener('resize', () => {
    if (state.view === 'stats') drawCharts();
  });
}

function doSend() {
  const cmdInput = $('#cmdInput');
  const cmd = cmdInput.value.trim();
  if (!cmd) return;
  sendCommand(cmd);
  cmdInput.value = '';
  state.cmdIndex = -1;
}

/* ---------- 启动 ---------- */
loadSettings();
bindEvents();
init();
