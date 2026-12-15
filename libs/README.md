# libs/ — 本地第三方依赖（不随仓库分发）

本仓库不包含第三方依赖 JAR（体积与许可证原因）。构建前请把以下 JAR 放进本目录，
文件名必须与 `build.gradle` 中的 `files("libs/...")` 一致：

| 文件 | 说明 |
|---|---|
| `star_rail_express-5.0.0.jar` | **必需**。StarRailExpress 5.0.0（mod id `starrailexpress`），需为 **2026-12-14 之后**、包含商店冷却 API（`ShopEntry#usesItemCooldownAsShopCooldown` / `getPurchaseCooldownTicks`）的构建；可从游戏整合包的 mods 目录获取，或从 StarRailExpress 源码执行 `./gradlew build` 后取 `build/libs/star_rail_express-5.0.0.jar`。旧版（4.3.0、2026-12-06 旧 5.0.0 等）缺少该 API，无法编译 1.0.3+。 |
| `wathe-1.3.2.jar` | **必需**。代码直接引用 `dev.doctor4t.wathe.util.ShopEntry.Type`。 |
| `habitrain_core-2.0.39.jar` | 构建脚本中列出的前置；源码本身不直接引用其类，可换成任意当前版本（改 `build.gradle` 文件名即可）。 |
| `cardinal-components-base-6.1.3.jar` | 编译期需要（SRE 的 API 类型引用 CCA）。 |
| `cardinal-components-entity-6.1.3.jar` | 同上 |
| `cardinal-components-world-6.1.3.jar` | 同上 |
| `cardinal-components-scoreboard-6.1.3.jar` | 同上 |
| `cardinal-components-block-6.1.3.jar` | 同上 |
| `cardinal-components-chunk-6.1.3.jar` | 同上 |
| `cardinal-components-item-6.1.3.jar` | 同上 |
| `cardinal-components-level-6.1.3.jar` | 同上 |

> 注意：`wathe` 的许可证为 ARR（All Rights Reserved），不要把它提交到公开仓库。
> SRE / habitrain / CCA 的 JAR 同样建议只本地放置，不要随仓库分发。
