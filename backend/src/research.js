const USER_AGENT = 'FryPanAIBuilder/1.0 (+https://github.com/long-life-2004/Yes)';

async function safeFetchJson(url, timeoutMs = 6000) {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), timeoutMs);
  try {
    const res = await fetch(url, {
      headers: { 'User-Agent': USER_AGENT, Accept: 'application/json' },
      signal: controller.signal
    });
    if (!res.ok) return null;
    return await res.json();
  } catch {
    return null;
  } finally {
    clearTimeout(timer);
  }
}

export async function runInternetResearch(query) {
  const q = String(query || '').trim();
  if (!q) return { query: '', sources: [], summary: '' };
  const enc = encodeURIComponent(q);

  const [wiki, github, reddit, stackoverflow, openalex, imdb, nvd, hn] = await Promise.all([
    safeFetchJson(`https://en.wikipedia.org/w/api.php?action=query&list=search&srsearch=${enc}&utf8=&format=json&srlimit=3`),
    safeFetchJson(`https://api.github.com/search/repositories?q=${enc}&sort=stars&per_page=3`),
    safeFetchJson(`https://www.reddit.com/search.json?q=${enc}&limit=3&sort=relevance`),
    safeFetchJson(`https://api.stackexchange.com/2.3/search/advanced?order=desc&sort=relevance&q=${enc}&site=stackoverflow&pagesize=3`),
    safeFetchJson(`https://api.openalex.org/works?search=${enc}&per-page=3`),
    safeFetchJson(`https://v3.sg.media-imdb.com/suggestion/x/${enc}.json`),
    safeFetchJson(`https://services.nvd.nist.gov/rest/json/cves/2.0?keywordSearch=${enc}&resultsPerPage=2`),
    safeFetchJson(`https://hn.algolia.com/api/v1/search?query=${enc}&hitsPerPage=3`)
  ]);

  const sources = [];

  for (const item of wiki?.query?.search || []) {
    sources.push({
      site: 'Wikipedia',
      category: 'knowledge',
      title: item.title,
      url: `https://en.wikipedia.org/wiki/${encodeURIComponent(item.title.replace(/ /g, '_'))}`,
      snippet: String(item.snippet || '').replace(/<[^>]+>/g, '')
    });
  }

  for (const repo of github?.items || []) {
    sources.push({
      site: 'GitHub',
      category: 'coding',
      title: repo.full_name,
      url: repo.html_url,
      snippet: `${repo.description || 'Repository'} (${repo.stargazers_count} stars · ${repo.language || 'multi'})`
    });
  }

  for (const child of reddit?.data?.children || []) {
    const d = child?.data;
    if (!d) continue;
    sources.push({
      site: 'Reddit',
      category: 'community',
      title: d.title,
      url: `https://www.reddit.com${d.permalink}`,
      snippet: `r/${d.subreddit} · ${d.score} upvotes · ${String(d.selftext || '').slice(0, 140)}`
    });
  }

  for (const item of stackoverflow?.items || []) {
    sources.push({
      site: 'Stack Overflow',
      category: 'coding',
      title: item.title,
      url: item.link,
      snippet: `Score ${item.score} · ${item.is_answered ? 'Answered' : 'Open'} · ${(item.tags || []).slice(0, 4).join(', ')}`
    });
  }

  for (const work of openalex?.results || []) {
    sources.push({
      site: 'Research Papers (OpenAlex)',
      category: 'research',
      title: work.title,
      url: work.doi || work.id,
      snippet: `Published ${work.publication_year || 'N/A'} · Cited by ${work.cited_by_count || 0}`
    });
  }

  for (const item of (imdb?.d || []).slice(0, 2)) {
    sources.push({
      site: 'IMDb',
      category: 'media',
      title: `${item.l}${item.y ? ` (${item.y})` : ''}`,
      url: `https://www.imdb.com/title/${item.id}/`,
      snippet: item.s || item.q || 'Media reference'
    });
  }

  for (const v of nvd?.vulnerabilities || []) {
    const cve = v.cve;
    if (!cve) continue;
    sources.push({
      site: 'NVD Cybersecurity',
      category: 'security',
      title: cve.id,
      url: `https://nvd.nist.gov/vuln/detail/${cve.id}`,
      snippet: (cve.descriptions?.[0]?.value || '').slice(0, 180)
    });
  }

  for (const hit of hn?.hits || []) {
    if (!hit.title) continue;
    sources.push({
      site: 'Hacker News',
      category: 'tech',
      title: hit.title,
      url: hit.url || `https://news.ycombinator.com/item?id=${hit.objectID}`,
      snippet: `${hit.points || 0} points · ${hit.num_comments || 0} comments`
    });
  }

  // Always include direct deep-search links for sites without open unauthenticated JSON search APIs
  sources.push(
    {
      site: 'ResearchGate',
      category: 'research',
      title: `Search ResearchGate: ${q}`,
      url: `https://www.researchgate.net/search/publication?q=${enc}`,
      snippet: 'Direct academic & engineering publication search.'
    },
    {
      site: 'Pinterest',
      category: 'design',
      title: `Search Pinterest UI/Design: ${q}`,
      url: `https://www.pinterest.com/search/pins/?q=${enc}`,
      snippet: 'Direct visual & UI inspiration reference board.'
    },
    {
      site: 'OWASP Security',
      category: 'security',
      title: `OWASP Cheat Sheets & Guides: ${q}`,
      url: `https://cheatsheetseries.owasp.org/?search=${enc}`,
      snippet: 'Defensive cybersecurity & secure coding guidelines.'
    }
  );

  const summary = sources
    .slice(0, 12)
    .map((s, i) => `[${i + 1}] ${s.site}: ${s.title} — ${s.snippet} (${s.url})`)
    .join('\n');

  return { query: q, count: sources.length, sources, summary };
}
