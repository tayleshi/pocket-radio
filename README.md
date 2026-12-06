# 随身收音机 · 开源版

一款安卓网络收音机。用旋钮播放和暂停，收藏常听的电台，设好时间自动停止。也可以退到桌面继续听，或者手动进入横屏专注模式。

## 使用

1. 打开应用，点「添加电台」。需要找电台时，点「去浏览器打开 Radio Browser」。
2. 在电台网站查找「音频流」或「第三方播放器」选项，复制该电台允许使用的 HTTPS 音频地址。
3. 回到应用，长按「HTTPS 音频地址」输入框，点「粘贴」。可以填写电台名称，然后点「添加并播放」。
4. 点电台旁的爱心加入收藏。回到「收听」用旋钮控制播放，或用刻度和上下台按钮切换已添加的电台。

应用从空列表开始。节目音频、台标、第三方直播清单和预置播放地址均不随源码分发。外部目录可通过 [Radio Browser 项目主页](https://www.radio-browser.info/) 访问。

练习粘贴时，可以打开 [SomaFM 官方的 Groove Salad 第三方播放器说明](https://somafm.com/groovesalad/directstreamlinks.html)，在 MP3 栏找到「Direct Server」，复制该行的 HTTPS 地址。按页面说明用于个人收听。

## 从源码构建

需要 Android SDK 37、JDK 17 或更新版本。首次构建需要联网下载 Gradle 和项目依赖。Windows 下从仓库根目录运行：

```powershell
.\gradlew.bat :app:assembleDebug
```

APK 位于 `app/build/outputs/apk/debug/`。调试包仅供本地构建和测试。应用支持 Android 9 及以上版本，开源版使用独立包名 `cn.pocketradio.opensource`。

## 许可与声明

项目自有源码和界面采用 [MIT License](LICENSE)。欢迎自由使用、修改和再分发，包括商用，条件见许可证。第三方项目依各自适用的许可提供。

- [发布声明、免责声明与隐私说明](发布声明.md)
- [第三方许可与服务](THIRD_PARTY_NOTICES.md)

## 贡献

欢迎通过 GitHub Issues 报告问题，通过 Pull Request 提交改进。提交素材时请附上出处和允许再分发的许可。示例以合成测试数据或明确允许再分发的内容为准。

- [@tayleshi](https://github.com/tayleshi) 发起项目、提出功能需求并参与真机测试。
- [ChatGPT（Codex）](https://github.com/codex)（AI 开发助手）协助界面、Android 功能、测试和开源文档。
