# AutoConfirmProjection

An Android Xposed-compatible module that automatically confirms Microsoft Phone Link screen-sharing requests on the Oplus System UI implementation used by OxygenOS.

The owner confirmed that the implementation worked on their device. This repository preserves the available project source; the published checkout has not been rebuilt or device-tested as part of publication.

## How it works

- Loads only in `com.android.systemui`.
- Hooks `com.oplus.systemui.media.BackStageMediaProjectionActivity.onCreate`.
- Acts only when the request identifies `com.microsoft.appmanager` as its calling package.
- Attempts to create the media projection through reflection, then falls back to clicking the confirmation control if that fails.

This is vendor-specific, not a general solution for all Android devices or firmware versions.

## Security warning

**This intentionally removes a screen-sharing consent interaction for Phone Link.** Enable it only on a device you own and for a Phone Link relationship you trust. Screen sharing can expose private information. The package-name check is the implementation's scope restriction, not a general security guarantee.

## Requirements

- A rooted Android device with a compatible Xposed implementation such as LSPosed.
- The Oplus System UI activity named above.
- Scope enabled for System UI (`com.android.systemui`).
- The manifest declares Xposed minimum version 93; the project compiles against the included API 82 stub JAR.

The Gradle configuration declares Android API 29 as the minimum and API 34 as the compile/target SDK. These declarations do not establish compatibility with every device running those versions.

## Project layout

- `app/src/main/java/`: module implementation.
- `app/src/main/AndroidManifest.xml`: Xposed module metadata.
- `app/src/main/res/values/arrays.xml`: suggested System UI scope.
- `xposed_init`: module entry-point declaration retained at its original project-root location.
- `app/libs/api-82.jar`: existing compile-only Xposed API dependency.
- `gradle/wrapper/`: existing Gradle wrapper.

Local SDK settings, IDE state, caches, signing keys, and generated APKs are intentionally not published.

## Build and packaging caveats

This is an archival publication of the available working-project source, not a newly validated release. Before attempting a fresh build:

1. Install an Android SDK with platform 34 and a suitable JDK. The project requests Java 17 compilation.
2. Set your local SDK location in an untracked `local.properties` file, or use your Android SDK environment configuration.
3. Override or replace the machine-specific `org.gradle.java.home` value in `gradle.properties`.
4. Review the toolchain pairing: the saved wrapper requests Gradle 9.6.0, while the Android Gradle Plugin is 8.2.0. That pairing was not validated during publication.
5. Ensure the Xposed entry point is packaged at `app/src/main/assets/xposed_init`. The saved checkout instead keeps `xposed_init` at the project root, and the saved APK inspected during publication did not contain `assets/xposed_init`. The relationship between that APK and the owner-confirmed working installation has not been established.

After resolving those local build and packaging requirements, the conventional build command is:

```sh
./gradlew :app:assembleDebug
```

No APK or Magisk ZIP is offered as a verified release here. The original device files were left unchanged during publication.

## Third-party components

The included Xposed API stub is from the [Xposed project](https://github.com/rovo89/XposedBridge); the Gradle wrapper is from [Gradle](https://github.com/gradle/gradle). These components retain their respective upstream terms. Inclusion does not imply authorship of those components. No license for the original module source is selected by this publication.
