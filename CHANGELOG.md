# Changelog

All notable changes to NymAsk (called eveAI until version 2.1). Releases are tagged `vX.Y`.

## NymAsk 2.2 - new app icon - 2027-01-02 (versionName 2.2, versionCode 7, tag v2.2)
### Changed
- New NymAsk app icon: on the launcher (adaptive icon with a themed monochrome version for Android 13+), on the
  website, in the web app and in the app cards on the VEXO sites.

## NymAsk 2.1 - eveAI is now NymAsk - 2027-01-02 (versionName 2.1, versionCode 6, tag v2.1)
### Changed
- eveAI is now NymAsk: new name on the launcher, in the app, in the About and privacy texts, in update dialogs
  and in the AI's answer when you ask who it is (still created by VEXO).
- Same package (`com.eveai.app`) and signing key, so it installs as an update over eveAI and keeps your chats
  and settings.
- The update checker and links now use the renamed project: https://github.com/llc71/NymAsk and
  https://llc71.github.io/NymAsk/ (the old eveAI addresses redirect).

## eveAI version 2 - photo update - 2026-12-30 (versionName 2, versionCode 5, tag v2)
### Added
- Ask about a photo: a photo button in the message box opens the Android Photo Picker (no storage permission) or
  the camera app (no camera permission). The photo is shrunk to at most 1280 px and JPEG-compressed before it is
  sent, previewed in the box with a remove button, and shown in your message. Send it with or without a question
  ("Explain this image and solve any problems in it." when empty).
- Server: photo questions go to a vision model (Gemma 4 26B, then Llama 4 Scout) without web search; photos are
  limited in size and to 3 a minute per phone, and are never stored or logged.
### Changed
- Chat history keeps only a small thumbnail of each photo you sent (database migrated 2 → 3).

## eveAI version 2 (Free AI, No API key needed) - 2026-12-30 (versionName 2, versionCode 4, tag v2)
### Added
- Contact links in Settings (X, Instagram, email).
- New Appearance options and theme: accent colors, AMOLED black, glass style, glass intensity and corner radius,
  with floating glass bars.
- Free answers with live web search, no API key and nothing to set up: the app talks to the eveAI server
  (Cloudflare Worker), which searches the web (Tavily) and streams an answer from a free open-weight model on
  Cloudflare Workers AI (Gemma-SEA-LION v4 27B, Gemma 4 26B, Llama 4 Scout).
- Fair-use limits: 8 messages a minute per phone, 3 web searches a minute, and a limited free search quota.
  When search is unavailable, the answer says so and comes from the model alone.
- Server source in `worker/`.
- Numbered citations [1] linked to their pages, source chips, and a Web switch under the message box.
- Model picker (Auto or a specific model), answer language (same as the question, or a fixed language).
- Share an answer with its sources; Delete all chats; first-start privacy notice (also in Settings › Privacy).
### Removed
- Bring-your-own-key providers, the API key fields, the custom server address, temperature and system prompt.
  Keys and provider settings saved by 1.x are deleted on first start; chats are kept (database migrated 1 → 2).
### Changed
- Plain-HTTP traffic is no longer allowed.
- The About screen and update dialog say "eveAI version N".

## [1.1] eveAI v1.1 (API) - 2026-12-28 (versionCode 2)
### Added
- Update checker: once a day on launch (only when online), eveAI asks GitHub for the latest release and offers it
  with the release notes. "Update now" downloads the APK with progress, verifies that it is signed with the same
  certificate as the installed app, then opens the system installer (asks for "Install unknown apps" if needed and
  continues when you come back). "Later" and "Skip this version"; releases marked `[critical]` or below
  `min-supported` cannot be dismissed.
- Settings › About: "Check for updates" and an "Auto-check for updates" switch (on by default).
### Changed
- Open-source release under GPL-3.0. Release signing is read from `keystore.properties` or environment variables;
  a plain clone builds unsigned / debug APKs.
- The default address for the "Custom (OpenAI-compatible)" provider is now `http://localhost:11434/v1`
  (was a LAN address); existing saved addresses are kept.
- OpenRouter attribution header now points to the GitHub repository.
- New permissions: `ACCESS_NETWORK_STATE` and `REQUEST_INSTALL_PACKAGES` (only to install eveAI updates you confirm).
- Update-checker texts are English only for now.

## [1.0] (versionCode 1)
- First release: bring-your-own-key chat for OpenAI, Anthropic, Gemini, OpenRouter, DeepSeek, Groq, Mistral, xAI
  and OpenAI-compatible servers; streaming, markdown, local history, encrypted key storage, 8 languages.
