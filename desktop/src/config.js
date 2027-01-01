'use strict';

const fs = require('node:fs');
const path = require('node:path');

const DEFAULT_CONFIG = Object.freeze({
  serverUrl: '',
  recentServers: [],
  audioEngine: 'web', // 'web' (0ms dual-deck Web Audio) | 'mpv' (bit-perfect mpv JSON IPC)
  customMpvPath: '',
  minimizeToTray: false,
  startMinimized: false,
  hardwareAcceleration: true,
  windowBounds: {
    width: 1380,
    height: 880,
    x: null,
    y: null,
    maximized: false,
  },
});

function normalizeServerUrl(raw) {
  if (typeof raw !== 'string') return '';
  let trimmed = raw.trim().replace(/\/+$/, '');
  if (!trimmed) return '';
  if (!/^[a-z][a-z0-9+.-]*:\/\//i.test(trimmed)) {
    trimmed = `https://${trimmed}`;
  }
  try {
    const parsed = new URL(trimmed);
    if (parsed.protocol !== 'http:' && parsed.protocol !== 'https:') return '';
    return parsed.origin + parsed.pathname.replace(/\/+$/, '');
  } catch {
    return '';
  }
}

class ConfigStore {
  constructor(filePath) {
    this.filePath = filePath;
    this.data = this._load();
  }

  _load() {
    try {
      if (fs.existsSync(this.filePath)) {
        const raw = JSON.parse(fs.readFileSync(this.filePath, 'utf8'));
        return {
          ...DEFAULT_CONFIG,
          ...raw,
          windowBounds: {
            ...DEFAULT_CONFIG.windowBounds,
            ...(raw.windowBounds || {}),
          },
          recentServers: Array.isArray(raw.recentServers)
            ? raw.recentServers.filter((u) => typeof u === 'string' && u.trim())
            : [],
        };
      }
    } catch {
      // Corrupt config falls back safely to defaults
    }
    return {
      ...DEFAULT_CONFIG,
      windowBounds: { ...DEFAULT_CONFIG.windowBounds },
      recentServers: [],
    };
  }

  getAll() {
    return this.data;
  }

  update(patch) {
    const next = {
      ...this.data,
      ...patch,
      windowBounds: patch.windowBounds
        ? { ...this.data.windowBounds, ...patch.windowBounds }
        : this.data.windowBounds,
    };
    if (typeof patch.serverUrl === 'string') {
      const normalized = normalizeServerUrl(patch.serverUrl);
      next.serverUrl = normalized;
      if (normalized) {
        const deduped = [normalized, ...next.recentServers.filter((u) => u !== normalized)].slice(0, 6);
        next.recentServers = deduped;
      }
    }
    if (patch.audioEngine && patch.audioEngine !== 'web' && patch.audioEngine !== 'mpv') {
      next.audioEngine = 'web';
    }
    this.data = next;
    this._save();
    return this.data;
  }

  _save() {
    try {
      fs.mkdirSync(path.dirname(this.filePath), { recursive: true });
      const tmp = `${this.filePath}.tmp`;
      fs.writeFileSync(tmp, JSON.stringify(this.data, null, 2), 'utf8');
      fs.renameSync(tmp, this.filePath);
    } catch (err) {
      console.error('[TuneCloud Config] Failed to save:', err.message);
    }
  }
}

module.exports = {
  ConfigStore,
  DEFAULT_CONFIG,
  normalizeServerUrl,
};
