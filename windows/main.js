'use strict';

const { app, BrowserWindow, Menu, shell, session } = require('electron');
const path = require('path');
const fs = require('fs');

const FALLBACK_URL = 'https://magmo3t-el3mal-build.ct.ws/';

function readConfig() {
  const file = path.join(__dirname, 'app.config.json');
  let raw = {};
  try {
    raw = JSON.parse(fs.readFileSync(file, 'utf8'));
  } catch (e) {
    raw = {};
  }
  const url = typeof raw.url === 'string' && raw.url.trim() ? raw.url.trim() : FALLBACK_URL;
  const name = typeof raw.name === 'string' && raw.name.trim() ? raw.name.trim() : 'Page App';
  return { url, name };
}

const cfg = readConfig();
app.setName(cfg.name);

let win = null;

function hostOf(value) {
  try {
    return new URL(value).hostname.toLowerCase();
  } catch (e) {
    return '';
  }
}

function isSameSite(target, base) {
  const t = hostOf(target);
  const b = hostOf(base);
  if (!t || !b) return false;
  return t === b || t.endsWith('.' + b) || b.endsWith('.' + t);
}

function openExternal(target) {
  let proto = '';
  try {
    proto = new URL(target).protocol;
  } catch (e) {
    return;
  }
  if (['http:', 'https:', 'mailto:', 'tel:'].includes(proto)) {
    shell.openExternal(target);
  }
}

function showOffline(code, description) {
  if (!win) return;
  win.loadFile(path.join(__dirname, 'offline.html'), {
    query: { url: cfg.url, code: String(code || ''), reason: String(description || '') }
  });
}

function createWindow() {
  win = new BrowserWindow({
    width: 1280,
    height: 820,
    minWidth: 480,
    minHeight: 360,
    title: cfg.name,
    backgroundColor: '#0B1220',
    icon: path.join(__dirname, 'icon.png'),
    autoHideMenuBar: true,
    show: false,
    webPreferences: {
      contextIsolation: true,
      nodeIntegration: false,
      sandbox: true,
      spellcheck: false,
      devTools: !app.isPackaged
    }
  });

  Menu.setApplicationMenu(null);
  win.once('ready-to-show', () => win.show());

  win.webContents.setWindowOpenHandler(({ url }) => {
    openExternal(url);
    return { action: 'deny' };
  });

  win.webContents.on('will-navigate', (event, url) => {
    if (!isSameSite(url, cfg.url)) {
      event.preventDefault();
      openExternal(url);
    }
  });

  win.webContents.on('did-fail-load', (event, code, description, url, isMainFrame) => {
    if (!isMainFrame) return;
    if (code === -3) return;
    if (url && url.startsWith('file://')) return;
    showOffline(code, description);
  });

  win.webContents.on('before-input-event', (event, input) => {
    if (input.type !== 'keyDown') return;
    if (input.key === 'F5') {
      win.webContents.reload();
      event.preventDefault();
    } else if (input.key === 'F11') {
      win.setFullScreen(!win.isFullScreen());
      event.preventDefault();
    } else if (input.key === 'Escape' && win.isFullScreen()) {
      win.setFullScreen(false);
    }
  });

  win.loadURL(cfg.url);
}

if (!app.requestSingleInstanceLock()) {
  app.quit();
} else {
  app.on('second-instance', () => {
    if (!win) return;
    if (win.isMinimized()) win.restore();
    win.focus();
  });

  app.whenReady().then(() => {
    session.defaultSession.setPermissionRequestHandler((webContents, permission, callback) => {
      callback(['fullscreen', 'clipboard-sanitized-write'].includes(permission));
    });
    createWindow();
  });

  app.on('window-all-closed', () => app.quit());
}
