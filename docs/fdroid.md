# F-Droid build

Monogram has two product flavors on the `distribution` dimension:

- `full` (default): Firebase Cloud Messaging push, Google Play services, and
  the Play services backed passkey provider. In-app self-update is enabled.
- `foss`: the F-Droid flavor. It links no Google Play services, no Firebase,
  and no other proprietary library. The Gradle build also excludes the
  `com.google.firebase` and `com.google.android.gms` groups from every foss
  compile and runtime classpath, so a transitive dependency cannot pull them
  back in silently.

In the `foss` flavor push uses UnifiedPush. With no distributor installed,
notifications only arrive while Monogram is connected; the app reports that
state instead of pretending push works. In-app self-update is disabled, so
updates come from the store that installed the app.

Build it with:

```sh
./gradlew :app:assembleFossRelease -Punsigned=true
```

## Notes for the fdroiddata recipe

- Build the `foss` flavor (`gradle: foss`), with submodules initialized
  (`vendor/mono-rs` is required).
- Telegram API credentials are read from `local.properties`, Gradle properties
  (`-PAPI_ID=... -PAPI_HASH=...`), or the environment. A build without them
  compiles but cannot log in, so the recipe must supply credentials.
- `app/google-services.json` is not needed and must not be present; the foss
  flavor never processes it.
- Native code is built from Rust source during the Gradle build
  (cargo-ndk; see the README for JDK, SDK, NDK, and Rust requirements).
  Two prebuilt inputs are checked into the repository and should be deleted
  by the recipe (`scandelete`) so everything is rebuilt from source:
  - `native/markup/src/main/jniLibs/` — rebuilt from `native/markup-rs`.
  - `native/vpx/prebuilt/` — prebuilt libvpx static libraries. Either build
    libvpx from source into the same layout
    (`native/vpx/prebuilt/<abi>/lib/libvpx.a`), or delete them: the build
    then compiles without libvpx and video-sticker decoding is unavailable.
- Remaining binary dependencies come from Maven: JNA (`net.java.dev.jna`,
  ships `libjnidispatch.so`) and `org.rustls:rustls-platform-verifier` from
  the rustls project's Maven archive. Both are free software; the recipe may
  need to build them from source or replace them per F-Droid policy.
- The app connects to Telegram's proprietary servers, which is an
  anti-feature to declare in the metadata.

Submitting the recipe to fdroiddata is a separate step outside this
repository and has not been done here.
