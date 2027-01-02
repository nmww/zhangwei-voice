# TinyASR Voice

[![APK downloads](https://img.shields.io/github/downloads/nmww/zhangwei-voice/total?style=flat-square&label=APK%20downloads)](https://github.com/nmww/zhangwei-voice/releases/latest)
[![Release](https://img.shields.io/github/v/release/nmww/zhangwei-voice?style=flat-square&label=release)](https://github.com/nmww/zhangwei-voice/releases/latest)
[![Stars](https://img.shields.io/github/stars/nmww/zhangwei-voice?style=flat-square)](https://github.com/nmww/zhangwei-voice/stargazers)
[![Build](https://img.shields.io/github/actions/workflow/status/nmww/zhangwei-voice/build.yml?style=flat-square&label=build)](https://github.com/nmww/zhangwei-voice/actions/workflows/build.yml)
[![License](https://img.shields.io/github/license/nmww/zhangwei-voice?style=flat-square)](https://github.com/nmww/zhangwei-voice/blob/main/LICENSE)

![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white)
![Rust](https://img.shields.io/badge/Rust-edition%202024-000000?style=flat-square&logo=rust&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-1.9.22-7F52FF?style=flat-square&logo=kotlin&logoColor=white)

An on-device, offline speech-recognition demo app for Android, powered by [TinyASR](https://github.com/dkaraush/tinyasr) (Zipformer + INT4 quantization).

**All audio is processed locally — no network, no cloud upload.**

<p align="center"><img src="https://modeai-lsky.ms.show/i/2026/12/29/6b336e7f5f9c8.jpg" width="320" alt="Screenshot" /></p>

## Features

- Offline real-time dictation in Chinese and English (plus Spanish / Italian / Portuguese)
- Streaming recognition: live partials, with a second-pass decode for better accuracy at end-of-sentence
- Automatic spoken-language identification (tinylid)
- Punctuation, casing, word timestamps, paragraph splitting
- Bilingual UI (Chinese / English, follows system language)
- Live waveform visualization
- Fun extra: a voice-controlled ball (say "up / down / left / right")

## Download

Get the latest APK from [Releases](https://github.com/nmww/zhangwei-voice/releases/latest).

**Using it?** Take 20 seconds to register your device so we know how many people use it:

- [Usage registry form](https://modeai-quickform.ms.show/p/QCtyZxqV4GD)
- [Live dashboard](https://modeai-quickform.ms.show/p/QCtyZxqV4GD/screen)

## Project stats

<!-- STATS:START -->
_Updated 2027-01-02_

- **APK downloads:** 113
- **Repository views (last 14 days):** 298 (77 unique)
- **Clones (last 14 days):** 235 (109 unique)
- **Usage registry submissions:** 11
<!-- STATS:END -->

## Tech stack

- ASR engine: [TinyASR](https://github.com/dkaraush/tinyasr) (Rust, zero dependencies)
- JNI bridge: Rust + `jni` crate
- UI: Kotlin + Jetpack Compose (Material 3)
- Build: GitHub Actions (cross-compiles `arm64-v8a` + `x86_64`)

## Build

Builds run entirely in GitHub Actions — see [`.github/workflows/build.yml`](.github/workflows/build.yml):

1. Download & decompress TinyASR models (`zh`, `en-es-it-pt`, VAD, LID, paragraph)
2. Cross-compile the Rust JNI library with `cargo-ndk` (`arm64-v8a` + `x86_64`)
3. Package with Gradle `assembleDebug`
4. Upload the APK artifact (also publishes a Release on `workflow_dispatch`)

> Note: TinyASR ships only aarch64 and x86_64 SIMD kernels (no 32-bit ARM), so `armeabi-v7a` is intentionally omitted.

## Project layout

```
rust/     Rust JNI bridge (tinyasr + jni)
android/  Android app (Kotlin + Compose)
```

## Gitee mirror

Also mirrored to Gitee: [markets2022/zhangwei-voice](https://gitee.com/markets2022/zhangwei-voice)

[![Gitee stars](https://img.shields.io/gitee/stars/markets2022/zhangwei-voice?style=flat-square)](https://gitee.com/markets2022/zhangwei-voice/stargazers)
[![Gitee forks](https://img.shields.io/gitee/forks/markets2022/zhangwei-voice?style=flat-square)](https://gitee.com/markets2022/zhangwei-voice/members)
[![Gitee watchers](https://img.shields.io/gitee/watchers/markets2022/zhangwei-voice?style=flat-square)](https://gitee.com/markets2022/zhangwei-voice)
[![Gitee license](https://img.shields.io/gitee/license/markets2022/zhangwei-voice?style=flat-square)](https://gitee.com/markets2022/zhangwei-voice/blob/master/LICENSE)
[![Gitee issues](https://img.shields.io/gitee/issues/markets2022/zhangwei-voice?style=flat-square)](https://gitee.com/markets2022/zhangwei-voice/issues)

## License

GPL-3.0-or-later (see [LICENSE](LICENSE)). TinyASR and its models are Copyright Telegram. Voice activity detection uses [Silero VAD](https://github.com/snakers4/silero-vad) (MIT).

## Acknowledgements

- [TinyASR](https://github.com/dkaraush/tinyasr) — ASR engine and INT4 models
- [Silero VAD](https://github.com/snakers4/silero-vad) — voice activity detection
