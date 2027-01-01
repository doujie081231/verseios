# iOS 等价迁移总方案（0 误差）

> 目标：把 Android 启动器（`D:\Verse Explorer X\Verse Android`，模块 `VerseApp`）的全部用户可见功能，
> 等价迁移到 iOS（`d:\Verse Explorer X\verseios`），并把"等价"变成可检查、可回归、差异可清零的工程约束。

---

## 1. "等价"的可执行定义

"0 误差"不是口号，必须可判定。以下六条全部成立才算等价，缺一不可：

| 维度 | 判定标准 | 检查手段 |
|---|---|---|
| 功能等价 | 入口、页面、状态机、错误分支与安卓逐条对应 | 逐页对照表（第 5 节）+ 用例清单 |
| 视觉等价 | 尺寸、圆角、边框、颜色、字号、字重、间距、动画时长/曲线/缩放/透明度数值一致 | 常量集中在 `tokens`，页面禁止字面量（6.2） |
| 文案等价 | 同一位置同一字符串（含标点、省略号形式） | 文案抽取比对脚本（6.1） |
| 数据等价 | 同一存储键、同一目录结构、同一协议（如账户 6 列、`CURRENT_VERSION_KEY`） | 契约测试（6.5） |
| 行为等价 | 手势阈值、速度判定、越界阻尼、降级路径、默认值一致 | 逐行为点核对表 |
| 差异清零 | `docs/ios-diff-registry.md` 中"未登记差异"为 0 条 | 评审门禁 |

> 明确排除项：字体栅格化、GPU 驱动差异导致的**像素级**不可控偏差。此类以"参数等价 + 截图像素容差 ≤ 阈值"判定，且在差异登记表中作为**唯一允许的常驻条目**记录。

---

## 2. 总架构：单源共享 UI + 双端适配层

0 误差的根本解法不是"照着安卓再写一遍"，而是**只写一份**。

```
VerseUI/commonMain        ← 页面 / 组件 / tokens（尺寸·色·动画）/ 文案 / 状态模型（唯一真源）
        ↑                        ↑
VerseApp（Android 壳）    VerseIOS（iOS 壳）
  适配器：现有 ViewModel     适配器：通知桥 + NSUserDefaults / ObjC 桥
        ↑                        ↑
   引擎 / JRE / 插件 / 传输 / 账户（平台能力）
```

四条硬规则：

- **R1 页面只写一份**：页面 Composable 必须位于 `VerseUI/src/commonMain`，禁止两端各存一份副本。
- **R2 常量单一来源**：所有 dp/sp/颜色/动画参数集中在 `VerseUI/.../tokens/`，页面内不得出现字面量。
- **R3 页面不碰平台 API**：`commonMain` 不得 import `platform.*` / `android.*`；能力一律通过 host 接口注入（现有 `VerseEngineProvider`、`VerseAccountProvider`、`VerseModpackProvider`、`VerseHorizonProvider` 就是这套模式）。
- **R4 差异必须登记**：任何"做不到完全一致"的点，写入 `docs/ios-diff-registry.md`（编号、位置、原因、等价替代方案、负责人），**未登记即视为缺陷**。

---

## 3. 现状矩阵（基线）

| 模块 | 安卓 | iOS 现状 | 等级 |
|---|---|---|---|
| 主页 / 卡片网格 | `HomeScreen` + `HomeGrid` | 共享 `home/` 已迁移 | A 已等价 |
| 资源中心·版本下载 | `ResourcesScreen` 第 1 类 + `VersionsScreen` | `resources/VersionsList` + `IosDownloadPage` | A |
| 资源中心·整合包 | `ModpacksScreen` + `ModpackDetail` | 共享 `ResourceSearchPage` + 详情/安装 | A（实例管理见阶段 C） |
| 资源中心·模组 | `ModsScreen` + `InstalledModsScreen` | 共享 `ResourceSearchPage` + 共享 `InstalledModsPage` | A |
| 资源中心·材质包 / 光影 | 同左 | 共享 `ResourceSearchPage`（筛选差异由参数表达） | A |
| 资源中心·数据包 / 地图 | 有分类 + 详情路由 | 共享 `ResourceSearchPage` + 数据包/地图列表与安装（`datapacks/`、`saves/<世界名>/`），iOS 未接分类 | B 安卓已单源，iOS 待接线 |
| 已安装版本 | `InstalledVersionsScreen` | `InstalledVersionsPage` | A |
| 版本设置 | `VersionSettingsScreen` | `VerseVersionSettingsPage` | B 字段待对齐 |
| 版本详情 | `VersionDetailScreen` + `VersionDetailComponents` | 共享 `VerseVersionInstallPage`（下载源/加载器/版本选择/安装流程/命名/移动数据确认） | A 已单源 |
| 账户 | `AccountsScreen` + `AccountsComponents` | `AccountsPage`（已等价重写） | A（除 authlib） |
| 皮肤库 | 共享 `VerseSkinPage`（公开皮肤库，一键换肤） | 同一共享实现；iOS 未接服务时回落「当前皮肤」概览 | A 安卓已单源，iOS 待接线 |
| 联机 | `LanScreen` | `LanPage` | A |
| 传输 | 已插件化 | `TransferPage`（sculk） | B 需与插件体系对齐 |
| 插件 | `PluginsScreen` + `PluginSlot` + 插件分类 | 无 | C 整块缺失 |
| Java / JRE 管理 | `JavaScreen` + `JavaComponents` | 共享 `VerseJavaSettingsPage`（运行时清单/安装/GC/参数预览/自定义参数）；iOS 未接服务 | B 页面已单源，iOS 待接线 |
| 设置 | 共享 `VerseLauncherSettingsPage`（6 子页） | 同一共享实现 + 平台插槽（布局仓库/指针外形/致谢许可） | A 已单源 |
| 问题反馈 | `ConsoleScreen`（+`FeedbackRepository`） | 共享 `VerseFeedbackPage` + 两端 `VerseFeedbackService` | A 已单源 |
| 控制布局 | — | `ControlLayoutsPage` | 需反向确认 |
| Rust 版（Horizon） | `HorizonScreen` + `HorizonPrep` | `HorizonPage` + iOS 引擎静态库 + 准备流程 | A（运行期待真机验证） |

完成度粗算：页面级约 85%；剩余为 **2 个整块能力（插件、Java 管理）+ 3 个中等页面（已装模组管理、版本详情、地图/数据包）+ 若干页面内字段对齐**。

---

## 4. 分批实施

### 阶段 A：收编已迁移页面（消除双份实现）

目的：把"iOS 复刻版"与"安卓原版"合并为一份，从机制上消除误差来源。

- 将已在共同层实现的页面接入安卓壳：账户、下载页与下载弹窗、Rust 版、安装流程卡、已安装版本、版本设置。
- 删除 `VerseApp/.../ui/` 下对应副本（`AccountsScreen.kt`、`AccountsComponents.kt`、`HorizonScreen.kt` 的 UI 部分等），改为调用共享页 + 保留 ViewModel 作为适配器。
- 若 `VerseUI` 尚未提供 Android 源集互操作（现有 `compileDebugKotlinAndroid` 任务已可编译，具备条件），补齐 `androidMain` 的 `actual` 适配。

验收：同一 Composable 文件被两端引用；两端构建通过；差异登记表无新增。

### 阶段 B：资源中心补全（数据包 / 地图）

- 共享 `resourceEntries` 扩展到 7 类（版本/整合包/模组/材质包/数据包/地图/光影）。
- 新增共享页面：数据包与地图的列表/详情/安装目标（`datapacks/`、`saves/` 或实例目录映射）。
- 对齐安卓的安装目标目录与"未找到实例目录"的降级文案。

验收：7 类入口全部可点开、可搜索、可下载、可落盘，落盘路径与安卓一致。

### 阶段 C：实例内容管理

- 新增共享页 `InstalledModsPage`：按版本列出已装模组，支持启停（`.disabled` 重命名规则与安卓一致）、删除、依赖提示。
- 接入 `version_detail` 路由：安装前配置（加载器、版本、安装选项）。
- 整合包实例管理（安装后可见、可删除、可打开目录）。

验收：与安卓 `InstalledModsScreen` 逐项对照；禁用的文件状态在游戏内生效。

### 阶段 D：Java / JRE 管理

iOS 不能装任意 JRE，但**页面与能力必须可见**，用等价映射实现（见第 5 节）：

- 共享 `JavaSettingsPage`：展示当前 runtime 名称/版本/架构/路径、可调参数（内存、JVM 参数）、可切换的 runtime 列表（iOS 提供内置列表，Android 提供已安装列表）。
- 行为对齐点：参数写入同一存储键、非法值校验文案一致、"重启生效"提示一致。

验收：两端页面字段一一对应；iOS 侧参数确实传入启动命令。

### 阶段 E：插件系统（最大块，先容器后执行）

分三步，每步都可独立上线：

1. **入口与容器**：共享 `PluginsPage` + `PluginSlot` 抽象 + 插件页容器（全屏、返回即回宿主），iOS 先支持内置/无插件空态。
2. **分类注入**：插件向资源中心注入分类（安卓已有该机制），iOS 走同一共享接口。
3. **执行**：插件运行在 JRE 内（iOS 的 Amethyst 运行时同样提供 Java 环境），需验证 ClassLoader 与资源路径；可行性 PoC 优先于页面开发。

验收：安卓现有插件在 iOS 上"可见→可打开→可运行"三档分别通过；不可运行必须登记差异并给出替代提示。

### 阶段 F：字段级对齐（设置 / 版本设置 / 账户 authlib）

- 逐项比对 `SettingsScreen` 与 `SettingsPage` 的开关项、默认值、持久化键。
- 逐项比对 `VersionSettingsScreen` 与 `VerseVersionSettingsPage` 的字段（内存、JVM 参数、窗口尺寸、渲染后端、全屏等）。
- 补 `authlib`（外置登录）：iOS 账户页当前只有微软/离线，需实现 authlib 校验与 profile 选择。

验收：两份页面字段表完全一致；差异登记表仅保留渲染相关的常驻条目。

### 阶段 G：全量回归与差异清零

- 跑第 6 节全部自动化校验。
- 真机回归清单（第 6.6）。
- 差异登记表清零（或仅保留第 1 节允许的常驻条目）。

---

## 5. 平台差异的等价映射

| 能力 | 安卓实现 | iOS 等价方案 | 判定基线 |
|---|---|---|---|
| 解释模式 | 关闭 JIT | `-Xint` + 设置开关 | 已实现 |
| 账户类型 | 微软 / 离线 / authlib | 微软 / 离线 / **需补 authlib** | 三型齐全 |
| JRE 管理 | 多版本下载与切换 | 内置 runtime 列表 + 参数页，键与校验文案一致 | 字段一致 |
| 插件 | JVM 插件 + `PluginSlot` | 同一 JRE 内加载，容器/分类/入口先对齐 | 可见→可打开→可运行 |
| 数据包/地图 | 分类 + 目录映射 | 同一共享实现 | 路径一致 |
| 传输 | 插件化 sculk 传输 | 现有 sculk 桥 | 协议一致 |
| 控制布局 | 需确认 | 已有页面 | 对齐后登记 |
| 分享导入 | `shareImportUri` | iOS Share Extension / `openURL` | 入口一致 |

原则：**不允许"iOS 没有所以删掉"**。能力必须要么等价实现，要么有明确替代并在登记表写明。

---

## 6. 自动化校验（0 误差的抓手）

### 6.1 文案一致性

脚本抽取：安卓 `res/values*/strings.xml` 与 Kotlin 内联中文字面量；共享层文案；生成差异清单。
规则：同一语义只允许一个来源；两份实现期间差异必须为 0。

### 6.2 常量白名单

`commonMain` 页面禁止出现 `dp`/`sp`/`Color(0x…)` 字面量（除 `tokens/` 包）。
实现：Grep/Detekt 自定义规则进 CI，命中即失败。

### 6.3 路由覆盖

校验 `Screen` 枚举与资源中心分类的**每一项**都有共享实现，且两端入口都能到达；缺一项即失败。

### 6.4 双端构建

- iOS：`.github/workflows/ios.yml`（Kotlin/Native + Horizon 引擎 + Xcode 链接 + IPA）。
- Android：`assembleDebug` + 单测。
两者任一红即阻断合并。

### 6.5 契约测试

账户 6 列格式、`CURRENT_VERSION_KEY`、实例目录结构、下载目标路径、状态行制表符协议（Horizon `stage\t…`）全部固化为测试。

### 6.6 真机回归清单（每阶段必跑）

安装引导 → 主页卡片 → 下载安装 → 启动（含解释模式）→ 资源搜索/详情/下载/落盘 → 已装模组启停 → 账户增删切换 → 皮肤 → 联机 → 传输 → Rust 版准备与启动 → 退出与二次进入。

---

## 7. 风险与需决策项

| 风险 | 影响 | 处置 |
|---|---|---|
| 插件在 iOS JRE 内的可行性 | 阶段 E 可能受阻 | 先做 PoC（加载一个最小插件），失败则登记差异并给出等价替代（只读浏览插件市场） |
| 字体/渲染像素差 | 视觉"0 误差"不可绝对达成 | 采用"参数等价 + 像素容差"，作为唯一常驻差异 |
| 共享页下沉导致安卓回归 | 阶段 A 风险 | 每页独立提交 + 双端构建 + 真机回归 |
| authlib 依赖三方服务器 | 账户三型缺口 | 复用安卓校验逻辑，iOS 侧仅补传输层 |

---

## 8. 完成定义（DoD）

1. 所有安卓一级路由与详情路由在共享层有唯一实现，两端入口可达。
2. `tokens` 之外无字面量；文案单一来源；契约测试全绿。
3. 差异登记表为空（仅允许第 1 节的像素容差条目）。
4. 双端 CI 绿 + 第 6.6 清单全通过。
