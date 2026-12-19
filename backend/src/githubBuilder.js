export async function pushProjectAndTriggerApk({ token, owner, repo, branch = 'main', project }) {
  if (!token || !owner || !repo) {
    throw new Error('GitHub token, owner, and repo are required to build an APK via GitHub Actions.');
  }
  const headers = {
    Authorization: `Bearer ${token}`,
    Accept: 'application/vnd.github+json',
    'Content-Type': 'application/json',
    'X-GitHub-Api-Version': '2022-11-28'
  };

  for (const file of project.files || []) {
    const apiUrl = `https://api.github.com/repos/${encodeURIComponent(owner)}/${encodeURIComponent(repo)}/contents/${file.path}`;
    let sha = undefined;
    const getRes = await fetch(`${apiUrl}?ref=${encodeURIComponent(branch)}`, { headers });
    if (getRes.ok) {
      const existing = await getRes.json();
      sha = existing.sha;
    }
    const putRes = await fetch(apiUrl, {
      method: 'PUT',
      headers,
      body: JSON.stringify({
        message: `Fry Pan: add ${file.path} for ${project.name}`,
        content: Buffer.from(file.content || '', 'utf8').toString('base64'),
        branch,
        ...(sha ? { sha } : {})
      })
    });
    if (!putRes.ok) {
      const errText = await putRes.text();
      throw new Error(`GitHub upload failed for ${file.path}: HTTP ${putRes.status} ${errText.slice(0, 180)}`);
    }
  }

  return {
    repoUrl: `https://github.com/${owner}/${repo}`,
    actionsUrl: `https://github.com/${owner}/${repo}/actions`,
    releaseUrl: `https://github.com/${owner}/${repo}/releases/latest`
  };
}
