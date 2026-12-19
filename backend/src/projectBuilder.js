import crypto from 'node:crypto';
import JSZip from 'jszip';
import { generateSvgIcon } from './svgGenerator.js';

export const SUPPORTED_LANGUAGES = [
  { id: 'kotlin', name: 'Kotlin (Jetpack Compose)', targets: ['android'], types: ['application', 'game'] },
  { id: 'java', name: 'Java (Android SDK)', targets: ['android'], types: ['application', 'game'] },
  { id: 'jetpack-xml', name: 'Android Studio XML UI + SDK/JDK/NDK', targets: ['android'], types: ['application'] },
  { id: 'cpp', name: 'C++ (NDK / Unreal / Engine)', targets: ['android', 'ios', 'both'], types: ['application', 'game'] },
  { id: 'flutter', name: 'Flutter (Dart)', targets: ['android', 'ios', 'both'], types: ['application', 'game'] },
  { id: 'react-native', name: 'React Native (TypeScript/JS)', targets: ['android', 'ios', 'both'], types: ['application'] },
  { id: 'maui', name: '.NET MAUI (C#)', targets: ['android', 'ios', 'both'], types: ['application'] },
  { id: 'swift', name: 'Swift / SwiftUI', targets: ['ios'], types: ['application', 'game'] },
  { id: 'objc', name: 'Objective-C', targets: ['ios'], types: ['application'] },
  { id: 'html-css-js', name: 'HTML / CSS / JS (Hybrid / WebView)', targets: ['android', 'ios', 'both'], types: ['application', 'game'] },
  { id: 'typescript', name: 'TypeScript', targets: ['android', 'ios', 'both'], types: ['application', 'game'] },
  { id: 'gdscript', name: 'GDScript (Godot Engine)', targets: ['android', 'ios', 'both'], types: ['game'] },
  { id: 'csharp-game', name: 'C# (Unity / Godot)', targets: ['android', 'ios', 'both'], types: ['game'] },
  { id: 'python', name: 'Python (Kivy / Pygame / FastAPI)', targets: ['android', 'ios', 'both'], types: ['application', 'game'] },
  { id: 'native', name: 'Native Multi-Target (Kotlin + Swift)', targets: ['both'], types: ['application', 'game'] }
];

const CLOUD_SIGNALS = [
  { regex: /\b(firebase|supabase|mongodb|postgres|postgresql|mysql|dynamodb|firestore|aws|gcp|azure|cloud\s*db|cloud\s*database|hosting|deploy\s*server|heroku|vercel|render)\b/i, reason: 'Explicit cloud database or hosting mentioned in your prompt.' },
  { regex: /\b(login|sign\s*up|signup|multi[- ]?user|user\s*accounts?|oauth|social\s*network|followers?|friend\s*list)\b/i, reason: 'Multi-user accounts and authentication require a remote server and database.' },
  { regex: /\b(real[- ]?time\s*chat|messaging\s*app|group\s*chat|multiplayer|online\s*leaderboard|matchmaking|live\s*sync|cloud\s*sync)\b/i, reason: 'Real-time multi-device sync, messaging, or multiplayer requires cloud hosting.' },
  { regex: /\b(e[- ]?commerce|payment|stripe|checkout|marketplace|booking\s*system|delivery\s*app|orders?)\b/i, reason: 'Payments, orders, and shared inventory require a secure cloud backend.' }
];

export function analyzeCloudRequirement(prompt = '') {
  const matched = [];
  for (const sig of CLOUD_SIGNALS) {
    if (sig.regex.test(prompt)) {
      matched.push(sig.reason);
    }
  }
  return {
    requiresCloud: matched.length > 0,
    reasons: matched,
    recommendedMode: matched.length > 0 ? 'ask_user' : 'local',
    options: matched.length > 0
      ? [
          { id: 'supabase', label: 'Supabase (Postgres Cloud)', desc: 'Managed Postgres + Auth + Realtime' },
          { id: 'firebase', label: 'Firebase (Firestore Cloud)', desc: 'NoSQL cloud DB + Google Auth + Hosting' },
          { id: 'postgres', label: 'Custom Backend + PostgreSQL', desc: 'Self-hosted Node/Python API + SQL DB' },
          { id: 'local', label: 'Local Storage Only (Offline)', desc: 'Run completely on device using SQLite/Room' }
        ]
      : []
  };
}

function slugify(name = 'frypan-app') {
  return name.toLowerCase().replace(/[^a-z0-9]+/g, '-').replace(/^-+|-+$/g, '').slice(0, 42) || 'frypan-app';
}

function deriveProjectName(prompt = '', buildType = 'application') {
  const cleaned = prompt
    .replace(/^(build|create|make|develop|generate|design)\s+(me\s+)?(an?|the)?\s*/i, '')
    .replace(/\b(android|ios|app|application|game|please|with|for)\b/gi, ' ')
    .replace(/\s+/g, ' ')
    .trim();
  const words = cleaned.split(' ').filter(Boolean).slice(0, 3);
  if (!words.length) return buildType === 'game' ? 'FryPanGame' : 'FryPanApp';
  return words.map((w) => w[0].toUpperCase() + w.slice(1)).join(' ');
}

function buildInteractivePreviewHtml({ name, buildType, prompt }) {
  if (buildType === 'game') {
    return `<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8"/>
<meta name="viewport" content="width=device-width,initial-scale=1,user-scalable=no"/>
<title>${name}</title>
<style>
  *{box-sizing:border-box;margin:0;padding:0}
  body{background:#fff;color:#000;font-family:system-ui,sans-serif;display:flex;flex-direction:column;align-items:center;justify-content:center;min-height:100vh;padding:12px}
  header{width:100%;max-width:420px;display:flex;justify-content:space-between;align-items:center;margin-bottom:10px;border-bottom:2px solid #000;padding-bottom:6px}
  canvas{border:2px solid #000;background:#fff;touch-action:none;max-width:100%;height:auto}
  button{background:#000;color:#fff;border:none;padding:8px 16px;font-weight:700;cursor:pointer;margin-top:10px}
  small{margin-top:8px;color:#444;text-align:center;max-width:400px}
</style>
</head>
<body>
  <header><strong>${name}</strong><span id="score">SCORE: 0</span></header>
  <canvas id="c" width="380" height="440"></canvas>
  <button id="restart">Restart Game</button>
  <small>Drag / move finger to control paddle · Physics engine built by Fry Pan</small>
<script>
const c = document.getElementById('c'), ctx = c.getContext('2d');
const scoreEl = document.getElementById('score');
let score = 0, paddleX = 140, paddleW = 100, paddleH = 12;
let ball = { x: 190, y: 300, vx: 3.1, vy: -3.6, r: 9 };
let bricks = [];
function init() {
  score = 0; scoreEl.textContent = 'SCORE: 0';
  ball = { x: 190, y: 300, vx: 3.1, vy: -3.6, r: 9 };
  bricks = [];
  for (let r = 0; r < 4; r++) for (let col = 0; col < 6; col++) {
    bricks.push({ x: 14 + col * 60, y: 36 + r * 28, w: 52, h: 18, alive: true });
  }
}
function movePaddle(clientX) {
  const rect = c.getBoundingClientRect();
  const x = (clientX - rect.left) * (c.width / rect.width);
  paddleX = Math.max(0, Math.min(c.width - paddleW, x - paddleW / 2));
}
c.addEventListener('pointermove', e => movePaddle(e.clientX));
c.addEventListener('pointerdown', e => movePaddle(e.clientX));
document.getElementById('restart').onclick = init;
function tick() {
  ctx.clearRect(0, 0, c.width, c.height);
  ball.x += ball.vx; ball.y += ball.vy;
  if (ball.x < ball.r || ball.x > c.width - ball.r) ball.vx *= -1;
  if (ball.y < ball.r) ball.vy *= -1;
  if (ball.y + ball.r >= 404 && ball.y - ball.r <= 416 && ball.x >= paddleX && ball.x <= paddleX + paddleW && ball.vy > 0) {
    const hit = (ball.x - (paddleX + paddleW / 2)) / (paddleW / 2);
    ball.vx = hit * 4.6; ball.vy = -Math.abs(ball.vy);
  }
  if (ball.y > c.height + 20) init();
  for (const b of bricks) {
    if (!b.alive) continue;
    if (ball.x + ball.r > b.x && ball.x - ball.r < b.x + b.w && ball.y + ball.r > b.y && ball.y - ball.r < b.y + b.h) {
      b.alive = false; ball.vy *= -1; score += 10; scoreEl.textContent = 'SCORE: ' + score;
    }
    ctx.fillStyle = '#000'; ctx.fillRect(b.x, b.y, b.w, b.h);
  }
  ctx.fillStyle = '#000';
  ctx.fillRect(paddleX, 404, paddleW, paddleH);
  ctx.beginPath(); ctx.arc(ball.x, ball.y, ball.r, 0, Math.PI * 2); ctx.fill();
  requestAnimationFrame(tick);
}
init(); tick();
</script>
</body>
</html>`;
  }

  return `<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8"/>
<meta name="viewport" content="width=device-width,initial-scale=1"/>
<title>${name}</title>
<style>
  *{box-sizing:border-box;margin:0;padding:0}
  body{background:#fff;color:#000;font-family:system-ui,sans-serif;padding:20px;max-width:480px;margin:0 auto}
  header{border-bottom:2px solid #000;padding-bottom:10px;margin-bottom:16px}
  h1{font-size:22px;font-weight:900}
  p{font-size:13px;color:#444;margin-top:4px}
  form{display:flex;gap:8px;margin-bottom:14px}
  input{flex:1;border:2px solid #000;padding:10px;font-size:14px;background:#fff;color:#000}
  button{background:#000;color:#fff;border:none;padding:10px 14px;font-weight:700;cursor:pointer}
  ul{list-style:none}
  li{border:1.5px solid #000;padding:10px 12px;margin-bottom:8px;display:flex;justify-content:space-between;align-items:center}
  .del{background:#fff;color:#000;border:1px solid #000;padding:4px 8px;font-size:12px}
</style>
</head>
<body>
  <header><h1>${name}</h1><p>${prompt.slice(0, 140).replace(/</g, '&lt;')}</p></header>
  <form id="f"><input id="inp" placeholder="Add new item..." required/><button type="submit">Add</button></form>
  <ul id="list"></ul>
<script>
const KEY = 'frypan_preview_${slugify(name)}';
let items = JSON.parse(localStorage.getItem(KEY) || '["Sample local record"]');
function render() {
  const ul = document.getElementById('list');
  ul.innerHTML = '';
  items.forEach((t, i) => {
    const li = document.createElement('li');
    const span = document.createElement('span'); span.textContent = t;
    const btn = document.createElement('button'); btn.className = 'del'; btn.textContent = 'Delete';
    btn.onclick = () => { items.splice(i, 1); save(); };
    li.append(span, btn); ul.appendChild(li);
  });
}
function save() { localStorage.setItem(KEY, JSON.stringify(items)); render(); }
document.getElementById('f').onsubmit = e => {
  e.preventDefault(); const v = document.getElementById('inp').value.trim();
  if (!v) return; items.unshift(v); document.getElementById('inp').value = ''; save();
};
render();
</script>
</body>
</html>`;
}

export function buildProjectScaffold({
  name,
  prompt,
  buildType = 'application',
  targetDevice = 'android',
  language = 'kotlin',
  storageDecision = 'local',
  cloudProvider = null,
  customLogoInstructions = '',
  aiExtraCode = ''
}) {
  const appName = (name && name.trim()) || deriveProjectName(prompt, buildType);
  const slug = slugify(appName);
  const pkg = `com.frypan.generated.${slug.replace(/[^a-z0-9]/g, '') || 'app'}`;
  const cloudAnalysis = analyzeCloudRequirement(prompt);
  const effectiveStorage = storageDecision || (cloudAnalysis.requiresCloud ? 'local' : 'local');
  const svgIcon = generateSvgIcon({ appName, prompt, buildType, customLogoInstructions });
  const previewHtml = buildInteractivePreviewHtml({ name: appName, buildType, prompt });

  const files = [
    {
      path: 'README.md',
      language: 'markdown',
      content: `# ${appName}\n\nGenerated by **Fry Pan AI App Builder**.\n\n- **Type**: ${buildType}\n- **Target Device**: ${targetDevice}\n- **Primary Language**: ${language}\n- **Storage Mode**: ${effectiveStorage === 'cloud' ? `Cloud (${cloudProvider || 'configured'})` : 'Local On-Device Storage (SQLite)'}\n\n## Prompt\n${prompt}\n`
    },
    {
      path: 'assets/icon/app_icon.svg',
      language: 'svg',
      content: svgIcon
    },
    {
      path: 'frontend/preview/index.html',
      language: 'html',
      content: previewHtml
    },
    {
      path: 'api/routes.json',
      language: 'json',
      content: JSON.stringify(
        {
          app: appName,
          storageMode: effectiveStorage,
          cloudProvider: cloudProvider || null,
          endpoints: [
            { method: 'GET', path: '/api/items', description: 'List stored items' },
            { method: 'POST', path: '/api/items', description: 'Create a new item' },
            { method: 'DELETE', path: '/api/items/:id', description: 'Delete an item' }
          ]
        },
        null,
        2
      )
    },
    {
      path: 'database/schema.sql',
      language: 'sql',
      content: effectiveStorage === 'cloud'
        ? `-- Cloud Database Schema (${cloudProvider || 'PostgreSQL / Supabase'})\nCREATE TABLE IF NOT EXISTS items (\n  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),\n  title TEXT NOT NULL,\n  payload JSONB DEFAULT '{}'::jsonb,\n  created_at TIMESTAMPTZ DEFAULT NOW()\n);\n`
        : `-- Local On-Device SQLite Schema (Room / SQLite)\nCREATE TABLE IF NOT EXISTS items (\n  id INTEGER PRIMARY KEY AUTOINCREMENT,\n  title TEXT NOT NULL,\n  payload TEXT DEFAULT '{}',\n  created_at INTEGER NOT NULL\n);\n`
    },
    {
      path: 'backend/server.js',
      language: 'javascript',
      content: `import express from 'express';\nimport cors from 'cors';\nconst app = express();\napp.use(cors());\napp.use(express.json());\nconst items = [];\napp.get('/api/health', (_, res) => res.json({ ok: true, app: '${appName}', storage: '${effectiveStorage}' }));\napp.get('/api/items', (_, res) => res.json(items));\napp.post('/api/items', (req, res) => { const item = { id: Date.now(), title: req.body?.title || 'Item', createdAt: new Date().toISOString() }; items.unshift(item); res.status(201).json(item); });\napp.delete('/api/items/:id', (req, res) => { const idx = items.findIndex(i => String(i.id) === req.params.id); if (idx >= 0) items.splice(idx, 1); res.json({ deleted: idx >= 0 }); });\napp.listen(process.env.PORT || 3000, '0.0.0.0', () => console.log('${appName} API running'));\n`
    }
  ];

  if (targetDevice === 'android' || targetDevice === 'both') {
    files.push(
      {
        path: 'android/app/src/main/AndroidManifest.xml',
        language: 'xml',
        content: `<?xml version="1.0" encoding="utf-8"?>\n<manifest xmlns:android="http://schemas.android.com/apk/res/android">\n  <application android:label="${appName}" android:theme="@android:style/Theme.Material.Light.NoActionBar">\n    <activity android:name=".MainActivity" android:exported="true">\n      <intent-filter>\n        <action android:name="android.intent.action.MAIN" />\n        <category android:name="android.intent.category.LAUNCHER" />\n      </intent-filter>\n    </activity>\n  </application>\n</manifest>\n`
      },
      {
        path: `android/app/src/main/java/${pkg.replace(/\./g, '/')}/MainActivity.kt`,
        language: 'kotlin',
        content: `package ${pkg}\n\nimport android.os.Bundle\nimport android.webkit.WebView\nimport android.webkit.WebViewClient\nimport androidx.activity.ComponentActivity\n\nclass MainActivity : ComponentActivity() {\n    override fun onCreate(savedInstanceState: Bundle?) {\n        super.onCreate(savedInstanceState)\n        val webView = WebView(this).apply {\n            settings.javaScriptEnabled = true\n            settings.domStorageEnabled = true\n            webViewClient = WebViewClient()\n            loadUrl("file:///android_asset/index.html")\n        }\n        setContentView(webView)\n    }\n}\n`
      },
      {
        path: 'android/app/src/main/assets/index.html',
        language: 'html',
        content: previewHtml
      },
      {
        path: '.github/workflows/build-apk.yml',
        language: 'yaml',
        content: `name: Build ${appName} APK\non:\n  push:\n    branches: [main]\n  workflow_dispatch:\npermissions:\n  contents: write\njobs:\n  build:\n    runs-on: ubuntu-latest\n    steps:\n      - uses: actions/checkout@v4\n      - uses: actions/setup-java@v4\n        with:\n          distribution: temurin\n          java-version: '17'\n      - uses: gradle/actions/setup-gradle@v4\n        with:\n          gradle-version: '8.9'\n      - run: gradle assembleDebug\n        working-directory: android\n      - uses: actions/upload-artifact@v4\n        with:\n          name: ${slug}-apk\n          path: android/app/build/outputs/apk/debug/*.apk\n`
      }
    );
  }

  if (targetDevice === 'ios' || targetDevice === 'both') {
    files.push({
      path: `ios/${slug}/ContentView.swift`,
      language: 'swift',
      content: `import SwiftUI\nimport WebKit\n\nstruct ContentView: View {\n    var body: some View {\n        VStack(spacing: 0) {\n            Text("${appName}")\n                .font(.title2.bold())\n                .padding()\n                .frame(maxWidth: .infinity, alignment: .leading)\n                .background(Color.white)\n                .foregroundColor(.black)\n            Divider()\n            Text("Storage: ${effectiveStorage}")\n                .padding()\n        }\n    }\n}\n`
    });
  }

  if (aiExtraCode && aiExtraCode.trim()) {
    files.push({
      path: 'docs/AI_GENERATED_IMPLEMENTATION.md',
      language: 'markdown',
      content: aiExtraCode.trim()
    });
  }

  return {
    id: crypto.randomUUID(),
    name: appName,
    description: prompt,
    buildType,
    targetDevice,
    language,
    storageMode: effectiveStorage,
    cloudProvider: effectiveStorage === 'cloud' ? cloudProvider : null,
    cloudReason: cloudAnalysis.reasons.join(' | ') || null,
    svgIcon,
    files,
    cloudAnalysis
  };
}

export async function createProjectZipBuffer(project) {
  const zip = new JSZip();
  for (const file of project.files || []) {
    zip.file(file.path, file.content || '');
  }
  return zip.generateAsync({ type: 'nodebuffer', compression: 'DEFLATE' });
}
