# Bing —— StarRailExpress 角色扩展包

一个面向 **StarRailExpress**（SRE）的独立角色扩展模组：在 SRE 原版框架上，用**完全独立的实现**
提供东方 Project 角色「**伊吹萃香**」（`b_js:suika`）。

- 版本：**1.0.3**
- Minecraft：**1.21.1**（Fabric，Java 21，Mojmap）
- 依赖 StarRailExpress 5.1.0 与 HabiTrain Core 2.2.0，须配套使用包含职业声明、胶囊和冷却归属接口的同批构件。
- 产物为 `Bing-1.0.3.jar`。

## 角色

### 伊吹萃香（`b_js:suika`）

| 项 | 值 |
|---|---|
| 阵营 | 杀手（与原版 `THSuikaRole` 一致） |
| 体力 | 平民的 100 倍 |
| 刷新 | 默认最多 1 个 / 需 18 人 / 概率 5000（万分比 50%） |
| 体型修饰符 | **系统随机不会**获得「矮小 / 高大 / 侏儒」；管理员指令可强制分配 |
| 其他 | 杀手直觉、黑暗夜视；`touhou` 标记 |

两个技能由 Core v2 随职业声明，使用 SRE 原生按键与 HUD。

| 技能 | 按键 | 冷却 | 效果 |
|---|---|---|---|
| 变大 | **G** | 60 秒 | 体型 ×2、变慢；疾跑冲撞玩家（击退 2 秒 CD、击杀 30 秒 CD）；自动破手铐；免疫手铐 |
| 变小 | **左 Shift + G** | 60 秒 | 10 秒小体型 + 速度 I；小体型时喝酒获得 10 秒速度 II |

- 变大后**再按 G 无反应**；恢复原体型只能使用**还原胶囊**（恢复时会立即清除变大残留效果）。
- 冲撞规则：不施加 debuff；撞到处于控制状态（定身/手铐类）的玩家直接击杀；被护盾挡住也消耗一次击杀名额，之后再有控可正常击杀；每个目标每次变大最多死一次；每 3 人进入 30 秒击杀冷却。

还原胶囊与切换形态会清空本次冲撞的命中记录和击杀计数，保留两个技能各自的倒计时。换角、玩家重置、局末、断线和停服时先移除萃香施加的属性、药水与冷却，再释放玩家状态。同局重连沿用游戏的身份和观战规则，以普通体型返回。

### 商店

伊吹瓢 100 / 还原胶囊 50 / 西瓜 25 / 两个 0 元冷却指示假商品 / 默认刀。

## 构建

普通职业可参考工作区的 `mods/habitrain-core/src/roleExample/java/example/MinimalRole.java`。该样例只用一个自施放技能、一个玩家状态和一个分配钩子，独立编译时不需要 SRE 的原生类型。运行游戏仍需 SRE 和 Core 主包。

Bing 的技能由 `RoleSkillSpec.self` 声明。其余玩法仍通过 SRE `:role-api` 编译，按成品类引用归类如下。

| 功能 | 原生类型 |
| --- | --- |
| 角色工厂与抽取 | `NormalRole`、`SRERole`、`SRERole.MoodType`、`TMMRoles`、`Color`、`InitModRolesMax`、`HMLModifiers`、`SREModifier` |
| 商店、饮品与冲撞 | `ShopContent`、`ShopEntry`、`CocktailItem`、`FunnyItems`、`HandCuffsItem`、`ModEffects`、`GameConstants`、`GameConstants.DeathReasons`、`GameUtils` |
| 状态与退出 | `SREAbilityPlayerComponent`、`SREAbilityPlayerComponent.SkillState`、`SREGameWorldComponent`、`OnGameEnd`、`ResetPlayerEvent` |

先在工作区根目录执行 `./sync.sh` 和 `./build-all.sh`。Windows PowerShell 使用 `.\sync.ps1` 和 `.\build-all.ps1`。内部依赖通过 Maven 解析，第三方文件见 [依赖说明](libs/README.md)。随后可单独构建本仓。

```bat
gradlew.bat clean build --no-daemon
```

- 产物：`build\libs\Bing-1.0.3.jar`；`assemble` 会同时复制到工作区顶层 `dist/`。
- 在工作区中可执行 `publishToMavenLocal`，供下游模组通过 Maven 消费。
- 本仓库已作为 `appletrain-workspace` 的 L4 模组接入（`workspace.manifest.json` 中 `bing` 为 `active`）。

## 项目结构

```
src/main/java/com/bjs/rolepack/
├── RolePackMod.java              # main 入口
├── RolePackClient.java           # client 入口（无自定义按键）
└── role/
    ├── BingSuikaRole.java        # 角色逻辑（体型 / 冲撞 / 商店 / 喝酒 / 事件清理）
    ├── SuikaState.java           # 服务端玩家槽位与效果归属
    └── SuikaRoleProvider.java    # Core v3 角色、技能、状态和退出回调
src/main/resources/
├── fabric.mod.json
└── assets/b_js/lang/{zh_cn,en_us}.json
```

## 许可证

本项目为 StarRailExpress 的衍生作品，按上游要求使用 **GPL-3.0-only** 许可，详见 [LICENSE](LICENSE) 与 [NOTICE](NOTICE)。

本项目**不包含**任何第三方依赖 JAR；请勿将 `libs/` 内的第三方 JAR 提交到公开仓库。
