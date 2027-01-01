'use strict';

const { EventEmitter } = require('node:events');
const { spawn } = require('node:child_process');
const fs = require('node:fs');
const net = require('node:net');
const os = require('node:os');
const path = require('node:path');

/**
 * Resolves the `mpv` executable in Feishin-style priority order:
 * 1. Explicit user custom path
 * 2. On Windows: bundled `resources/mpv/mpv.exe`, then PATH
 * 3. On Linux/macOS: system `/usr/bin/mpv` (native PipeWire/CoreAudio), then bundled, then PATH
 */
function resolveMpvBinary({ customPath = '', resourcesPath = '', platform = process.platform } = {}) {
  const trimmed = String(customPath || '').trim();
  if (trimmed && fs.existsSync(trimmed) && fs.statSync(trimmed).isFile()) {
    return trimmed;
  }

  const exe = platform === 'win32' ? 'mpv.exe' : 'mpv';
  const bundled = resourcesPath
    ? [path.join(resourcesPath, 'mpv', exe), path.join(resourcesPath, exe)]
    : [];
  const system =
    platform === 'win32'
      ? []
      : platform === 'darwin'
        ? ['/opt/homebrew/bin/mpv', '/usr/local/bin/mpv', '/usr/bin/mpv']
        : ['/usr/bin/mpv', '/usr/local/bin/mpv', '/bin/mpv'];

  const ordered = platform === 'win32' ? [...bundled, ...system] : [...system, ...bundled];
  for (const candidate of ordered) {
    try {
      if (fs.existsSync(candidate) && fs.statSync(candidate).isFile()) {
        return candidate;
      }
    } catch {}
  }

  const pathDirs = (process.env.PATH || '').split(path.delimiter).filter(Boolean);
  for (const dir of pathDirs) {
    const candidate = path.join(dir, exe);
    try {
      if (fs.existsSync(candidate) && fs.statSync(candidate).isFile()) {
        return candidate;
      }
    } catch {}
  }
  return null;
}

function buildIpcCommand(args) {
  return `${JSON.stringify({ command: args })}\n`;
}

function parseIpcLine(line) {
  const trimmed = String(line || '').trim();
  if (!trimmed || trimmed[0] !== '{') return null;
  let obj;
  try {
    obj = JSON.parse(trimmed);
  } catch {
    return null;
  }
  if (!obj || typeof obj.event !== 'string') return null;

  if (obj.event === 'property-change') {
    return {
      type: 'property-change',
      name: obj.name,
      data: obj.data,
    };
  }
  if (obj.event === 'end-file') {
    return {
      type: 'end-file',
      reason: obj.reason || 'unknown',
      fileError: obj.file_error || null,
    };
  }
  if (obj.event === 'file-loaded' || obj.event === 'playback-restart' || obj.event === 'start-file') {
    return { type: obj.event };
  }
  return null;
}

/**
 * Isolated `mpv` JSON IPC audio engine (Unix socket on Linux/macOS, Named Pipe on Windows).
 * Emits:
 * - 'time-pos' (seconds)
 * - 'duration' (seconds)
 * - 'pause' (boolean)
 * - 'buffering' (boolean)
 * - 'loaded' ()
 * - 'ended' ()
 * - 'error' (message)
 */
class MpvEngine extends EventEmitter {
  constructor({ customPath = '', resourcesPath = '' } = {}) {
    super();
    this.customPath = customPath;
    this.resourcesPath = resourcesPath;
    this.proc = null;
    this.socket = null;
    this.ipcPath = null;
    this.readyPromise = null;
    this.buffer = '';
    this.volume = 1.0;
    this.muted = false;
    this.disposed = false;
  }

  setCustomPath(customPath) {
    if (this.customPath !== customPath) {
      this.customPath = customPath || '';
      this.stopProcess();
    }
  }

  isAvailable() {
    return Boolean(resolveMpvBinary({ customPath: this.customPath, resourcesPath: this.resourcesPath }));
  }

  async ensureStarted() {
    if (this.disposed) return false;
    if (this.proc && !this.proc.killed && this.socket && !this.socket.destroyed) {
      return true;
    }
    if (this.readyPromise) return this.readyPromise;

    this.readyPromise = this._startInternal().finally(() => {
      this.readyPromise = null;
    });
    return this.readyPromise;
  }

  async _startInternal() {
    this.stopProcess();

    const bin = resolveMpvBinary({ customPath: this.customPath, resourcesPath: this.resourcesPath });
    if (!bin) {
      this.emit('error', 'mpv binary not found. Install mpv (e.g. pacman -S mpv) or switch to Web Audio.');
      return false;
    }

    const suffix = `${process.pid}-${Date.now()}`;
    if (process.platform === 'win32') {
      this.ipcPath = `\\\\.\\pipe\\tunecloud-mpv-${suffix}`;
    } else {
      const runtimeDir = process.env.XDG_RUNTIME_DIR || os.tmpdir();
      this.ipcPath = path.join(runtimeDir, `tunecloud-mpv-${suffix}.sock`);
      try { fs.unlinkSync(this.ipcPath); } catch {}
    }

    const args = [
      '--no-video',
      '--no-terminal',
      '--idle=yes',
      '--audio-display=no',
      '--gapless-audio=yes',
      '--cache=yes',
      '--demuxer-max-bytes=64MiB',
      '--demuxer-readahead-secs=60',
      '--force-seekable=yes',
      '--audio-client-name=TuneCloud',
      `--input-ipc-server=${this.ipcPath}`,
    ];

    try {
      this.proc = spawn(bin, args, {
        stdio: ['ignore', 'ignore', 'ignore'],
        windowsHide: true,
      });
      this.proc.on('exit', () => {
        this._cleanupSocket();
        this.proc = null;
      });
    } catch (err) {
      this.emit('error', err.message || 'Failed to spawn mpv');
      return false;
    }

    const connected = await this._connectWithRetry(this.ipcPath);
    if (!connected) {
      this.stopProcess();
      this.emit('error', 'Timed out connecting to mpv IPC socket');
      return false;
    }

    this._send(['observe_property', 1, 'time-pos']);
    this._send(['observe_property', 2, 'duration']);
    this._send(['observe_property', 3, 'pause']);
    this._send(['observe_property', 4, 'paused-for-cache']);
    this._send(['set_property', 'volume', Math.round(this.volume * 100)]);
    this._send(['set_property', 'mute', Boolean(this.muted)]);
    return true;
  }

  _connectWithRetry(ipcPath) {
    return new Promise((resolve) => {
      let attempts = 0;
      const tryConnect = () => {
        if (!this.proc || this.proc.killed || this.disposed) {
          resolve(false);
          return;
        }
        attempts += 1;
        const sock = net.createConnection(ipcPath);
        const onConnect = () => {
          sock.removeListener('error', onError);
          this.socket = sock;
          this.buffer = '';
          sock.setEncoding('utf8');
          sock.on('data', (chunk) => this._onSocketData(chunk));
          sock.on('error', () => {});
          sock.on('close', () => {
            if (this.socket === sock) this.socket = null;
          });
          resolve(true);
        };
        const onError = () => {
          sock.destroy();
          if (attempts >= 50) {
            resolve(false);
          } else {
            setTimeout(tryConnect, 50);
          }
        };
        sock.once('connect', onConnect);
        sock.once('error', onError);
      };
      tryConnect();
    });
  }

  _onSocketData(chunk) {
    this.buffer += chunk;
    let idx;
    while ((idx = this.buffer.indexOf('\n')) >= 0) {
      const line = this.buffer.slice(0, idx);
      this.buffer = this.buffer.slice(idx + 1);
      const evt = parseIpcLine(line);
      if (!evt) continue;

      if (evt.type === 'property-change') {
        if (evt.name === 'time-pos' && typeof evt.data === 'number' && Number.isFinite(evt.data)) {
          this.emit('time-pos', evt.data);
        } else if (evt.name === 'duration' && typeof evt.data === 'number' && Number.isFinite(evt.data)) {
          this.emit('duration', evt.data);
        } else if (evt.name === 'pause' && typeof evt.data === 'boolean') {
          this.emit('pause', evt.data);
        } else if (evt.name === 'paused-for-cache' && typeof evt.data === 'boolean') {
          this.emit('buffering', evt.data);
        }
      } else if (evt.type === 'file-loaded') {
        this.emit('loaded');
      } else if (evt.type === 'end-file') {
        if (evt.reason === 'eof') {
          this.emit('ended');
        } else if (evt.reason === 'error') {
          this.emit('error', evt.fileError || 'mpv stream error');
        }
      }
    }
  }

  _send(args) {
    if (!this.socket || this.socket.destroyed) return false;
    try {
      this.socket.write(buildIpcCommand(args));
      return true;
    } catch {
      return false;
    }
  }

  async load(url, { authToken = '', startSec = 0, autoPlay = true, volume, muted } = {}) {
    const ok = await this.ensureStarted();
    if (!ok) return false;
    if (typeof volume === 'number' && Number.isFinite(volume)) {
      this.volume = Math.max(0, Math.min(1, volume));
      this._send(['set_property', 'volume', Math.round(this.volume * 100)]);
    }
    if (typeof muted === 'boolean') {
      this.muted = muted;
      this._send(['set_property', 'mute', this.muted]);
    }
    if (authToken) {
      this._send(['set_property', 'http-header-fields', [`Authorization: Bearer ${authToken}`]]);
    } else {
      this._send(['set_property', 'http-header-fields', []]);
    }
    this._send(['set_property', 'pause', !autoPlay]);
    if (startSec && startSec > 0.05) {
      this._send(['loadfile', url, 'replace', -1, { start: String(startSec) }]);
    } else {
      this._send(['loadfile', url, 'replace']);
    }
    return true;
  }

  async play() {
    const ok = await this.ensureStarted();
    if (!ok) return false;
    return this._send(['set_property', 'pause', false]);
  }

  pause() {
    return this._send(['set_property', 'pause', true]);
  }

  seek(seconds) {
    const target = Math.max(0, Number(seconds) || 0);
    return this._send(['seek', target, 'absolute']);
  }

  setVolume(vol) {
    this.volume = Math.max(0, Math.min(1, Number(vol) || 0));
    return this._send(['set_property', 'volume', Math.round(this.volume * 100)]);
  }

  setMuted(muted) {
    this.muted = Boolean(muted);
    return this._send(['set_property', 'mute', this.muted]);
  }

  stop() {
    return this._send(['stop']);
  }

  _cleanupSocket() {
    if (this.socket) {
      try { this.socket.destroy(); } catch {}
      this.socket = null;
    }
    if (this.ipcPath && process.platform !== 'win32') {
      try { fs.unlinkSync(this.ipcPath); } catch {}
    }
    this.ipcPath = null;
  }

  stopProcess() {
    if (this.socket && !this.socket.destroyed) {
      this._send(['quit']);
    }
    this._cleanupSocket();
    if (this.proc) {
      try { this.proc.kill('SIGTERM'); } catch {}
      this.proc = null;
    }
  }

  dispose() {
    this.disposed = true;
    this.stopProcess();
  }
}

module.exports = {
  MpvEngine,
  resolveMpvBinary,
  buildIpcCommand,
  parseIpcLine,
};
