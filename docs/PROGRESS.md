# 执行状态

本文件是审计与首轮迭代的执行记录。`docs/AUDIT.md` 保留问题和验收要求，此处只记录状态与证据。

## 当前基线

- 基线提交：`6a02494bb949c747371a8befd55621dd0c993f78`
- 分支：`master`，相对 `origin/master` ahead 1
- 工作区：已修改 `README.md`、`BookChapterDao.kt`、`BookChapterList.kt`、`CacheBookService.kt`；未跟踪 `.omc/`、三个测试/实体文件和 `docs/`。这些内容均为开始前已有修改，保留原样。
- Schema：Room v75，已存在 schema 文件 `app/schemas/io.legado.app.data.AppDatabase/75.json`；本轮尚未执行运行时 schema 验证。
- Android 工具链：已在用户目录安装 Temurin JDK 17、Gradle Wrapper 8.13、Android SDK Platform 36、Build Tools 36.0.0 和 platform-tools。没有改系统级配置。全套本地单元测试已执行 13 tests、0 failures、0 errors。当前没有已配置模拟器/设备，Instrumentation 尚未运行。
- Web 工具链：Node `v24.24.0`、pnpm 9.15.9。仓库无 Web lockfile，依赖用 `pnpm install --lockfile=false` 安装。`type-check` 和 `build` 通过；本地 `sync.js` 跳过 APK 资源复制。
- Gradle/CI：AGP 8.13.2、Kotlin 2.3.0、KSP 2.3.4、Room 2.7.1；应用使用 JDK 17、compile/target SDK 36、minSdk 21。Android CI 已增加 JVM 测试 job，尚未运行远程 CI。
- 性能：未取得 Android 设备实测数据。任何复杂度推算不记作性能实测。

## 子任务

未运行的任务保持 TODO。状态变更需补充真实命令和结果。

| 编号 | 状态 | 依赖 | 负责人 | 修改文件 / 测试 / RED、GREEN、回归证据 / 审核 / 风险 |
| --- | --- | --- | --- | --- |
| R01a | ANALYZING | — | /root + analyze_r01a | Web preview enters `BookController.saveBook`; unique `(name, author)` collision can replace the existing book. URL-only lookup misses the collision. Need preserve explicit save/source-change behavior and prove original chapter rows survive. Room test execution is blocked by no device. |
| R01b | TODO | R01a | — | — |
| R02a | BLOCKED | — | /root + r02a_dev + review_r02a + review_r02a_final | `Backup.kt`, `BackupPublicationTest.kt`. REDs: interrupted copy on original regular-file path truncated prior contents; SAF alternate rename callback succeeded then publication threw `IOException`. GREEN: regular path stages/syncs/fully validates ZIP before rename; SAF validates local ZIP, hashes staged stream without a second cache copy, and successful alternate name returns normally/logs outcome. Focused tests 3/3, `assembleAppDebug`, diff-check pass; independent review final PASS after initial CHANGES_REQUIRED findings were fixed. Still blocked for DONE by AUDIT-required real SAF provider failure/cancellation/permission execution, no device connected and `/dev/kvm` absent. Reviewer considered this non-blocking, but task acceptance explicitly requires SAF/device failure-path evidence. |
| R02b | TODO | R02a、R05、R06 | — | — |
| R03a | TODO | R19a、R19b | — | — |
| R03b | TODO | R03a、R04a、R04b | — | — |
| R03c | TODO | R03b | — | — |
| R03d | TODO | R03b | — | — |
| R03e | TODO | R03b | — | — |
| R03f | TODO | R03b | — | — |
| R04a | TODO | R03a | — | — |
| R04b | TODO | R03a | — | — |
| R04c | TODO | R03a、R04b | — | — |
| R05a | CHANGES_REQUIRED | R19a | /root + r05a_dev + analyze_r05a + review_r05a + review_r05a_final + review_r05a_latest | `Restore.kt`, `RestorePreflightTest.kt`. REDs cover malformed bookshelf, `[null]`, non-array source root, malformed Bookmark field; GREEN typed-decodes host-safe lists before first DAO write, validates Book/source structure, and preserves recognized legacy source fallback. Target 7/7, full JVM suite, assemble and diff-check pass. Latest independent review still finds a Book gap: malformed object field such as `bookUrl:{...}` passes structural-only bookshelf preflight, then typed parsing is swallowed later after restore may write other lists. JVM Gson cannot construct Book adapter because of `LocalDate` reflection, so cannot claim typed Book validation from current tests. Fix or device-backed validation required before DONE. No DB restore/device drill executed. |
| R05b | TODO | R05a、R06a | — | — |
| R06a | TODO | R02a、R05a | — | — |
| R07a | TODO | R19a | — | — |
| R07b | TODO | R07a | — | — |
| R08a | REVIEW | R04b | /root + r08a_dev + analyze_r08a | `AppWebDav.kt`, `AppWebDavBookProgressTest.kt`. RED: pure helper with original bare `return` skipped later books when a first remote file was missing. GREEN: helper uses `return@forEach`, preserving remote/local progress rules and continuing later books. Focused test and full suite await serial JDK/SDK run. No device/WebDAV integration available; independent review pending. |
| R09a | BLOCKED | R19a | /root + r09a_dev | Source analysis confirmed TXT and full EPUB delete same-name targets before writing, while `createEpubs()` deletes every target volume up front. A valid RED must exercise actual service writer paths and SAF behavior; writer depends on Android service/database/config, `adb devices -l` is empty, and no test seam currently exists. No files changed and no test result claimed. Resume with a production-connected ordinary/SAF writer test seam and a device-capable runner; preserve old and not-yet-started volumes on failure. |
| R09b | TODO | R09a | — | — |
| R10a | TESTING | R19a | /root + analyze_r10a + r10a_dev | `ReadBook.kt`, `CacheBook.kt`, `ReadSessionGateTest.kt`. RED: temporary rollback caused `staleCompletionCannotApplyAfterSessionSwitch` to fail 1/2. GREEN: monotonically increments token on `resetData/upData`; propagates token through load/download/cache callbacks; checks token before loading removal, chapter slot updates, layout callbacks and post-suspension notifications. Focused gate test passes. Full JVM was rerun while R08 helper was stale and failed only the unrelated AppWebDav test; rerun serially after R08 helper build. Independent review pending. |
| R10b | TODO | R10a | — | — |
| R11a | TODO | R03a | — | — |
| R12a | DONE | R19a | /root + review_r12 | Files: `BookChapterList.kt`, text/manga `Read*ViewModel.kt`, `BookChapterListTest.kt`. RED failed because current/middle selection returned the same chapter. GREEN uses `chapter.index + 1`, wrapping to first, shared by both callers. Focused regression and full JVM suite pass (15 tests, 0 failures/errors). Independent review PASS. |
| R17a | DONE | — | /root + review_r17 | Files: `BookExtensions.kt`, `BookExtensionsTest.kt`. RED: cross-month test failed with `Period.days`; a review found and reproduced extreme positive-rate multiplication overflow. GREEN and target suite pass. Covers month/year/leap, inclusive start, future date, cap, disabled mode, positive overflow, and negative-rate bounds. Full JVM suite passes 13 tests, 0 failures/errors. Independent final review PASS. |
| R13a | TESTING | R19a | /root + 独立 Reviewer | 文件：`BookChapterList.kt`、`BookChapterListTest.kt`。RED：目标测试因刷新章节 `titleMD5` 为空失败。GREEN：旧目录存在且字数统计开启时初始化摘要，再恢复匹配字数；目标测试通过。完整 JVM 回归：15 tests、0 failures、0 errors。独立复审 PASS。SQLite 3.46.1 内存库 10,000 行微基准每次中位数：`count(url)` 0.4954 ms，`count(*)` 0.1930 ms，`EXISTS` 0.0009 ms，全列查询 9.2293 ms，字数窄列查询 3.6975 ms；每项预热后 20 轮、每轮 100 次。此为 Python SQLite 微基准，不是 Android/Room 实测。未完成项：HTTP/Provider A13、配置分支及设备实测尚未执行。 |
| R14a | DONE | R19a | /root + r14a_dev + review_r14a + review_r14a_final | `BookChapter.vue`, `views/chapterRequests.ts`, `store/bookStore.ts`, `tests/chapterRequests.test.js`. RED: request-order/scroll/book-switch tests failed against initial stub session; review follow-up RED: dispatch export assertion failed before seam existed, then production success/error/finally paths use guarded dispatch. GREEN: tokens reject stale book/jump callbacks, scroll claims append once in order, latest catalog request alone writes store. Final tests 7/7, Web type-check/build and diff-check pass. Independent review initially CHANGES_REQUIRED for missing UI callback behavior coverage, then PASS after controlled Promise tests exercised actual dispatch used by the component. Browser manual interaction not run; embedded APK Web resource sync remains unverified because local `sync.js` skips without `GITHUB_ENV`. |
| R14b | TODO | R14a | — | — |
| R15a | DONE | R19a | /root + review_r15a + review_r15a_final | `modules/web/src/store/searchResults.ts`, `modules/web/src/store/bookStore.ts`, `modules/web/src/views/BookShelf.vue`, `modules/web/tests/searchResults.test.js`, `modules/web/package.json`, `.github/workflows/web.yml`. RED before fix: cumulative snapshots produced duplicate A (`[A]`, then `[A,B]` became `[A,A,B]`); callbacks from the prior request were still current. GREEN: replace the displayed list from each latest snapshot, filter shelf books, and gate both receive and finish callbacks by request sequence. Final tests: Node 24 test command 2/2 pass, including 100 ordered snapshots; `corepack pnpm@9.15.9 type-check` and `build` pass; `git diff --check` passes. Independent reviews PASS (initial and after the 100-snapshot test). Android Web-resource sync was skipped by `sync.js` because `GITHUB_ENV` is absent, so embedded APK resource parity remains unverified. Existing SearchModel exception path may leave a WebSocket search open without `onSearchFinish`, outside this change. |
| R16a | BLOCKED | R19a | /root + r16a_dev | Source analysis confirms both `ReadBook.resetData()` and `ReadManga.resetData()` initialize from the all-device aggregate, while `upReadTime()` persists the local row. No code or tests changed because valid TDD RED requires exercising reset/read/write with Room, and the host has no connected device (`adb devices -l` empty; `/dev/kvm` absent). Resume with an isolated Room test on a device-capable runner; expected same-unit sample is other-device 60 + local 10, then local +1 gives aggregate 71. |
| R18a | TESTING | R19a | /root + review_r18 | `Book.kt`, `BookTest.kt`. RED: adding flags failed from default mask 0. GREEN: `addDelTag` ORs flags; focused and full JVM tests pass (14 total). Independent review PASS. EPUB fixture/parser and persisted reopen acceptance remain unverified. |
| R19a | DONE | — | /root + r19a_ci + review_ci | `.github/workflows/test.yml` 增加 JVM unit-test job；workflow YAML 解析通过、独立审核 PASS。负向验证中临时破坏断言后 `:app:testAppDebugUnitTest` 以测试失败退出，恢复后全量 JVM 15 tests 通过。远程 GitHub Actions 未运行，因为未授权 push；本地任务与静态验收均完成。 |
| R19b | BLOCKED | R19a | /root、baseline_env | Room 仪器 APK 编译成功，但执行失败于 `No connected devices!`。Android 36 模拟器已安装，主机无 `/dev/kvm`，x86_64 模拟器拒绝无硬件加速运行。需要可用专用设备或支持 KVM 的 runner 才能执行。 |
| R20a | TODO | R09a、R19a | — | — |
| R20b | TODO | R20a、R09b | — | — |

## TDD 基础任务与验收矩阵

| 编号 | 状态 | 证据 / 阻塞 |
| --- | --- | --- |
| T01 | ANALYZING | Debug APK assemble 成功；JVM 15 tests 通过。固定合成样本矩阵、恢复演练和设备性能基线未建立；lint 有 14 个既有错误。 |
| T02 | BLOCKED | 无法执行隔离设备数据库备份恢复演练；CI job 已添加但尚未在 GitHub Actions 实际运行。 |
| T03 | TODO | 依赖 T01、T02 与 R19 测试入口。 |
| T04 | TODO | 依赖 T03；R04a/R04b 分开验收。 |
| T05 | TODO | 依赖 T04；缓存迁移跨重启验证未做。 |
| T06 | TODO | 依赖 T05；各调用入口尚未迁移。 |
| T07 | TODO | 依赖 T06；兼容性及发布复核尚未执行。 |

A01～A15：均 TODO，尚无设备或完整测试证据。

## 本轮已执行

- 读取 README、ROADMAP、AUDIT、首轮迭代文档、API 文档和 ponytail 三项技能说明。
- 查看当前已跟踪差异及未跟踪文件清单。既有工作区内容尚未改写。
- 检查并在用户目录准备 JDK/SDK/Gradle；最初无 Java 的启动失败不算有效 RED。全量 JVM 测试已通过。
- R13 RED/GREEN 与完整 JVM 回归已执行；独立复审 PASS，A13 设备/API 分支仍未验收。
- Android `assembleAppDebug` 成功；`:app:connectedAppDebugAndroidTest` 成功编译 AndroidTest APK，执行因无设备失败。`:app:lintAppDebug` 完成扫描但失败于 14 个已有 lint errors、872 warnings、18 hints，未涉及本次修改文件。
- Web 在 Node 24.24.0、pnpm 9.15.9 下 `type-check`、`build` 均通过。仓库无 lockfile，使用 `pnpm install --lockfile=false`；`sync.js` 因无 `GITHUB_ENV` 未复制 APK 资源。
- R17a 首次复审发现极端每日速率的乘法溢出，已先添加失败用例，再以饱和边界修复；修复后的专属 JVM 测试通过，等待复审。
- R17a 已补负速率边界断言并通过独立复审。R18a bitmask RED/GREEN 及独立审核通过，EPUB fixture 仍未验收。R12a RED/GREEN 和独立审核 PASS。最终完整 JVM 回归为 15 tests、0 failures、0 errors。
- R19a 本地负向检查已通过：临时失败断言使 JVM task 失败，恢复断言后全套测试通过。未触发远程 workflow。
- R13a 固定 10,000 章 SQLite 微基准已记录，仅作为 SQLite 微基准结果，不代表 Android 设备实测。
- Android 36 x86_64 AVD 因宿主无 KVM 无法启动，已停止尝试，没有常驻模拟器进程。
- 独立分析 Agent 已完成 R01a、R02a 只读分析；R13a、R17a、R18a 与 R19a 均已有独立审核记录，其中 R17a 已满足当前任务验收。

## 下一步

1. 推进 R14a Web 请求顺序修复与独立审核，特别核对目录 store 的过期响应路径。
2. 按依赖推进 P0 数据保护任务；共享备份逻辑需协调 R02、R05、R06。
3. R16a、R19b 和设备相关验收等待可用 Android 设备；不以 APK 编译替代设备测试。
4. 继续验证 R13a 的 A13 HTTP/Provider 与配置分支，并为 R19a 补充远程 CI 证据。
