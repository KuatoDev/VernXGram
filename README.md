<h1 align="center">
  <a href="https://github.com/KuatoDev/monogram"><img width="130" height="130" alt="VernXGram" src="./documents/vernxgram.png" /></a>
  <br />VernXGram
</h1>

<p align="center">
  <a href="./LICENSE"><img alt="GPLv3" src="https://img.shields.io/badge/License-GPLv3-blue.svg" /></a>
  <img alt="Kotlin + Rust" src="https://img.shields.io/badge/Kotlin_+_Rust-MTProto-blue" />
</p>

<p align="center"><a href="README.md">English</a> · <a href="README_RU.md">Русский</a> · <a href="README_TR.md">Türkçe</a> · <a href="README_KOR.md">한국어</a> · <a href="README_UR.md">اُردو</a> · <a href="README_ES.md">Español</a></p>

> **VernXGram** is Vern's personal fork of [Monogram](https://github.com/monogram-android/monogram) by monogram-android. Full credit for the original project goes to Monogram and its contributors. VernXGram is not an official Monogram release; Vern maintains this fork for personal use. It is licensed under the same GPLv3 license, and upstream attribution is retained.

**VernXGram** is a fully native Telegram client for Android 7.0 and newer, built with **Kotlin**, **Jetpack Compose**, and **Material 3**, using the independent [mono-rs MTProto library](https://github.com/monogram-android/mono-rs). It is in **active development**, so bugs and incomplete behavior are possible. Support the upstream Monogram project on [Boosty](https://boosty.to/monogram).

## Screenshots

<div align="center">

| | | | |
|:---:|:---:|:---:|:---:|
| <img src="./documents/1.png" width="180" alt="VernXGram 1" /> | <img src="./documents/2.png" width="180" alt="VernXGram 2" /> | <img src="./documents/3.png" width="180" alt="VernXGram 3" /> | <img src="./documents/4.png" width="180" alt="VernXGram 4" /> |

</div>

## Highlights

- **Fully native** — Kotlin and Jetpack Compose, with Material 3 layouts for phones, tablets, and larger displays
- **Chats with media** — Photos, videos, and animated stickers in your conversations
- **Fast, powered by Rust** — MTProto through [mono-rs](https://github.com/monogram-android/mono-rs)
- **No NFT or crypto** — No NFT promotions, gifts, or similar features outside the scope of a messaging app

**Tech stack:** Kotlin, Rust, MTProto, UniFFI · Jetpack Compose, Material 3, Decompose, MVIKotlin · Koin, Coroutines, Flow, Room · Media3, Coil, libvpx, tlottie, Firebase Cloud Messaging, UnifiedPush. See [AGENTS.md](AGENTS.md) for the project structure and development conventions.

## Build from source

### Requirements

- **JDK 17**, an Android Studio version compatible with the project's Android Gradle Plugin (see [the version catalog](gradle/libs.versions.toml)), **Android SDK Platform 37**, platform tools, and an **Android NDK** (CI uses **NDK r28c**; set `ANDROID_NDK_HOME` to select one explicitly)
- **Rust 1.98 or newer**, Cargo, the host platform's C/C++ build tools, **Git**, and **cargo-ndk**:

```console
rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android
cargo install cargo-ndk --locked
```

### Clone and configure

```console
git clone --recurse-submodules -b develop https://github.com/KuatoDev/monogram.git
cd monogram
git submodule update --init --recursive
cp local.properties.example local.properties
```

In `local.properties`, set `sdk.dir`, `API_ID`, and `API_HASH` (from [my.telegram.org/apps](https://my.telegram.org/apps); builds work without them, but Telegram login requires valid credentials). Keep `local.properties`, signing keys, and service-account credentials untracked.

For your own release signing key, also set `RELEASE_STORE_FILE`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`, and `RELEASE_KEY_PASSWORD`. Without `RELEASE_STORE_FILE`, release and beta builds use the debug signing key; `-Punsigned=true` disables that fallback.

Push notifications are optional: for **FCM**, register a Firebase Android app for `id.vern.xgram`, place its configuration at `app/google-services.json` (the Google Services plugin applies only when this file exists), and register the FCM credentials for your Telegram API ID at [my.telegram.org/apps](https://my.telegram.org/apps). **UnifiedPush** registration support is included; install a compatible distributor on the device.

### Build and run

Open the repository in Android Studio and select the `app` run configuration, or from the repository root (`installDebug` needs a connected device or emulator; on Windows use `./gradlew.bat`):

```sh
./gradlew :app:assembleDebug
./gradlew :app:installDebug
./gradlew :app:assembleRelease
./gradlew :app:assembleBeta
```

`debug` is the development build, `release` is optimized with R8, and `beta` is release-derived with R8 disabled. Gradle also builds the Rust libraries for `armeabi-v7a`, `arm64-v8a`, and `x86_64` and regenerates the UniFFI Kotlin bindings. Use `-PskipNativeBuild=true` only for Kotlin-only work when compatible native libraries and generated bindings already exist.

## Contributing

Branch from `develop` and target `develop` with your pull request. Keep changes focused, follow the existing architecture and style, and run the checks relevant to the changed module, for example:

```sh
./gradlew :network:bridge:test
cargo test --manifest-path native/mtproto-rs/Cargo.toml
git diff --check
```

Report bugs with `[Bug]` and feature requests with `[Feature]` in the issue title. Respect the [Telegram API Terms of Service](https://core.telegram.org/api/terms).

UI strings live in `core/ui/src/main/res/values/strings.xml` and `feature/*/src/main/res/values/strings.xml`; add translations as `values-<locale>/strings.xml` in each relevant module, preserving resource names, placeholders, and plural forms.

## License

VernXGram, as a fork of Monogram, is licensed under the [GNU General Public License v3.0](LICENSE), with upstream attribution retained. Third-party components and native crates retain the licenses declared in their respective source directories.
