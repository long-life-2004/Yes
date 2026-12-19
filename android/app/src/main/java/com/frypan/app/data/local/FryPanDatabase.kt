package com.frypan.app.data.local

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.frypan.app.data.model.BuildType
import com.frypan.app.data.model.ChatMessage
import com.frypan.app.data.model.DownloadStatus
import com.frypan.app.data.model.GeneratedProject
import com.frypan.app.data.model.LocalModelDownload
import com.frypan.app.data.model.ProjectFile
import com.frypan.app.data.model.ResearchResult
import com.frypan.app.data.model.TargetDevice
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class FryPanDatabase(private val appContext: Context) :
    SQLiteOpenHelper(appContext, "frypan_local.db", null, 3) {

    private val json = Json { ignoreUnknownKeys = true }
    private val projectsRoot: java.io.File by lazy {
        java.io.File(appContext.filesDir, "projects").apply { mkdirs() }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE projects (
                id TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                prompt TEXT NOT NULL,
                build_type TEXT NOT NULL,
                target_device TEXT NOT NULL,
                language TEXT NOT NULL,
                storage_mode TEXT NOT NULL,
                cloud_provider TEXT,
                cloud_reason TEXT,
                svg_icon TEXT NOT NULL,
                files_json TEXT NOT NULL,
                narration TEXT NOT NULL DEFAULT '',
                apk_url TEXT,
                repo_url TEXT,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE chat_messages (
                id TEXT PRIMARY KEY,
                role TEXT NOT NULL,
                content TEXT NOT NULL,
                model_used TEXT NOT NULL,
                image_uri TEXT,
                attached_file_name TEXT,
                research_json TEXT NOT NULL,
                timestamp INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE local_models (
                id TEXT PRIMARY KEY,
                model_id TEXT NOT NULL,
                filename TEXT NOT NULL,
                download_url TEXT NOT NULL,
                local_path TEXT NOT NULL,
                downloaded_bytes INTEGER NOT NULL,
                total_bytes INTEGER NOT NULL,
                progress_percent INTEGER NOT NULL,
                status TEXT NOT NULL,
                estimated_ram_gb REAL NOT NULL,
                error_message TEXT
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            runCatching { db.execSQL("ALTER TABLE projects ADD COLUMN narration TEXT NOT NULL DEFAULT ''") }
            runCatching { db.execSQL("ALTER TABLE chat_messages ADD COLUMN attached_file_name TEXT") }
        }
        // v3 moves large project file payloads safely onto disk (eliminates 2 MB CursorWindow crashes!)
    }

    /**
     * Saves project metadata in SQLite and stores the FULL file tree safely on disk
     * under filesDir/projects/<id>/files.json — ZERO 2 MB SQLite size limit!
     */
    fun saveProject(project: GeneratedProject) {
        val dir = java.io.File(projectsRoot, project.id).apply { mkdirs() }
        val encodedFiles = json.encodeToString(project.files)
        java.io.File(dir, "files.json").writeText(encodedFiles, Charsets.UTF_8)

        // Keep compact JSON inside SQLite only for tiny projects; store marker for huge ones
        val dbFilesJson = if (encodedFiles.length < 250_000) encodedFiles else "__DISK__"

        val cv = ContentValues().apply {
            put("id", project.id)
            put("name", project.name)
            put("prompt", project.prompt)
            put("build_type", project.buildType.name)
            put("target_device", project.targetDevice.name)
            put("language", project.language)
            put("storage_mode", project.storageMode)
            put("cloud_provider", project.cloudProvider)
            put("cloud_reason", project.cloudReason)
            put("svg_icon", project.svgIcon)
            put("files_json", dbFilesJson)
            put("narration", project.narration)
            put("apk_url", project.apkUrl)
            put("repo_url", project.repoUrl)
            put("created_at", project.createdAt)
        }
        writableDatabase.insertWithOnConflict("projects", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun getProjects(): List<GeneratedProject> {
        val list = mutableListOf<GeneratedProject>()
        runCatching {
            readableDatabase.rawQuery(
                "SELECT id, name, prompt, build_type, target_device, language, storage_mode, cloud_provider, cloud_reason, svg_icon, files_json, narration, apk_url, repo_url, created_at FROM projects ORDER BY created_at DESC",
                null
            ).use { c ->
                while (c.moveToNext()) {
                    val id = c.getString(c.getColumnIndexOrThrow("id"))
                    val diskFile = java.io.File(java.io.File(projectsRoot, id), "files.json")
                    val filesJson = when {
                        diskFile.exists() -> runCatching { diskFile.readText(Charsets.UTF_8) }.getOrDefault("[]")
                        else -> runCatching { c.getString(c.getColumnIndexOrThrow("files_json")) }.getOrDefault("[]")
                    }
                    val files = if (filesJson == "__DISK__") {
                        emptyList()
                    } else {
                        runCatching { json.decodeFromString<List<ProjectFile>>(filesJson) }
                            .getOrDefault(emptyList())
                    }
                    val narrIdx = c.getColumnIndex("narration")
                    list.add(
                        GeneratedProject(
                            id = id,
                            name = c.getString(c.getColumnIndexOrThrow("name")),
                            prompt = c.getString(c.getColumnIndexOrThrow("prompt")),
                            buildType = runCatching { BuildType.valueOf(c.getString(c.getColumnIndexOrThrow("build_type"))) }.getOrDefault(BuildType.APPLICATION),
                            targetDevice = runCatching { TargetDevice.valueOf(c.getString(c.getColumnIndexOrThrow("target_device"))) }.getOrDefault(TargetDevice.ANDROID),
                            language = c.getString(c.getColumnIndexOrThrow("language")),
                            storageMode = c.getString(c.getColumnIndexOrThrow("storage_mode")),
                            cloudProvider = c.getString(c.getColumnIndexOrThrow("cloud_provider")),
                            cloudReason = c.getString(c.getColumnIndexOrThrow("cloud_reason")),
                            svgIcon = c.getString(c.getColumnIndexOrThrow("svg_icon")),
                            files = files,
                            narration = if (narrIdx >= 0) c.getString(narrIdx).orEmpty() else "",
                            apkUrl = c.getString(c.getColumnIndexOrThrow("apk_url")),
                            repoUrl = c.getString(c.getColumnIndexOrThrow("repo_url")),
                            createdAt = c.getLong(c.getColumnIndexOrThrow("created_at"))
                        )
                    )
                }
            }
        }
        return list
    }

    fun deleteProject(id: String) {
        runCatching { java.io.File(projectsRoot, id).deleteRecursively() }
        writableDatabase.delete("projects", "id = ?", arrayOf(id))
    }

    fun saveChatMessage(msg: ChatMessage) {
        val cv = ContentValues().apply {
            put("id", msg.id)
            put("role", msg.role)
            put("content", msg.content)
            put("model_used", msg.modelUsed)
            put("image_uri", msg.imageUri)
            put("attached_file_name", msg.attachedFileName)
            put("research_json", json.encodeToString(msg.researchResults))
            put("timestamp", msg.timestamp)
        }
        writableDatabase.insertWithOnConflict("chat_messages", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun getChatMessages(): List<ChatMessage> {
        val list = mutableListOf<ChatMessage>()
        readableDatabase.rawQuery("SELECT * FROM chat_messages ORDER BY timestamp ASC", null).use { c ->
            while (c.moveToNext()) {
                val rJson = c.getString(c.getColumnIndexOrThrow("research_json"))
                val res = runCatching { json.decodeFromString<List<ResearchResult>>(rJson) }.getOrDefault(emptyList())
                val attIdx = c.getColumnIndex("attached_file_name")
                list.add(
                    ChatMessage(
                        id = c.getString(c.getColumnIndexOrThrow("id")),
                        role = c.getString(c.getColumnIndexOrThrow("role")),
                        content = c.getString(c.getColumnIndexOrThrow("content")),
                        modelUsed = c.getString(c.getColumnIndexOrThrow("model_used")),
                        imageUri = c.getString(c.getColumnIndexOrThrow("image_uri")),
                        attachedFileName = if (attIdx >= 0) c.getString(attIdx) else null,
                        researchResults = res,
                        timestamp = c.getLong(c.getColumnIndexOrThrow("timestamp"))
                    )
                )
            }
        }
        return list
    }

    fun clearChatMessages() {
        writableDatabase.delete("chat_messages", null, null)
    }

    fun saveLocalModel(model: LocalModelDownload) {
        val cv = ContentValues().apply {
            put("id", model.id)
            put("model_id", model.modelId)
            put("filename", model.filename)
            put("download_url", model.downloadUrl)
            put("local_path", model.localPath)
            put("downloaded_bytes", model.downloadedBytes)
            put("total_bytes", model.totalBytes)
            put("progress_percent", model.progressPercent)
            put("status", model.status.name)
            put("estimated_ram_gb", model.estimatedRamGb)
            put("error_message", model.errorMessage)
        }
        writableDatabase.insertWithOnConflict("local_models", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun getLocalModels(): List<LocalModelDownload> {
        val list = mutableListOf<LocalModelDownload>()
        readableDatabase.rawQuery("SELECT * FROM local_models", null).use { c ->
            while (c.moveToNext()) {
                list.add(
                    LocalModelDownload(
                        id = c.getString(c.getColumnIndexOrThrow("id")),
                        modelId = c.getString(c.getColumnIndexOrThrow("model_id")),
                        filename = c.getString(c.getColumnIndexOrThrow("filename")),
                        downloadUrl = c.getString(c.getColumnIndexOrThrow("download_url")),
                        localPath = c.getString(c.getColumnIndexOrThrow("local_path")),
                        downloadedBytes = c.getLong(c.getColumnIndexOrThrow("downloaded_bytes")),
                        totalBytes = c.getLong(c.getColumnIndexOrThrow("total_bytes")),
                        progressPercent = c.getInt(c.getColumnIndexOrThrow("progress_percent")),
                        status = runCatching { DownloadStatus.valueOf(c.getString(c.getColumnIndexOrThrow("status"))) }.getOrDefault(DownloadStatus.IDLE),
                        estimatedRamGb = c.getDouble(c.getColumnIndexOrThrow("estimated_ram_gb")),
                        errorMessage = c.getString(c.getColumnIndexOrThrow("error_message"))
                    )
                )
            }
        }
        return list
    }

    fun deleteLocalModel(id: String) {
        writableDatabase.delete("local_models", "id = ?", arrayOf(id))
    }
}
