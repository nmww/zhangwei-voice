# 张维语音 (Zhangwei Voice)

端侧离线语音识别 Android 演示应用，基于 [TinyASR](https://github.com/dkaraush/tinyasr)（Zipformer + INT4 量化）。

**音频完全在本地处理，不联网、不上传云端。**

## 功能

- 中文 + 英语（含西班牙语/意大利语/葡萄牙语）离线实时听写
- 流式识别：边说边出结果，句末二次重解码提升准确率
- 语种自动识别（tinylid）
- 标点、大小写、单词时间戳
- 实时波形可视化
- 趣味玩法：语音遥控小球（说"上/下/左/右"）

## 技术栈

- 识别引擎：[TinyASR](https://github.com/dkaraush/tinyasr)（Rust，零第三方依赖）
- JNI 桥：Rust + `jni` crate
- UI：Kotlin + Jetpack Compose（Material 3）
- 构建：GitHub Actions（云端交叉编译 arm64-v8a）

## 构建

构建完全在 GitHub Actions 中完成，无需本地环境，见 [`.github/workflows/build.yml`](.github/workflows/build.yml)：

1. 下载并解压 TinyASR 模型（`zh`、`en-es-it-pt`、VAD、语种识别、段落）
2. 用 `cargo-ndk` 交叉编译 Rust JNI 库到 `arm64-v8a`
3. 用 Gradle 打包 `assembleDebug`
4. 上传 APK artifact（`workflow_dispatch` 时额外发布 Release）

## 目录结构

```
rust/     Rust JNI 桥（依赖 tinyasr + jni）
android/  Android 应用（Kotlin + Compose）
```

## 许可

本项目（含集成的模型）遵循 **GPL-3.0-or-later**，见 [LICENSE](LICENSE)。TinyASR 及模型版权归原作者（Telegram）。语音活动检测使用 [Silero VAD](https://github.com/snakers4/silero-vad)（MIT）。

## 致谢

- [TinyASR](https://github.com/dkaraush/tinyasr) — 语音识别引擎与 INT4 模型
- [Silero VAD](https://github.com/snakers4/silero-vad) — 人声检测
