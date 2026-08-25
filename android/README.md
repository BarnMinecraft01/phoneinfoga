# PhoneInfoga for Android

A native Android front-end for PhoneInfoga. The Go scanning engine is compiled
into the app as a native library and called directly over JNI — there is no
bundled web server, no WebView, and no remote backend. Scans run on the device.

## How it fits together

```
mobile/phoneinfoga.go        Go package with a gomobile-compatible API
        │  gomobile bind
        ▼
android/libs/phoneinfoga.aar Native archive (one .so per ABI + Java bindings)
        │  implementation(...)
        ▼
android/app                  Jetpack Compose UI in Kotlin
```

`mobile/` is a thin wrapper: it reuses `lib/number`, `lib/remote` and
`lib/filter` unchanged, so the scanners behave exactly as they do in the CLI.
Structured data crosses the language boundary as JSON, because gomobile only
supports a narrow set of types.

### Why not run `phoneinfoga serve` in a WebView?

That approach — ship the CLI binary, start the HTTP server on localhost, point a
WebView at it — works, but it costs you an exec'd binary (blocked from
app-writable storage since API 29), a listening TCP socket any other app on the
device can reach, cleartext HTTP traffic, and a desktop-oriented UI on a phone
screen. Binding the library directly avoids all four.

## Building

You need Go, the Android SDK, and the Android NDK (r25 or newer).

```sh
# 1. Compile the Go engine into an Android archive.
./scripts/build-android-aar.sh

# 2. Build the app.
cd android
./gradlew assembleDebug
```

The APKs land in `android/app/build/outputs/apk/debug/`. The build is split per
ABI, plus a universal APK — each Go `.so` is several MB, so the per-ABI APK is
roughly a third the size of the universal one.

`libs/phoneinfoga.aar` is generated and deliberately not checked in; Gradle
fails with a pointer to the script if it is missing.

The `Android` GitHub Actions workflow runs the whole thing on every push and
uploads the APKs as artifacts, which is the easiest way to get a build without
installing the NDK locally.

## Scanners

| Scanner | Network | Needs credentials |
| --- | --- | --- |
| `local` | no | no |
| `googlesearch` | no | no |
| `ovh` | yes | no |
| `numverify` | yes | Numverify API key |
| `googlecse` | yes | Google API key + CSE engine ID |

`local` and `googlesearch` work offline: the first parses the number with
libphonenumber, the second only generates Google dork URLs — it does not run
the searches, it hands you links to tap.

Credentials are entered in Settings and stored in the app's private DataStore,
excluded from cloud backup and device transfer. That is Android sandbox
protection, not encryption at rest — a rooted device can read them.

## Notes on behaviour

- Scanners run concurrently and results stream into the UI as each one lands,
  so a slow API does not hold up the rest.
- **Cancel stops the UI, not the scan.** The Go call is a blocking JNI
  invocation with no cancellation hook, so in-flight HTTP requests run to
  completion in the background and their results are discarded. Adding real
  cancellation means threading a `context.Context` through the upstream
  `Scanner` interface.
- A scanner that cannot run — missing API key, unsupported country — is
  reported as *Skipped* with the reason, not as a failure.

## Project layout

```
android/
├── app/src/main/kotlin/com/phoneinfoga/android/
│   ├── MainActivity.kt          Entry point, clipboard/share/link plumbing
│   ├── core/                    Kotlin façade over the gomobile bindings
│   ├── data/                    Credential and scanner-toggle storage
│   └── ui/                      Compose screens, theme, result rendering
├── app/src/test/kotlin/         JVM unit tests for payload rendering
└── libs/phoneinfoga.aar         Generated; see scripts/build-android-aar.sh
```

## Licence

GPL-3.0, the same as PhoneInfoga itself.
