# My Theme
Wallpapers, themes and fonts — mostly dark, easy on the eyes.
192 wallpapers (168 built in + 24 catalog), 52 themes, 39 fonts.
New wallpapers/themes/fonts arrive through `catalog.json` in this repo; the app fetches it, so no app update is needed for new items.
Release process: build the APK, then update `update.json` (version, encoded MSC1 changelog, APK sha256 + size) and push, then publish the GitHub release with the same APK and the same MSC1 block hidden in the release body. `update.json` is the rate-limit fallback, so the in-app popup still shows the serial changelog when the GitHub API is unavailable. Never delete old releases.
