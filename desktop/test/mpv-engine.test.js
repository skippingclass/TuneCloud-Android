'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');

const { ConfigStore, normalizeServerUrl } = require('../src/config');
const { buildIpcCommand, parseIpcLine, resolveMpvBinary } = require('../src/mpv-engine');

test('normalizeServerUrl adds https and strips trailing slashes', () => {
  assert.equal(normalizeServerUrl('music.example.com/'), 'https://music.example.com');
  assert.equal(normalizeServerUrl('http://localhost:3000///'), 'http://localhost:3000');
  assert.equal(normalizeServerUrl('ftp://bad.host'), '');
  assert.equal(normalizeServerUrl('   '), '');
});

test('ConfigStore defaults have no hardcoded personal servers and persist updates atomically', () => {
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'tc-desktop-test-'));
  const file = path.join(tmpDir, 'config.json');
  try {
    const store = new ConfigStore(file);
    assert.equal(store.getAll().serverUrl, '');
    assert.deepEqual(store.getAll().recentServers, []);
    assert.equal(store.getAll().minimizeToTray, false);

    store.update({ serverUrl: 'http://localhost:3000/', audioEngine: 'mpv', minimizeToTray: true });

    const reloaded = new ConfigStore(file);
    assert.equal(reloaded.getAll().serverUrl, 'http://localhost:3000');
    assert.equal(reloaded.getAll().audioEngine, 'mpv');
    assert.equal(reloaded.getAll().minimizeToTray, true);
    assert.equal(reloaded.getAll().recentServers[0], 'http://localhost:3000');
  } finally {
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});

test('mpv JSON IPC encoder and parser handle commands & events cleanly', () => {
  assert.equal(
    buildIpcCommand(['observe_property', 1, 'time-pos']),
    '{"command":["observe_property",1,"time-pos"]}\n',
  );
  assert.deepEqual(
    parseIpcLine('{"event":"property-change","id":1,"name":"time-pos","data":42.75}'),
    { type: 'property-change', name: 'time-pos', data: 42.75 },
  );
  assert.deepEqual(
    parseIpcLine('{"event":"end-file","reason":"eof"}'),
    { type: 'end-file', reason: 'eof', fileError: null },
  );
  assert.deepEqual(parseIpcLine('{"event":"file-loaded"}'), { type: 'file-loaded' });
  assert.equal(parseIpcLine('{"error":"success"}'), null);
  assert.equal(parseIpcLine('not-json'), null);
});

test('resolveMpvBinary respects explicit custom path when valid', () => {
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'tc-mpv-bin-'));
  const fakeMpv = path.join(tmpDir, 'mpv-custom');
  fs.writeFileSync(fakeMpv, '');
  try {
    assert.equal(resolveMpvBinary({ customPath: fakeMpv }), fakeMpv);
  } finally {
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});
