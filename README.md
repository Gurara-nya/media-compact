# Media Compact

Media Compact 是一个安卓本地媒体库。通过系统文件选择器多选导入图片或视频，可浏览缩略图、搜索筛选、预览图片和播放视频。

[下载 Android APK](https://github.com/Gurara-nya/media-compact/releases/latest)

媒体和缩略图分别加密，保存在应用内部的私有目录。Android Keystore 保护媒体库密钥，Media3 通过可跳转的解密通道读取视频。导入是复制，源文件可在系统相册或文件管理器中查看。

## 管理媒体库

- 设置页按媒体、缩略图及索引与密钥显示文件占用，并显示设备剩余空间。
- 添加媒体时保存系统授予的文档读写权限。导入完成后可点「移出这批」，也可在媒体详情或原件管理中逐项移出。应用核对原件和库内副本的 SHA-256 与长度后，才向安卓文档提供器请求删除。
- Android 11 及更新版本可在用户授予的相册范围内查找旧导入对应的同内容文件。只有找到唯一匹配时才询问确认，获得系统写入权限并再次校验后移入回收站。
- 播放器支持进度记忆、拖动进度条、画面横划定位、双击前后跳转 10 秒、上下一个视频、倍速、静音、适配、全屏和横屏。播放时长按画面可临时加速，松手恢复。画面设置还可切换内嵌音轨和字幕，或锁定触控。
- 设置页可生成密码保护的 `.mcv` 整库备份。恢复会把媒体追加到当前库，媒体详情也可将单个原件导出到选定位置。卸载或清除应用数据前可先把备份保存到应用之外。
- 「检查更新」手动查询本仓库的 GitHub Releases，发现新版后提供官方 APK 下载。公开发行版使用相同包名和发行签名进行原地更新。

## 构建 APK

在 Android Studio 打开项目，使用 JDK 17 或更新版本及 Android SDK Platform 37.0。命令行可在设置 `JAVA_HOME` 和 `ANDROID_HOME` 后运行以下命令。

```powershell
.\gradlew.bat :app:assembleDebug
```

输出文件位于 `app/build/outputs/apk/debug/app-debug.apk`，支持 Android 8.0 及更新版本。

第三方组件和许可信息随应用资源一起提供。[第三方组件](app/src/main/resources/META-INF/media-compact-third-party.txt)
