package com.frypan.app.data.model

import kotlinx.serialization.Serializable

@Serializable
enum class AppScreen {
    BUILDER,
    PLAYGROUND,
    CHAT,
    PROJECTS,
    DOWNLOADS,
    FREEPI,
    GITHUB_PLUGIN,
    SETTINGS
}

@Serializable
enum class BuildType(val label: String) {
    APPLICATION("Application"),
    GAME("Game")
}

@Serializable
enum class TargetDevice(val label: String) {
    ANDROID("Android"),
    IOS("iOS"),
    BOTH("Android & iOS")
}

@Serializable
enum class ProviderType(
    val displayName: String,
    val defaultModel: String,
    val endpointUrl: String,
    val modelsUrl: String,
    val keyHint: String
) {
    GEMINI(
        displayName = "Gemini",
        defaultModel = "gemini-2.5-flash",
        endpointUrl = "https://generativelanguage.googleapis.com/v1beta",
        modelsUrl = "https://generativelanguage.googleapis.com/v1beta/models",
        keyHint = "AIza..."
    ),
    OPENROUTER(
        displayName = "OpenRouter",
        defaultModel = "openai/gpt-4o-mini",
        endpointUrl = "https://openrouter.ai/api/v1/chat/completions",
        modelsUrl = "https://openrouter.ai/api/v1/models",
        keyHint = "sk-or-v1-..."
    ),
    OPENAI(
        displayName = "ChatGPT",
        defaultModel = "gpt-4o-mini",
        endpointUrl = "https://api.openai.com/v1/chat/completions",
        modelsUrl = "https://api.openai.com/v1/models",
        keyHint = "sk-proj-..."
    ),
    GROK(
        displayName = "Grok",
        defaultModel = "grok-3-mini",
        endpointUrl = "https://api.x.ai/v1/chat/completions",
        modelsUrl = "https://api.x.ai/v1/models",
        keyHint = "xai-..."
    ),
    DEEPSEEK(
        displayName = "DeepSeek",
        defaultModel = "deepseek-chat",
        endpointUrl = "https://api.deepseek.com/chat/completions",
        modelsUrl = "https://api.deepseek.com/models",
        keyHint = "sk-..."
    ),
    KIMI(
        displayName = "Kimi",
        defaultModel = "moonshot-v1-32k",
        endpointUrl = "https://api.moonshot.ai/v1/chat/completions",
        modelsUrl = "https://api.moonshot.ai/v1/models",
        keyHint = "sk-..."
    ),
    CLAUDE(
        displayName = "Claude",
        defaultModel = "claude-3-7-sonnet-latest",
        endpointUrl = "https://api.anthropic.com/v1/messages",
        modelsUrl = "https://api.anthropic.com/v1/models",
        keyHint = "sk-ant-..."
    ),
    QWEN(
        displayName = "Qwen",
        defaultModel = "qwen-plus",
        endpointUrl = "https://dashscope-intl.aliyuncs.com/compatible-mode/v1/chat/completions",
        modelsUrl = "https://dashscope-intl.aliyuncs.com/compatible-mode/v1/models",
        keyHint = "sk-..."
    ),
    FREEPI(
        displayName = "Freepi (Free + Credits)",
        defaultModel = "deepseek-v4.1-flash",
        endpointUrl = "https://api.freepi.ai/v1/chat/completions",
        modelsUrl = "https://api.freepi.ai/v1/models",
        keyHint = "Sign in via Freepi Hub (no key!)"
    ),
    CUSTOM(
        displayName = "Custom Endpoint",
        defaultModel = "custom-model",
        endpointUrl = "",
        modelsUrl = "",
        keyHint = "Optional Bearer token"
    )
}

@Serializable
data class FreepiModelInfo(
    val id: String,
    val name: String,
    val provider: String,
    val tier: String, // "free_unlimited", "free_daily", "credits", "defense"
    val contextLabel: String = "",
    val capabilities: String = "",
    val multiplier: String = ""
)

@Serializable
data class GithubRepoInfo(
    val fullName: String,
    val name: String,
    val owner: String,
    val isPrivate: Boolean,
    val defaultBranch: String = "main",
    val htmlUrl: String = ""
)

@Serializable
data class ApiKeyEntry(
    val id: String,
    val label: String,
    val provider: ProviderType,
    val apiKey: String,
    val model: String,
    val customEndpointUrl: String = "",
    val availableModels: List<String> = emptyList(),
    val enabled: Boolean = true
)

@Serializable
data class ResearchResult(
    val site: String,
    val category: String,
    val title: String,
    val url: String,
    val snippet: String
)

@Serializable
data class AttachedFile(
    val name: String,
    val mimeType: String,
    val kind: String, // "image", "zip", "apk", "code", "text", "binary"
    val sizeBytes: Long = 0L,
    val summary: String = "",
    val textContent: String = "",
    val imageBase64: String? = null,
    val extractedFiles: List<ProjectFile> = emptyList()
)

@Serializable
data class ChatMessage(
    val id: String,
    val role: String, // "user" or "assistant"
    val content: String,
    val modelUsed: String = "",
    val imageUri: String? = null,
    val attachedFileName: String? = null,
    val researchResults: List<ResearchResult> = emptyList(),
    val timestamp: Long = System.currentTimeMillis()
)

@Serializable
data class ProjectFile(
    val path: String,
    val language: String,
    val content: String
)

enum class BuildStepState {
    PENDING,
    ACTIVE,
    RETRYING,
    FIXED,
    DONE,
    FAILED
}

data class BuildStepInfo(
    val index: Int,
    val title: String,
    val detail: String = "",
    val state: BuildStepState = BuildStepState.PENDING
)

@Serializable
data class GeneratedProject(
    val id: String,
    val name: String,
    val prompt: String,
    val buildType: BuildType,
    val targetDevice: TargetDevice,
    val language: String,
    val storageMode: String, // "local" or "cloud"
    val cloudProvider: String? = null,
    val cloudReason: String? = null,
    val svgIcon: String,
    val files: List<ProjectFile>,
    val narration: String = "",
    val apkUrl: String? = null,
    val repoUrl: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

data class CloudAnalysis(
    val requiresCloud: Boolean,
    val reasons: List<String>,
    val options: List<CloudOption>
)

data class CloudOption(
    val id: String,
    val label: String,
    val description: String
)

data class PendingBuildRequest(
    val projectName: String,
    val prompt: String,
    val buildType: BuildType,
    val targetDevice: TargetDevice,
    val customLogoPrompt: String,
    val attachment: AttachedFile?,
    val useResearch: Boolean,
    val analysis: CloudAnalysis
)

data class HuggingFaceFile(
    val filename: String,
    val sizeBytes: Long,
    val sizeLabel: String,
    val estimatedRamGb: Double,
    val downloadUrl: String
)

data class HuggingFaceModel(
    val id: String,
    val author: String,
    val downloads: Long,
    val likes: Long,
    val pipelineTag: String,
    val estimatedStorageLabel: String,
    val estimatedStorageBytes: Long,
    val estimatedRamGb: Double,
    val files: List<HuggingFaceFile>
)

enum class DownloadStatus {
    IDLE,
    DOWNLOADING,
    PAUSED,
    COMPLETED,
    STOPPED,
    ERROR
}

@Serializable
data class LocalModelDownload(
    val id: String,
    val modelId: String,
    val filename: String,
    val downloadUrl: String,
    val localPath: String,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val progressPercent: Int = 0,
    val status: DownloadStatus = DownloadStatus.IDLE,
    val estimatedRamGb: Double = 0.0,
    val errorMessage: String? = null
)

@Serializable
data class SelectedModelRef(
    val mode: String = "smart_local", // "together", "smart_local", "api", "local_hf"
    val entryId: String = "",
    val modelName: String = "",
    val label: String = "Fry Pan Core"
)
