# Changelog

All notable changes to eveAI. Versions follow `MAJOR.MINOR.PATCH`; tags are `vX.Y.Z`.

## [1.1] - 2026-12-28 (versionCode 2)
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
