# eveAI

**eveAI: free AI answers from open-weight models, with live web sources.**

**Website:** https://theprime30.github.io/eveAI/ · [Download the latest APK](https://github.com/ThePrime30/eveAI/releases/latest) · Instagram [@_vexo69](https://www.instagram.com/_vexo69/) · X [@xos71](https://x.com/xos71) · Email xos71@hotmail.com

**Topics:** `android` `ai` `llm` `open-weight` `gemma` `web-search` `bangla` `open-source` `kotlin` `jetpack-compose`

## Overview

eveAI version 2 is a free AI assistant for Android 8.0 and newer. Ask anything in English or Bangla: eveAI searches
the web, answers with a free open-weight model (Gemma 4, gpt-oss, GLM, Nemotron) and shows numbered sources you can
tap. There is no account, nothing to pay and **no API key to enter**: the keys live only on the eveAI server.

It is written in Kotlin with Jetpack Compose (Material 3) and is free and open source under GPL-3.0.

## Screenshots

<!-- Put screenshots in docs/screenshots/ and reference them here, e.g.
<img src="docs/screenshots/home.png" width="240" alt="Home screen"> -->
_Screenshots coming soon._

## How it works

```
phone ──question──▶ eveAI server (Cloudflare Worker) ──▶ web search (Tavily / Brave): top 5 snippets
                                                     └─▶ open-weight model (Gemma 4 on Google's Gemini API,
                                                         Cloudflare Workers AI, OpenRouter or Groq)
      ◀── answer streamed word by word, with numbered sources
```

- The server (source in `worker/`, see its README) holds every API key as a Cloudflare secret, picks the first free
  model that is available, and streams the answer back. The app only knows the server's address, set at build time.
- **Web** switch under the message box: on, the answer is based on live web results and cites them as [1], [2]…
  (tap a number or a source chip to open the page); off, the model answers alone, which is quicker.
- **Model picker** (tap the model name at the top): Auto picks the best free model available; you can also choose one.
- Answers follow the language you write in, or always English / Bangla (Settings › Answer language).
- Copy or Share an answer together with its source list.

## Features

- Streaming answers with Stop and Try again
- Live web search with source chips and tappable citations
- Free open-weight models, Auto or your choice
- English and Bangla answers; app in English, Bengali, Hindi, Arabic, Spanish, French, Indonesian, Chinese
- Copy and Share, Markdown with tables
- Chat history on the phone only, with rename, delete and Delete all chats
- Light, dark or system theme and Material You colours (Android 12+)
- Built-in update checker with signature-verified installs

## Requirements and permissions

- Android 8.0 (API 26) or newer, internet connection
- **Internet:** send your question to the eveAI server, and check for updates.
- **Network state:** run the daily update check only when a network is available.
- **Request install packages:** install an eveAI update after you tap Update now and confirm.

## Install

1. Open the [latest release](https://github.com/ThePrime30/eveAI/releases/latest) on GitHub.
2. Under **Assets**, download `eveAI-version-2.apk`.
3. Open the file on your phone. If Android asks, allow your browser or file manager to install apps.
4. Open eveAI and read the privacy notice. Later versions arrive through the built-in update checker.

Updating from eveAI 1.x keeps your chats. The API keys and provider settings that 1.x stored are deleted on first start, because version 2 no longer uses them.

## Privacy

eveAI has **no analytics, no advertising SDK and no account**.

- Your chats are stored only on your phone (app backup is off).
- To answer, your question and the last messages of the chat go to the eveAI server (Cloudflare). The server keeps
  no logs and stores nothing; rate limits use a hashed random install ID, not your identity.
- The server sends the question to a web search service (Tavily or Brave) and to the model provider. **On its free
  tier, Google (Gemini API) may use questions and answers to improve its products, and people may review them.**
  Don't share passwords, health or money details, or anything private. Users in the EEA, Switzerland and the UK are
  never sent to Google's free tier.
- eveAI is for people aged 18 and over. Answers can be wrong; check the sources.
- `api.github.com` once a day for the update check (can be turned off), and GitHub for the APK when you tap Update now.

## FAQ

**Is eveAI free?**  
Yes. It uses free tiers of open-weight model and search services. When they are busy, eveAI asks you to wait a minute.

**Do I need an API key?**  
No. The app contains no keys and never asks for one.

**Why is web search sometimes skipped?**  
Free search is limited. When it is unavailable or you have searched a lot in one minute, eveAI says so and answers
from the model alone.

**Where are my chats stored?**  
Only in the app's local database on your phone.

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
./gradlew assembleRelease -PeveEndpoint=https://eveai.<you>.workers.dev   # release APK (unsigned unless you add your own key)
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
Without `-PeveEndpoint` the app is built with a placeholder server address and shows "no eveAI server address yet".
Deploy the server first: see `worker/README.md`.

## Contact

- Instagram: [@_vexo69](https://www.instagram.com/_vexo69/) for questions, feedback and bug reports
- X: [@xos71](https://x.com/xos71)
- Email: [xos71@hotmail.com](mailto:xos71@hotmail.com)
- Bug reports and feature requests: [GitHub Issues](https://github.com/ThePrime30/eveAI/issues)
- Website (source in `docs/`): https://theprime30.github.io/eveAI/

## License

eveAI is free software: you can redistribute it and/or modify it under the terms of the GNU General Public License v3.0 as published by the Free Software Foundation. See [LICENSE](LICENSE). Copyright © 2026 ThePrime30.
