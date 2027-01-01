'use strict';

const { contextBridge, ipcRenderer, webFrame } = require('electron');

// Synchronously read active engine from main process so switching engines is never stale
const audioEngine = ipcRenderer.sendSync('desktop:get-engine') || 'web';

contextBridge.exposeInMainWorld('tunecloudDesktop', {
  isDesktop: true,
  platform: process.platform,
  audioEngine,
  openServerSwitcher: () => ipcRenderer.invoke('desktop:open-switcher'),
  getConfig: () => ipcRenderer.invoke('desktop:get-config'),
  updateConfig: (patch) => ipcRenderer.invoke('desktop:update-config', patch),
  openExternal: (url) => ipcRenderer.invoke('desktop:open-external', url),
});

// Sync auth token to main process so Web Audio /api/stream/* works over plain HTTP LAN/Tailscale too
let lastSentToken = null;
function syncAuthToken() {
  let token = '';
  try {
    token = localStorage.getItem('tunecloud-token') || '';
  } catch {
    token = '';
  }
  if (token !== lastSentToken) {
    lastSentToken = token;
    ipcRenderer.send('desktop:auth-token', token);
  }
}

// Hide the web PWA install card inside Settings on Desktop (also handled natively in PwaSettings.jsx)
function injectDesktopCss() {
  if (document.getElementById('tc-desktop-overrides')) return;
  const style = document.createElement('style');
  style.id = 'tc-desktop-overrides';
  style.textContent = `
    section.settings-card[aria-label="TuneCloud app"] {
      display: none !important;
    }
  `;
  (document.head || document.documentElement).appendChild(style);
}

function pickBestArtwork(artworkList) {
  if (!Array.isArray(artworkList) || artworkList.length === 0) return '';
  const last = artworkList[artworkList.length - 1];
  const raw = last && typeof last.src === 'string' ? last.src : '';
  if (!raw) return '';
  try {
    return new URL(raw, window.location.origin).href;
  } catch {
    return raw;
  }
}

function readDomAudioMetrics() {
  const audios = Array.from(document.querySelectorAll('audio'));
  const active =
    audios.find((a) => !a.paused && a.src) ||
    audios.find((a) => a.src && a.currentTime > 0) ||
    audios.find((a) => a.src);
  if (!active) {
    return { hasAudio: false, playing: false, positionSec: 0, durationSec: 0, volume: 1 };
  }
  return {
    hasAudio: true,
    playing: !active.paused && !active.ended,
    positionSec: Number.isFinite(active.currentTime) ? active.currentTime : 0,
    durationSec: Number.isFinite(active.duration) && active.duration > 0 ? active.duration : 0,
    volume: Number.isFinite(active.volume) ? active.volume : 1,
  };
}

window.addEventListener('DOMContentLoaded', () => {
  injectDesktopCss();
  syncAuthToken();

  let lastMetaSig = '';
  let lastPosBucket = -1;
  const pushMeta = () => {
    syncAuthToken();
    const ms = navigator.mediaSession;
    const meta = ms && ms.metadata;
    const dom = audioEngine === 'web' ? readDomAudioMetrics() : null;
    const title = meta?.title || '';
    const artist = meta?.artist || '';
    const album = meta?.album || '';
    const artUrl = pickBestArtwork(meta?.artwork);
    const playing = dom ? dom.playing : ms?.playbackState === 'playing';
    const hasTrack = Boolean(title || dom?.hasAudio);
    const positionSec = dom ? dom.positionSec : undefined;
    const durationSec = dom ? dom.durationSec : undefined;
    const volume = dom ? dom.volume : undefined;

    const metaSig = JSON.stringify([title, artist, album, artUrl, playing, hasTrack, Math.round(durationSec || 0)]);
    const posBucket = dom ? Math.floor((positionSec || 0) / 1) : -1;
    if (metaSig !== lastMetaSig || posBucket !== lastPosBucket) {
      lastMetaSig = metaSig;
      lastPosBucket = posBucket;
      ipcRenderer.send('desktop:now-playing', {
        title,
        artist,
        album,
        artUrl,
        playing,
        hasTrack,
        positionSec,
        durationSec,
        volume,
        documentTitle: document.title || 'TuneCloud',
      });
    }
  };

  setInterval(pushMeta, 500);

  window.addEventListener('storage', (e) => {
    if (e.key === 'tunecloud-token') syncAuthToken();
  });

  // Desktop mouse Back / Forward side buttons
  window.addEventListener('mouseup', (e) => {
    if (e.button === 3) {
      e.preventDefault();
      window.history.back();
    } else if (e.button === 4) {
      e.preventDefault();
      window.history.forward();
    }
  });
});

// Receive tray / MPRIS2 / global media key commands from Electron main process
ipcRenderer.on('desktop:media-command', (_event, cmd, arg) => {
  const clickFirst = (selector) => {
    const el = document.querySelector(selector);
    if (el) {
      el.click();
      return true;
    }
    return false;
  };

  if (cmd === 'play') {
    if (clickFirst('[aria-label="Play"]')) return;
  } else if (cmd === 'pause' || cmd === 'stop') {
    if (clickFirst('[aria-label="Pause"]')) return;
  } else if (cmd === 'playPause') {
    if (clickFirst('[aria-label="Play"], [aria-label="Pause"], button[data-action="play-pause"]')) return;
  } else if (cmd === 'next') {
    if (clickFirst('[aria-label="Next track"], [aria-label="Next"], button[data-action="next"]')) return;
  } else if (cmd === 'previous') {
    if (clickFirst('[aria-label="Previous track"], [aria-label="Previous"], button[data-action="previous"]')) return;
  } else if (cmd === 'seekTo' || cmd === 'seekBy' || cmd === 'setVolume') {
    const safeArg = Number(arg);
    if (!Number.isFinite(safeArg)) return;
    webFrame.executeJavaScript(`(() => {
      const audios = Array.from(document.querySelectorAll('audio'));
      const active = audios.find((a) => !a.paused && a.src) || audios.find((a) => a.src);
      if (!active) return;
      if (${JSON.stringify(cmd)} === 'seekTo') {
        active.currentTime = Math.max(0, ${safeArg});
      } else if (${JSON.stringify(cmd)} === 'seekBy') {
        active.currentTime = Math.max(0, (active.currentTime || 0) + ${safeArg});
      } else if (${JSON.stringify(cmd)} === 'setVolume') {
        active.volume = Math.max(0, Math.min(1, ${safeArg}));
      }
    })()`).catch(() => {});
    return;
  }

  if (cmd === 'playPause' || cmd === 'play' || cmd === 'pause' || cmd === 'stop') {
    webFrame.executeJavaScript(`(() => {
      const audios = Array.from(document.querySelectorAll('audio'));
      const active = audios.find((a) => !a.paused && a.src) || audios.find((a) => a.src);
      if (!active) return;
      const c = ${JSON.stringify(cmd)};
      if (c === 'play') active.play().catch(() => {});
      else if (c === 'pause' || c === 'stop') active.pause();
      else if (active.paused) active.play().catch(() => {});
      else active.pause();
    })()`).catch(() => {});
  }
});

/**
 * Bit-perfect `mpv` JSON IPC audio bridge (active only when audioEngine === 'mpv').
 * Because `contextIsolation: true` isolates preload prototypes from page scripts,
 * we expose a minimal IPC bridge via `contextBridge` and install the HTMLAudioElement
 * proxy directly inside the main JS world via `webFrame.executeJavaScript`.
 */
if (audioEngine === 'mpv') {
  const mpvListeners = new Set();
  ipcRenderer.on('mpv:event', (_event, evt) => {
    for (const cb of mpvListeners) {
      try {
        cb(evt);
      } catch {}
    }
  });

  contextBridge.exposeInMainWorld('__tcMpvBridge', {
    load: (opts) => ipcRenderer.invoke('mpv:load', opts),
    play: () => ipcRenderer.invoke('mpv:play'),
    pause: () => ipcRenderer.invoke('mpv:pause'),
    seek: (sec) => ipcRenderer.invoke('mpv:seek', sec),
    setVolume: (vol) => ipcRenderer.invoke('mpv:volume', vol),
    setMuted: (muted) => ipcRenderer.invoke('mpv:mute', muted),
    stop: () => ipcRenderer.invoke('mpv:stop'),
    onEvent: (cb) => {
      if (typeof cb !== 'function') return () => {};
      mpvListeners.add(cb);
      return () => mpvListeners.delete(cb);
    },
  });

  const installMainWorldMpvHook = () => {
    if (window.__tcMpvHookInstalled) return;
    window.__tcMpvHookInstalled = true;

    const bridge = window.__tcMpvBridge;
    if (!bridge) return;

    const virtualSrc = new WeakMap();
    const active = {
      el: null,
      src: '',
      currentTime: 0,
      duration: NaN,
      paused: true,
      ended: false,
      readyState: 0,
      volume: 1,
      muted: false,
      lastAnchorSec: 0,
      lastAnchorPerfMs: 0,
      tickTimer: null,
    };

    const readInterpolatedTime = () => {
      if (!active.paused && active.lastAnchorPerfMs > 0) {
        const delta = Math.max(0, (performance.now() - active.lastAnchorPerfMs) / 1000);
        const est = active.lastAnchorSec + delta;
        return Number.isFinite(active.duration) && active.duration > 0
          ? Math.min(est, active.duration)
          : est;
      }
      return active.currentTime;
    };

    const startTicker = () => {
      if (active.tickTimer) return;
      active.tickTimer = setInterval(() => {
        if (!active.el || active.paused || active.ended) return;
        active.el.dispatchEvent(new Event('timeupdate'));
      }, 150);
    };

    const stopTicker = () => {
      if (active.tickTimer) {
        clearInterval(active.tickTimer);
        active.tickTimer = null;
      }
    };

    bridge.onEvent((evt) => {
      const el = active.el;
      if (!el || !evt) return;
      if (evt.type === 'time-pos') {
        active.currentTime = evt.value;
        active.lastAnchorSec = evt.value;
        active.lastAnchorPerfMs = performance.now();
        el.dispatchEvent(new Event('timeupdate'));
      } else if (evt.type === 'duration') {
        active.duration = evt.value;
        active.readyState = 4;
        el.dispatchEvent(new Event('durationchange'));
        el.dispatchEvent(new Event('loadedmetadata'));
        el.dispatchEvent(new Event('canplay'));
      } else if (evt.type === 'pause') {
        const wasPaused = active.paused;
        active.paused = evt.value;
        active.lastAnchorPerfMs = performance.now();
        if (evt.value) stopTicker();
        else startTicker();
        if (wasPaused !== evt.value) {
          el.dispatchEvent(new Event(evt.value ? 'pause' : 'playing'));
        }
      } else if (evt.type === 'loaded') {
        active.readyState = 4;
        active.ended = false;
        el.dispatchEvent(new Event('loadeddata'));
        el.dispatchEvent(new Event('canplay'));
      } else if (evt.type === 'ended') {
        active.ended = true;
        active.paused = true;
        stopTicker();
        el.dispatchEvent(new Event('ended'));
      } else if (evt.type === 'error') {
        console.error('[TuneCloud mpv]', evt.value);
      }
    });

    const proto = HTMLMediaElement.prototype;
    const origPlay = proto.play;
    const origPause = proto.pause;
    const origLoad = proto.load;
    const origSrcDesc = Object.getOwnPropertyDescriptor(proto, 'src');
    const origCurrentTimeDesc = Object.getOwnPropertyDescriptor(proto, 'currentTime');
    const origDurationDesc = Object.getOwnPropertyDescriptor(proto, 'duration');
    const origPausedDesc = Object.getOwnPropertyDescriptor(proto, 'paused');
    const origEndedDesc = Object.getOwnPropertyDescriptor(proto, 'ended');
    const origReadyStateDesc = Object.getOwnPropertyDescriptor(proto, 'readyState');
    const origVolumeDesc = Object.getOwnPropertyDescriptor(proto, 'volume');
    const origMutedDesc = Object.getOwnPropertyDescriptor(proto, 'muted');
    const origSeekableDesc = Object.getOwnPropertyDescriptor(proto, 'seekable');
    const origErrorDesc = Object.getOwnPropertyDescriptor(proto, 'error');
    const origSetAttr = Element.prototype.setAttribute;
    const origGetAttr = Element.prototype.getAttribute;
    const origRemoveAttr = Element.prototype.removeAttribute;

    const isStreamUrl = (val) => typeof val === 'string' && val.includes('/api/stream/');
    const isManagedAudio = (el) => el instanceof HTMLAudioElement && virtualSrc.has(el);

    const setVirtualStreamSrc = (el, val) => {
      const prev = virtualSrc.get(el);
      virtualSrc.set(el, val);
      // Keep native Chromium src empty so Chromium never double-streams or opens a second audio deck
      try {
        if (origGetAttr.call(el, 'src')) {
          origRemoveAttr.call(el, 'src');
          origLoad.call(el);
        }
      } catch {}
      if (active.el === el && prev !== val) {
        const absUrl = new URL(val, window.location.origin).href;
        if (active.src !== absUrl) {
          active.src = '';
          active.currentTime = 0;
          active.lastAnchorSec = 0;
          active.duration = NaN;
          active.readyState = 1;
          active.ended = false;
        }
      }
    };

    const clearVirtualStreamSrc = (el) => {
      if (!virtualSrc.has(el)) return;
      virtualSrc.delete(el);
      if (active.el === el) {
        active.el = null;
        active.src = '';
        active.paused = true;
        stopTicker();
        bridge.stop();
      }
    };

    Object.defineProperty(proto, 'src', {
      configurable: true,
      get() {
        if (isManagedAudio(this)) {
          try {
            return new URL(virtualSrc.get(this), window.location.origin).href;
          } catch {
            return virtualSrc.get(this);
          }
        }
        return origSrcDesc.get.call(this);
      },
      set(val) {
        if (this instanceof HTMLAudioElement && isStreamUrl(val)) {
          setVirtualStreamSrc(this, val);
          return;
        }
        if (isManagedAudio(this)) {
          clearVirtualStreamSrc(this);
        }
        origSrcDesc.set.call(this, val);
      },
    });

    Element.prototype.setAttribute = function patchedSetAttribute(name, value) {
      if (
        this instanceof HTMLAudioElement &&
        typeof name === 'string' &&
        name.toLowerCase() === 'src'
      ) {
        if (isStreamUrl(String(value))) {
          setVirtualStreamSrc(this, String(value));
          return;
        }
        if (isManagedAudio(this)) {
          clearVirtualStreamSrc(this);
        }
      }
      return origSetAttr.call(this, name, value);
    };

    Element.prototype.getAttribute = function patchedGetAttribute(name) {
      if (
        isManagedAudio(this) &&
        typeof name === 'string' &&
        name.toLowerCase() === 'src'
      ) {
        return virtualSrc.get(this);
      }
      return origGetAttr.call(this, name);
    };

    Element.prototype.removeAttribute = function patchedRemoveAttribute(name) {
      if (
        isManagedAudio(this) &&
        typeof name === 'string' &&
        name.toLowerCase() === 'src'
      ) {
        clearVirtualStreamSrc(this);
        return;
      }
      return origRemoveAttr.call(this, name);
    };

    // Prevent PlayerContext's ensureWebAudio() from claiming mpv-managed <audio> elements
    // so PlayerContext continues routing el.volume changes directly into our volume setter.
    const patchAudioContext = (Ctor) => {
      if (!Ctor || !Ctor.prototype || !Ctor.prototype.createMediaElementSource) return;
      const origCreate = Ctor.prototype.createMediaElementSource;
      Ctor.prototype.createMediaElementSource = function patchedCreateMediaElementSource(el) {
        if (el instanceof HTMLAudioElement) {
          throw new DOMException('Audio element managed by TuneCloud mpv engine', 'NotSupportedError');
        }
        return origCreate.call(this, el);
      };
    };
    patchAudioContext(window.AudioContext);
    if (window.webkitAudioContext && window.webkitAudioContext !== window.AudioContext) {
      patchAudioContext(window.webkitAudioContext);
    }

    proto.play = function playViaMpv() {
      if (!isManagedAudio(this)) return origPlay.apply(this, arguments);
      const rawSrc = virtualSrc.get(this);
      const absUrl = new URL(rawSrc, window.location.origin).href;
      let token = '';
      try {
        token = localStorage.getItem('tunecloud-token') || '';
      } catch {}

      const isNewSource = active.el !== this || active.src !== absUrl;
      active.el = this;
      active.src = absUrl;
      active.ended = false;
      active.paused = false;
      active.lastAnchorPerfMs = performance.now();

      if (isNewSource) {
        active.currentTime = 0;
        active.lastAnchorSec = 0;
        active.duration = NaN;
        active.readyState = 2;
        bridge.load({
          url: absUrl,
          authToken: token,
          autoPlay: true,
          volume: active.volume,
          muted: active.muted,
        });
      } else {
        bridge.play();
      }

      startTicker();
      this.dispatchEvent(new Event('play'));
      this.dispatchEvent(new Event('playing'));
      return Promise.resolve();
    };

    proto.pause = function pauseViaMpv() {
      if (!isManagedAudio(this)) return origPause.apply(this, arguments);
      if (active.el === this) {
        active.currentTime = readInterpolatedTime();
        active.lastAnchorSec = active.currentTime;
        active.paused = true;
        stopTicker();
        bridge.pause();
        this.dispatchEvent(new Event('pause'));
      }
    };

    proto.load = function loadViaMpv() {
      if (!isManagedAudio(this)) return origLoad.apply(this, arguments);
      if (active.el === this) {
        active.src = '';
      }
    };

    Object.defineProperty(proto, 'currentTime', {
      configurable: true,
      get() {
        if (active.el === this) return readInterpolatedTime();
        if (isManagedAudio(this)) return 0;
        return origCurrentTimeDesc.get.call(this);
      },
      set(val) {
        if (active.el === this) {
          const sec = Math.max(0, Number(val) || 0);
          active.currentTime = sec;
          active.lastAnchorSec = sec;
          active.lastAnchorPerfMs = performance.now();
          this.dispatchEvent(new Event('seeking'));
          bridge.seek(sec);
          this.dispatchEvent(new Event('seeked'));
          this.dispatchEvent(new Event('timeupdate'));
          return;
        }
        if (isManagedAudio(this)) return;
        origCurrentTimeDesc.set.call(this, val);
      },
    });

    Object.defineProperty(proto, 'duration', {
      configurable: true,
      get() {
        if (active.el === this) return active.duration;
        if (isManagedAudio(this)) return NaN;
        return origDurationDesc.get.call(this);
      },
    });

    Object.defineProperty(proto, 'paused', {
      configurable: true,
      get() {
        if (active.el === this) return active.paused;
        if (isManagedAudio(this)) return true;
        return origPausedDesc.get.call(this);
      },
    });

    Object.defineProperty(proto, 'ended', {
      configurable: true,
      get() {
        if (active.el === this) return active.ended;
        if (isManagedAudio(this)) return false;
        return origEndedDesc.get.call(this);
      },
    });

    Object.defineProperty(proto, 'readyState', {
      configurable: true,
      get() {
        if (active.el === this) return active.readyState;
        if (isManagedAudio(this)) return 0;
        return origReadyStateDesc.get.call(this);
      },
    });

    Object.defineProperty(proto, 'seekable', {
      configurable: true,
      get() {
        if (active.el === this && Number.isFinite(active.duration) && active.duration > 0) {
          const dur = active.duration;
          return { length: 1, start: () => 0, end: () => dur };
        }
        return origSeekableDesc.get.call(this);
      },
    });

    Object.defineProperty(proto, 'error', {
      configurable: true,
      get() {
        if (isManagedAudio(this)) return null;
        return origErrorDesc.get.call(this);
      },
    });

    Object.defineProperty(proto, 'volume', {
      configurable: true,
      get() {
        if (isManagedAudio(this) || active.el === this) return active.volume;
        return origVolumeDesc.get.call(this);
      },
      set(val) {
        const clamped = Math.max(0, Math.min(1, Number(val) || 0));
        if (this instanceof HTMLAudioElement) {
          active.volume = clamped;
          bridge.setVolume(clamped);
          if (isManagedAudio(this)) return;
        }
        origVolumeDesc.set.call(this, clamped);
      },
    });

    Object.defineProperty(proto, 'muted', {
      configurable: true,
      get() {
        if (isManagedAudio(this) || active.el === this) return active.muted;
        return origMutedDesc.get.call(this);
      },
      set(val) {
        const nextMuted = Boolean(val);
        if (this instanceof HTMLAudioElement) {
          active.muted = nextMuted;
          bridge.setMuted(nextMuted);
          if (isManagedAudio(this)) return;
        }
        origMutedDesc.set.call(this, nextMuted);
      },
    });
  };

  webFrame.executeJavaScript(`(${installMainWorldMpvHook.toString()})()`).catch((err) => {
    console.error('[TuneCloud mpv] Failed to install main-world audio hook:', err);
  });
}
