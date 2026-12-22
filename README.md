# Feedbrake

Counts the short videos you watch in Instagram, TikTok, YouTube and Facebook, and stops you at the limit you set. Android 9 or newer.

## Two editions

| | Feedbrake | Feedbrake Lite |
|---|---|---|
| Measures | Every video, plus time in the short-video feed | Time in the whole app |
| At your limit | Full-screen stop, notification or nothing | Notification or nothing |
| Live counter | On-screen pill or notification | Notification |
| Special permission | Accessibility | Usage access |
| Banking apps | Some will warn while it is on | Has neither accessibility nor draw-over-apps access |

Both keep everything on the phone and have no internet permission. They can be installed side by side, but if your bank objects, keep only Lite.

Snapchat and Reddit counting is experimental and off by default.

## Permission problems

The app has step-by-step instructions for each phone maker under Settings > Permissions. In short:

1. **"Restricted setting" message (Android 13+).** Android blocks accessibility for apps installed from a file. Try the switch once so the message appears, then open app info > three dots > *Allow restricted settings*, and try again. The three dots only appear after the first attempt.
2. **vivo / iQOO (OriginOS, Funtouch OS).** Accessibility is under Settings > Shortcuts & accessibility > Accessibility. Also allow Autostart and high background power use, or the phone switches the service off by itself.
3. **Advanced Protection (Android 16+).** On newer versions it blocks accessibility for every app that is not an accessibility tool. Use Lite.

## Banking app warnings

Banks look for apps with accessibility access, draw-over-apps access, debug builds, and apps installed outside a store, because malware uses all four. Feedbrake 2 no longer asks for draw-over-apps and is no longer published as a debug build. The accessibility access remains in the full edition, so either turn it off before banking with the Quick Settings tile, or use Lite. Feedbrake does not try to hide from banking apps.

## Building

```
./gradlew testFullDebugUnitTest assembleDebug
```

Test APKs land in `app/build/outputs/apk/`.

### Publishing a release

1. Once only: run `scripts/create-signing-key.sh` and add the two GitHub secrets it names.
2. Raise `versionCode` and `versionName` in `app/build.gradle.kts`.
3. Push a tag, for example `v2.0.0`. GitHub Actions publishes both signed APKs.

Version 1.x was signed with a throwaway debug key, so 1.x users must uninstall once before installing 2.0. Later updates install normally.

## How it works

- `core/`: plain Kotlin with unit tests. `SwipeTracker` turns scroll events into a video count, `PageSnap` recognises a short-video feed by its shape, `Stats` has limits and streaks.
- `data/`: `FeedbrakeStore`, the single source of truth.
- `setup/`: per-maker permission steps.
- `src/full/`: accessibility service, on-screen pill, full-screen stop, Quick Settings tile.
- `src/lite/`: usage-access reader and the monitoring service.

If an app update breaks counting, check that platform's `viewerIds` in `core/Platform.kt` first.
