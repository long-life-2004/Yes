const HF_BASE = 'https://huggingface.co';

function estimateRamGb(fileBytes = 0, modelId = '') {
  if (fileBytes > 0) {
    // Runtime KV cache + overhead is typically ~1.25x file size + 0.5 GB buffer
    return Number(((fileBytes / (1024 ** 3)) * 1.28 + 0.5).toFixed(2));
  }
  const m = modelId.toLowerCase().match(/(\d+(?:\.\d+)?)b\b/);
  if (m) {
    const paramsB = parseFloat(m[1]);
    // Assuming Q4_K_M quantization (~0.62 GB per B params + overhead)
    return Number((paramsB * 0.62 + 0.6).toFixed(2));
  }
  return 2.0;
}

export async function searchHuggingFaceModels(query = '', limit = 15) {
  const q = String(query || '').trim();
  const url = q
    ? `${HF_BASE}/api/models?search=${encodeURIComponent(q)}&sort=downloads&direction=-1&limit=${limit}&full=true`
    : `${HF_BASE}/api/models?filter=gguf&sort=downloads&direction=-1&limit=${limit}&full=true`;

  const res = await fetch(url, { headers: { 'User-Agent': 'FryPanAIBuilder/1.0' } });
  if (!res.ok) throw new Error(`Hugging Face API HTTP ${res.status}`);
  const raw = await res.json();

  return raw.map((item) => {
    const siblings = Array.isArray(item.siblings) ? item.siblings : [];
    const ggufFiles = siblings
      .filter((s) => s.rfilename && s.rfilename.toLowerCase().endsWith('.gguf'))
      .map((s) => {
        const bytes = s.size || s.lfs?.size || 0;
        return {
          filename: s.rfilename,
          sizeBytes: bytes,
          sizeLabel: formatBytes(bytes),
          estimatedRamGb: estimateRamGb(bytes, item.id),
          downloadUrl: `${HF_BASE}/${item.id}/resolve/main/${s.rfilename}`
        };
      });

    const primaryFile = ggufFiles.find((f) => /q4_k_m|q4_0/i.test(f.filename)) || ggufFiles[0] || null;
    const totalSafetensors = siblings
      .filter((s) => s.rfilename && /\.(safetensors|bin|onnx)$/i.test(s.rfilename))
      .reduce((acc, s) => acc + (s.size || s.lfs?.size || 0), 0);

    const estStorageBytes = primaryFile?.sizeBytes || totalSafetensors || 0;
    return {
      id: item.id,
      author: item.author || item.id.split('/')[0] || 'unknown',
      downloads: item.downloads || 0,
      likes: item.likes || 0,
      pipelineTag: item.pipeline_tag || 'text-generation',
      tags: (item.tags || []).slice(0, 6),
      isGguf: ggufFiles.length > 0,
      estimatedStorageBytes: estStorageBytes,
      estimatedStorageLabel: estStorageBytes > 0 ? formatBytes(estStorageBytes) : 'Inspect model',
      estimatedRamGb: estimateRamGb(estStorageBytes, item.id),
      files: ggufFiles.slice(0, 8)
    };
  });
}

export async function getHuggingFaceModelDetails(modelId) {
  const safeId = modelId.split('/').map(encodeURIComponent).join('/');
  const res = await fetch(`${HF_BASE}/api/models/${safeId}?blobs=true`, {
    headers: { 'User-Agent': 'FryPanAIBuilder/1.0' }
  });
  if (!res.ok) throw new Error(`Hugging Face model HTTP ${res.status}`);
  const item = await res.json();
  const files = (item.siblings || [])
    .filter((s) => s.rfilename && /\.(gguf|bin|safetensors|onnx|pte|task)$/i.test(s.rfilename))
    .map((s) => {
      const bytes = s.size || s.lfs?.size || 0;
      return {
        filename: s.rfilename,
        sizeBytes: bytes,
        sizeLabel: formatBytes(bytes),
        estimatedRamGb: estimateRamGb(bytes, item.id),
        downloadUrl: `${HF_BASE}/${item.id}/resolve/main/${s.rfilename}`
      };
    });
  return {
    id: item.id,
    downloads: item.downloads || 0,
    likes: item.likes || 0,
    pipelineTag: item.pipeline_tag || 'text-generation',
    files
  };
}

export function formatBytes(bytes = 0) {
  if (!bytes || bytes <= 0) return 'Unknown';
  const units = ['B', 'KB', 'MB', 'GB', 'TB'];
  let val = bytes;
  let i = 0;
  while (val >= 1024 && i < units.length - 1) {
    val /= 1024;
    i += 1;
  }
  return `${val.toFixed(i === 0 ? 0 : 2)} ${units[i]}`;
}
