<p align="center">
  <img src="brand/fry-pan-icon-512.png" width="128" alt="Fry Pan Logo" />
</p>

<h1 align="center">Fry Pan — AI App & Game Builder</h1>

<p align="center">
  Full-stack Android application (Kotlin + Jetpack Compose + Material 3) & Node.js/Express/SQLite backend API.<br/>
  Pure White background, Pure Black text & design system.
</p>

## Direct APK Download (GitHub)
- **Latest Release APK (v1.6.0):** `https://github.com/long-life-2004/Yes/releases/download/fry-pan-v1.6.0/FryPan-v1.6.0.apk`
- **Releases Page:** `https://github.com/long-life-2004/Yes/releases/latest`

## Key Features (v1.6.0)
- **Freepi AI Hub (`https://freepi.ai/models`)**: In-app **GitHub Device Code** & **Guest Trial** login (zero API key required!) with the verified 34-model catalog: **DeepSeek V4.1 Flash (FREE ∞)**, **Particle-1 (FREE ∞)**, **GLM 5.3 Flash (FREE ∞)**, **Free Daily** models, **GPT-6.3 Astra** (credits), and **Defense / Uncensored** models (credits, authorized security work). Bundled `free-pi-cli@0.6.41` in `backend/`. (Note: `Claude Fable 5.2` is not currently listed on `freepi.ai/models`.)
- **GitHub Plugin**: Browse & tap ANY of your GitHub repos (or create a brand-new repo from inside Fry Pan!), enable auto-build `.APK`, and automatically receive a real direct `.apk` Release download link on every build or upgrade.
- **7 AI Capabilities**: Advanced Reasoning mode, Programming & Coding, Function Calling / Tools, Web Search Agent, Python Execution (`POST /api/tools/python`), Structured JSON Output, and Fine-Tuning `.jsonl` dataset export (`Downloads/FryPan/frypan-finetune-dataset.jsonl`).
- **Hardened ZIP Export**: Safe entry normalization & deduplication in `exportProjectZip()`.
- **3-Mode Workspace**:
  - **Application Builder** & **Game Builder** with pre-build selection (`App` / `Game`, `Android` / `iOS` / `Both`, all languages & frameworks: Kotlin, Java, Jetpack Compose/XML, SDK/JDK/NDK, C++, Flutter/Dart, React Native, .NET MAUI, HTML/CSS/JS, TypeScript, GDScript/Godot, C#, Python, Swift, Objective-C, Native & custom).
  - **Coding AI Playground** with live HTML/JS/Canvas WebView preview & code editor.
  - **Normal AI Chat** with history, multimodal reference images, voice dictation, and live research citations.
- **Auto Folder Architecture**: Automatically creates `frontend/`, `api/`, `backend/`, `database/`, `assets/icon/`, `android/`, `ios/`, and `.github/workflows/build-apk.yml`.
- **Smart Local-First Storage Rule**: Runs on local on-device SQLite by default. **Only** pauses to ask before finishing when your prompt genuinely requires a Cloud Database or Hosting (Supabase, Firebase, PostgreSQL, or fallback to local storage).
- **1:1 SVG App Icon Generator**: Generates strict `512x512` (1:1) SVG app icons tailored to your prompt or custom logo instructions.
- **Bottom Composer**: Typing bar, **Microphone** (speech-to-text), **Reference Image Upload**, **Internet Research Toggle Icon** (Wikipedia, GitHub, Reddit, Stack Overflow, OpenAlex Research Papers, IMDb, NVD CVE Security, Hacker News, ResearchGate, Pinterest, OWASP), and **Send**.
- **Top Bar**: Left **3-line Menu**, Center **AI Model / Together AI Selector** (orchestrates all connected models simultaneously), Right **Settings**.
- **Multi-Provider AI Settings**: Gemini, OpenRouter, ChatGPT, Grok, DeepSeek, Kimi, Claude, Qwen (with **auto-detection from pasted API key**, multi-key support, custom OpenAI-compatible endpoints, and encrypted Keystore storage).
- **Direct Hugging Face Model Hub**: Search & download models right inside Fry Pan with **live file size, storage, RAM estimate, % progress bar**, and **Android Notification Bar controls** (**Pause / Resume / Stop → resets to 0%**).
- **System Prompt Editor**: Supports up to **10,000 words** with live word counter and quick presets.
- **Exports**: Download full project source code as `.zip`, export 1:1 `.svg` icon, and trigger real `.apk` builds via GitHub Actions.

## Backend API Setup (`backend/`)
```bash
cd backend
npm install
npm test
npm start
```
Runs on `http://0.0.0.0:8787` with local SQLite persistence (`node:sqlite`).

## Android Project (`android/`)
Built automatically via `.github/workflows/build-apk.yml` using JDK 17, Android SDK 35, and Gradle 8.10.2.
