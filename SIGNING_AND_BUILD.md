# 编译、签名与安装说明

## 1. 环境准备

- JDK 17 或 21
- Android SDK Platform 36 (`android-36`)
- Gradle 8.9+（使用工程自带 `./gradlew`）

## 2. 构建 Debug APK

```bash
./gradlew :app:assembleDebug
```

输出路径：
`app/build/outputs/apk/debug/app-arm64-v8a-debug.apk`

## 3. Release 签名配置

为避免将私钥提交至代码仓库，本工程通过根目录 `keystore.properties` 配置签名：

1. 生成自己的发布签名密钥库：
   ```bash
   keytool -genkeypair -v -keystore streamseal-release.jks -alias streamseal \
     -keyalg RSA -keysize 4096 -validity 10000
   ```
2. 在项目根目录创建 `keystore.properties`：
   ```properties
   storeFile=streamseal-release.jks
   storePassword=YOUR_STORE_PASSWORD
   keyAlias=streamseal
   keyPassword=YOUR_KEY_PASSWORD
   ```
3. 执行构建：
   ```bash
   ./gradlew :app:assembleRelease
   ```

输出路径：
`app/build/outputs/apk/release/app-arm64-v8a-release.apk`

> 注意：如无 `keystore.properties`，Gradle 会生成未签名的 `app-arm64-v8a-release-unsigned.apk`。公开分发前请务必使用您自己妥善保管的私钥签名。

## 4. 安装到 Android 16 ARM64 真机

```bash
adb install -r app/build/outputs/apk/debug/app-arm64-v8a-debug.apk
```
