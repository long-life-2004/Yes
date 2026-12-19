package com.frypan.app.data.model

import kotlinx.serialization.Serializable

@Serializable
enum class AppScreen {
    BUILDER,
    PLAYGROUND,
    CHAT,
    PROJECTS,
    DOWNLOADS,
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

data class LanguageSpec(
    val id: String,
    val name: String,
    val category: String,
    val targets: Set<TargetDevice>,
    val types: Set<BuildType>
)

@Serializable
enum class ProviderType(
    val displayName: String,
    val defaultModel: String,
    val suggestedModels: List<String>,
    val endpointUrl: String,
    val keyHint: String
) {
    GEMINI(
        displayName = "Gemini",
        defaultModel = "gemini-2.5-flash",
        suggestedModels = listOf("gemini-2.5-flash", "gemini-2.5-pro", "gemini-2.0-flash"),
        endpointUrl = "https://generativelanguage.googleapis.com/v1beta",
        keyHint = "AIza..."
    ),
    OPENROUTER(
        displayName = "OpenRouter",
        defaultModel = "anthropic/claude-3.7-sonnet",
        suggestedModels = listOf(
            "anthropic/claude-3.7-sonnet",
            "openai/gpt-4o",
            "deepseek/deepseek-r1",
            "qwen/qwen-2.5-coder-32b-instruct",
            "google/gemini-2.5-flash"
        ),
        endpointUrl = "https://openrouter.ai/api/v1/chat/completions",
        keyHint = "sk-or-v1-..."
    ),
    OPENAI(
        displayName = "ChatGPT",
        defaultModel = "gpt-4o-mini",
        suggestedModels = listOf("gpt-4o", "gpt-4o-mini", "o3-mini", "gpt-4.1"),
        endpointUrl = "https://api.openai.com/v1/chat/completions",
        keyHint = "sk-proj-..."
    ),
    GROK(
        displayName = "Grok",
        defaultModel = "grok-3-mini",
        suggestedModels = listOf("grok-3", "grok-3-mini", "grok-2-latest"),
        endpointUrl = "https://api.x.ai/v1/chat/completions",
        keyHint = "xai-..."
    ),
    DEEPSEEK(
        displayName = "DeepSeek",
        defaultModel = "deepseek-chat",
        suggestedModels = listOf("deepseek-chat", "deepseek-reasoner"),
        endpointUrl = "https://api.deepseek.com/chat/completions",
        keyHint = "sk-..."
    ),
    KIMI(
        displayName = "Kimi",
        defaultModel = "moonshot-v1-32k",
        suggestedModels = listOf("moonshot-v1-8k", "moonshot-v1-32k", "moonshot-v1-128k"),
        endpointUrl = "https://api.moonshot.ai/v1/chat/completions",
        keyHint = "sk-..."
    ),
    CLAUDE(
        displayName = "Claude",
        defaultModel = "claude-3-7-sonnet-latest",
        suggestedModels = listOf("claude-3-7-sonnet-latest", "claude-3-5-sonnet-latest", "claude-3-5-haiku-latest"),
        endpointUrl = "https://api.anthropic.com/v1/messages",
        keyHint = "sk-ant-..."
    ),
    QWEN(
        displayName = "Qwen",
        defaultModel = "qwen-plus",
        suggestedModels = listOf("qwen-max", "qwen-plus", "qwen-coder-plus", "qwen-turbo"),
        endpointUrl = "https://dashscope-intl.aliyuncs.com/compatible-mode/v1/chat/completions",
        keyHint = "sk-..."
    ),
    CUSTOM(
        displayName = "Custom Endpoint",
        defaultModel = "custom-model",
        suggestedModels = listOf("custom-model"),
        endpointUrl = "",
        keyHint = "Optional Bearer token"
    )
}

@Serializable
data class ApiKeyEntry(
    val id: String,
    val label: String,
    val provider: ProviderType,
    val apiKey: String,
    val model: String,
    val customEndpointUrl: String = "",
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
data class ChatMessage(
    val id: String,
    val role: String, // "user" or "assistant"
    val content: String,
    val modelUsed: String = "",
    val imageUri: String? = null,
    val researchResults: List<ResearchResult> = emptyList(),
    val timestamp: Long = System.currentTimeMillis()
)

@Serializable
data class ProjectFile(
    val path: String,
    val language: String,
    val content: String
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
    val language: String,
    val customLogoPrompt: String,
    val imageBase64: String?,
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
    val label: String = "Fry Pan Core (Local)"
)

object LanguageCatalog {
    val all: List<LanguageSpec> = listOf(
        LanguageSpec("kotlin", "Kotlin (Jetpack Compose)", "Android", setOf(TargetDevice.ANDROID), setOf(BuildType.APPLICATION, BuildType.GAME)),
        LanguageSpec("java", "Java (Android SDK)", "Android", setOf(TargetDevice.ANDROID), setOf(BuildType.APPLICATION, BuildType.GAME)),
        LanguageSpec("jetpack-ui", "Jetpack UI / Android Studio XML", "Android", setOf(TargetDevice.ANDROID), setOf(BuildType.APPLICATION)),
        LanguageSpec("sdk-jdk-ndk", "SDK / JDK / NDK Native", "Android", setOf(TargetDevice.ANDROID), setOf(BuildType.APPLICATION, BuildType.GAME)),
        LanguageSpec("flutter", "Flutter (Dart)", "Cross-Platform", setOf(TargetDevice.ANDROID, TargetDevice.IOS, TargetDevice.BOTH), setOf(BuildType.APPLICATION, BuildType.GAME)),
        LanguageSpec("react-native", "React Native (JS/TS)", "Cross-Platform", setOf(TargetDevice.ANDROID, TargetDevice.IOS, TargetDevice.BOTH), setOf(BuildType.APPLICATION)),
        LanguageSpec("maui", ".NET MAUI (C#)", "Cross-Platform", setOf(TargetDevice.ANDROID, TargetDevice.IOS, TargetDevice.BOTH), setOf(BuildType.APPLICATION)),
        LanguageSpec("html-css-js", "HTML / CSS / JS", "Web & Hybrid", setOf(TargetDevice.ANDROID, TargetDevice.IOS, TargetDevice.BOTH), setOf(BuildType.APPLICATION, BuildType.GAME)),
        LanguageSpec("typescript", "TypeScript", "Web & Hybrid", setOf(TargetDevice.ANDROID, TargetDevice.IOS, TargetDevice.BOTH), setOf(BuildType.APPLICATION, BuildType.GAME)),
        LanguageSpec("native", "Native (Kotlin + Swift)", "Cross-Platform", setOf(TargetDevice.BOTH), setOf(BuildType.APPLICATION, BuildType.GAME)),
        LanguageSpec("swift", "Swift / SwiftUI", "iOS", setOf(TargetDevice.IOS), setOf(BuildType.APPLICATION, BuildType.GAME)),
        LanguageSpec("objc", "Objective-C", "iOS", setOf(TargetDevice.IOS), setOf(BuildType.APPLICATION)),
        LanguageSpec("cpp", "C++ (NDK / Engine)", "Systems & Game", setOf(TargetDevice.ANDROID, TargetDevice.IOS, TargetDevice.BOTH), setOf(BuildType.APPLICATION, BuildType.GAME)),
        LanguageSpec("gdscript", "GDScript (Godot)", "Game", setOf(TargetDevice.ANDROID, TargetDevice.IOS, TargetDevice.BOTH), setOf(BuildType.GAME)),
        LanguageSpec("csharp", "C# (Unity / Godot)", "Game & App", setOf(TargetDevice.ANDROID, TargetDevice.IOS, TargetDevice.BOTH), setOf(BuildType.APPLICATION, BuildType.GAME)),
        LanguageSpec("python", "Python (Kivy / Pygame / API)", "Backend & Game", setOf(TargetDevice.ANDROID, TargetDevice.IOS, TargetDevice.BOTH), setOf(BuildType.APPLICATION, BuildType.GAME))
    )

    fun filterFor(buildType: BuildType, targetDevice: TargetDevice): List<LanguageSpec> =
        all.filter { buildType in it.types && targetDevice in it.targets }
}
