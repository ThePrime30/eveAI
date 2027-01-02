# NymAsk

> **eveAI is now NymAsk.** Same app, same package and signing key: it installs as an update and keeps your chats.

**NymAsk: free AI answers from open-weight models, with live web sources.**

**NymAsk** (Free AI, No API key needed). Nothing to set up.

**Website:** https://llc71.github.io/NymAsk/ · [Download NymAsk 2.1](https://github.com/llc71/NymAsk/releases/download/v2.1/NymAsk-v2.1.apk) · Instagram [@_vexo69](https://www.instagram.com/_vexo69/) · X [@xos71](https://x.com/xos71) · Email xos71@hotmail.com

**Topics:** `android` `ai` `llm` `open-weight` `gemma` `web-search` `open-source` `kotlin` `jetpack-compose`

## Overview

NymAsk is a free AI assistant for Android 8.0 and newer. Ask anything: NymAsk searches
the web, answers with a free open-weight model on Cloudflare Workers AI (Gemma-SEA-LION 27B, Gemma 4 26B, Llama 4 Scout) and
shows numbered sources you can tap. There is no account, nothing to pay and **no API key to enter**: the keys live
only on the NymAsk server. You can also send a photo and ask about it, like a math problem to solve.

NymAsk is a free service with fair-use limits: up to 8 messages a minute per phone, and web search is limited
(free search quota). When the search quota is used up, NymAsk says so and answers without search.

It is written in Kotlin with Jetpack Compose (Material 3) and is free and open source under GPL-3.0.

## Screenshots

<!-- Put screenshots in docs/screenshots/ and reference them here, e.g.
<img src="docs/screenshots/home.png" width="240" alt="Home screen"> -->
_Screenshots coming soon._

## How it works

```
phone ──question──▶ NymAsk server (Cloudflare Worker) ──▶ web search (Tavily): top 5 snippets
                                                     └─▶ open-weight model on Cloudflare Workers AI
                                                         (optional fallbacks: Gemini API, OpenRouter, Groq)
      ◀── answer streamed word by word, with numbered sources
```

- The server (source in `worker/`, see its README) holds every API key as a Cloudflare secret, picks the first free
  model that is available, and streams the answer back. The app only knows the server's address, set at build time.
- **Web** switch under the message box: on, the answer is based on live web results and cites them as [1], [2]…
  (tap a number or a source chip to open the page); off, the model answers alone, which is quicker.
- **Model picker** (tap the model name at the top): Auto picks the best free model available; you can also choose one.
- Answers follow the language you write in, or a fixed answer language you pick (Settings › Answer language).
- Copy or Share an answer together with its source list.
- **Photo button** in the message box: send a photo from the gallery or camera and ask about it, e.g. solve the math
  in a picture. A photo question skips web search and goes to a vision model.

## Features

- Streaming answers with Stop and Try again
- Live web search with source chips and tappable citations
- Send a photo (gallery or camera) and ask about it, e.g. solve math from a picture
- Free open-weight models, Auto or your choice
- Answers in the language you write in; app interface available in several languages
- Copy and Share, Markdown with tables
- Chat history on the phone only, with rename, delete and Delete all chats
- Appearance: System, Light or Dark theme, accent colors, AMOLED black, glass style and corner radius; Material You colours (Android 12+)
- Contact links in Settings (X, Instagram, email)
- Built-in update checker with signature-verified installs

## Requirements and permissions

- Android 8.0 (API 26) or newer, internet connection
- **Internet:** send your question to the NymAsk server, and check for updates.
- **Network state:** run the daily update check only when a network is available.
- **Request install packages:** install a NymAsk update after you tap Update now and confirm.

## Install

1. Download [`NymAsk-v2.1.apk`](https://github.com/llc71/NymAsk/releases/download/v2.1/NymAsk-v2.1.apk)
   (or open the [latest release](https://github.com/llc71/NymAsk/releases/latest) and pick it under **Assets**).
   SHA-256: `e28c6a7cac05f46de5adabfb19249762013b50e4f5954b7e3b76671e777e1dd0`
2. It installs as an update over eveAI v1.1 (API): same package and signing key.
3. Open the file on your phone. If Android asks, allow your browser or file manager to install apps.
4. Open NymAsk and read the privacy notice. Later versions arrive through the built-in update checker.

Updating from eveAI v1.1 (API) keeps your chats. The API keys and provider settings that 1.x stored are deleted on first start, because version 2 no longer uses them.

## Use NymAsk on the web

No Android phone? NymAsk also runs as a free web app in any modern browser:
**[llc71.github.io/NymAsk/app](https://llc71.github.io/NymAsk/app/)**. Same server, answers, web sources and
photo questions. No account, no API key, no ads, no analytics. Chats are saved only in your browser.

To use it like an app:

1. Open [llc71.github.io/NymAsk/app](https://llc71.github.io/NymAsk/app/) in your browser.
2. Choose **Add to Home Screen** or **Install app** from the browser's menu or share sheet.
3. Open NymAsk from your Home Screen. It runs full screen like an app.
The web app's source is in [`docs/app/`](docs/app/).

## Privacy

NymAsk has **no analytics, no advertising SDK and no account**.

- Your chats are stored only on your phone (app backup is off).
- To answer, your question and the last messages of the chat go to the NymAsk server (Cloudflare). The server keeps
  no logs and stores nothing; rate limits use a hashed random install ID, not your identity.
- The server sends the question to a web search service (Tavily or Brave) and to the model provider, which is
  Cloudflare Workers AI by default. The server can also fall back to Google's Gemini API, OpenRouter or Groq if they
  are configured; **on its free tier, Google (Gemini API) may use questions and answers to improve its products, and
  people may review them.** Users in the EEA, Switzerland and the UK are never sent to Google's free tier.
  Don't share passwords, health or money details, or anything private.
- A photo you send goes to the NymAsk server and the model provider with your question; it is never stored or logged
  on the server. Only a small thumbnail is kept in the chat history on your phone.
- NymAsk is for people aged 18 and over. Answers can be wrong; check the sources.
- `api.github.com` once a day for the update check (can be turned off), and GitHub for the APK when you tap Update now.

## FAQ

**Is NymAsk free?**  
Yes. It uses free tiers of open-weight model and search services, so there are daily limits and a fair-use limit
of 8 messages a minute. When they are busy, NymAsk asks you to wait a minute.

**Do I need an API key?**  
No. The app contains no keys and never asks for one.

**Why is web search sometimes skipped?**  
Free search is limited (a monthly quota, and 3 searches a minute per phone). When search is unavailable or the
quota is reached, NymAsk says so and answers from the model alone.

**Where are my chats stored?**  
Only in the app's local database on your phone.

**Is NymAsk on the Play Store?**  
No. Official builds are on GitHub Releases.

## Building from source

Requirements: JDK 17 and the Android SDK (platform 35). The Gradle wrapper downloads Gradle 8.11.1.

```sh
git clone https://github.com/llc71/NymAsk.git
cd NymAsk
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
Without `-PeveEndpoint` the app is built with a placeholder server address and shows "no NymAsk server address yet".
Deploy the server first: see `worker/README.md`.

## Contact

- Instagram: [@_vexo69](https://www.instagram.com/_vexo69/) for questions, feedback and bug reports
- X: [@xos71](https://x.com/xos71)
- Email: [xos71@hotmail.com](mailto:xos71@hotmail.com)
- Bug reports and feature requests: [GitHub Issues](https://github.com/llc71/NymAsk/issues)
- Website (source in `docs/`): https://llc71.github.io/NymAsk/

## License

NymAsk is free software: you can redistribute it and/or modify it under the terms of the GNU General Public License v3.0 as published by the Free Software Foundation. See [LICENSE](LICENSE). Copyright © 2026 llc71.
