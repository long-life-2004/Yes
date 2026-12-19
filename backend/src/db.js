import fs from 'node:fs';
import path from 'node:path';
import { DatabaseSync } from 'node:sqlite';

const DATA_DIR = process.env.FRYPAN_DATA_DIR || path.resolve(process.cwd(), 'data');
if (!fs.existsSync(DATA_DIR)) {
  fs.mkdirSync(DATA_DIR, { recursive: true });
}

const DB_PATH = path.join(DATA_DIR, 'frypan.sqlite');
export const db = new DatabaseSync(DB_PATH);

db.exec(`
  PRAGMA journal_mode = WAL;
  CREATE TABLE IF NOT EXISTS projects (
    id TEXT PRIMARY KEY,
    name TEXT NOT NULL,
    description TEXT NOT NULL,
    build_type TEXT NOT NULL,
    target_device TEXT NOT NULL,
    language TEXT NOT NULL,
    storage_mode TEXT NOT NULL,
    cloud_provider TEXT,
    cloud_reason TEXT,
    svg_icon TEXT NOT NULL,
    apk_url TEXT,
    repo_url TEXT,
    created_at INTEGER NOT NULL,
    updated_at INTEGER NOT NULL
  );

  CREATE TABLE IF NOT EXISTS project_files (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    project_id TEXT NOT NULL,
    file_path TEXT NOT NULL,
    language TEXT NOT NULL,
    content TEXT NOT NULL,
    UNIQUE(project_id, file_path),
    FOREIGN KEY(project_id) REFERENCES projects(id) ON DELETE CASCADE
  );

  CREATE TABLE IF NOT EXISTS chat_sessions (
    id TEXT PRIMARY KEY,
    title TEXT NOT NULL,
    mode TEXT NOT NULL,
    created_at INTEGER NOT NULL,
    updated_at INTEGER NOT NULL
  );

  CREATE TABLE IF NOT EXISTS chat_messages (
    id TEXT PRIMARY KEY,
    session_id TEXT NOT NULL,
    role TEXT NOT NULL,
    content TEXT NOT NULL,
    model_used TEXT,
    research_json TEXT,
    created_at INTEGER NOT NULL,
    FOREIGN KEY(session_id) REFERENCES chat_sessions(id) ON DELETE CASCADE
  );

  CREATE TABLE IF NOT EXISTS settings (
    key TEXT PRIMARY KEY,
    value TEXT NOT NULL
  );
`);

export function saveProject(project) {
  const now = Date.now();
  db.prepare(`
    INSERT INTO projects (id, name, description, build_type, target_device, language, storage_mode, cloud_provider, cloud_reason, svg_icon, apk_url, repo_url, created_at, updated_at)
    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
    ON CONFLICT(id) DO UPDATE SET
      name = excluded.name,
      description = excluded.description,
      build_type = excluded.build_type,
      target_device = excluded.target_device,
      language = excluded.language,
      storage_mode = excluded.storage_mode,
      cloud_provider = excluded.cloud_provider,
      cloud_reason = excluded.cloud_reason,
      svg_icon = excluded.svg_icon,
      apk_url = excluded.apk_url,
      repo_url = excluded.repo_url,
      updated_at = excluded.updated_at
  `).run(
    project.id,
    project.name,
    project.description,
    project.buildType,
    project.targetDevice,
    project.language,
    project.storageMode,
    project.cloudProvider || null,
    project.cloudReason || null,
    project.svgIcon,
    project.apkUrl || null,
    project.repoUrl || null,
    project.createdAt || now,
    now
  );

  const delStmt = db.prepare('DELETE FROM project_files WHERE project_id = ?');
  delStmt.run(project.id);

  const insFile = db.prepare(`
    INSERT INTO project_files (project_id, file_path, language, content)
    VALUES (?, ?, ?, ?)
  `);
  for (const file of project.files || []) {
    insFile.run(project.id, file.path, file.language || 'text', file.content || '');
  }
  return getProject(project.id);
}

export function listProjects() {
  const rows = db.prepare('SELECT * FROM projects ORDER BY updated_at DESC').all();
  return rows.map((row) => ({
    id: row.id,
    name: row.name,
    description: row.description,
    buildType: row.build_type,
    targetDevice: row.target_device,
    language: row.language,
    storageMode: row.storage_mode,
    cloudProvider: row.cloud_provider,
    cloudReason: row.cloud_reason,
    svgIcon: row.svg_icon,
    apkUrl: row.apk_url,
    repoUrl: row.repo_url,
    createdAt: row.created_at,
    updatedAt: row.updated_at,
    fileCount: db.prepare('SELECT COUNT(*) as c FROM project_files WHERE project_id = ?').get(row.id).c
  }));
}

export function getProject(id) {
  const row = db.prepare('SELECT * FROM projects WHERE id = ?').get(id);
  if (!row) return null;
  const files = db.prepare('SELECT file_path as path, language, content FROM project_files WHERE project_id = ? ORDER BY file_path ASC').all(id);
  return {
    id: row.id,
    name: row.name,
    description: row.description,
    buildType: row.build_type,
    targetDevice: row.target_device,
    language: row.language,
    storageMode: row.storage_mode,
    cloudProvider: row.cloud_provider,
    cloudReason: row.cloud_reason,
    svgIcon: row.svg_icon,
    apkUrl: row.apk_url,
    repoUrl: row.repo_url,
    createdAt: row.created_at,
    updatedAt: row.updated_at,
    files
  };
}

export function deleteProject(id) {
  db.prepare('DELETE FROM project_files WHERE project_id = ?').run(id);
  const info = db.prepare('DELETE FROM projects WHERE id = ?').run(id);
  return info.changes > 0;
}

export function getSetting(key, fallback = null) {
  const row = db.prepare('SELECT value FROM settings WHERE key = ?').get(key);
  return row ? row.value : fallback;
}

export function setSetting(key, value) {
  db.prepare(`
    INSERT INTO settings (key, value) VALUES (?, ?)
    ON CONFLICT(key) DO UPDATE SET value = excluded.value
  `).run(key, String(value));
}
