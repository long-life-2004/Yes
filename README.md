<p align="center">
  <img src="brand/fry-pan-icon-512.png" width="128" alt="Fry Pan Logo" />
</p>

<h1 align="center">Fry Pan — AI App & Game Builder</h1>

<p align="center">
  Full-stack Android application (Kotlin + Jetpack Compose + Material 3) & Node.js/Express/SQLite backend API.<br/>
  Pure White background, Pure Black text & design system.
</p>

## Direct APK Download (GitHub)
- **Latest Release APK (v1.7.0):** `https://github.com/long-life-2004/Yes/releases/download/fry-pan-v1.7.0/FryPan-v1.7.0.apk`
- **Releases Page:** `https://github.com/long-life-2004/Yes/releases/latest`

## Key Features (v1.7.0)
- **Solid Black Pan + White `</>` Logo**: Clean upright 1:1 zero-text icon.
- **Fixed App Icon & Live Preview**: Base64 `<img>` SVG renderer (fixes Samsung OneUI blank icon boxes), live `window.FryPanNative` hardware bridge (`setTorch`, `vibrate`, `toast`, `copyText`), runtime Camera/Mic/GPS permissions, JS Error Console badge, Reload button, and Full-Screen Preview.
- **Inline Chat Live Preview**: Test HTML pages and 1:1 SVGs directly inside AI Chat replies.
- **Persistent Prompt Card + `Terminal` Tab**: Sent prompts stay visible in Builder; built-in `Terminal` runs local project checks (`check`, `files`), Python (`POST /api/tools/python`), and safe backend shell commands (`POST /api/tools/terminal`).
- **Fixed Freepi Protocol + GitHub Plugin Pull/Push**: Exact `free-pi-cli@0.6.41` `poll_secret`/`consent_version` auth flow, 1-Tap GitHub token helper, repo Pull/Import, and auto-build `.APK` releases.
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
