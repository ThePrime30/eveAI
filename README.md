# eveAI

**eveAI: AI chat for Android with your own API keys.**

**Website:** https://theprime30.github.io/eveAI/ · [Download the latest APK](https://github.com/ThePrime30/eveAI/releases/latest) · Instagram [@_vexo69](https://www.instagram.com/_vexo69/) · X [@xos71](https://x.com/xos71) · Email xos71@hotmail.com

**Topics:** `android` `ai` `chatgpt` `claude` `gemini` `llm` `byok` `open-source` `kotlin` `jetpack-compose`

## Overview

eveAI is an AI chat app for Android 8.0 and newer that uses **your own API keys**. It talks directly to OpenAI, Anthropic (Claude), Google Gemini, OpenRouter, DeepSeek, Groq, Mistral and xAI (Grok), or to any OpenAI-compatible server such as Ollama or LM Studio.

There is no eveAI account and no eveAI server: messages go straight from your phone to the provider you choose, and your chats and keys stay on the phone.

It is written in Kotlin with Jetpack Compose (Material 3) and is free and open source under GPL-3.0.

## Screenshots

<!-- Put screenshots in docs/screenshots/ and reference them here, e.g.
<img src="docs/screenshots/home.png" width="240" alt="Home screen"> -->
_Screenshots coming soon._

## How it works

### Providers

- Each provider has a built-in API address and default model: OpenAI (`gpt-4o-mini`), Anthropic (`claude-sonnet-4-5`), Gemini via its OpenAI-compatible endpoint (`gemini-2.5-flash`), OpenRouter, DeepSeek, Groq, Mistral, xAI, and **Custom** for any OpenAI-compatible server (default `http://localhost:11434/v1`, the Ollama address; no key needed).
- OpenAI-compatible providers use `POST /chat/completions` with an `Authorization: Bearer` key; Anthropic uses `POST /messages` with `x-api-key` and `anthropic-version`. OpenRouter also receives the app name and the project's GitHub URL as attribution headers.
- **Choose model** fetches the provider's `/models` list, which you can search, or you can type any model ID.

### Chatting

- Replies are streamed (Server-Sent Events) and appear as they are written; if a server ignores streaming, the full reply is shown when it arrives.
- The whole conversation, with the chat's system prompt, is sent with each message. Temperature comes from Settings; for Anthropic it is limited to 0–1 with up to 8,192 output tokens, and it is left out for OpenAI reasoning models (o1, o3, o4, gpt-5) that do not accept it.
- **Stop** cancels the request immediately and keeps the text received so far; **Retry** runs the model again on the conversation after an error or a stop.
- Replies are rendered as Markdown (with tables, strikethrough and links) by Markwon, and each message can be copied.

### Storage

- Chats are stored in a local Room (SQLite) database. Each chat remembers its provider, model and system prompt; its title comes from the first line of your first message and can be renamed.
- API keys and settings are stored in EncryptedSharedPreferences (AES-256, with the key held in the Android Keystore). If the phone's keystore is broken, eveAI falls back to the app's private storage so it keeps working.
- App backup is disabled, so chats and keys are not copied to cloud backups.

## Features

### Providers and models

- OpenAI, Anthropic (Claude), Google Gemini, OpenRouter, DeepSeek, Groq, Mistral, xAI (Grok)
- Custom OpenAI-compatible server (Ollama, LM Studio and others), plain HTTP allowed for local servers
- Fetch and search each provider's model list, or type a model ID

### Chat

- Streaming replies with Stop and Retry
- Markdown rendering with tables, strikethrough and links
- Copy any message
- Per-chat system prompt and a default system prompt
- Temperature setting
- Chat list with rename and delete

### Privacy and settings

- Keys encrypted on the device and sent only to the provider in use
- Light, dark or system theme and Material You colours (Android 12+)
- App language: English, Bengali, Hindi, Arabic, Spanish, French, Indonesian, Chinese (per-app language)
- Built-in update checker with signature-verified installs

## Requirements and permissions

- Android 8.0 (API 26) or newer

### Permissions

| Permission | Why |
|---|---|
| Internet | Send your messages to the AI provider you chose, and check for updates. |
| Network state | Run the daily update check only when a network is available. |
| Request install packages | Install an eveAI update after you tap Update now and confirm. |

## Install

1. Open the [latest release](https://github.com/ThePrime30/eveAI/releases/latest) on GitHub.
2. Under **Assets**, download `eveAI-v1.1.apk`.
3. Open the file on your phone. If Android asks, allow your browser or file manager to install apps.
4. Open eveAI. Later versions arrive through the built-in update checker.

## Updates

- Once a day, when the app starts and a network is available, it makes one unauthenticated request to `api.github.com/repos/ThePrime30/eveAI/releases/latest`. You can turn this off in Settings (**Auto-check for updates**) and check by hand with **Check for updates**.
- If the release is newer than the installed version, a dialog shows the version and the release notes with **Update now**, **Later** and **Skip this version**.
- **Update now** downloads the release's `.apk` with a progress bar. Before anything is installed, the app reads the downloaded file's signing certificate and compares it with its own. A file signed with any other key is deleted and refused.
- The verified APK is handed to Android's package installer. If Android asks, allow **Install unknown apps** for the app; when you come back, the installation continues. Your data is kept.
- Offline, or when GitHub limits requests, the automatic check stays silent and tries again on a later launch.

### Publishing a release (maintainers)

Tag releases `vX.Y.Z`, attach the signed `.apk` as a release asset, and optionally add these lines to the release notes:

- `versionCode: N`: a rebuilt release with the same version name counts as newer.
- `[critical]`: the update dialog cannot be dismissed.
- `min-supported: X.Y.Z`: installs older than X.Y.Z must update; newer installs may skip.

## Privacy

eveAI has **no analytics, no advertising SDK, no account and no eveAI server**. It does not collect your data.

Your chats are stored only on your phone; your API keys are stored encrypted on your phone.

eveAI connects only to:

- The AI provider you use (or your own server), which receives your messages, the system prompt and your key for that provider. That provider's own privacy policy applies.
- `api.github.com` once a day for the update check (can be turned off), and GitHub for the APK when you tap Update now.

## FAQ

**Do I need to pay for eveAI?**  
No. eveAI is free. You pay your AI provider for API usage under your own account (some providers have free tiers).

**Where do I get an API key?**  
From your provider's developer console (for example OpenAI, Anthropic, Google AI Studio or OpenRouter). Paste it in Settings › API keys.

**Can I use a local model?**  
Yes. Run an OpenAI-compatible server such as Ollama or LM Studio and set the Custom provider's base URL (for a server on your computer use its LAN address, for example `http://192.168.x.x:11434/v1`).

**Is a key built into the app?**  
No. The source and the APK contain no API keys. You enter your own.

**Where are my chats stored?**  
Only in the app's local database on your phone.

**Why does a model fail with an error?**  
The provider's error message is shown as received (for example an invalid key, an unknown model or exhausted credit). Tap Retry after fixing it.

**Is eveAI on the Play Store?**  
No. Official builds are on GitHub Releases.

## Building from source

Requirements: JDK 17 and the Android SDK (platform 35). The Gradle wrapper downloads Gradle 8.11.1.

```sh
git clone https://github.com/ThePrime30/eveAI.git
cd eveAI
./gradlew assembleDebug            # debug APK in app/build/outputs/apk/debug/
./gradlew testDebugUnitTest        # JVM unit tests
./gradlew lintRelease              # Android lint (NewApi is an error)
./gradlew assembleRelease          # release APK (unsigned unless you add your own key)
```

**Release signing keys are private and are not in this repository.** An APK you build is signed with your own key
(or the debug key), so it cannot update an official install: uninstall the official app first. To sign release builds
with your own key, create `keystore.properties` in the project root (it is git-ignored):

```properties
storeFile=/absolute/path/to/your-release.jks
storePassword=...
keyAlias=...
keyPassword=...
```

or set `SIGNING_STORE_FILE`, `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS` and `SIGNING_KEY_PASSWORD`.
Without them, `assembleRelease` produces an unsigned APK.

On aarch64 Linux hosts, set `android.aapt2FromMavenOverride` to an arm64 `aapt2` in `~/.gradle/gradle.properties`.
GitHub Actions (`.github/workflows/build.yml`) runs the unit tests and builds a debug APK on every push.
Strings for all 8 languages are generated by `tools/gen_strings.py`.

## Contact

- Instagram: [@_vexo69](https://www.instagram.com/_vexo69/) for questions, feedback and bug reports
- X: [@xos71](https://x.com/xos71)
- Email: [xos71@hotmail.com](mailto:xos71@hotmail.com)
- Bug reports and feature requests: [GitHub Issues](https://github.com/ThePrime30/eveAI/issues)
- Website (source in `docs/`): https://theprime30.github.io/eveAI/

## License

eveAI is free software: you can redistribute it and/or modify it under the terms of the GNU General Public License v3.0 as published by the Free Software Foundation. See [LICENSE](LICENSE). Copyright © 2026 ThePrime30.
