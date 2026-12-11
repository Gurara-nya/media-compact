# Media Compact

Media Compact 是一个安卓本地媒体库。它支持从相册或文件多选导入、浏览缩略图、搜索和筛选、预览图片、拖动播放视频以及删除库内副本。

[下载 Android APK](https://github.com/Gurara-nya/media-compact/releases/latest)

原件和缩略图分别分段加密，保存在应用内部的私有目录。Android Keystore 保护媒体库密钥，Media3 通过可跳转的解密通道读取视频。导入是复制，源文件可在系统相册或文件管理器中查看。卸载应用或清除应用数据会移除本机库。

## 构建 APK

在 Android Studio 打开项目，使用 JDK 17 或更新版本及 Android SDK Platform 37.0。命令行可在设置 `JAVA_HOME` 和 `ANDROID_HOME` 后运行以下命令。

```powershell
.\gradlew.bat :app:assembleDebug
```

输出文件位于 `app/build/outputs/apk/debug/app-debug.apk`，支持 Android 8.0 及更新版本。

第三方组件和许可信息随应用资源一起提供。[第三方组件](app/src/main/resources/META-INF/media-compact-third-party.txt)
