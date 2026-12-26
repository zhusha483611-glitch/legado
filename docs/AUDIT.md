# Legado 可靠性审计与修复任务

[项目路线图](ROADMAP.md) · [迭代 01：目录与进度](iterations/01-reading-reliability.md) · [项目首页](../README.md)

**范围：** `6a02494bb` 加本次审计时工作区的章节查询优化与测试。沿用审计编号：R01～R18 必须修复，R19～R20 建议修复。R13 是未提交优化引入的兼容风险，其他项不归因于该优化。以下是待办，不是发布说明。

**负载：** 单设备、单读者，数百本书和书源，长篇按 10,000 章验证。重点模拟阅读、刷新、下载、备份、同步和浏览器请求重叠，不按多用户服务器估算。

| 执行批次 | 审计编号 | 交付边界 |
| --- | --- | --- |
| 贯穿各批 | R19 | 从迭代 01 的 T01、T02 开始；每个修复带回归用例，不等全部改完才接测试 |
| 1 · P0 数据保护 | R01、R02、R03、R04、R13 | 保护原书、备份、目录与进度；合入查询优化前验证接口兼容性 |
| 2 · P0 恢复与离线 | R05、R06、R07、R08、R09 | 恢复、同步、下载、导出不漏数据、不误报成功 |
| 3 · P1 阅读正确性 | R10、R11、R12 | 切书、倒序和换源不串章、不跳错位置 |
| 4 · P1 使用体验 | R14、R15、R16、R17、R18 | Web 阅读和搜索、阅读时长、模拟更新、EPUB 设置正确 |
| 5 · P2 分卷性能 | R20 | 安全校验范围，一次筛选目录，逐卷生成和写出 |

批次是修复顺序，不是路线图的里程碑编号。备份和同步的现有缺陷不用等 M6 的新功能。子任务编号可作 Issue / PR 前缀；每项包含修复范围与验收条件。

**第一批依赖：** R03a → R04a、R04b → R03b → 分入口迁移（R03c～R03f、R04c）。复用迭代 01 的 T 任务和 A 用例，不重复立项。R01、R02 可独立推进；R13 不等目录迁移，先验证当前优化，迁移接口时再跑一次。

**证据说明：** 「SQLite」仅复现了 [Room v75 表和索引](../app/schemas/io.legado.app.data.AppDatabase/75.json) 上的写入结果；「Node」仅执行了隔离的前端逻辑。其余来自静态检查或明确标注的推算。均不等于 Android、浏览器或真实 WebDAV 的端到端验证。

## 贯穿各批：回归测试

### R19 · 构建出 APK 不代表测试通过

[Android 工作流](../.github/workflows/test.yml) 构建并检查 APK，未执行 JVM 和 Room 回归测试。[Web 工作流](../.github/workflows/web.yml) 负责构建，不验证阅读行为。

- [x] **R19a**（T01～T02）在 Android PR 检查中运行 `:app:testAppDebugUnitTest`，确认工作区新增的 `BookChapterListTest` 随优化提交并实际执行。用一次临时失败断言验证检查会失败，恢复后留存测试报告。本地 JVM 15 tests 通过，临时失败断言验证 CI task 失败检测，workflow YAML 检查及独立审核通过。远程 Actions 未执行（未授权 push）；证据见 [`PROGRESS.md`](PROGRESS.md)。
- [ ] **R19b** 按[首轮命令](iterations/01-reading-reliability.md)在专用模拟器中单跑随优化提交的 `BookChapterDaoTest`，逐批加入事务和进度用例。核对实际执行数和失败状态；外部网站、TTS 等联网测试单列，不作为确定性回归的前提。

## 第一批：保护现有数据

### R01 · Web 搜索预览可能替换并删除原书

[书架点击](../modules/web/src/views/BookShelf.vue#L228) 先保存搜索结果，[退出预览](../modules/web/src/views/BookChapter.vue#L530) 选“否”会删除。客户端只按 URL 过滤，但[书籍](../app/src/main/java/io/legado/app/data/entities/Book.kt#L34) 的书名和作者也唯一。[插入替换](../app/src/main/java/io/legado/app/data/dao/BookDao.kt#L145) 会级联删除原目录。**SQLite：** 同名同作者换 URL 后原进度索引 42 变 0、原目录消失；再删新书，书架剩 0 本。

- [ ] **R01a** 在 [BookController.saveBook](../app/src/main/java/io/legado/app/api/controller/BookController.kt#L228) 区分搜索预览与正常保存。按 URL 和书名作者校验冲突，检查和写入同一事务，冲突时不得上传预览进度。保留正常 HTTP、Provider 保存和用户明确换源的语义。用过期书架快照和并发入架验证原书、目录、配置、本地及云端进度不变。
- [ ] **R01b** Web 端遇到已有书时打开原书或提示确认换源；检查业务返回值，失败不得进入临时书流程。只有本次预览确实新建且仍属临时的书才能删除。验证重复打开、拒绝入架、确认入架、预览期间另端入架和同名不同作者。与 R01a 联验，不能只依赖前端标记或 HTTP 状态码。

### R02 · 备份失败会损坏上一份备份并推迟重试

[Backup](../app/src/main/java/io/legado/app/help/storage/Backup.kt#L99) 在写入前更新 `lastBackup`，默认目录可能先删除 `backup.zip`；[复制到目标](../app/src/main/java/io/legado/app/help/storage/Backup.kt#L268) 时也会先删或截断同名文件。该时间又用于一天一次的自动备份判断。

- [ ] **R02a** 先生成、关闭并验证临时 ZIP，再安全替换。普通路径和系统文件选择器（SAF）分测；不支持可靠替换时保留旧文件，另存并说明结果。注入空间不足、撤销权限、取消及中断，旧包必须仍可恢复。
- [ ] **R02b** 本次本地备份成功后才更新时间、提示成功；压缩失败、复制失败不能推迟重试。区分 WebDAV 上传结果、远端已有当日包、[发现新包](../app/src/main/java/io/legado/app/ui/main/MainActivity.kt#L296) 和实际恢复成功。取消恢复不能冒充成功；与 R05、R06 一起复测自动备份。

### R03 · 刷新或换源中断会丢目录

[书架刷新](../app/src/main/java/io/legado/app/ui/main/MainViewModel.kt#L149) 和 [主动换源](../app/src/main/java/io/legado/app/ui/book/read/ReadBookViewModel.kt#L270) 分步写书籍和章节。`BookDao.replace()` 的事务不包括随后插入的章节。**SQLite：** 强制插入失败后，记录章数 / 实际行数为 `2 / 0`，同一事务回滚后为 `1 / 1`。

- [ ] **R03a**（T03）仅接入已入架、同地址的书架刷新。解析在事务外，书籍与章节在同一事务提交，通知在提交后发出。通过 A01～A05，包含清空后和插入中途失败。
- [ ] **R03b**（T05）接入书架地址变化。通过 A09～A10；目标冲突不覆盖别的书，重启后可处理未完成的缓存迁移。
- [ ] **R03c**（T06）按[接入清单](iterations/01-reading-reliability.md)分别接入阅读页、末章自动更新、详情和接口。通过 A11～A13；未入架预览不写书架，失败不发成功事件。
- [ ] **R03d**（T06）漫画和音频逐入口接入。注入插入失败，旧目录可读，播放位置、加载状态和会话仍指向原书。
- [ ] **R03e**（T06）主动换源、批量换源和按 URL 添加已有书逐书提交。模拟目标冲突、取消、第二本写入失败，已成功的书不受影响，失败的书保留旧目录和进度。
- [ ] **R03f**（T06）单独核对目录规则修改、导出前刷新、本地重新导入及详情入架。分别模拟解析失败和写入失败；不丢原书、规则与目录不脱节、首次入架不留半本书。T07 逐入口记录未覆盖项。

### R04 · 过期的整书写入会覆盖新目录或新进度

[ReadBook.saveRead](../app/src/main/java/io/legado/app/model/ReadBook.kt#L901) 等路径异步写整本书；`Book.sync()` 回读后到提交前仍可能有新操作。单给 R03 加事务不能防止随后写回旧快照。

- [ ] **R04a**（T04）文本、漫画、音频的 `saveRead()` 在排队前记录书籍和位置，按操作顺序局部写进度；保留未读标记行为。先找出依赖整书写回的设置，如[正文净化开关](../app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt#L1559)，显式保存。A06～A08 加测切书、排队、主动回读及重启后设置不丢。
- [ ] **R04b**（T04）覆盖 [BookController.saveBookProgress](../app/src/main/java/io/legado/app/api/controller/BookController.kt#L253)、文本和漫画上传、定时备份上传及启动拉取。只更新本次有效的进度或同步字段。延迟网络响应后，本地新进度、目录、分组和配置不被覆盖；不按最大章号决定新旧。
- [ ] **R04c**（T06）[CacheBookService.addDownloadData](../app/src/main/java/io/legado/app/service/CacheBookService.kt#L102) 补目录成功和失败都在提交事务内重查书籍和章节。A07 验证“标称 12 章、无章节行 → 刷新到 15 章 → 旧下载返回”，不得清零、混入旧章或恢复旧进度。

### R13 · 字数查询优化改变了刷新接口的 JSON

原逻辑刷新在线书籍时，若开启 `tocCountWords` 且旧目录非空，会为每个新章节调用 [getFileName](../app/src/main/java/io/legado/app/data/entities/BookChapter.kt#L164)，顺带初始化 `titleMD5`。[窄列查询](../app/src/main/java/io/legado/app/model/webBook/BookChapterList.kt#L167) 不再触发它，空字段可能被 Gson 省略。旧目录存在不等于有非空字数。

- [ ] **R13a** 在 [refreshToc](../app/src/main/java/io/legado/app/api/controller/BookController.kt#L122) 返回边界保留原行为，判断应依据替换前的目录。保留 `COUNT(*)`、`EXISTS`、窄列查询和索引加标题匹配，不在普通刷新恢复全量文件名计算。按 A13 比对 HTTP 和 Provider 的实际 JSON，覆盖旧字数全空、部分有值、无旧目录、关闭统计及本地书。

## 第二批：恢复、离线、同步与导出

### R05 · 损坏的备份可能先报错再提示恢复成功

[Restore.fileToListT](../app/src/main/java/io/legado/app/help/storage/Restore.kt#L295) 对文件不存在和解析失败都返回 `null`，外层仍可能提示成功。旧格式和空列表本来就可能缺文件。

- [ ] **R05a** 写入前预检书架等关键数据，区分未包含、合法空列表、旧格式、内容损坏。保留旧书源导入和忽略本地书配置。损坏 `bookshelf.json` 不改变原书架；空书架及旧包按约定恢复。
- [ ] **R05b** 本地和 WebDAV 入口传递真实结果，已部分写入时列出成功和失败项，不提示全部成功、不推进成功时间。执行 A14，覆盖空环境、已有同书、重复恢复和中途失败。

### R06 · 备份和恢复可能互删临时文件

[本地恢复](../app/src/main/java/io/legado/app/help/storage/Restore.kt#L70) 与 [WebDAV 恢复](../app/src/main/java/io/legado/app/help/AppWebDav.kt#L122) 在加恢复锁之前就操作备份目录；备份使用另一把锁，启动时还有 `Backup.clearCache()`。

- [ ] **R06a** 对共享工作目录从准备、下载、解压、读写到清理统一互斥，或按任务隔离临时文件。让自动备份分别与本地、远端恢复交错，并取消其中一项；另一项内容完整，无混包、死锁或误删。与 R02、R05 联验。

### R07 · 首次下载可能只保存正文，离线时缺图

[CacheBook.download](../app/src/main/java/io/legado/app/model/CacheBook.kt#L328) 仅在已有正文时显式补图。首次拉取直接报成功；[BookHelp](../app/src/main/java/io/legado/app/help/book/BookHelp.kt#L160) 记录保存错误后可能正常返回，正文保存事件不保证图片齐全。

- [ ] **R07a** 离线队列在首次下载和补图时均验证正文可读、必需图片可用，统一相对地址解析；保存失败、取消不算完成。不要让前台阅读等待整章图片。用未打开过的图文章节和漫画首次下载后断网重启验证。
- [ ] **R07b** 核对 `SAVE_CONTENT`、[缓存列表](../app/src/main/java/io/legado/app/ui/book/cache/CacheViewModel.kt#L22) 和下载完成计数。模拟一张图失败、损坏或正文写满，显示未完成，重试能补齐；纯文本和卷标题不重复计数。

### R08 · WebDAV 遇到无需同步的书就停止整批同步

[downloadAllBookProgress](../app/src/main/java/io/legado/app/help/AppWebDav.kt#L306) 中找不到远端文件、远端修改时间不晚于本地同步时间这两处 `return` 会退出整个函数。

- [ ] **R08a** 两处只跳过当前书（`return@forEach`），保留函数入口的网络与配置检查。固定 A 无远端文件、B 时间相同、C 远端时间更新且进度领先，交换 A/B 顺序，两次均只更新 C；进度提交沿用 R04b。

### R09 · 导出失败可能毁掉旧文件或误报成功

[ExportBookService](../app/src/main/java/io/legado/app/service/ExportBookService.kt#L190) 的 TXT、普通 EPUB 和分卷会预删旧文件。[EpubWriter](../modules/book/src/main/java/me/ag2s/epublib/epub/EpubWriter.java#L84) 记录目录或资源写入异常后继续执行。

- [ ] **R09a** 每个输出先写临时文件并关闭、校验，再替换对应旧文件；不预删后续分卷。普通路径与 SAF 分别模拟取消、写满和第 2 卷失败，原失败卷及未开始卷仍可读，明确报告已完成卷。
- [ ] **R09b** 让目录和必需资源写入错误传至服务；核对 `fixPic()`，不生成指向缺失资源的本地链接。模拟目录生成失败、图片缺失及延迟读取失败，不得报告完整成功或用残缺文件替换原件。成功样本能重开并读取目录、正文及图片。

## 第三批：阅读与换源

### R10 · 旧阅读会话的回调可能污染新书

[文本加载](../app/src/main/java/io/legado/app/model/ReadBook.kt#L566) 和 [漫画加载](../app/src/main/java/io/legado/app/model/ReadManga.kt#L175) 存在只按章节序号处理结果的路径。[CacheBook.downloadFinish](../app/src/main/java/io/legado/app/model/CacheBook.kt#L443) 已检查书籍 URL，但不能区分同书重开。

- [ ] **R10a** 文本读取、下载、排版绑定发起时的会话。在清理加载标记、更新当前章和相邻章、通知页面前拒绝过期结果。阻塞 A 第 5 章，打开 B 第 5 章后释放 A；B 的正文、加载状态和进度不变。
- [ ] **R10b** 覆盖漫画及共享下载回调。重放同书重开、换源、旧请求失败和取消；新会话不收旧错误，正常预加载和独立离线队列仍可完成。

### R11 · 目录倒序改变当前章节，顺序设置未一起保存

[TocViewModel.reverseToc](../app/src/main/java/io/legado/app/ui/book/toc/TocViewModel.kt#L55) 重编号后只写章节，[页面返回](../app/src/main/java/io/legado/app/ui/book/toc/TocActivity.kt#L141) 仍用旧索引并把章内位置清零。**SQLite：** `[A,B,C]` 反转后索引 0 由 A 指向 C。

- [ ] **R11a** 复用 R03 的事务边界，按章节身份重定位，同时保存倒序设置、索引、标题和章内位置，页面使用提交结果。验证首中末章、同标题不同 URL、连续倒序两次、重启再刷新和写入失败；不读错缓存。

### R12 · 自动换源试读把当前章当成下一章

[文本](../app/src/main/java/io/legado/app/ui/book/read/ReadBookViewModel.kt#L310) 和 [漫画](../app/src/main/java/io/legado/app/ui/book/manga/ReadMangaViewModel.kt#L178) 都用 `chapter.index` 获取下一章，可能让[分页解析](../app/src/main/java/io/legado/app/model/webBook/BookContent.kt#L50) 越过章节边界。

- [x] **R12a** 两处改用 `chapter.index + 1`，保留末章回退到首章的现有约定。用固定目录验证当前章下一章 URL；单章、末章不越界、不循环。TDD 与独立审核证据见 [`PROGRESS.md`](PROGRESS.md)。

## 第四批：Web、统计与设置

### R14 · Web 跳章乱序或旧进度越界

[BookChapter.vue](../modules/web/src/views/BookChapter.vue#L289) 异步追加结果，挂载时也直接访问保存的索引。**Node：** 先请求 B 再请求 C，按 C、B 返回后得到 `[C,B]`；索引越界抛出 `TypeError`。

- [x] **R14a** 区分主动跳转和连续滚动。按书籍和本次跳转过滤过期目录、正文、错误和加载状态；B 晚到时只显示 C，正常下滑仍按序追加一次，换书不串目录。Node 回归 7/7、类型检查、构建与 diff check 通过，独立复审在补齐生产回调 seam 测试后 PASS。未做浏览器手工交互；详情见 [`PROGRESS.md`](PROGRESS.md)。
- [ ] **R14b** 在更新进度、读取标题、请求正文之前校验索引，覆盖挂载及[目录缓存刷新](../modules/web/src/store/bookStore.ts#L108)。空目录、负值、非数值、缩短后的越界位置均可恢复选择，不提交无效进度；首末章边界可继续操作。

### R15 · Web 把累计搜索结果当增量追加

[SearchModel](../app/src/main/java/io/legado/app/model/webBook/SearchModel.kt#L99) 按书源合并后通过 [WebSocket](../app/src/main/java/io/legado/app/web/socket/BookSearchWebSocket.kt#L89) 发送完整列表。**Node：** 打包后的 [setSearchBooks](../modules/web/src/store/bookStore.ts#L179) 收到 `[A]`、`[A,B]` 后变为 `[A,A,B]`。

- [x] **R15a** 用当前搜索的最新快照替换列表，保留排序、合并和 R01 的书架过滤，忽略旧搜索的消息与结束回调。连续 100 次各新增一本未入架书，最终为 100 条而非推算的 5,050 条；换关键词后旧结果不回流。Node 回归 2/2 通过（含 100 次快照、顺序和书架过滤），Web 类型检查与构建通过，独立复审两次 PASS。详情见 [`PROGRESS.md`](PROGRESS.md)。

### R16 · 阅读时长跨设备重复累计

文本和漫画的 `resetData()` 从[所有设备汇总](../app/src/main/java/io/legado/app/data/dao/ReadRecordDao.kt#L35) 初始化，再由 `upReadTime()` 写入默认空设备 ID 的单行。**SQLite：** 其他设备 60、空 ID 10，新增 1 后总计 131 而非 71（同一时间单位）。

- [ ] **R16a** 使用现有设备标识和 `getReadTime(deviceId, bookName)` 初始化并写回本机行。汇总仅用于展示，保留历史空 ID 行，不重复迁入或猜测修正历史值。文本、漫画分别验证上述样本、初次阅读和重复恢复，新增 1 只增加 1。

### R17 · 模拟更新跨月后已解锁章节重新隐藏

[simulatedTotalChapterNum](../app/src/main/java/io/legado/app/help/book/BookExtensions.kt#L355) 取 `Period.days`，得到扣除整月和整年后的剩余天数。

- [x] **R17a** 改用总天数 `ChronoUnit.DAYS.between`，含起始日，沿用 `Book.getStartDate()` 的缺省行为，结果限制在 0 到真实章数。起始章数 0、每天 3 章、总数至少 96 时，1 月 1 日、1 月 31 日、2 月 1 日依次为 3、93、96；补测闰日、跨年、未来日期及关闭模拟。TDD 与独立审核证据见 [`PROGRESS.md`](PROGRESS.md)。

### R18 · EPUB 去注音和去标题设置无法开启

[Book.addDelTag](../app/src/main/java/io/legado/app/data/entities/Book.kt#L301) 用按位与添加标志，初始值 0 与任何标志相与仍为 0。[EPUB 解析器](../app/src/main/java/io/legado/app/model/localBook/EpubFile.kt#L174) 依赖这些标志。

- [ ] **R18a** 添加用按位或 `or`，保留查询和移除逻辑。用含 `rt/rp` 与 `h1` 的 EPUB 验证分别开启、同时开启、仅关闭一项和重开书籍，菜单与正文一致；与 R04a 联验配置持久化。

## 第五批：分卷导出

### R20 · 分卷重复读取全目录，非法参数还可能导致导出失败

[导出弹窗](../app/src/main/java/io/legado/app/ui/book/cache/CacheActivity.kt#L451) 允许每卷 0 章。[CustomExporter](../app/src/main/java/io/legado/app/service/ExportBookService.kt#L644) 先展开范围，再按卷数创建全部 EPUB，每卷重读目录。**推算：** 10,000 章按每卷 100 章，会读取 100 次全目录，共 1,000,000 行，不是实测耗时。

- [ ] **R20a** UI 和服务都校验每卷章数大于 0；按实际章数在展开前校验范围，处理 0、倒序、越界、超大数字、重叠和空选择。非法输入明确提示，不分配巨大集合、不写文件；合法输入按目录顺序去重，整书导出不受影响。
- [ ] **R20b** 在 R09 的安全写出基础上，一次读取并筛选目录，分块逐卷生成、保存、释放。验证每卷 1、100、超过总数及尾卷不足；记录查询次数、峰值内存和取消结果。万章样本仅一次全目录查询，卷名、顺序、图片、进度和已选章节与原规则一致。

## 文档复核与完成条件

**本次复核：** 对照审计原编号和源码入口核查了 20 项。明确区分 R03 的原子提交与 R04 的过期写入；补入下载补目录的成功、失败两条路径（A07），以及有旧章但字数全空时的双接口验收（A13）。这些是验收要求，不代表缺陷已修复。

- 每项先记录失败样本，再附修复 PR、环境、测试报告和回退办法，验收通过后才勾选。数据库和文件故障只用隔离样本；不把回退代码当成恢复数据。
- 保持 Room v75、缓存命名、书源规则、备份格式与[外部协议](../api.md)不变。Android 执行方式见[首轮计划](iterations/01-reading-reliability.md)。Web 改动在 `modules/web` 运行 `pnpm build` 并验收内置页面；[同步脚本](../modules/web/scripts/sync.js) 在没有 `GITHUB_ENV` 时不会复制到 APK 资源目录。
- 发布前复核所有已接入入口，发现丢书、破坏旧备份、目录不完整、进度回退或跨书显示正文即停止放行。保留已知未覆盖项和下一步，不根据单个 SQLite 或 Node 样例关闭任务。
