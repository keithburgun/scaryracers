# Scary Racers

A spooky low-poly kart racer. The whole game is one HTML page (`game/index.html`) using three.js, plus its music.

## Versions

- **Web:** the published page runs in any modern browser.
- **Windows:** an installer built with Electron (`electron/`).
- **Android:** an APK built with Capacitor (`android/`). On dual-screen devices such as the AYN Thor, the second screen shows the map, standings and physics panel.

Both installed versions check GitHub Releases for a newer version and show an **Update** button on the title screen that downloads and installs it.

## Releasing a new version

1. Update `game/index.html`.
2. Bump `"version"` in `package.json` (for example `0.2.0`).
3. Commit and push to `main`.

GitHub Actions (`.github/workflows/release.yml`) notices the new version, builds the Windows installer and Android APK, and publishes them as release `v0.2.0`. Pushes that don't change the version build nothing. Installed copies offer the update on their next launch.

### itch.io

Each release is also uploaded to https://keithburgungames.itch.io/scary-racers (channels `html5`, `windows` and `android`) when the repository has a `BUTLER_API_KEY` secret, an API key from itch.io > Settings > API keys.

### Android signing

Android updates only install over an existing copy when every release is signed with the same key. The workflow reads it from three repository secrets:

| Secret | Value |
| --- | --- |
| `ANDROID_KEYSTORE_B64` | the keystore file, base64-encoded |
| `ANDROID_KEYSTORE_PASSWORD` | the keystore and key password |
| `ANDROID_KEY_ALIAS` | `scaryracers` |

Without them the APK is debug-signed, which works for a first install but cannot update itself later.

## Local builds

```
npm install
npm start            # run the desktop app
npm run dist:win     # Windows installer (on Windows) -> release/
npm run android:sync # copy the game into android/, then build with Android Studio or ./gradlew assembleDebug
```
