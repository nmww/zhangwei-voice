# TinyASR 语音

[![APK 下载量](https://img.shields.io/github/downloads/nmww/zhangwei-voice/total?style=flat-square&label=APK%20%E4%B8%8B%E8%BD%BD)](https://github.com/nmww/zhangwei-voice/releases/latest)
[![最新版本](https://img.shields.io/github/v/release/nmww/zhangwei-voice?style=flat-square&label=%E6%9C%80%E6%96%B0%E7%89%88%E6%9C%AC)](https://github.com/nmww/zhangwei-voice/releases/latest)
[![Stars](https://img.shields.io/github/stars/nmww/zhangwei-voice?style=flat-square)](https://github.com/nmww/zhangwei-voice/stargazers)
[![构建](https://img.shields.io/github/actions/workflow/status/nmww/zhangwei-voice/build.yml?style=flat-square&label=%E6%9E%84%E5%BB%BA)](https://github.com/nmww/zhangwei-voice/actions/workflows/build.yml)
[![许可证](https://img.shields.io/github/license/nmww/zhangwei-voice?style=flat-square&label=%E8%AE%B8%E5%8F%AF%E8%AF%81)](https://github.com/nmww/zhangwei-voice/blob/main/LICENSE)

![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white)
![Rust](https://img.shields.io/badge/Rust-edition%202024-000000?style=flat-square&logo=rust&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-1.9.22-7F52FF?style=flat-square&logo=kotlin&logoColor=white)

端侧离线语音识别 Android 应用，基于 [TinyASR](https://github.com/dkaraush/tinyasr)（Zipformer + INT4 量化）。

**音频完全在本地处理，不联网、不上传云端。**

<p align="center"><img src="https://modeai-lsky.ms.show/i/2026/12/29/6b336e7f5f9c8.jpg" width="320" alt="界面预览" /></p>

## 功能

- 中文 + 英语（含西班牙语/意大利语/葡萄牙语）离线实时听写
- 流式识别：边说边出结果，句末二次重解码提升准确率
- 语种自动识别（tinylid）
- 标点、大小写、单词时间戳、段落分割
- 界面中英双语（跟随系统语言自动切换）
- 实时波形可视化
- 趣味玩法：语音遥控小球（说"上/下/左/右"）

## 下载

最新 APK 见 [Releases](https://github.com/nmww/zhangwei-voice/releases/latest)。

**在用？** 花 20 秒登记一下设备，让作者知道有多少人在用：

- [使用登记表](https://modeai-quickform.ms.show/p/QCtyZxqV4GD)
- [实时数据大屏](https://modeai-quickform.ms.show/p/QCtyZxqV4GD/screen)

## 项目数据

<!-- STATS:START -->
_更新于 2027-01-02_

- **APK 下载：** 113
- **仓库浏览（近 14 天）：** 298（77 位独立访客）
- **克隆（近 14 天）：** 235（109 位独立克隆者）
- **使用登记提交：** 11
<!-- STATS:END -->

## 技术栈

- 识别引擎：[TinyASR](https://github.com/dkaraush/tinyasr)（Rust，零第三方依赖）
- JNI 桥：Rust + `jni` crate
- UI：Kotlin + Jetpack Compose（Material 3）
- 构建：GitHub Actions（云端交叉编译 `arm64-v8a` + `x86_64`）

## 构建

构建完全在 GitHub Actions 中完成，无需本地环境，见 [`.github/workflows/build.yml`](.github/workflows/build.yml)：

1. 下载并解压 TinyASR 模型（`zh`、`en-es-it-pt`、VAD、语种识别、段落）
2. 用 `cargo-ndk` 交叉编译 Rust JNI 库到 `arm64-v8a` + `x86_64`
3. 用 Gradle 打包 `assembleDebug`
4. 上传 APK artifact（`workflow_dispatch` 时额外发布 Release）

> 注：TinyASR 仅支持 aarch64 与 x86_64（无 32 位 ARM 内核），因此不含 `armeabi-v7a`。

## 目录结构

```
rust/     Rust JNI 桥（依赖 tinyasr + jni）
android/  Android 应用（Kotlin + Compose）
```

## Gitee 镜像

同步镜像到 Gitee：[markets2022/zhangwei-voice](https://gitee.com/markets2022/zhangwei-voice)

[![Gitee stars](https://img.shields.io/gitee/stars/markets2022/zhangwei-voice?style=flat-square)](https://gitee.com/markets2022/zhangwei-voice/stargazers)
[![Gitee forks](https://img.shields.io/gitee/forks/markets2022/zhangwei-voice?style=flat-square)](https://gitee.com/markets2022/zhangwei-voice/members)
[![Gitee watchers](https://img.shields.io/gitee/watchers/markets2022/zhangwei-voice?style=flat-square)](https://gitee.com/markets2022/zhangwei-voice)
[![Gitee license](https://img.shields.io/gitee/license/markets2022/zhangwei-voice?style=flat-square)](https://gitee.com/markets2022/zhangwei-voice/blob/master/LICENSE)
[![Gitee issues](https://img.shields.io/gitee/issues/markets2022/zhangwei-voice?style=flat-square)](https://gitee.com/markets2022/zhangwei-voice/issues)

## 许可

本项目（含集成的模型）遵循 **GPL-3.0-or-later**，见 [LICENSE](LICENSE)。TinyASR 及模型版权归原作者（Telegram）。语音活动检测使用 [Silero VAD](https://github.com/snakers4/silero-vad)（MIT）。

## 致谢

- [TinyASR](https://github.com/dkaraush/tinyasr) — 语音识别引擎与 INT4 模型
- [Silero VAD](https://github.com/snakers4/silero-vad) — 人声检测
