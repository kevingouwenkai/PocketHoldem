# 随手德扑 1.1

面向 Android 8.0 及以上版本的离线德州扑克练习应用，支持六人桌、九人桌与六人锦标赛。牌桌、操作面板与行动前可展开的教练提示均采用 Java 和 Android 原生视图实现，无需浏览器、WebView 或网络权限。

## 源码与静态资源

- `src/com/pocketpractice/holdem/` 包含启动页 MainActivity 和原生应用逻辑。
- `assets/` 存放界面所需的 PNG 图片。脚本打包此目录下的 PNG 和图标许可证 LICENSE.txt。
- `res/` 包含启动图标、配色及主题。
- `AndroidManifest.xml` 定义包名 `com.pocketpractice.holdem.cup`、versionCode 3、versionName 1.1、最低 API 26 和目标 API 35。

## 生成安装包

在 Linux x86_64 上准备 Python 3.9+、OpenJDK 21（含 java 与 keytool）、curl 和 unzip。以下命令从包含 native 目录的项目根执行。

```sh
export POCKET_SDK="$HOME/.cache/pocket-holdem/sdk"
export POCKET_SIGNING_DIR="$HOME/.local/share/pocket-holdem/signing"
python3 native/get_tools.py
python3 native/build.py
```

第一条 Python 命令下载并核验 Android SDK Platform 35、Build Tools 35 和 Eclipse ECJ。以后可以离线执行第二条命令。构建脚本会核对签名、对齐、应用信息、权限及每张图片的内容，验证通过后在项目根目录生成或原子替换 `PocketHoldem-1.1.apk`。也可通过 `--out` 指定另一个目录中新的 APK 路径。

首次构建会在私有签名目录生成 pocket.p12 和 pocket.pass，请分别保密备份，不要加入源码。未设置 POCKET_SIGNING_DIR 时，默认路径为临时目录 /tmp/pocket-android-private。若需覆盖安装，后续版本须沿用原签名。升级版本号时请同步更新清单与 build.py 中的版本检查。
