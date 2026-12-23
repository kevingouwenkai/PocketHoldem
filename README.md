# 随手德扑 · PocketHoldem

一款离线练习德州扑克的原生 Android 应用。每次轮到你，可以先想好打法，再打开「实时教练」查看建议和计算过程。只有你点选动作后，牌局才继续。

<p align="center">
  <img src="docs/screenshots/six-player.png" width="30%" alt="六人桌，翻牌前轮到玩家行动">
  <img src="docs/screenshots/coach.png" width="30%" alt="九人桌翻牌，展开实时教练查看估算权益和过牌建议">
  <img src="docs/screenshots/raise.png" width="30%" alt="选择加注金额并确认">
</p>

## 1.1 · 六人锦标赛

安装后打开「随手德扑·赛」，点顶部桌名 → 六人锦标赛。并存版包名为 `com.pocketpractice.holdem.cup`，和 1.0 的签名不同。保留旧版即可，旧进度不会迁移。下方截图展示普通练习。

- 每人 1,000 虚拟筹码，固定总量 6,000。无充值、真钱或奖励兑换。每 6 手升一级，大盲依次为 20、30、50、80、120、200、300、500、800、1,200、2,000、3,000、6,000、12,000，之后封顶，小盲为大盲一半。
- 顶部显示手数、剩余人数或单挑阶段、级别与大小盲。点「排名」查看实时榜，进行中的一手按发牌前筹码排序。普通练习仍以 BB 显示。
- 结算完主池和边池后才判定淘汰，不补筹码。同手出局按本手开始时筹码从多到少排列，相同时按庄家左侧起顺时针顺序排。单挑时庄家兼小盲。
- 出局后可点「模拟至完赛」得到完整名次，模拟中可关闭暂停。最终排名页可开始新比赛。三种模式独立存档。
- 教练仍在行动前按需展开，建议基于筹码权益，不包含锦标赛奖金模型。

## 开始练习

- **切换桌型**　点顶部桌名选择六人桌或九人桌。两张桌的进度分别保存在设备上，退出后可以继续。
- **自己做决定**　可以过牌、下注、弃牌、跟注、加注或全下。可用动作随局面变化。加注金额表示本轮合计投入，确认后才会提交。
- **随手看提示**　在行动区打开教练，点「怎么算的」查看计算过程。下一次轮到你时提示会收起。左上角可以选择完整提示、只看概率或自主练习。
- **观察对手**　点对手头像查看风格。电脑玩家会根据位置、牌力和下注历史作出不同选择。

仅使用虚拟筹码。普通练习每人起始 100 BB，1 BB 代表一个大盲注。应用无需登录，没有申请网络或其他系统权限。

## 教练怎么算

假设你拿着 8♠ 7♦，翻牌是 6♣ 5♥ K♠。任何一张 4 或 9 都能让你成顺，共有 8 张补牌。

| 你能看到几张牌 | 命中至少一张补牌的概率 |
| --- | --- |
| 只看转牌 | 8 ÷ 47 ≈ 17.0% |
| 一直看到河牌 | 1 − (39 ÷ 47) × (38 ÷ 46) ≈ 31.5% |

命中补牌不保证赢下底池。教练会把成牌概率、摊牌权益和跟注门槛分开解释。

- `Game.view(0)` 只向教练提供玩家底牌和公开局面，隐藏对手暗牌和未发出的牌。
- 摊牌权益估算你平均分到的底池份额，计入平局与边池资格。大多数场景使用抽样模拟，河牌只剩一名对手时枚举可能的底牌组合。
- 跟注门槛是本次需补的筹码除以跟注后能争夺的底池。后续下注和对手弃牌会影响决策。行动建议采用经验策略，未求解博弈均衡。

## 构建 APK

运行环境为 Android 8.0 及以上。构建使用 Linux x86_64、Python 3.9+、OpenJDK 21、curl 和 unzip。首次构建会下载并校验 Android SDK 和 Java 编译器。

```sh
export POCKET_SDK="$HOME/.cache/pocket-holdem/sdk"
export POCKET_SIGNING_DIR="$HOME/.local/share/pocket-holdem/signing"
python3 native/get_tools.py
python3 native/build.py
```

构建产物为 `PocketHoldem-1.1.apk`。首次运行会生成本地签名，后续覆盖安装需保留同一签名。详见 [Android 构建说明](native/README.md)。

## 运行测试

```sh
python3 native/test.py
```

测试脚本在 JVM 上使用校验过的 `org.json` 和 Eclipse ECJ。Android 应用使用系统提供的 JSON 实现。测试覆盖五张牌的全部组合、六人和九人牌局、边池分配、短筹码全下、存档恢复、教练可见信息、100 场完整锦标赛及固定牌序下的同手淘汰排序。

## 项目结构

| 源文件 | 职责 |
| --- | --- |
| [Game.java](native/src/com/pocketpractice/holdem/Game.java) | 洗牌、行动顺序、牌型判断、结算、电脑对手和存档 |
| [Coach.java](native/src/com/pocketpractice/holdem/Coach.java) | 对手范围、权益模拟、补牌分析和建议 |
| [TableView.java](native/src/com/pocketpractice/holdem/TableView.java) | 原生牌桌绘制和座位交互 |
| [MainActivity.java](native/src/com/pocketpractice/holdem/MainActivity.java) | 操作面板、提示开关、设置和进度保存 |

## 许可

项目原创代码使用 [MIT 许可证](LICENSE)。[Lucide](https://lucide.dev/) 图标及其衍生素材的许可见 [第三方声明](native/assets/LICENSE.txt)。头像来自 Zoish 的 [Notionists](https://www.dicebear.com/styles/notionists/)，通过 DiceBear 生成，采用 CC0 1.0。
