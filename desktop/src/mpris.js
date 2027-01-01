'use strict';

/**
 * Native Linux MPRIS2 D-Bus service (`org.mpris.MediaPlayer2.tunecloud`).
 * Replaces Chromium's hardcoded `org.mpris.MediaPlayer2.chromium.instance*` so
 * KDE Plasma, GNOME, Waybar, Hyprland, and `playerctl` show "TuneCloud" with full
 * track metadata, album art, live interpolated seekbar position, and media controls
 * across BOTH Web Audio and mpv engines.
 */
class MprisService {
  constructor({ onCommand, onRaise, onQuit } = {}) {
    this.onCommand = typeof onCommand === 'function' ? onCommand : () => {};
    this.onRaise = typeof onRaise === 'function' ? onRaise : () => {};
    this.onQuit = typeof onQuit === 'function' ? onQuit : () => {};
    this.bus = null;
    this.rootIface = null;
    this.playerIface = null;
    this.started = false;
    this.state = {
      hasTrack: false,
      playing: false,
      title: '',
      artist: '',
      album: '',
      artUrl: '',
      durationSec: 0,
      positionSec: 0,
      positionAnchorMs: Date.now(),
      volume: 1.0,
      trackKey: '',
    };
  }

  async start() {
    if (this.started || process.platform !== 'linux') return false;
    let dbus;
    try {
      dbus = require('dbus-next');
    } catch (err) {
      console.warn('[TuneCloud MPRIS] dbus-next unavailable:', err.message);
      return false;
    }

    try {
      if (typeof dbus.setBigIntCompat === 'function') {
        dbus.setBigIntCompat(true);
      }
      const { Variant } = dbus;
      const { Interface, ACCESS_READ, ACCESS_READWRITE } = dbus.interface;
      const service = this;

      class MediaPlayer2Interface extends Interface {
        constructor() {
          super('org.mpris.MediaPlayer2');
        }
        get CanQuit() { return true; }
        get CanRaise() { return true; }
        get HasTrackList() { return false; }
        get Identity() { return 'TuneCloud'; }
        get DesktopEntry() { return 'tunecloud-desktop'; }
        get SupportedUriSchemes() { return []; }
        get SupportedMimeTypes() { return []; }
        Raise() { service.onRaise(); }
        Quit() { service.onQuit(); }
      }

      MediaPlayer2Interface.configureMembers({
        properties: {
          CanQuit: { signature: 'b', access: ACCESS_READ },
          CanRaise: { signature: 'b', access: ACCESS_READ },
          HasTrackList: { signature: 'b', access: ACCESS_READ },
          Identity: { signature: 's', access: ACCESS_READ },
          DesktopEntry: { signature: 's', access: ACCESS_READ },
          SupportedUriSchemes: { signature: 'as', access: ACCESS_READ },
          SupportedMimeTypes: { signature: 'as', access: ACCESS_READ },
        },
        methods: {
          Raise: {},
          Quit: {},
        },
      });

      class MediaPlayer2PlayerInterface extends Interface {
        constructor() {
          super('org.mpris.MediaPlayer2.Player');
          this._loopStatus = 'None';
          this._shuffle = false;
        }
        get PlaybackStatus() {
          if (!service.state.hasTrack) return 'Stopped';
          return service.state.playing ? 'Playing' : 'Paused';
        }
        get LoopStatus() { return this._loopStatus; }
        set LoopStatus(val) { this._loopStatus = String(val || 'None'); }
        get Rate() { return 1.0; }
        set Rate(_val) {}
        get Shuffle() { return this._shuffle; }
        set Shuffle(val) { this._shuffle = Boolean(val); }
        get Metadata() { return service._buildMetadata(Variant); }
        get Volume() { return service.state.volume; }
        set Volume(val) {
          const clamped = Math.max(0, Math.min(1, Number(val) || 0));
          service.state.volume = clamped;
          service.onCommand('setVolume', clamped);
        }
        get Position() {
          return BigInt(Math.max(0, Math.round(service._estimatedPositionSec() * 1e6)));
        }
        get MinimumRate() { return 1.0; }
        get MaximumRate() { return 1.0; }
        get CanGoNext() { return true; }
        get CanGoPrevious() { return true; }
        get CanPlay() { return true; }
        get CanPause() { return true; }
        get CanSeek() { return true; }
        get CanControl() { return true; }

        Next() { service.onCommand('next'); }
        Previous() { service.onCommand('previous'); }
        Pause() { service.onCommand('pause'); }
        PlayPause() { service.onCommand('playPause'); }
        Stop() { service.onCommand('stop'); }
        Play() { service.onCommand('play'); }
        Seek(offsetUs) {
          const deltaSec = Number(offsetUs) / 1e6;
          if (Number.isFinite(deltaSec)) {
            service.onCommand('seekBy', deltaSec);
          }
        }
        SetPosition(_trackId, posUs) {
          const targetSec = Number(posUs) / 1e6;
          if (Number.isFinite(targetSec) && targetSec >= 0) {
            service.onCommand('seekTo', targetSec);
          }
        }
        Seeked(posUs) {
          return BigInt(Math.max(0, Math.round(Number(posUs) || 0)));
        }
      }

      MediaPlayer2PlayerInterface.configureMembers({
        properties: {
          PlaybackStatus: { signature: 's', access: ACCESS_READ },
          LoopStatus: { signature: 's', access: ACCESS_READWRITE },
          Rate: { signature: 'd', access: ACCESS_READWRITE },
          Shuffle: { signature: 'b', access: ACCESS_READWRITE },
          Metadata: { signature: 'a{sv}', access: ACCESS_READ },
          Volume: { signature: 'd', access: ACCESS_READWRITE },
          Position: { signature: 'x', access: ACCESS_READ },
          MinimumRate: { signature: 'd', access: ACCESS_READ },
          MaximumRate: { signature: 'd', access: ACCESS_READ },
          CanGoNext: { signature: 'b', access: ACCESS_READ },
          CanGoPrevious: { signature: 'b', access: ACCESS_READ },
          CanPlay: { signature: 'b', access: ACCESS_READ },
          CanPause: { signature: 'b', access: ACCESS_READ },
          CanSeek: { signature: 'b', access: ACCESS_READ },
          CanControl: { signature: 'b', access: ACCESS_READ },
        },
        methods: {
          Next: {},
          Previous: {},
          Pause: {},
          PlayPause: {},
          Stop: {},
          Play: {},
          Seek: { inSignature: 'x' },
          SetPosition: { inSignature: 'ox' },
        },
        signals: {
          Seeked: { signature: 'x' },
        },
      });

      this._Variant = Variant;
      this._Interface = Interface;
      this.bus = dbus.sessionBus();
      this.bus.on('error', (err) => {
        console.warn('[TuneCloud MPRIS] D-Bus error:', err?.message || err);
      });

      this.rootIface = new MediaPlayer2Interface();
      this.playerIface = new MediaPlayer2PlayerInterface();

      this.bus.export('/org/mpris/MediaPlayer2', this.rootIface);
      this.bus.export('/org/mpris/MediaPlayer2', this.playerIface);
      await this.bus.requestName('org.mpris.MediaPlayer2.TuneCloud', 0);
      this.started = true;
      return true;
    } catch (err) {
      console.warn('[TuneCloud MPRIS] Failed to initialize MPRIS2:', err?.message || err);
      this.dispose();
      return false;
    }
  }

  _estimatedPositionSec() {
    const s = this.state;
    if (!s.hasTrack) return 0;
    let pos = s.positionSec || 0;
    if (s.playing && s.positionAnchorMs > 0) {
      pos += Math.max(0, (Date.now() - s.positionAnchorMs) / 1000);
    }
    if (s.durationSec > 0) {
      pos = Math.min(pos, s.durationSec);
    }
    return Math.max(0, pos);
  }

  _trackObjectPath() {
    const raw = this.state.trackKey || `${this.state.title}|${this.state.artist}|${this.state.album}`;
    let hash = 2166136261;
    for (let i = 0; i < raw.length; i++) {
      hash ^= raw.charCodeAt(i);
      hash = Math.imul(hash, 16777619) >>> 0;
    }
    return `/org/tunecloud/track/${hash.toString(16)}`;
  }

  _buildMetadata(Variant) {
    const s = this.state;
    if (!s.hasTrack && !s.title) {
      return {};
    }
    const meta = {
      'mpris:trackid': new Variant('o', this._trackObjectPath()),
      'xesam:title': new Variant('s', s.title || 'TuneCloud'),
      'xesam:artist': new Variant('as', s.artist ? [s.artist] : []),
      'xesam:album': new Variant('s', s.album || ''),
    };
    if (s.artUrl && /^(https?|file):\/\//i.test(s.artUrl)) {
      meta['mpris:artUrl'] = new Variant('s', s.artUrl);
    }
    if (Number.isFinite(s.durationSec) && s.durationSec > 0) {
      meta['mpris:length'] = new Variant('x', BigInt(Math.round(s.durationSec * 1e6)));
    }
    return meta;
  }

  update(payload) {
    if (!payload || typeof payload !== 'object') return;
    const prev = this.state;
    const prevStatus = !prev.hasTrack ? 'Stopped' : prev.playing ? 'Playing' : 'Paused';
    const prevEstimated = this._estimatedPositionSec();
    const prevMetaSig = `${prev.hasTrack}|${prev.title}|${prev.artist}|${prev.album}|${prev.artUrl}|${Math.round(prev.durationSec || 0)}`;
    const prevVol = prev.volume;

    const title = String(payload.title || '');
    const artist = String(payload.artist || '');
    const album = String(payload.album || '');
    const artUrl = String(payload.artUrl || '');
    const playing = Boolean(payload.playing);
    const hasTrack = Boolean(payload.hasTrack || title);
    const durationSec = Number.isFinite(Number(payload.durationSec)) && Number(payload.durationSec) > 0
      ? Number(payload.durationSec)
      : 0;
    const positionSec = Number.isFinite(Number(payload.positionSec)) && Number(payload.positionSec) >= 0
      ? Number(payload.positionSec)
      : 0;
    const volume = Number.isFinite(Number(payload.volume))
      ? Math.max(0, Math.min(1, Number(payload.volume)))
      : prev.volume;

    this.state = {
      hasTrack,
      playing,
      title,
      artist,
      album,
      artUrl,
      durationSec,
      positionSec,
      positionAnchorMs: Date.now(),
      volume,
      trackKey: `${title}|${artist}|${album}|${artUrl}`,
    };

    if (!this.started || !this.playerIface) return;

    const nextStatus = !hasTrack ? 'Stopped' : playing ? 'Playing' : 'Paused';
    const nextMetaSig = `${hasTrack}|${title}|${artist}|${album}|${artUrl}|${Math.round(durationSec)}`;
    const changed = {};

    if (nextStatus !== prevStatus) {
      changed.PlaybackStatus = nextStatus;
    }
    if (nextMetaSig !== prevMetaSig) {
      changed.Metadata = this._buildMetadata(this._Variant);
    }
    if (Math.abs(volume - prevVol) > 0.005) {
      changed.Volume = volume;
    }

    try {
      if (Object.keys(changed).length > 0) {
        this._Interface.emitPropertiesChanged(this.playerIface, changed, []);
      }
      // Emit Seeked when position jumped by >1.2s (manual seek or track start)
      if (hasTrack && (nextMetaSig !== prevMetaSig || Math.abs(positionSec - prevEstimated) > 1.2)) {
        this.playerIface.Seeked(BigInt(Math.max(0, Math.round(positionSec * 1e6))));
      }
    } catch {}
  }

  dispose() {
    this.started = false;
    if (this.bus) {
      try {
        this.bus.disconnect();
      } catch {}
      this.bus = null;
    }
    this.rootIface = null;
    this.playerIface = null;
  }
}

module.exports = { MprisService };
