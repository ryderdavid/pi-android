# AGENTS.md — Pi Android 架构与防回退指南

**Pi Android** = 官方 Pi Coding Agent（`@earendil-works/pi-coding-agent` 1.10.0）的原生 Android 前端。

```
Kotlin / Jetpack Compose（原生手机界面 + 富渲染管线）
        │  Typed JSONL 帧协议（seq · epoch · backpressure，见 docs/sdk-host/protocol.md）
        ▼
Node 宿主 sdk-host（app/src/main/assets/guest/sdk-host/host.bundle.mjs）  ← 单文件薄适配层
        │  直接调用
        ▼
官方 Pi SDK（AgentSession / SessionManager / SettingsManager / ModelRuntime / ResourceLoader）
        运行在 App 内置的 PRoot / Proroot / TAWCROOT Linux 容器中（docs/runtime-engines.md）
```

---

## 一、核心原则

1. **官方 SDK 优先，绝不重复造轮子**：凡是 Pi SDK 已提供的能力（会话、树分支 `/tree`、设置、模型/OAuth、资源、扩展、MCP、Codemode、工具渲染、项目信任），一律通过 `sdk-host` 薄命令直调官方 SDK，不在 App 侧重写逻辑或维护并行状态机。
2. **以真实 SDK 源码为唯一事实源**：不凭记忆猜字段名、默认值或行为，动手前直接查阅 `build/pi-contract/node_modules/@earendil-works/pi-coding-agent/dist/`。
3. **单一内置扩展纪律**：App 侧仅保留 `builtin:pi-android-bridge`（通过官方 `DefaultResourceLoader` 的 `builtin: true, replaceable: true` 预编译进 `host.bundle.mjs`，零 jiti / 零 Babel 冷启动开销）。已移除的 `pi-highlight` 与 `pi-android-permission-gate` 不得回流；代码高亮与 Mermaid/MathJax 全部走 Android 原生离线管线。
4. **移动优先审美，官方语义不变**：界面与交互按现代 Material 3 极简高质感设计，不受旧版 RPC 时代的布局或数值束缚；同时严格保持与官方 Pi 桌面端语义、主题与配置目录（`~/.pi/agent/`、`.pi/`）100% 兼容。
5. **不留死代码与 RPC 历史包袱**：接管完成后立即清理旧路径与废弃设置项。

---

## 二、目录地图

- `app/src/main/assets/guest/sdk-host/`：Node 宿主源码（`main.mjs`、`controller.mjs`、`commands/*.mjs`、`ui/`、`state.mjs`）及打包产物 `host.bundle.mjs`（修改任何 `sdk-host/**` 后**必须**执行 `node tools/sdk-host/build-bundle.mjs` 重建）。
- `app/src/main/assets/rich/`：离线富渲染宿主与引擎资源（`mermaid/` Mermaid 12.2.0、`mathjax/` MathJax 4）。
- `app/src/main/kotlin/app/pi/`：
  - `engine/`、`host/`、`runtime/`：三引擎容器启动（PRoot / Proroot / TAWCROOT）、`PiEngineHost`、`PiEngineSession`、JSONL 协议客户端。
  - `bridge/`：`DeviceBridgeController` 与 Android 设备能力（无障碍/通知/剪贴板/位置/相机/Shizuku）。
  - `ui/`：`PiRoot`、`PiSessionViewModel`、`PiMemoryTrimmer`、`chat/`、`blocks/`、`settings/`、`workspace/`、`tui/`、`theme/`。
  - `ui/render/`：自研 GFM Markdown 管线（`PiMarkdown.kt`、`PiMarkdownComponents.kt`、`PiInlineMath.kt`、`PiLatex.kt`、`PiFastCodeHighlighter.kt`、`RowHeightCache.kt`、`rich/`、`rich/svg/`）。
  - `ui/map/`：地图（MapLibre Native + OpenFreeMap，无密钥）。聊天行内只放 `PiMapPicture` 静态图，实时地图只在 `PiMapScreen` 里；首个地图出现前不得初始化 MapLibre；署名 `PiMapStyle.CREDIT` 必须可见。
- `protocol/`：纯 Kotlin 协议模型、ANSI/Diff/JSONL/Transcript 及单元测试（`:protocol:test`）。
- `docs/sdk-host/`：`architecture.md`、`protocol.md`、`upgrading.md`；`docs/runtime-engines.md`。

---

## 三、冷启动性能硬门禁（严禁回退）

由 `tools/check-startup-perf.mjs`（12 项静态守卫）与 `tools/sdk-host/test.mjs`（运行态 `import-audit.mjs`）双重把关：

1. **禁止在 `PiApplication.onCreate()` 中初始化任何 `WebView`**：`WebView.enableSlowWholeDocumentDraw()` 统一通过 `PiWebViewBootstrap.ensureWholeDocumentDraw()` 在首次真正需要富渲染 WebView 时懒调用，冷启动保持 0 ms Chromium 初始化成本。
2. **冷启动零 jiti / Babel / undici / `http-dispatcher`**：
   - 仅当用户显式配置了 `httpProxy` 或 `httpIdleTimeoutMs` 时才在 `ext.bound` 后调用 `ensureHttpSettings()`；默认网络下延迟至首次实际请求。
   - 禁止往 `/root/.pi/agent/extensions/` 投放需 jiti 实时编译的内置 `.ts` 扩展。
3. **打包产物与零 RTT 握手**：
   - 修改 `sdk-host/**` 必须重打 `host.bundle.mjs`。
   - `main.mjs` 必须在 `host.ready` 中内嵌 `buildHelloPayload(reg)`、通过 `setImmediate` 预载 SDK、并同步 `process.env.PWD = cfg.cwd`；`PiEngineSession.kt` 必须消费 `readyHello` 跳过串行 `host.hello` 往返。
   - `controller.mjs` 的 `session.open` 必须内嵌初始 `state`（`snapshotOf(this)`）；`PiSessionViewModel.attach()` 必须复用 `stateStore.state.value`。
4. **进程拉起与资产快路径**：
   - `PiEngineHost.kt` 必须保留 `.scandir-fix.stamp` 快路径、`async(Dispatchers.IO)` 并行预处理与 `selection.planDirect()`（禁止套 `/bin/bash -c`）。
   - `DeviceBridgeController.kt` 必须保留 `.pi-android-apk-stamp` 快路径，并把 `usableCapabilities` 快照写入 `device-bridge.json`，让 `builtin:pi-android-bridge` 启动期 0 HTTP 激活工具。
5. **Activity 启动与首屏防抢占**：
   - `MainActivity.onCreate()` 必须在 `setContent {}` **之前**触发 `session.boot()`，且 `boot()` 保留 `bootInFlight` 并发保护。
   - `attach()` 仅在 `_state.value.stats == null` 时补拉 `refreshStats()`，并维持 `delay(400) -> refreshTrustPrompt()`、`delay(800) -> refreshSessions()` 的错峰节奏，不与首屏争抢单线程 Node。

---

## 四、流式输出零抖动与滚动性能硬门禁（严禁回退）

1. **流式文本匀速流出，绝不成批节流**（openspec `calm-streaming-text`）：`AssistantTextBlock` 经 `rememberFlowingText` / `CalmPace` 以每次一两个词的稳定节奏增长，字母显现只在绘制阶段完成（`Modifier.revealed`，每帧零解析、零布局）；约 200 字/秒封顶，落后约 1 秒内平缓追上。不可改回 50ms/140ms 之类的成批刷新——成批增长会制造高度跳变与跟底抖动。列表滑动感由 `TailGlide` 仅在绘制层完成，`TailFollow` 与真实滚动位置不得依赖它。
2. **禁止在 `LazyColumn` 聊天行内使用 `BoxWithConstraints` 或 `SubcomposeLayout`**：子组合布局会导致行高在测量期反复变动引发滚动回弹/闪跳。富组件（如 `PiMermaidView`）一律使用 `LocalConfiguration.current.screenWidthDp` 推导确定性布局尺寸。
3. **保留双路径零闪烁 Markdown 解析与跨滚动缓存**：
   - 短内容与命中 `PiMarkdownDocCache` 的已定稿消息走帧 0 同步路径（计入 `piMarkdownParseBudget`）；长流式回复走 `Channel.CONFLATED` 后台解析并在 `sync -> async` 切换期间通过 `retainedDoc` 保底，绝不闪回原始 `**markdown**` 或塌陷为 0 高度。
   - 保留 `RowHeightCache`（记住已测行高兜底）、`PiMarkdownDocCache`（64 条定稿 AST LRU）、`PiCodeHighlightCache`（128 条语法高亮 LRU）与行内 `withStreamingCursor`（`▍`）。
4. **统一内存裁剪**：新增任何进程级缓存（位图 / AST / 高亮 / 树解析）都**必须**接入 `PiMemoryTrimmer`（`onSessionReplaced` / `onTrimMemory` / `onLowMemory`），防止后台堆膨胀导致 Android LMK 连带杀掉 Node 宿主进程。

---

## 五、富渲染管线硬约束（Mermaid / MathJax / LaTeX / 代码高亮）

1. **WebView 离屏捕获铁律**：
   - 任何新 WebView 创建前必须先调 `PiWebViewBootstrap.ensureWholeDocumentDraw()`。
   - `mermaid/host.html` 与 `mathjax/host.html` 必须携带 `<meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, minimum-scale=1.0, user-scalable=no">`；`PiMermaidRenderEngine.configure()` 锁定 `useWideViewPort = false`、`loadWithOverviewMode = false`、`textZoom = 100`，**严禁调用 `view.setInitialScale(100)`**（Android WebView 中 `100` 表示 1 CSS px = 1 物理像素而非 1 dp，在 3x 屏上会把图硬缩成左上角 1/3 小方块）。
   - 抓图缩放必须经 `__piFitStageToViewport` 在 Chromium 真实回传的新视口 `clientWidth / clientHeight` 中直接计算 `min(vw/sw, vh/sh)`，并在 `view.draw()` 后做逐行精确 `trimVisibleBitmap()` 自动裁切空白边距（兼作全透明帧检测，触发 `LAYER_TYPE_SOFTWARE` 重试与 AndroidSVG 兜底）。
   - 修改 `mermaid/host.html` 或升级 `mermaid.min.js` 时，必须同步递增 `PiMermaidSvg.ENGINE_VERSION` 令旧缓存失效。
2. **公式与围栏完备性**：
   - `PiMathRenderEngine` 保持 MathJax 4 `linebreaks.inline: false`，确保行内公式不异常断行。
   - `PiInlineMath` 必须持续覆盖行内 `$...$` / `\(...\)` / `\[...\]`、单/多行 `$$...$$` / `\[...\]`（含首行直接写内容）以及独立 `egin{aligned/equation/align/gather/cases/matrix/...}` 环境，同时避开代码块、货币 `$5 and $10` 与 Markdown 表格。
   - `PiFenceSniff` 覆盖 Mermaid 12 全系图种（含 `xychart-beta`、`sankey-beta`、`kanban`、`architecture-beta`、`C4*`、前置 `%%` 注释与 YAML frontmatter）。

---

## 六、UI / Compose 与双语规范

1. **现代 Compose API**：状态收集统一使用 `collectAsStateWithLifecycle()`；方向性图标统一用 `Icons.AutoMirrored.*`；不引入已废弃的 Material 2 或 Accompanist API；全面屏遵循 `applyPiSystemBars()` + `WindowInsets`（不用 AndroidX `enableEdgeToEdge()`：它会在折叠/旋转时重放首次样式，导航栏变白）。
2. **克制中性视觉**：严禁默认 M3 紫粉配色与 `surfaceTint` 脏紫染色；优先用 `surfaceContainer` 色阶层级与留白区分模块，关键交互接入 `LocalHapticFeedback`。
3. **严格中英双语**：所有面向用户的 UI 字符串必须使用 `tr("中文", "English")` 并保持中英文 XML key 100% 对齐，通过 `node tools/check-i18n.mjs` 检验。

---

4. **先用现有组件，再谈新画**（openspec `share-composer-parts`）：新界面必须由 `ui/components` 与 `ui/theme` 的现有组件和令牌组成。阴影、渐变、颜色、字号、圆角、输入框与 Material 原生控件不得在屏幕文件里自行绘制。缺少合适组件时，先在 `ui/components` 里加一个再使用。由 `tools/check-ui-consistency.mjs` 把关：旧文件的存量只减不增，新文件从零开始；确有例外时写明理由 `// ui-check: allow <rule>: <why>`。
5. **卡片分两种，不可混用**（owner，2026-12-30，openspec `boards-made-right`）：设置类分组用 `PiCardGroup`，各项断开 2 dp；会话、构建、变更列表是一整张卡片，项之间只有细线（`slimGroupSegment`）。间距：屏幕边缘到卡片 14 dp，彼此独立的卡片之间 12 dp。旧设计稿画法不同时，以此为准。
6. **应用图标的别名只增不减**（openspec `app-icon-in-theme`）：主屏幕入口是 `AndroidManifest.xml` 里的 `activity-alias`，由 `tools/octo-icon.py` 生成。删除或改名一个别名，会让正在使用它的手机失去入口。内置主题配色变化后：`OCTO_WRITE=1` 跑 `AppIconsTest`，再 `uv run tools/octo-icon.py`。
7. **每个界面都有基准图**（owner，2026-12-30，openspec `golden-screens`）：`design/goldens/` 是每个界面、弹层和对话框的视觉规格：参考机 Galaxy A35 上的浅色与深色图、各部件的位置，以及绘制它的源文件及其哈希。规则见 `design/goldens/README.md`。设计稿从组件库（`design/kit`）和该界面的新图开始，不从旧基准图开始：`node tools/goldens.mjs fresh <界面>` 用当前代码拍一张，不改动基准图。改完后用 `check <界面>` 比较所改的界面（看起来一样的会自动标为最新）；`stale <commit>` 列出改动可能波及的界面。只有 owner 认可了新外观的界面才可 `record`，逐个进行，绝不成批补拍。图片均为 sRGB。新界面必须同时加入 `goldens/Book.kt`，或在 `missing.json` 里写明理由。

## 七、验证清单

| 改动范围 | 验证命令 |
|---|---|
| 修改 `sdk-host/**` 打包 | `node tools/sdk-host/build-bundle.mjs` |
| 宿主契约与运行态套件（326 项 + `import-audit`） | `node tools/sdk-host/contract.mjs && node tools/sdk-host/test.mjs` |
| 共享组件或主题（设计稿组件库） | `node tools/mockup-kit.mjs check`，过期时运行 `node tools/mockup-kit.mjs refresh` |
| `:protocol` 核心模型单测 | `./gradlew :protocol:test` |
| 界面外观（基准图，需 A35） | `node tools/goldens.mjs check <所改的界面>`；改了 `tools/goldens*` 时 `node --test tools/goldens.test.mjs` |
| Kotlin / Android API / 双语 / 冷启动 12 项守卫 | `python3 tools/check-nested-comments.py && bash tools/check-android-apis.sh && node tools/check-i18n.mjs && node tools/check-startup-perf.mjs && node tools/check-ui-consistency.mjs` |
| JVM 单测、SDK Host、静态守卫 | 每次推送由 `ci.yml` 在后台运行；不等待，用 `bash tools/ci-status.sh` 查看最近结果 |
| 完整 APK 与 TAWCROOT（`apk.yml`） | 每晚一次、构建配置变更时、或手动 `gh workflow run apk.yml`；落到 `main` 后由 `tools/deploy.mjs` 自动发布到手机 |

- 直接推送 `main` 分支，推送前先同步 `origin/main`；禁止提交 `session-*.jsonl` 或任何密钥/Token。
- 完成任务汇报时，如实列出实际执行的本地校验；CI 只在失败时说明。

---

## Owner workflow (English)

- **Communicate in prose.** The owner expects brief, clear prose updates — especially before starting multi-step work and when hitting snags or changing direction. Do not run long chains of tool-only turns in silence without explaining what you found and what you are doing next.
- **Always commit finished work.** Commit completed, verified changes (and land them on `main`, see below) rather than leaving them uncommitted in the working tree, unless the owner explicitly asks not to commit.
- **No pull requests.** This is a solo project. Work on a branch and land it on `main`. Never open a pull request or wait for a review. If one is ever needed, approve and merge it yourself.
- **Always use OpenSpec + Beads before implementing.** For every new feature or bug fix in this repo, create an OpenSpec change under `openspec/changes/<name>/` (`proposal.md`, `design.md`, delta `specs/`, `tasks.md`) and matching Beads issues in `.beads/` before modifying project code, unless the owner explicitly asks to skip planning.
- **Build new UI from what exists.** Before drawing anything, find the component the app already uses for it in `ui/components` and `ui/theme`, and list it in the change's `design.md` under "Component inventory". Only add a shared part when nothing fits, and use it from there. A simpler version of an existing element (such as a smaller composer) shares that element's parts instead of copying its look. Compare the result with the existing element on the same theme, typeface and text size before calling it done. `tools/check-ui-consistency.mjs` enforces the drawing part in CI; never raise its record to get past it.
- **A signed-off mock is the spec, and is tested as one** (the owner, 2026-12-29: "once I sign off on them, exactly that is what I expect to see"). Before building, open the signed-off screens and read their markup and CSS: sizes, gaps, colours and order come from there, not from memory. Name board, revision and screens in the change's `parity.json`. After each part that can be seen, call `design_board` with `action: "compare"` (see the design-board skill, section 7) and open the picture it returns; take the app's picture at the mock's size, in its theme and with its words, and once more with real, long content. Never say that something matches without having opened both pictures in that same step. If the mock cannot be built as drawn, or two signed-off boards disagree, ask before building it differently. When asking for a build, show mock and app side by side and name every difference that is left.
- **Always extend the UI that is there** (the owner, 2026-12-29: "ALWAYS EXTEND A UI UNLESS I AM ASKING FOR A TOTALLY DIFFERENT INTERFACE"). A mock and a build both start from the real screen: its layout, shared parts, spacing, fades and motion stay, and only what he asked for changes. Something of your own in place of a part the app has is a bug, also if it looks fine alone. Say in the mock's text what is new; everything else is the app's.
- **Mocks are made of the kit, never of older mocks** (the owner, 2027-01-01). `design/kit/` has the app's shared parts as HTML and the theme's values as CSS, each proven by pixels against the real component in his theme. When you change a shared part or the theme, landing runs `node tools/mockup-kit.mjs check`. If it says that the kit is out of date, run `node tools/mockup-kit.mjs refresh` as a job (about a minute, two to three in a new checkout) and commit `design/kit` with your change. Only a part whose look changed needs a hand; `design/kit/README.md` says how. Take colours from the kit's tokens and never from a picture.
- **A mock starts from the app as it is today, one screen at a time** (the owner, 2027-01-02). Take a fresh picture of the screen from the current code (`node tools/goldens.mjs fresh feed/stream`, a job of two to four minutes on the A35), rebuild the screen from the kit, and hold the two against each other with `design_board` `compare` before anything new is added. An old golden is not a starting point: it shows the release it was taken from. Goldens are recorded only for screens whose changed look he approved, one by one; being out of date is no work by itself, and there is no catching up in a batch.
- **Mocks work, they are not pictures** (the owner, 2026-12-29). Every mock of a screen can be used: it scrolls with enough content to pass under the fixed parts, what can be tapped or typed does what it will do, and states change as they will. Fades, shadows, pressed states and movement are drawn with the app's own values. What the mock cannot show has not been approved: ask, or add it to the mock, never invent it in the app.
- **From a fix to the phone** (the owner, 2026-12-27: a new version should not take 20 minutes). Run the tests of what changed on the Mac, once more on the final code after the last rebase. On the Galaxy A35 test phone, one run on the final code, only the test classes that the change touches; none if nothing on screen changed. Land it, and it goes out by itself.
- **Say what a test is for, and never let one run long** (the owner, 2026-12-28). Before running tests, say in a plain sentence what is being checked, why, and about how long it takes; afterwards, what came out and what that means for him, not only "passed" or a count. Give every step its own limit of about twice what it should take: a step is normally done in 1 to 3 minutes, and none may run longer than 5 without telling him first and why. When a limit is hit, don't raise it or run it again: something is wrong, so look into it and say so. Run the build, the setup and the test as separate steps, the smallest test first. `tools/limit.sh <seconds> "<what>" <command>` does the limit.
- **Narrow checks only** (the owner, 2026-12-29). Before landing, run the tests of what the change affects: the changed files' own tests, and those of code that uses them. That should take a minute or two. Do not run the full suite for each change or each landing, and do not repeat it because something unrelated failed. Run it once only if something that everything shares changed (the test harness, the SDK version, the build setup), or if the owner asks. If a test outside your change fails, note it in Beads and go on. For the daemon: `cd pi-remote-daemon && node --test test/<affected>.test.ts`. The table above says which guard belongs to which change; only the rows that apply count.
- **Finished work lands on `main` right away; builds are made from `main`** (the owner, 2026-12-28). When a feature or fix is complete, committed and green, land it with the `land` tool, without asking: it takes in the latest `main`, runs the checks you name on that, and moves `main` only if nobody else did meanwhile. Without the tool, do the same by hand and push `main` without force. Everything on `main` goes out at once, so unfinished work, and work the owner wants to decide on first, stays on its branch. There are no release branches.
- **What lands goes live, and his yes for that stands** (the owner, 2027-01-01: "when an item is merged to main it gets immediately deployed in the case of the daemon, or installed in the case of the APK ... This will take the place of the constant permission"). The launch agent `com.pi.deploy` (`tools/deploy.mjs`, openspec `live-from-main`) watches `main`: a change of the app is built, started once on the A35 and installed on the Fold; a change of the daemon is rolled out; plans, drawings, notes and tests release nothing. So do not ask before landing, building, installing or rolling out in this repository, and do none of the last three by hand: no version commits, no `join`, no `adb install` on the Fold, no `rollout.sh deploy`.
  - **Landing is the release.** Land only what he may have on his phone a few minutes later: tested, and for a visible change with a signed-off mock. What he wants to see or decide first stays on its branch. Ask before landing what would delete or change his data, or needs a setting or a new right on the Mac.
  - **See it through.** After landing something that goes out, start a background job with `node tools/deploy.mjs wait` in your checkout (20 minutes). When it ends with "live", tell him in a sentence what is new, and open a sign-off if he can see or feel it. When it ends with "NOT live", mending it or reverting it comes before other work.
  - **Going back** is `git revert` and landing that. For the daemon alone `node tools/deploy.mjs back` is there in seconds; revert as well. `status` says what is live; `pause` and `resume` are his to ask for.
- **Never wait for CI**, neither before a release nor after it, and don't offer to. It runs in the background. `tools/ci-status.sh` shows the last finished runs without waiting: look when you begin work (the signed build prints it too). Tell the owner only if something failed, and fix it or put the version before back. `tools/watch-ci.sh [commit]` waits; use it only when CI itself is what you changed, as a tool call of its own, and say so.
- **`[skip ci]`** counts for the whole push, by its newest commit. Push code first; only then a commit without code, such as the version number or a note, may say it.
- **Beads board.** This repository's issues live on its own board in `.beads/` (prefix `pia`). Commit `.beads/` changes with the work they describe, then run `bd dolt push`. The board syncs to `refs/dolt/data` on `origin`.
- **npm in Studio sessions.** Sessions started by the 2026-12-18 release (roll31 and later) no longer inherit the daemon's `NODE_ENV=production`. Sessions still running on older daemon processes do, and there npm removes dev packages, so run npm in `pi-remote-daemon` with `--include=dev` when in doubt.
- **Preview Compose without a device first.** For visual checks of Compose screens, components or fixture states, use the Mac renderer (`docs/card-preview.md`, `node tools/compose-preview.mjs`). Add a trusted scene lambda in `ComposeScenes.kt` if needed; prepare the preview runtime in the same checkout after changes. Use the device for real interactions, platform services and device goldens, not to repeat a static preview.
- **Use the test phone instead of emulators** (owner, 2026-12-31). Use the Galaxy A35 (`adb -s RFCX40K712T`) for UI tests and screenshots. Do not start an emulator unless the owner specifically asks. Since 2026-12-30 the A35 has no screen lock; don't set a PIN on it again.
- **Nothing on the test phone matters** (the owner, 2026-12-29). Install, uninstall, clear and reset whatever is on the Galaxy A35 without asking; that is what it is for. Always name it (`adb -s RFCX40K712T`), so that nothing meant for it reaches another phone.
- **Never test on the owner's phone.** When a real device is needed, on-device checks, instrumented tests, screenshots and UI driving happen on the Galaxy A35 test phone (`adb -s RFCX40K712T`, Android 16, USB). The Fold8 (`100.70.101.118:5555`) is the owner's daily phone: only the deployer installs there, and nobody drives its UI or changes its settings for testing. Changing display size, font scale, navigation mode or installing debug builds is fine on the A35. Target 36 is the default for every build and the only one CI makes; do not build target 28, which Play Protect blocks there. Instrumented tests: `./gradlew :app:assembleDebug :app:assembleDebugAndroidTest`, then `am instrument -w -e class <test> pi.mac.test/androidx.test.runner.AndroidJUnitRunner` (the A2UI gallery needs `-e gallery yes`). Debug and release builds are signed differently, so switching between them on the A35 means uninstalling first. The A35 has no Tailscale; checks that need the Mac connection go through a debug build and `adb reverse`, or are left to the owner.

