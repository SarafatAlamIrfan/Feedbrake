# Feedbrake

Feedbrake is a free Android app that counts the Reels, Shorts and TikToks you watch and stops you at the daily limit you set. No ads, no account and no internet permission.

**[Download the latest version](https://github.com/SarafatAlamIrfan/Feedbrake/releases/latest)** · **[Website](https://feedbrake.pages.dev/)** · Android 9 or newer

![Feedbrake's Today screen, the live counter over a video and the stop screen at the daily limit](docs/preview.png)

*Preview of the app's screens with sample numbers.*

## What it does

- **Counts across apps.** Instagram, TikTok, YouTube and Facebook share one number. Snapchat and Reddit are experimental and off by default, and you can add other apps yourself.
- **Counts what you watch.** A video counts after 3 seconds on screen. Videos you skip add nothing.
- **Stops you at your limit.** Leaving is instant, and 5 more videos takes a 10 second wait. You can choose a notification instead, or only keep count.
- **Shows the count live.** Use a small pill on the screen, a notification or both, with an optional vibration for each video.
- **Turns off with one tap.** Use the power button in the app, the notification or the Quick Settings tile. You don't need Android's settings.
- **Keeps your history.** See the last 7 or 30 days, put a widget on your home screen, and export everything as a CSV file.

## Which version should I get?

| | Feedbrake | Feedbrake Lite |
|---|---|---|
| Measures | Videos watched, plus time in the short-video feed | Time in the whole app |
| At your limit | Full-screen stop, notification or nothing | Notification or nothing |
| Live counter | Pill, notification or both | Notification |
| Permission it needs | Accessibility | Usage access |
| Apps that refuse to open while an accessibility service is on | Can turn itself off for the apps you choose | Not affected |

Start with Feedbrake. Choose Lite if you'd rather not allow accessibility. You can also install both.

## Install

1. Open the [latest release](https://github.com/SarafatAlamIrfan/Feedbrake/releases/latest) on your phone and download `Feedbrake-v….apk` or `Feedbrake-Lite-v….apk`.
2. Open the file. If Android asks, allow your browser to install apps.
3. Open Feedbrake and follow the permission steps for your phone.
4. Set your daily limit in Settings, then open a short-video feed and swipe.

**Updating:** install the new version over the old one. Your history stays. If you still have version 1, uninstall it first, which erases its counts.

## How counting works

- The 3 seconds start when a video comes to rest. The number, the vibration and the stop all come at the 3-second mark.
- Counting starts with your first swipe, so the video that is already open when you enter a feed isn't counted.
- In Facebook and other apps that don't label their video player, the counter appears on your second swipe. This keeps the news feed from being counted.
- Going back to a video you already watched doesn't count it again.

## Something not working?

**"Restricted setting" message (Android 13 or newer).** Android blocks accessibility for apps installed from a file. Try the switch once so the message appears. Then open app info, tap the three dots, choose *Allow restricted settings* and try again. The dots only appear after the first try.

**It stops counting after a while.** Your phone is closing it in the background. Open Settings > Permissions in Feedbrake for the steps for your phone. On vivo and iQOO, turn on Autostart, allow high background power use, and lock Feedbrake in recent apps.

**Accessibility can't be switched on at all.** Android's Advanced Protection can block it for apps like this one. Use Lite.

**Another app shows a warning or won't open.** Some apps refuse to run while an accessibility service they don't know is on. Choose them under Settings > Turn off for certain apps, and Feedbrake switches off when one opens. Android doesn't let apps switch such a service back on, so you get a reminder to tap. Feedbrake doesn't try to hide from these apps.

<details>
<summary>Switch back on automatically (needs a computer)</summary>

Allow usage access for Feedbrake. Then connect your phone with USB debugging on and run this once:

```
adb shell pm grant com.reelcounter.app android.permission.WRITE_SECURE_SETTINGS
```

Turn USB debugging off again afterwards.

</details>

**Still stuck?** Go to Settings > Share a problem report, then [open an issue](https://github.com/SarafatAlamIrfan/Feedbrake/issues) with it. Issues are public, so read the report before you post it.

There are longer guides on the website:

- [Limit Reels, Shorts and TikTok on Android](https://feedbrake.pages.dev/guides/limit-short-videos-android/)
- [Accessibility keeps turning off](https://feedbrake.pages.dev/guides/accessibility-turns-off-android/)
- [An app won't open because an accessibility service is on](https://feedbrake.pages.dev/guides/app-wont-open-accessibility-service/)

## Privacy

Your counts stay on your phone. Feedbrake reads the position, size and type of parts of the feed, not text or video titles. A problem report leaves your phone only if you share it. Read the [privacy policy](https://feedbrake.pages.dev/privacy/).

## For developers

Kotlin and Jetpack Compose. Building needs JDK 17 and the Android SDK.

```
./gradlew testFullDebugUnitTest assembleDebug
```

Test APKs land in `app/build/outputs/apk/`.

| Folder in `app/src` | What's in it |
|---|---|
| `main/…/core/` | Plain Kotlin with unit tests. `SwipeTracker` turns scrolling into videos, `PageSnap` recognises a video feed by its shape, `Stats` has limits and streaks |
| `main/…/data/` | Settings, counts and the problem log. `FeedbrakeStore` is the single source of truth |
| `main/…/setup/` | Permission steps for each phone maker |
| `main/…/ui/`, `main/…/widget/` | Screens and home screen widgets |
| `full/` | Accessibility service, pill, full-screen stop and Quick Settings tile |
| `lite/` | Usage-access reader and monitoring service |

If an app stops being counted, look at the Swipes section of a problem report first. Then check that app's `viewerIds` in `core/Platform.kt`.

### Publishing a release

1. Once only: run `scripts/create-signing-key.sh` and add the two GitHub secrets it names.
2. Raise `versionCode` and `versionName` in `app/build.gradle.kts`.
3. Publish a release with a new tag, such as `v2.8.0`. GitHub Actions adds both signed APKs and their checksums.
4. When the APKs are there, update `main`. The website finds the new version by itself.
