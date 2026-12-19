import test from 'node:test';
import assert from 'node:assert/strict';
import http from 'node:http';
import { app } from '../src/server.js';
import { detectProviderFromApiKey, enforceWordLimit } from '../src/aiProviders.js';
import { analyzeCloudRequirement } from '../src/projectBuilder.js';
import { generateSvgIcon } from '../src/svgGenerator.js';

let server;
let baseUrl;

test.before(async () => {
  await new Promise((resolve) => {
    server = http.createServer(app);
    server.listen(0, '127.0.0.1', () => {
      const addr = server.address();
      baseUrl = `http://127.0.0.1:${addr.port}`;
      resolve();
    });
  });
});

test.after(async () => {
  if (server) await new Promise((resolve) => server.close(resolve));
});

test('auto-detects API key platforms accurately', () => {
  assert.equal(detectProviderFromApiKey('AIzaSyFakeKey123456').provider, 'gemini');
  assert.equal(detectProviderFromApiKey('sk-or-v1-abcdef').provider, 'openrouter');
  assert.equal(detectProviderFromApiKey('sk-ant-api03-abcdef').provider, 'claude');
  assert.equal(detectProviderFromApiKey('xai-123456789').provider, 'grok');
  assert.equal(detectProviderFromApiKey('sk-proj-123456789').provider, 'openai');
});

test('enforces 10,000 word system prompt limit', () => {
  const words = Array.from({ length: 10500 }, (_, i) => `word${i}`).join(' ');
  const res = enforceWordLimit(words, 10000);
  assert.equal(res.wordCount, 10000);
  assert.equal(res.truncated, true);
});

test('cloud requirement analyzer only asks when cloud is really required', () => {
  const localApp = analyzeCloudRequirement('Build an offline brick breaker game with bouncing physics');
  assert.equal(localApp.requiresCloud, false);
  assert.equal(localApp.recommendedMode, 'local');

  const cloudApp = analyzeCloudRequirement('Build a real-time chat app with user signup and Firebase');
  assert.equal(cloudApp.requiresCloud, true);
  assert.equal(cloudApp.recommendedMode, 'ask_user');
  assert.ok(cloudApp.options.length >= 2);
});

test('generates strict 1:1 SVG app icons', () => {
  const svg = generateSvgIcon({ appName: 'Brick Rush', prompt: 'bouncy ball brick game', buildType: 'game' });
  assert.ok(svg.includes('viewBox="0 0 512 512"'));
  assert.ok(svg.includes('width="512" height="512"'));
  assert.ok(svg.includes('</svg>'));
});

test('API health and meta endpoints work', async () => {
  const h = await fetch(`${baseUrl}/api/health`).then((r) => r.json());
  assert.equal(h.ok, true);
  assert.equal(h.name, 'Fry Pan Backend API');

  const m = await fetch(`${baseUrl}/api/meta`).then((r) => r.json());
  assert.equal(m.maxSystemPromptWords, 10000);
  assert.ok(m.providers.length >= 8);
  assert.ok(m.languages.length >= 12);
});

test('project build pauses for cloud DB confirmation, then completes with ZIP export', async () => {
  const pauseRes = await fetch(`${baseUrl}/api/projects/build`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({
      prompt: 'Build a real-time chat app with login and cloud database',
      buildType: 'application',
      targetDevice: 'both',
      language: 'flutter'
    })
  }).then((r) => r.json());
  assert.equal(pauseRes.status, 'needs_storage_decision');

  const buildRes = await fetch(`${baseUrl}/api/projects/build`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({
      name: 'Brick Blitz',
      prompt: 'Build an offline bouncy ball brick breaker game',
      buildType: 'game',
      targetDevice: 'both',
      language: 'kotlin'
    })
  }).then((r) => r.json());
  assert.equal(buildRes.status, 'completed');
  assert.equal(buildRes.project.storageMode, 'local');
  assert.ok(buildRes.project.svgIcon.includes('viewBox="0 0 512 512"'));
  assert.ok(buildRes.project.files.some((f) => f.path.includes('android/')));
  assert.ok(buildRes.project.files.some((f) => f.path.includes('ios/')));
  assert.ok(buildRes.project.files.some((f) => f.path.includes('backend/')));
  assert.ok(buildRes.project.files.some((f) => f.path.includes('database/')));
  assert.ok(buildRes.project.files.some((f) => f.path.includes('assets/icon/app_icon.svg')));

  const zipRes = await fetch(`${baseUrl}${buildRes.downloadZipUrl}`);
  assert.equal(zipRes.status, 200);
  assert.equal(zipRes.headers.get('content-type'), 'application/zip');
  const buf = await zipRes.arrayBuffer();
  assert.ok(buf.byteLength > 500);

  const delRes = await fetch(`${baseUrl}/api/projects/${buildRes.project.id}`, { method: 'DELETE' }).then((r) => r.json());
  assert.equal(delRes.deleted, true);
});
