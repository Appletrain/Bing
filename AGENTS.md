# AGENTS.md — Bing 模组工作守则（`b_js`）

> 写给在本仓库（`Appletrain/Bing`）工作的 agent 与协作开发者。只写已验证的事实；推测会标注。

---

## 0. 仓库与身份

- **仓库**：`https://github.com/Appletrain/Bing`（public，`main` 单分支）
- **工作区位置**：`appletrain-workspace/mods/bing`（L4，依赖 `star-rail-express` + `habitrain-core`）
- **mod id**：`b_js`；**版本**：`1.0.4`（`gradle.properties` 的 `mod_version`，**由人工确认后再改**）
- **主类**：`com.bjs.rolepack.RolePackMod`（main）/ `RolePackClient`（client）
- **许可证**：`GPL-3.0-only`（StarRailExpress 衍生作品，见 `LICENSE` / `NOTICE`）

## 1. 角色

| 角色 | ID | 阵营 | 说明 |
| --- | --- | --- | --- |
| 伊吹萃香 | `b_js:suika` | 杀手 | `sre:role_bootstrap` 绑定同 ID 的数据包角色；`BingSuikaRole` 管理变大/变小、疾跑冲撞、专属商店；无 Mixin |

历史删除内容（不要在代码里找）：梦魇/区区、瘟疫医生、「测试」枪、傀儡/里世界技能、灰度 shader、6 个 Mixin —— 已于 2026-12-04 删除。

## 2. 依赖与 `libs/`

- 构建依赖 Jar **不随仓库提交**（`.gitignore` 已排除 `libs/*.jar`），新环境按 `libs/README.md` 放置：
  - `star_rail_express-5.0.0.jar`（必需，SRE 5.0.0）
  - `wathe-1.3.2.jar`（必需；也可由工作区 `../../shared-libs/` 解析）
  - `habitrain_core-2.0.39.jar`（软依赖，仅 `fabric.mod.json` 声明）
  - `cardinal-components-{base,entity,world,scoreboard,block,chunk,item,level}-6.1.3.jar`（编译期需要）
- `build.gradle` 的解析顺序：`libs/` → `../../shared-libs/` → Maven（`mavenLocal()` / GitHub Packages）。
- 禁止提交 `libs/*.jar`、`build/`、`dist/*.jar`、个人路径与凭据。

## 3. 构建

```bat
cd mods\bing
gradlew.bat clean build --no-daemon
```

- 产物：`build\libs\Bing-<version>.jar`；`assemble` 会同时复制到工作区顶层 `dist/`（可用 `-PappletrainDistDir=<dir>` 覆盖）。
- `gradlew.bat publishToMavenLocal --no-daemon` 供工作区完整构建链（L4）消费。
- Windows 上如遇文件监听报错，附加 `--no-watch-fs`。
- 版本组合：Gradle wrapper `9.5.0` + Loom `1.17.13` + **Mojmap** + Java 21 + MC 1.21.1。

## 4. 同步与推送（重要）

- **没有用户明确确认，禁止执行 `git pull`、工作区 `sync.ps1`、`git commit` 或 `git push`。**
- 每次修改前：先询问用户「是否需要先同步 Appletrain 最新内容」，由用户决定。
- 修改完成且构建通过后：先汇报改动摘要与构建结果，**得到用户明确同意**后再提交并推送。
- 只推 `origin`（Appletrain），只走 `main`；禁止 force push、禁止 `git reset --hard`。
- 提交信息使用 Conventional Commits（如 `feat(suika): ...`、`fix(suika): ...`）。

## 5. 已知坑

- 工作区可能位于非 ASCII 路径（Windows 中文目录）；Gradle 可用，但仓库内新增目录/文件名保持 ASCII。
- 使用 SRE 原生角色 API（`TMMRoles` / `RoleSkill` / `SimpleRoleData`）；不要重复实现框架已有能力。
- 本模组无 Mixin；新增前先读工作区 `.trellis/spec/guides/fabric-1.21.1-pitfalls.md`，评估客户端/服务端隔离与 remap。
- 本地游戏测试：把 JAR 复制到游戏 `mods` 目录后启动；覆盖 JAR 前确认游戏已完全退出。
