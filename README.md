<div align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher_round.png" width="104" height="104" alt="YFileManager app icon">
  <h1>YFileManager</h1>
  <p>Browse files, review storage cleanup suggestions, and compress photos on Android.</p>
  <p><strong>Android 8.0+</strong> · <strong>Kotlin</strong> · <strong>Jetpack Compose</strong></p>
  <p><a href="https://github.com/yashwantmandal26/YFileManager/releases/download/v1.1.3/YFileManager-v1.1.3.apk"><strong>↓ Download YFileManager v1.1.3 for Android (.apk)</strong></a></p>
</div>

## What you can do

- 📂 **Browse and organize** with dual-pane browsing, file search, copy and move, and batch rename.
- 🧹 **Clean up storage** by reviewing suggestions across Images, Videos, Documents, and Miscellaneous.
- 🖼️ **Review photos** in groups of exact duplicates or visually similar shots, and find older screenshots.
- 📉 **Compress JPEGs** at quality 78, 84, or 90, with the measured output size shown before you apply changes.
- 🗜️ **Work with ZIP files** by creating archives, previewing their contents, or extracting files.
- 📲 **Share files** over local Wi-Fi or choose **YFileManager** in the Android share menu to save offline copies in `Downloads/Shared with YFileManager/<source app>`.
- ♻️ **Recover files** from the in-app Recycle Bin until you confirm permanent deletion.

## Install

1. Download the signed `.apk` using the button above. You can also find it under **Assets** on the [latest release page](https://github.com/yashwantmandal26/YFileManager/releases/latest).
2. Open the APK and allow installation from the app you used to open it if Android prompts you.
3. Launch **YFileManager** and follow the storage access prompts. On Android 11 and later, all-files access supports browsing and managing folders in shared storage.

> YFileManager uses the package ID `com.yfilemanager.app`. Android installs it separately from YManager, with its own app settings and Recycle Bin.

## Publish an in-app update

1. Set a higher `versionCode` and the matching three-part `versionName` in `app/build.gradle.kts`. Update the direct download link above to match.
2. Generate the **release** APK with the same signing key used for the previous GitHub APK. The release build packages the app without code or resource shrinking.
3. Publish a stable GitHub release tagged with the version, such as `v1.1.2`. Attach the signed APK as `YFileManager-v1.1.2.apk`. The release title and description appear in the app alongside the download size.

Installed release builds check when opened, at most once every six hours after a successful check. **Settings → Check for updates** checks immediately. Android presents its install confirmation and may request install permission for YFileManager the first time.

## Compress photos

```mermaid
flowchart LR
    A["Clean → Images"] --> B["Open Image Optimizer"]
    B --> C["Choose mode and select photos"]
    C --> D["Dry Run measures output"]
    D --> E["Optimize eligible photos"]
    E --> F["Originals go to Recycle Bin"]
```

- **Visually-lossless** re-encodes JPEGs at the selected quality. Start at **84** and use **Dry Run** to see what each photo saves. Lower settings can save more space and may make compression artifacts more visible.
- **Pixel-lossless** trims removable metadata while keeping the encoded image intact. PNG screenshots stay in PNG. HEIC and AVIF are skipped.
- For supported JPEGs, the optimizer keeps capture date, GPS when present, orientation, and color profile information. Files with less than **15% measured savings** are skipped.

## Build from source

- **Requirements.** JDK 17 and Android SDK Platform 36.
- **Android Studio.** Open the repository, let Gradle sync, then run the `app` configuration.
- **Windows terminal.** Run the Gradle wrapper from the repository root to test the code and build a debug APK.

```powershell
.\gradlew.bat testDebugUnitTest assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.
