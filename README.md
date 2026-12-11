# Media Compact

Media Compact 是一个安卓本地媒体库。它支持从相册或文件多选导入、浏览缩略图、搜索和筛选、预览图片、拖动播放视频以及删除库内副本。

[下载 Android APK](https://github.com/Gurara-nya/media-compact/releases/latest)

媒体和缩略图分别加密，保存在应用内部的私有目录。Android Keystore 保护媒体库密钥，Media3 通过可跳转的解密通道读取视频。导入是复制，源文件可在系统相册或文件管理器中查看。

## 管理媒体库

- 设置页按媒体、缩略图及索引与密钥显示文件占用，并显示设备剩余空间。
- 在「清理源文件」中逐项确认。应用读取加密库内副本并与系统所选原件核对 SHA-256 和长度，校验一致后才向安卓文档提供器请求删除。通过相册导入、早期版本导入或授权已失效的条目可以手动选择对应原件。
- 设置页可生成密码保护的 `.mcv` 整库备份。恢复会把媒体追加到当前库，媒体详情也可将单个原件导出到选定位置。卸载或清除应用数据前可先把备份保存到应用之外。
- 「检查更新」手动查询本仓库的 GitHub Releases，发现新版后提供官方 APK 下载。公开发行版使用相同包名和发行签名进行原地更新。

## 构建 APK

在 Android Studio 打开项目，使用 JDK 17 或更新版本及 Android SDK Platform 37.0。命令行可在设置 `JAVA_HOME` 和 `ANDROID_HOME` 后运行以下命令。

```powershell
.\gradlew.bat :app:assembleDebug
```

输出文件位于 `app/build/outputs/apk/debug/app-debug.apk`，支持 Android 8.0 及更新版本。

第三方组件和许可信息随应用资源一起提供。[第三方组件](app/src/main/resources/META-INF/media-compact-third-party.txt)
