import express from 'express';
import cors from 'cors';
import {
  PROVIDERS,
  detectProviderFromApiKey,
  enforceWordLimit,
  callSingleModel,
  runTogetherModels
} from './aiProviders.js';
import { runInternetResearch } from './research.js';
import { generateSvgIcon } from './svgGenerator.js';
import { searchHuggingFaceModels, getHuggingFaceModelDetails } from './huggingface.js';
import {
  SUPPORTED_LANGUAGES,
  analyzeCloudRequirement,
  buildProjectScaffold,
  createProjectZipBuffer
} from './projectBuilder.js';
import { pushProjectAndTriggerApk } from './githubBuilder.js';
import { saveProject, listProjects, getProject, deleteProject } from './db.js';

const app = express();
app.use(cors());
app.use(express.json({ limit: '15mb' }));

app.get('/api/health', (_, res) => {
  res.json({
    ok: true,
    name: 'Fry Pan Backend API',
    version: '1.0.0',
    storage: 'local-sqlite',
    providers: Object.keys(PROVIDERS)
  });
});

app.get('/api/meta', (_, res) => {
  res.json({
    providers: Object.values(PROVIDERS),
    languages: SUPPORTED_LANGUAGES,
    maxSystemPromptWords: 10000
  });
});

app.post('/api/ai/detect-key', (req, res) => {
  res.json(detectProviderFromApiKey(req.body?.apiKey || ''));
});

app.post('/api/ai/models', async (req, res) => {
  try {
    const { provider, apiKey } = req.body || {};
    const meta = PROVIDERS[provider];
    if (!meta || !apiKey) return res.status(400).json({ error: 'provider and apiKey are required.' });
    const headers = {};
    let url;
    if (provider === 'gemini') {
      url = `${meta.baseUrl}/models?key=${encodeURIComponent(apiKey)}&pageSize=100`;
    } else if (provider === 'claude') {
      url = 'https://api.anthropic.com/v1/models';
      headers['x-api-key'] = apiKey;
      headers['anthropic-version'] = '2023-06-01';
    } else {
      url = meta.baseUrl.replace(/\/chat\/completions$/, '/models');
      headers.Authorization = `Bearer ${apiKey}`;
    }
    const r = await fetch(url, { headers });
    const data = await r.json();
    if (!r.ok) return res.status(r.status).json({ error: data?.error?.message || 'Failed to fetch models' });
    const models = provider === 'gemini'
      ? (data.models || [])
          .filter((m) => (m.supportedGenerationMethods || []).includes('generateContent'))
          .map((m) => String(m.name || '').replace(/^models\//, ''))
          .filter(Boolean)
      : (data.data || []).map((m) => m.id).filter(Boolean);
    res.json({ provider, count: models.length, models });
  } catch (err) {
    res.status(502).json({ error: err.message || 'Model listing failed' });
  }
});

app.post('/api/ai/chat', async (req, res) => {
  try {
    const {
      mode = 'single',
      provider,
      apiKey,
      model,
      endpointUrl,
      configs = [],
      systemPrompt = '',
      prompt = '',
      useResearch = false
    } = req.body || {};

    if (!prompt.trim()) {
      return res.status(400).json({ error: 'Prompt is required.' });
    }

    const research = useResearch ? await runInternetResearch(prompt) : null;
    const enrichedPrompt = research?.summary
      ? `${prompt}\n\n[Live Internet Research Sources]\n${research.summary}`
      : prompt;
    const sysCheck = enforceWordLimit(systemPrompt, 10000);

    if (mode === 'together') {
      const out = await runTogetherModels({
        configs,
        systemPrompt: sysCheck.text,
        userPrompt: enrichedPrompt
      });
      return res.json({ ...out, research, systemPromptWords: sysCheck.wordCount });
    }

    const out = await callSingleModel({
      provider,
      apiKey,
      model,
      endpointUrl,
      systemPrompt: sysCheck.text,
      userPrompt: enrichedPrompt
    });
    res.json({
      mode: 'single',
      text: out.text,
      provider: out.provider,
      model: out.model,
      research,
      systemPromptWords: sysCheck.wordCount
    });
  } catch (err) {
    res.status(502).json({ error: err.message || 'AI call failed' });
  }
});

app.get('/api/research', async (req, res) => {
  try {
    const q = String(req.query.q || '').trim();
    if (!q) return res.status(400).json({ error: 'Missing query parameter q' });
    const data = await runInternetResearch(q);
    res.json(data);
  } catch (err) {
    res.status(502).json({ error: err.message || 'Research failed' });
  }
});

app.get('/api/hf/search', async (req, res) => {
  try {
    const q = String(req.query.q || '');
    const limit = Math.min(30, Math.max(1, Number(req.query.limit || 15)));
    const models = await searchHuggingFaceModels(q, limit);
    res.json({ query: q, count: models.length, models });
  } catch (err) {
    res.status(502).json({ error: err.message || 'Hugging Face search failed' });
  }
});

app.get('/api/hf/model/*', async (req, res) => {
  try {
    const modelId = req.params[0];
    const details = await getHuggingFaceModelDetails(modelId);
    res.json(details);
  } catch (err) {
    res.status(502).json({ error: err.message || 'Hugging Face model lookup failed' });
  }
});

app.post('/api/svg/generate', (req, res) => {
  const { appName = 'Fry Pan App', prompt = '', buildType = 'application', customLogoInstructions = '' } = req.body || {};
  const svg = generateSvgIcon({ appName, prompt, buildType, customLogoInstructions });
  res.json({ width: 512, height: 512, aspectRatio: '1:1', svg });
});

app.post('/api/projects/analyze-storage', (req, res) => {
  const analysis = analyzeCloudRequirement(req.body?.prompt || '');
  res.json(analysis);
});

app.post('/api/projects/build', async (req, res) => {
  try {
    const {
      name,
      prompt = '',
      buildType = 'application',
      targetDevice = 'android',
      language = 'kotlin',
      storageDecision = null,
      cloudProvider = null,
      customLogoInstructions = '',
      useResearch = false,
      aiConfig = null
    } = req.body || {};

    if (!prompt.trim()) {
      return res.status(400).json({ error: 'Project prompt is required.' });
    }

    const analysis = analyzeCloudRequirement(prompt);
    if (analysis.requiresCloud && !storageDecision) {
      return res.json({
        status: 'needs_storage_decision',
        cloudAnalysis: analysis,
        message: 'Before finishing this project, confirm whether to configure Cloud DB/Hosting or run on Local Storage.'
      });
    }

    const research = useResearch ? await runInternetResearch(prompt) : null;
    let aiExtraCode = '';
    if (aiConfig?.apiKey && aiConfig?.provider) {
      try {
        const result = await callSingleModel({
          ...aiConfig,
          systemPrompt: 'You are Fry Pan, a senior full-stack mobile & game architect. Return clean architecture notes and production code.',
          userPrompt: `Build a ${buildType} for ${targetDevice} in ${language}: ${prompt}${research?.summary ? `\n\nResearch:\n${research.summary}` : ''}`
        });
        aiExtraCode = result.text;
      } catch {
        aiExtraCode = '';
      }
    }

    const project = buildProjectScaffold({
      name,
      prompt,
      buildType,
      targetDevice,
      language,
      storageDecision: storageDecision || 'local',
      cloudProvider,
      customLogoInstructions,
      aiExtraCode
    });

    const saved = saveProject(project);
    res.status(201).json({
      status: 'completed',
      project: saved,
      research,
      downloadZipUrl: `/api/projects/${saved.id}/zip`
    });
  } catch (err) {
    res.status(500).json({ error: err.message || 'Build failed' });
  }
});

app.get('/api/projects', (_, res) => {
  res.json({ projects: listProjects() });
});

app.get('/api/projects/:id', (req, res) => {
  const project = getProject(req.params.id);
  if (!project) return res.status(404).json({ error: 'Project not found' });
  res.json(project);
});

app.get('/api/projects/:id/zip', async (req, res) => {
  const project = getProject(req.params.id);
  if (!project) return res.status(404).json({ error: 'Project not found' });
  const buf = await createProjectZipBuffer(project);
  const safe = project.name.toLowerCase().replace(/[^a-z0-9]+/g, '-') || 'project';
  res.setHeader('Content-Type', 'application/zip');
  res.setHeader('Content-Disposition', `attachment; filename="${safe}-source.zip"`);
  res.send(buf);
});

app.delete('/api/projects/:id', (req, res) => {
  const ok = deleteProject(req.params.id);
  res.json({ deleted: ok });
});

app.post('/api/projects/:id/github-apk', async (req, res) => {
  try {
    const project = getProject(req.params.id);
    if (!project) return res.status(404).json({ error: 'Project not found' });
    const result = await pushProjectAndTriggerApk({
      token: req.body?.token,
      owner: req.body?.owner,
      repo: req.body?.repo,
      branch: req.body?.branch || 'main',
      project
    });
    res.json({ ok: true, ...result });
  } catch (err) {
    res.status(502).json({ error: err.message || 'GitHub APK trigger failed' });
  }
});

// ---- Freepi AI Hub (free-pi-cli / https://freepi.ai/models) ----
app.get('/api/freepi/models', (_req, res) => {
  res.json({
    platform: 'https://freepi.ai/models',
    cli: 'npx -y free-pi-cli@latest',
    version: '0.6.41',
    note: 'Claude Fable 5.2 is not currently offered on Freepi. DeepSeek V4.1 Flash, Particle-1 & GLM 5.3 Flash are Free Unlimited.',
    models: [
      { id: 'deepseek-v4.1-flash', name: 'DeepSeek V4.1 Flash 1214', tier: 'free_unlimited', ctx: '1.05M' },
      { id: 'particle', name: 'Particle-1', tier: 'free_unlimited', ctx: '850K' },
      { id: 'glm-5.3-flash', name: 'GLM 5.3 Flash', tier: 'free_unlimited', ctx: '1.05M' },
      { id: 'gpt-oss-20b', name: 'GPT-OSS 20B', tier: 'free_daily', ctx: '131K' },
      { id: 'hy4-flash', name: 'Hy4 Flash', tier: 'free_daily', ctx: '1.05M' },
      { id: 'qwen3.7-flash', name: 'Qwen 3.7 Flash', tier: 'free_daily', ctx: '1M' },
      { id: 'gpt-6.3-astra', name: 'GPT-6.3 Astra', tier: 'credits', ctx: '1.05M' },
      { id: 'gemini-4-neon', name: 'Gemini 4 Neon', tier: 'credits', ctx: '1.05M' },
      { id: 'deepseek-v4-pro', name: 'DeepSeek V4 Pro', tier: 'credits', ctx: '1.05M' },
      { id: 'gemma-4-uncensored', name: 'Gemma 4 Uncensored', tier: 'defense', ctx: 'security-audit' },
      { id: 'deepseek-v4.1-flash-abliterated', name: 'DeepSeek V4.1 Flash Abliterated', tier: 'defense', ctx: 'security-audit' },
      { id: 'uncensored-1.2', name: 'Uncensored 1.2', tier: 'defense', ctx: 'security-audit' }
    ]
  });
});

app.post('/api/freepi/device-login', async (_req, res) => {
  try {
    const r = await fetch('https://api.freepi.ai/auth/github/device', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', 'x-client-version': '0.6.41' },
      body: JSON.stringify({ clientVersion: '0.6.41' })
    });
    const text = await r.text();
    res.status(r.status).type('application/json').send(text);
  } catch (err) {
    res.status(502).json({ error: err.message || 'Freepi device login failed' });
  }
});

// ---- Python Execution Tool (for AI function calling) ----
app.post('/api/tools/python', async (req, res) => {
  const code = String(req.body?.code || '');
  if (!code.trim()) return res.status(400).json({ error: 'code is required' });
  if (code.length > 20000) return res.status(413).json({ error: 'code exceeds 20KB limit' });
  try {
    const { execFile } = await import('node:child_process');
    execFile('python3', ['-I', '-c', code], { timeout: 10000, maxBuffer: 256 * 1024 }, (err, stdout, stderr) => {
      res.json({
        ok: !err,
        exitCode: err ? (err.code ?? 1) : 0,
        stdout: String(stdout || ''),
        stderr: String(stderr || (err ? err.message : ''))
      });
    });
  } catch (err) {
    res.status(500).json({ error: err.message || 'Python execution failed' });
  }
});

// ---- Terminal Build Runner (for AI technical commands on connected backend) ----
app.post('/api/tools/terminal', async (req, res) => {
  const command = String(req.body?.command || '').trim();
  if (!command) return res.status(400).json({ error: 'command is required' });
  if (command.length > 2000) return res.status(413).json({ error: 'command too long' });
  // Only allow safe build/dev inspection commands in backend workspace
  const allowed = /^(ls|pwd|node|npm|npx|python3|cat|head|tail|wc|grep|find|echo|git status|git log|git diff)\b/;
  if (!allowed.test(command)) {
    return res.status(403).json({ error: 'Command not allowed on remote terminal runner. Allowed: ls, pwd, node, npm, npx, python3, cat, head, tail, wc, grep, find, echo, git status/log/diff.' });
  }
  try {
    const { exec } = await import('node:child_process');
    exec(command, { timeout: 15000, maxBuffer: 512 * 1024, cwd: process.cwd() }, (err, stdout, stderr) => {
      res.json({
        ok: !err,
        exitCode: err ? (err.code ?? 1) : 0,
        stdout: String(stdout || ''),
        stderr: String(stderr || (err ? err.message : ''))
      });
    });
  } catch (err) {
    res.status(500).json({ error: err.message || 'Terminal execution failed' });
  }
});

export { app };

if (process.argv[1] && process.argv[1].endsWith('server.js')) {
  const port = Number(process.env.PORT || 8787);
  app.listen(port, '0.0.0.0', () => {
    console.log(`Fry Pan backend API listening on http://0.0.0.0:${port}`);
  });
}
