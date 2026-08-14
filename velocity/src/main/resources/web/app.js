/* ============================================
   ConsoleUI (Velocity 群组服版) · 前端逻辑
   ============================================ */
'use strict';

/* ---------- 状态 ---------- */
const state = {
  token: localStorage.getItem('consoleui.token') || '',
  view: 'console',
  filter: '',
  levelMode: 'ALL',
  paused: false,
  autoScroll: true,
  scrolledUp: false,
  cmdHistory: JSON.parse(localStorage.getItem('consoleui.history') || '[]'),
  cmdIndex: -1,
  stats: null,
  logs: [],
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

const ANSI_COLORS = {
  30: '#3d4454', 31: '#ff5c5c', 32: '#7dffa0', 33: '#ffc75f', 34: '#7aa2ff',
  35: '#c792ea', 36: '#4dd8ff', 37: '#e6ebf5',
  90: '#5c6475', 91: '#ff7b72', 92: '#9cffb0', 93: '#ffd48a', 94: '#9db6ff',
  95: '#d8b0f0', 96: '#7de6ff', 97: '#ffffff',
};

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
    $('#statusSub').textContent = 'HTTP 正常 · ' + state.stats.players.online + ' 人在线 · ' +
      state.stats.servers.length + ' 个子服';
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

const MAX_LOG_ENTRIES = 3000;
const MAX_RENDERED = 1500;

function refreshLogs() {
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
    refreshLogs();
  } catch (e) { /* 忽略 */ }
}

function connectSSE() {
  if (state.sse) state.sse.close();
  const es = new EventSource('/api/logs/stream?token=' + encodeURIComponent(state.token));
  state.sse = es;
  es.onopen = () => {
    setStatus('online', '已连接');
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
    renderServers(data);
    renderPlayers(data);
    renderPlugins(data);
    updateSettingsInfo(data);
    $('#infoLogCount').textContent = state.logs.length;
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
  $('#badgePlayers').textContent = '👥 ' + s.players.online + ' 人';
  const onlineServers = (s.servers || []).filter((x) => x.reachable).length;
  $('#badgeServers').textContent = '🖥 ' + onlineServers + '/' + s.servers.length + ' 个子服';
  $('#badgeServers').className = 'badge ' + (onlineServers === s.servers.length ? 'good' : onlineServers > 0 ? 'mid' : 'bad');
  $('#badgeMem').textContent = '内存 ' + s.memory.usedMb + 'MB/' + s.memory.maxMb + 'MB';
}

function renderServers(s) {
  $('#serverCount').textContent = '(' + (s.servers || []).length + ')';
  const cards = $('#serverCards');
  cards.innerHTML = '';
  for (const sv of s.servers || []) {
    const el = document.createElement('div');
    el.className = 'card srv-card';
    const pingCls = sv.ping < 50 ? 'good' : sv.ping < 100 ? 'mid' : 'bad';
    el.innerHTML =
      '<div class="srv-head">' +
        '<span class="srv-dot ' + (sv.reachable ? 'good' : 'bad') + '"></span>' +
        '<span class="srv-name">' + esc(sv.name) + '</span>' +
        '<span class="srv-ping ' + (sv.reachable ? pingCls : 'bad') + '">' + (sv.reachable ? sv.ping + 'ms' : '离线') + '</span>' +
      '</div>' +
      '<div class="srv-players"><b>' + sv.online + '</b> 人在线</div>';
    cards.appendChild(el);
  }
  if (!(s.servers || []).length) {
    cards.innerHTML = '<div class="muted center">未配置任何后端服务器</div>';
  }
  // 概览卡片
  $('#statPlayers').textContent = s.players.online;
  $('#statServers').textContent = s.servers.length;
  $('#statMem').textContent = s.memory.usedMb + ' MB / ' + s.memory.maxMb + ' MB (' +
    Math.round((s.memory.usedMb / Math.max(1, s.memory.maxMb)) * 100) + '%)';
  $('#statUptime').textContent = fmtUptime(s.server.uptimeSeconds);
  $('#statOnlineMode').textContent = s.server.onlineMode ? '正版验证' : '离线模式';
  $('#statVersion').textContent = (s.server.version || '—') + ' · ' + (s.server.name || '');
}

function renderPlayers(s) {
  $('#playerCount').textContent = '(' + s.players.online + ')';
  const tbody = $('#playerTable tbody');
  tbody.innerHTML = '';
  if (!s.players.list.length) {
    tbody.innerHTML = '<tr><td colspan="5" class="muted center">暂无玩家在线</td></tr>';
    return;
  }
  for (const p of s.players.list) {
    const tr = document.createElement('tr');
    tr.innerHTML =
      '<td><img class="head" src="https://mc-heads.net/avatar/' + esc(p.uuid) + '/32" alt="" loading="lazy" onerror="this.style.visibility=\'hidden\'"/></td>' +
      '<td class="pname">' + esc(p.name) + '</td>' +
      '<td class="mono ' + (p.ping < 80 ? 'good' : p.ping < 150 ? 'mid' : 'bad') + '">' + p.ping + 'ms</td>' +
      '<td><span class="srv-tag">' + esc(p.currentServer || '—') + '</span></td>' +
      '<td class="ops">' +
        '<button class="btn ghost sm" data-act="kick" data-name="' + esc(p.name) + '">踢出</button>' +
        '<button class="btn ghost sm" data-act="send" data-name="' + esc(p.name) + '">换服</button>' +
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
    el.className = 'plugin-item on';
    el.innerHTML =
      '<div class="plugin-name">' + esc(p.name || p.id) +
        '<span class="pver">v' + esc(p.version || '?') + ' · ' + esc(p.id) + '</span></div>' +
      '<div class="plugin-status good">● 已加载</div>';
    list.appendChild(el);
  }
}

function updateSettingsInfo(s) {
  $('#infoUrl').textContent = location.origin + '/';
  $('#infoToken').textContent = state.token || '无';
}

/* ---------- 视图切换 ---------- */

const VIEW_TITLES = { console: '控制台', servers: '群组服务器', players: '玩家', plugins: '插件', settings: '设置' };

function switchView(view) {
  state.view = view;
  $$('.view').forEach((v) => v.classList.toggle('hidden', v.id !== 'view-' + view));
  $$('.nav-btn').forEach((b) => b.classList.toggle('active', b.dataset.view === view));
  $('#viewTitle').textContent = VIEW_TITLES[view] || view;
  if (view === 'servers' || view === 'players' || view === 'plugins') fetchStatus();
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
  refreshLogs();

  try {
    const r = await api('/api/status');
    if (r.status === 401) { showTokenModal(); return; }
    if (!r.ok) { setStatus('offline', '无法连接'); return; }
    const data = await r.json();
    state.stats = data;
    renderBadges(data);
    renderServers(data);
    $('#serverName').textContent = (data.server.version || '') + ' · 群组服控制台';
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
  $$('.nav-btn').forEach((b) => b.onclick = () => switchView(b.dataset.view));

  $$('#levelChips .chip').forEach((chip) => chip.onclick = () => {
    state.levelMode = chip.dataset.level;
    $$('#levelChips .chip').forEach((c) => c.classList.toggle('active', c === chip));
    refreshLogs();
  });

  $('#filterInput').addEventListener('input', (e) => {
    state.filter = e.target.value.toLowerCase().trim();
    refreshLogs();
  });

  const view = $('#consoleView');
  view.addEventListener('scroll', () => {
    const near = view.scrollHeight - view.scrollTop - view.clientHeight < 40;
    state.scrolledUp = !near;
  });

  $('#btnClear').onclick = clearConsole;
  $('#btnPause').onclick = () => {
    state.paused = !state.paused;
    $('#btnPause').textContent = state.paused ? '继续' : '暂停';
    if (!state.paused) scrollIfNeeded();
  };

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

  // 玩家操作: 踢出 / 换服
  $('#playerTable tbody').addEventListener('click', (e) => {
    const btn = e.target.closest('button[data-act]');
    if (!btn) return;
    const act = btn.dataset.act, name = btn.dataset.name;
    if (act === 'kick') {
      const reason = prompt('踢出 ' + name + ' 的原因 (可留空):');
      if (reason === null) return;
      sendCommand('kick ' + name + (reason ? ' ' + reason : ''));
    } else if (act === 'send') {
      const server = prompt('把 ' + name + ' 发送到哪个服务器? (如 lobby)');
      if (!server) return;
      sendCommand('send ' + name + ' ' + server);
    }
  });

  $('#btnRefreshServers').onclick = fetchStatus;
  $('#btnRefreshPlayers').onclick = fetchStatus;
  $('#btnRefreshPlugins').onclick = fetchStatus;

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
