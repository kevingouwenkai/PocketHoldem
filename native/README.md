# 随手德扑 1.2

面向 Android 8.0 及以上版本的离线德州扑克练习应用，支持六人桌、九人桌与六人锦标赛。牌桌、操作面板与行动前可展开的教练提示均采用 Java 和 Android 原生视图实现，无需浏览器、WebView 或网络权限。

## 源码与静态资源

- `src/com/pocketpractice/holdem/` 包含启动页 MainActivity 和原生应用逻辑。
- `assets/` 存放界面所需的 PNG 图片。脚本打包此目录下的 PNG 和图标许可证 LICENSE.txt。
- `res/` 包含启动图标、配色及主题。
- `AndroidManifest.xml` 定义包名 `com.pocketpractice.holdem.voice`、versionCode 4、versionName 1.2、最低 API 26 和目标 API 35。

## 生成安装包

在 Linux x86_64 上准备 Python 3.9+、OpenJDK 21（含 java 与 keytool）、curl 和 unzip。以下命令从包含 native 目录的项目根执行。

```sh
export POCKET_SDK="$HOME/.cache/pocket-holdem/sdk"
export POCKET_SIGNING_DIR="$HOME/.local/share/pocket-holdem-voice/signing"
python3 native/get_tools.py
python3 native/build.py
```

第一条 Python 命令下载并核验 Android SDK Platform 35、Build Tools 35 和 Eclipse ECJ。以后可以离线执行第二条命令。构建脚本会核对签名、对齐、应用信息、权限及每张图片的内容，验证通过后在项目根目录生成或原子替换 `PocketHoldem-1.2.apk`。也可通过 `--out` 指定另一个目录中新的 APK 路径。

生产模式必须提供语音版原签名环境。签名后校验证书 SHA-256 为 `d8e37609c1f4fe60b29b9b8957969381fef6402c368ac9633154824ba7c98f15` 才输出正式版。语音版独立安装，与 1.0、1.1 的本地进度相互隔离。正式模式不会自动生成签名。

- `python3 native/build.py --unsigned` 生成对齐未签名包，仅供持有语音版签名的授权构建环境使用。
- `python3 native/build.py --test-key` 使用隔离的本地测试签名，只输出 `PocketHoldem-1.2-TEST.apk`，仅限没有正式版的设备或模拟器。不要为安装测试包而卸载正式版。
- `python3 native/test.py` 运行规则、教练、存档、赛事和播报测试。
- `res/raw/` 的低音量循环音乐由 Sound 为本项目原创，时长 63.75 秒。六种短音使用衰减谐波、滤波噪声合成。私人续作文件、签名和口令不在源码中。
- 活动层仅在实时行动前后、进入牌桌与查看排名时请求声音。模拟完赛中间步骤不产生声音。Narrator 不读暗牌。TableAudio 使用系统离线普通话、媒体音量和系统音频焦点，离开前台即停止。系统没有合适的本地中文语音时不请求在线语音。
