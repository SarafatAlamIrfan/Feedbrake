# Feedbrake

Counts the short videos you watch in Instagram, TikTok, YouTube and Facebook, and stops you at the limit you set. Android 9 or newer.

![Feedbrake's Today screen, the live counter over a video and the stop screen at the daily limit](docs/preview.png)

*Preview of the app's screens with sample numbers.*

## Two editions

| | Feedbrake | Feedbrake Lite |
|---|---|---|
| Measures | Every video watched for 3 seconds or more, plus time in the short-video feed | Time in the whole app |
| At your limit | Full-screen stop, notification or nothing | Notification or nothing |
| Live counter | On-screen pill, notification or both | Notification |
| Special permission | Accessibility | Usage access |
| Apps that reject accessibility services | Warn while it is on | Nothing for them to find |

Both keep everything on the phone and have no internet permission. They can be installed side by side.

You can add any other app under Settings > Add another app. Snapchat and Reddit counting is experimental and off by default.

## Permission problems

The app has step-by-step instructions for each phone maker under Settings > Permissions. In short:

1. **"Restricted setting" message (Android 13+).** Android blocks accessibility for apps installed from a file. Try the switch once so the message appears, then open app info > three dots > *Allow restricted settings*, and try again. The three dots only appear after the first attempt.
2. **vivo / iQOO (OriginOS, Funtouch OS).** Accessibility is under Settings > Shortcuts & accessibility > Accessibility. First allow Autostart and high background power use and lock Feedbrake in recent apps, or the phone switches the service off by itself, for example after Clear all.
3. **Advanced Protection (Android 16+).** On newer versions it blocks accessibility for every app that is not an accessibility tool. Use Lite.

## Warnings from other apps

Some apps, mostly banking apps, refuse to open while an accessibility service they don't know is on. Choose them under Settings > Turn off for certain apps: Feedbrake switches its accessibility service off when one opens. Android does not let apps switch such a service on again by themselves, so by default you get a reminder to tap. To make it automatic, allow usage access and run this once from a computer:

```
adb shell pm grant com.reelcounter.app android.permission.WRITE_SECURE_SETTINGS
```

Or use Lite, which has no accessibility service. Feedbrake does not try to hide from these apps.

## Building

```
./gradlew testFullDebugUnitTest assembleDebug
```

Test APKs land in `app/build/outputs/apk/`.

### Publishing a release

1. Once only: run `scripts/create-signing-key.sh` and add the two GitHub secrets it names.
2. Raise `versionCode` and `versionName` in `app/build.gradle.kts`.
3. Push a tag, for example `v2.5.0`. GitHub Actions publishes both signed APKs.

Version 1.x was signed with a throwaway debug key, so 1.x users must uninstall once before installing 2.0. Later updates install normally.

## How it works

- `core/`: plain Kotlin with unit tests. `SwipeTracker` turns scroll events into a video count, `PageSnap` recognises a short-video feed by its shape, `Stats` has limits and streaks.
- `data/`: `FeedbrakeStore`, the single source of truth.
- `setup/`: per-maker permission steps.
- `src/full/`: accessibility service, on-screen pill, full-screen stop, Quick Settings tile.
- `src/lite/`: usage-access reader and the monitoring service.

If an app stops being counted, ask for Settings > Share a problem report: its Swipes section shows what the app's feed reported. Then check that platform's `viewerIds` in `core/Platform.kt` first.
