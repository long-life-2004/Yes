export const PROVIDERS = {
  gemini: {
    id: 'gemini',
    name: 'Google Gemini',
    defaultModel: 'gemini-2.5-flash',
    models: ['gemini-2.5-flash', 'gemini-2.5-pro', 'gemini-2.0-flash'],
    baseUrl: 'https://generativelanguage.googleapis.com/v1beta',
    style: 'gemini'
  },
  openrouter: {
    id: 'openrouter',
    name: 'OpenRouter',
    defaultModel: 'anthropic/claude-3.7-sonnet',
    models: ['anthropic/claude-3.7-sonnet', 'openai/gpt-4o', 'deepseek/deepseek-r1', 'qwen/qwen-2.5-coder-32b-instruct', 'google/gemini-2.5-flash'],
    baseUrl: 'https://openrouter.ai/api/v1/chat/completions',
    style: 'openai'
  },
  openai: {
    id: 'openai',
    name: 'ChatGPT (OpenAI)',
    defaultModel: 'gpt-4o-mini',
    models: ['gpt-4o', 'gpt-4o-mini', 'o3-mini', 'gpt-4.1'],
    baseUrl: 'https://api.openai.com/v1/chat/completions',
    style: 'openai'
  },
  grok: {
    id: 'grok',
    name: 'Grok (xAI)',
    defaultModel: 'grok-3-mini',
    models: ['grok-3', 'grok-3-mini', 'grok-2-latest'],
    baseUrl: 'https://api.x.ai/v1/chat/completions',
    style: 'openai'
  },
  deepseek: {
    id: 'deepseek',
    name: 'DeepSeek',
    defaultModel: 'deepseek-chat',
    models: ['deepseek-chat', 'deepseek-reasoner'],
    baseUrl: 'https://api.deepseek.com/chat/completions',
    style: 'openai'
  },
  kimi: {
    id: 'kimi',
    name: 'Kimi (Moonshot)',
    defaultModel: 'moonshot-v1-32k',
    models: ['moonshot-v1-8k', 'moonshot-v1-32k', 'moonshot-v1-128k'],
    baseUrl: 'https://api.moonshot.ai/v1/chat/completions',
    style: 'openai'
  },
  claude: {
    id: 'claude',
    name: 'Claude (Anthropic)',
    defaultModel: 'claude-3-7-sonnet-latest',
    models: ['claude-3-7-sonnet-latest', 'claude-3-5-sonnet-latest', 'claude-3-5-haiku-latest'],
    baseUrl: 'https://api.anthropic.com/v1/messages',
    style: 'anthropic'
  },
  qwen: {
    id: 'qwen',
    name: 'Qwen (Alibaba)',
    defaultModel: 'qwen-plus',
    models: ['qwen-max', 'qwen-plus', 'qwen-coder-plus', 'qwen-turbo'],
    baseUrl: 'https://dashscope-intl.aliyuncs.com/compatible-mode/v1/chat/completions',
    style: 'openai'
  }
};

export function detectProviderFromApiKey(rawKey = '') {
  const key = rawKey.trim();
  if (!key) return { provider: 'openai', confidence: 'low', reason: 'Empty key' };
  if (key.startsWith('AIza')) return { provider: 'gemini', confidence: 'high', reason: 'Matches Google AIza prefix' };
  if (key.startsWith('sk-or-v1-') || key.startsWith('sk-or-')) return { provider: 'openrouter', confidence: 'high', reason: 'Matches OpenRouter sk-or- prefix' };
  if (key.startsWith('sk-ant-')) return { provider: 'claude', confidence: 'high', reason: 'Matches Anthropic sk-ant- prefix' };
  if (key.startsWith('xai-')) return { provider: 'grok', confidence: 'high', reason: 'Matches xAI xai- prefix' };
  if (key.startsWith('sk-proj-') || key.startsWith('sk-svcacct-')) return { provider: 'openai', confidence: 'high', reason: 'Matches OpenAI project key prefix' };
  if (key.startsWith('sk-') && key.length === 35) return { provider: 'deepseek', confidence: 'medium', reason: 'Matches DeepSeek 35-char sk- key pattern' };
  if (key.startsWith('sk-') && key.length >= 48 && key.length <= 56) return { provider: 'openai', confidence: 'medium', reason: 'Matches standard OpenAI sk- length' };
  if (key.startsWith('sk-')) return { provider: 'qwen', confidence: 'low', reason: 'Generic sk- key (OpenAI/DeepSeek/Qwen/Kimi — verify provider)' };
  return { provider: 'custom', confidence: 'low', reason: 'Unrecognized prefix — use Custom Endpoint or pick provider manually' };
}

export function enforceWordLimit(text = '', maxWords = 10000) {
  const trimmed = String(text).trim();
  if (!trimmed) return { text: '', wordCount: 0, truncated: false };
  const words = trimmed.split(/\s+/);
  if (words.length <= maxWords) {
    return { text: trimmed, wordCount: words.length, truncated: false };
  }
  return { text: words.slice(0, maxWords).join(' '), wordCount: maxWords, truncated: true };
}

async function fetchJsonWithTimeout(url, options, timeoutMs = 45000) {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), timeoutMs);
  try {
    const res = await fetch(url, { ...options, signal: controller.signal });
    const text = await res.text();
    let data;
    try {
      data = JSON.parse(text);
    } catch {
      data = { raw: text };
    }
    if (!res.ok) {
      throw new Error(data?.error?.message || data?.message || `HTTP ${res.status}: ${text.slice(0, 220)}`);
    }
    return data;
  } finally {
    clearTimeout(timer);
  }
}

export async function callSingleModel({ provider, apiKey, model, endpointUrl, systemPrompt, userPrompt, temperature = 0.4 }) {
  const safeSys = enforceWordLimit(systemPrompt, 10000).text;
  const meta = PROVIDERS[provider];

  if (endpointUrl || meta?.style === 'openai') {
    const url = endpointUrl || meta.baseUrl;
    const headers = { 'Content-Type': 'application/json' };
    if (apiKey) headers.Authorization = `Bearer ${apiKey}`;
    if (provider === 'openrouter') {
      headers['HTTP-Referer'] = 'https://frypan.app';
      headers['X-Title'] = 'Fry Pan AI App Builder';
    }
    const messages = [];
    if (safeSys) messages.push({ role: 'system', content: safeSys });
    messages.push({ role: 'user', content: userPrompt });
    const data = await fetchJsonWithTimeout(url, {
      method: 'POST',
      headers,
      body: JSON.stringify({ model: model || meta?.defaultModel || 'gpt-4o-mini', messages, temperature })
    });
    return {
      provider,
      model: model || meta?.defaultModel || 'custom',
      text: data?.choices?.[0]?.message?.content || data?.response || data?.output_text || ''
    };
  }

  if (meta?.style === 'gemini') {
    const targetModel = model || meta.defaultModel;
    const url = `${meta.baseUrl}/models/${encodeURIComponent(targetModel)}:generateContent?key=${encodeURIComponent(apiKey)}`;
    const body = {
      contents: [{ role: 'user', parts: [{ text: userPrompt }] }],
      generationConfig: { temperature }
    };
    if (safeSys) body.systemInstruction = { parts: [{ text: safeSys }] };
    const data = await fetchJsonWithTimeout(url, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(body)
    });
    return {
      provider,
      model: targetModel,
      text: (data?.candidates?.[0]?.content?.parts || []).map((p) => p.text || '').join('')
    };
  }

  if (meta?.style === 'anthropic') {
    const targetModel = model || meta.defaultModel;
    const body = {
      model: targetModel,
      max_tokens: 4096,
      temperature,
      messages: [{ role: 'user', content: userPrompt }]
    };
    if (safeSys) body.system = safeSys;
    const data = await fetchJsonWithTimeout(meta.baseUrl, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        'x-api-key': apiKey,
        'anthropic-version': '2023-06-01'
      },
      body: JSON.stringify(body)
    });
    return {
      provider,
      model: targetModel,
      text: (data?.content || []).map((c) => c.text || '').join('')
    };
  }

  throw new Error(`Unsupported provider: ${provider}`);
}

export async function runTogetherModels({ configs = [], systemPrompt, userPrompt }) {
  if (!configs.length) {
    throw new Error('No active AI models provided for Together mode.');
  }
  const results = await Promise.allSettled(
    configs.map((cfg) =>
      callSingleModel({
        provider: cfg.provider,
        apiKey: cfg.apiKey,
        model: cfg.model,
        endpointUrl: cfg.endpointUrl,
        systemPrompt,
        userPrompt
      })
    )
  );
  const succeeded = [];
  const failed = [];
  results.forEach((res, idx) => {
    const label = `${configs[idx].provider}/${configs[idx].model || 'default'}`;
    if (res.status === 'fulfilled' && res.value.text) {
      succeeded.push({ label, ...res.value });
    } else {
      failed.push({ label, error: res.reason?.message || 'Empty response' });
    }
  });
  if (!succeeded.length) {
    throw new Error(`All Together models failed: ${failed.map((f) => `${f.label}: ${f.error}`).join('; ')}`);
  }
  if (succeeded.length === 1) {
    return {
      mode: 'together',
      synthesized: succeeded[0].text,
      contributors: succeeded.map((s) => s.label),
      failed
    };
  }
  const synthPrompt = [
    'You are the Fry Pan Together AI Synthesizer.',
    'Combine the best architecture, logic, physics, security practices, and clean code from the following AI responses into one authoritative answer.',
    '',
    ...succeeded.map((s, i) => `--- MODEL ${i + 1}: ${s.label} ---\n${s.text.slice(0, 6000)}`)
  ].join('\n\n');

  let synthesized;
  try {
    const primary = configs[0];
    const out = await callSingleModel({
      provider: primary.provider,
      apiKey: primary.apiKey,
      model: primary.model,
      endpointUrl: primary.endpointUrl,
      systemPrompt,
      userPrompt: synthPrompt,
      temperature: 0.2
    });
    synthesized = out.text;
  } catch {
    synthesized = succeeded.map((s) => `### ${s.label}\n\n${s.text}`).join('\n\n---\n\n');
  }

  return {
    mode: 'together',
    synthesized,
    contributors: succeeded.map((s) => s.label),
    failed
  };
}
