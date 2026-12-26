# 迭代 01：刷新目录后仍能从原处继续读

[项目路线图](../ROADMAP.md) / M1～M2 · [审计问题与修复任务](../AUDIT.md) · **状态：待实施** · 提交基线：`6a02494bb`

本轮负责 R03（目录事务）、R04（进度与补目录竞态）；R13 通过 A13 验证，R19 通过 T01～T02 接入。当前未提交的查询优化和测试单独记录，不算入提交基线。

**验收场景：** 用户在第 10 章点击刷新，等待期间读到第 11 章。刷新成功后应看到新目录，阅读位置仍在第 11 章；如果新目录写入失败，重启后仍能打开旧目录并从第 11 章继续读。用户若主动退回第 8 章，也应尊重这次操作，而非保留最大章节号。

首个目录写入 PR 只改**已入架、`bookUrl` 不变的书架刷新**。之后逐个接入地址变更、阅读页、详情页和外部接口。正文加载器、多次跳转撤销和阅读估时排在 M3，不阻塞本轮。首轮保持 Room v75、书源规则、缓存命名和对外协议不变。

## 1. 现状与风险依据

以下结论来自静态代码检查。风险需要用下文测试复现，不视为已确认的线上故障。

| 位置 | 现有行为 | 对本轮的影响 |
| --- | --- | --- |
| [MainViewModel.updateToc](../../app/src/main/java/io/legado/app/ui/main/MainViewModel.kt) | 请求目录，调用 `book.sync(oldBook)`，更新或替换书籍，删旧目录、插入新目录，通知阅读页并安排下载 | 已有保留进度的逻辑，但各次写入不在同一事务中；迁移时保留原更新策略 |
| [BookDao.replace](../../app/src/main/java/io/legado/app/data/dao/BookDao.kt)、[BookChapter](../../app/src/main/java/io/legado/app/data/entities/BookChapter.kt) | `replace` 的事务只包含删旧书和插新书；`chapters.bookUrl` 外键随书籍删除而级联删除 | `replace` 成功不等于新目录已保存，必须把书籍和章节变更纳入同一次提交 |
| [BookChapterDao](../../app/src/main/java/io/legado/app/data/dao/BookChapterDao.kt) | 章节联合主键为 `(url, bookUrl)`，`(bookUrl, index)` 唯一，插入采用 `REPLACE` | 重复键可能替换已有行而不抛异常；要先校验输入，不能用重复键模拟写入失败 |
| [BookChapterList](../../app/src/main/java/io/legado/app/model/webBook/BookChapterList.kt)、[LocalBook](../../app/src/main/java/io/legado/app/model/localBook/LocalBook.kt) | 在线和本地解析都检查空目录、整理索引并修改传入的 `Book` | 使用独立候选对象；数据库回滚不会撤销共享对象已经发生的修改 |
| [Book.sync](../../app/src/main/java/io/legado/app/help/book/BookExtensions.kt)、[ReadBook.saveRead](../../app/src/main/java/io/legado/app/model/ReadBook.kt) | 前者回读部分最新字段，后者异步更新整本书 | 既要防目录覆盖刚保存的进度，也要防排队的旧书籍快照写回旧章节总数 |
| [CacheBookService.addDownloadData](../../app/src/main/java/io/legado/app/service/CacheBookService.kt#L102) | 无章节行时发起补目录；成功插入后更新整书，失败可能将章节总数清零 | 服务内的锁不能阻止书架并行刷新，成功和失败都要防止旧结果写回 |
| [BookHelp.updateCacheFolder](../../app/src/main/java/io/legado/app/help/book/BookHelp.kt)、[BookChapter.getFileName](../../app/src/main/java/io/legado/app/data/entities/BookChapter.kt) | 缓存目录与书名、地址相关；章节文件名与索引、标题相关 | 移动目录不代表每章都可复用；文件系统无法和 Room 一起回滚 |

## 2. 可独立提交的任务

下列 ID 可直接作为 Issue 或 PR 前缀。每项合并后补充 PR 链接和验证记录；遇到范围扩大时拆出独立任务。

- [ ] **T01 · 固定样本与构建基线（M1）**：准备两本合成书、固定书源响应、TXT/EPUB 和测试数据库。记录构建、测试、性能现状，区分已有失败与本轮引入的失败。
- [ ] **T02 · 恢复演练与测试入口（M1）**：在隔离环境验证备份恢复；为 PR 增加独立的编译、JVM 测试和静态检查任务。仪器测试单独记录设备与结果，不把 APK 打包当成测试通过。
- [ ] **T03 · 书架同地址刷新（M2，首个目录写入 PR）**：先用可控写入异常验证原路径，再新增 `data/repository/ChapterRepository.kt`，注入 `AppDatabase`，只接入 `MainViewModel.updateToc()` 的同地址分支。通过 A01～A05。
- [ ] **T04 · 并发与进度保护**：覆盖刷新慢返回、阅读进度排队写回、用户回读、删书和重复刷新。按 R04a、R04b 分开迁移阅读端、接口和同步的进度写入，保留原先随进度写回的用户设置。通过 A06～A08 的进度和刷新场景；A07 的下载补目录场景由 T06 验收。
- [ ] **T05 · 地址变更与缓存补偿**：保留旧书身份，校验目标冲突，书籍和章节一次提交；为缓存移动失败和进程中断提供恢复路径。通过 A09～A10 后接入书架地址变更分支。
- [ ] **T06 · 逐入口迁移**：按第 4 节和 R03c～R03f、R04c 分批提交，分别验证本地、在线、阅读中自动更新、未入架预览、HTTP、Provider 和下载补目录。通过 A11～A13，下载补目录另验 A07～A08。
- [ ] **T07 · 兼容性与发布复核**：完成 A14～A15，复测 M1 性能基线，列出暂未迁移的写入路径、责任范围和后续任务；确认回退步骤可执行。

T01 后可以并行推进 T02 与 T03 的测试准备。T03～T05 是数据保护链，不能仅因同地址刷新已通过就宣告全部入口安全。

## 3. 目录提交约定

### 第一步：在事务外准备候选目录

1. 记录刷新开始时的书籍身份、原地址和请求序号。解析使用与当前阅读会话隔离的候选对象，注意 Kotlin `copy()` 不会深拷贝可变嵌套字段。
2. 保留调用方的 `runPreUpdateJs`、详情补全、本地解析和更新条件。请求、规则执行、标题处理及耗时的章节匹配不占用数据库事务。
3. 拒绝空目录、归属错误、重复章节键或不连续的索引。索引以 `0` 开始；章节条数与候选书籍的实际 `totalChapterNum` 一致，不拿界面模拟章节数做数据库校验。
4. 对重排或删章优先按稳定章节身份定位，再评估 `BookHelp.getDurChapter()` 的匹配结果；无法可靠定位时保留旧状态并提示确认，不静默跳到末章。

### 第二步：在同一个 Room 事务内提交

- 按原地址重新读取当前书籍，核对来源、请求是否仍有效以及目标地址是否冲突。同书的提交串行化；用户已删除、已换源或请求已过期则放弃，不复活旧书。
- 合并目录相关字段，以最新持久化的阅读位置、分组、排序、用户配置为准。若进度在准备阶段又发生变化且需要重新映射，则退出事务重算；不要直接写回网络请求前的整本书快照。
- 同地址更新书籍并替换该书章节；地址改变时，确认新地址及书名作者唯一约束不会覆盖其他书，再替换旧书并写入新目录。检查实际章节数与期望一致。
- 任一步失败都让异常退出事务；取消不能被吞掉或转为成功。需要标注更新失败时只修改对应状态，不用旧对象覆盖进度。事务成功后返回已提交的书籍快照。

**反向写入也要限制字段。** 进度保存只能修改自己负责的位置、时间、标题及必要的阅读状态；不能顺带改写目录统计。若排队写入对应旧目录或旧地址，先重新定位或丢弃过期操作。不要仅比较章节大小判断哪次操作更新。

### 第三步：提交后执行副作用

- 按调用方原有策略通知 `ReadBook.onChapterListUpdated()`、刷新页面和安排下载；未提交时不得发送成功通知。用户已切书时不得跳回旧书。
- 地址变化时单独处理缓存。先验证目标目录和文件对应关系；仅复用可确认的章节，失败则保留可恢复的旧文件，记录待重试状态。不把缓存移动失败报告成数据库已回滚。
- **T05 的放行前提**：选定并测试可跨重启恢复的迁移记录或等效方案，覆盖数据库已提交、文件尚未移动即退出的情况。与 `BookHelp.clearInvalidCache()` 协调，避免启动清理先删掉待迁移文件。方案未验证前不切换地址变更分支。

## 4. 接入顺序与行为差异

| 批次 | 入口 | 必须保留的行为 |
| --- | --- | --- |
| 1 | [MainViewModel.updateToc](../../app/src/main/java/io/legado/app/ui/main/MainViewModel.kt) | 更新前脚本、失败标记、通知当前阅读书籍和安排下载；先同地址，后地址变化 |
| 2 | [ReadBookViewModel.loadChapterListAwait](../../app/src/main/java/io/legado/app/ui/book/read/ReadBookViewModel.kt) | 保留本地文件权限提示、在线失败提示及阅读回调 |
| 3 | [ReadBook.upToc](../../app/src/main/java/io/legado/app/model/ReadBook.kt) | 保留接近末章、检查间隔、仅目录增长时更新的限制；不能因刷新重复加载当前章 |
| 4 | [BookInfoViewModel.loadChapter](../../app/src/main/java/io/legado/app/ui/book/info/BookInfoViewModel.kt) | 在线详情未入架时只预览，不因共用提交逻辑自动加入书架 |
| 5 | [BookController.refreshToc](../../app/src/main/java/io/legado/app/api/controller/BookController.kt) | [HTTP](../../app/src/main/java/io/legado/app/web/HttpServer.kt) 的 `/refreshToc` 与 [Provider](../../app/src/main/java/io/legado/app/api/ReaderProvider.kt) 的 `book/refreshToc/query` 共用 Controller，保持参数和返回结构 |
| 6 | [CacheBookService.addDownloadData](../../app/src/main/java/io/legado/app/service/CacheBookService.kt#L102) | `hasChapters()` 仅用于决定是否请求。成功或失败返回后，在同一写事务内重查书籍、来源和章节行，再决定是否提交；已有新目录时不插旧章、不清零、不写旧快照。按有效目录计算下载范围，保留取消和错误通知 |

**T06 后续分支各自评审、独立提交。** T07 逐项记录覆盖情况，不以搜索替换 `delByBook()` 的方式迁移。

- R03d：漫画 `ReadMangaViewModel.loadChapterListAwait()`、`ReadManga.upToc()` 与音频 `AudioPlayViewModel.loadChapterList()`：提交后再更新阅读或播放状态。
- R03e：文本、漫画、音频、详情的 `changeTo()`，批量 `BookshelfManageViewModel.changeSource()` 与 `BookshelfViewModel.addBookByUrl()` 的同书分支：逐书验证 `Book.migrateTo()`、目标冲突和失败时保留旧会话，不能提前调用会清空当前阅读书籍的 `Book.delete()`。
- R03f：`TocViewModel.upBookTocRule()`、`ExportBookService.refreshChapterList()`、`LocalBook.importFile()` 和详情入架：分别核对规则保存、导出前重解析、本地重新导入和首次入架语义。目录倒序另见 R11。

## 5. 验收矩阵

建议将纯逻辑放在 `app/src/test/`，真实 Room 事务放在 `app/src/androidTest/` 的隔离数据库中。初始样本 A 共 12 章，当前为第 10 章（`index = 9`），章内位置非零；B 用来检测误覆盖。网络与执行顺序使用固定响应和可控制的协程同步点，不依赖真实站点或固定延时。

| ID | 场景与操作 | 通过条件 | 验证方式 |
| --- | --- | --- | --- |
| A01 | A 从 12 章更新到 15 章 | A 的 `totalChapterNum` 和实际章节数均为 15，索引为 0～14，原章内位置不变，B 不变 | Room |
| A02 | 输入为空、索引重复、章节 URL 重复或归属错误 | 明确失败，未删除原目录 | JVM + Room |
| A03 | 在清旧目录后、插入过程中分别注入异常 | 重新查询仍为旧书和完整 12 章，无部分提交，无成功回调 | Room |
| A04 | 请求失败或在提交前取消 | 旧目录可读；取消不记成功、不触发下载 | 协程测试 |
| A05 | 更新期间并发读取书籍与目录 | 同一读事务只看到完整旧版或新版；不要求跨两次独立查询的一致快照 | Room |
| A06 | 请求发出后分别前进到第 11 章、主动回第 8 章，随后返回目录 | 两次独立测试均保留用户最新章节与章内位置；重启后相同 | Room + 设备 |
| A07 | 新目录提交后才执行排队的进度保存；两次刷新反序返回。另设恢复样本：记录 12 章但无章节行，下载补目录挂起，书架先刷新到 15 章并保存新进度，再让旧下载分别失败或返回旧目录 | 最新目录和进度都保留；恢复样本章数及行数均为 15，不清零、不混入旧章，不覆盖新位置 | 协程 + Room |
| A08 | 请求期间删除 A、切换来源或打开 B | 已删书不复活，新来源不被改回，B 的页面和进度不变 | 集成 |
| A09 | 更新脚本改地址；再分别模拟目标冲突和插入失败 | 成功时只有新书和完整新目录；失败时旧书、旧目录和目标书均不受损 | Room |
| A10 | 缓存移动失败或提交后立即退出，重启并执行缓存清理 | 不误删待恢复文件，不展示错章；重试不重复覆盖已完成的迁移 | 文件 + 设备 |
| A11 | 重新解析 TXT、EPUB，再模拟文件失去访问权限 | 正常可续读，失败保留旧目录并提示文件问题 | 设备 |
| A12 | 在线详情预览、阅读末尾自动更新、重排或删除当前章 | 预览不入架；自动更新保留触发条件；无法定位不静默改进度 | 设备 |
| A13 | 分别通过 HTTP、Provider 刷新，再读取目录与正文。各端独立重置样本，对照提交基线，覆盖在线字数统计开关、无旧章、旧章字数全空或部分有值，以及本地书 | 两端看到相同已提交内容。在线开启统计且有旧章时，即使旧字数全空，刷新 JSON 中每章的 `titleMD5` 仍与基线对同一新标题计算的值一致；其他分支字段有无及值均与基线一致 | 接口 + 设备 |
| A14 | 备份后在空环境及已有同书环境恢复，再重复恢复 | 按配置核对书籍、进度、分组、书签和规则，重复恢复不产生多余副本 | 恢复演练 |
| A15 | 已缓存章节断网续读，执行翻页、朗读、漫画和音频冒烟测试 | 断网已缓存内容可读，其他阅读方式无新增阻断 | 设备 |

A03 可用仅存在于测试数据库的 SQLite 触发器，在指定章节插入时执行 `RAISE(ABORT, ...)`，使异常离开外层事务。不要依赖违反唯一索引来触发失败，也不要在生产代码增加故障开关。

## 6. 执行和记录

### 本地命令

仓库根目录，JDK 17、Android SDK 36，当前 flavor 为 `app`。以下为计划执行的命令，不代表已通过。

```bash
./gradlew :app:assembleAppDebug
./gradlew :app:testAppDebugUnitTest
./gradlew :app:lintAppDebug

# R19b：在专用测试设备或模拟器上先单跑 Room 查询回归
./gradlew :app:connectedAppDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=io.legado.app.BookChapterDaoTest

# 完整仪器测试另跑，包含依赖外部网络的用例
./gradlew :app:connectedAppDebugAndroidTest
```

- 样本建议放在 `app/src/test/resources/` 和 `app/src/androidTest/assets/`。Room 迁移另见 [MigrationTest](../../app/src/androidTest/java/io/legado/app/MigrationTest.kt) 和 [已有 Schema](../../app/schemas/io.legado.app.data.AppDatabase/75.json)。外部网络依赖的既有测试单列结果。
- 恢复演练参考 [Backup](../../app/src/main/java/io/legado/app/help/storage/Backup.kt) 和 [Restore](../../app/src/main/java/io/legado/app/help/storage/Restore.kt)，记录是否忽略本地书籍。备份包不等同于原书文件或完整正文缓存，原始文件单独保留。不得对日常使用的书架做故障注入或恢复测试。
- 性能记录：同设备、同构建类型和固定样本，冷启动及缓存首屏各运行至少 10 次，记录中位数、最慢值和失败次数。首屏从点击书籍到目标页可读；比较同一批次基线。建议以中位数退化超过 10% 为复测触发条件，连续两轮退化需查明原因后再放行。这是拟定标准，不是实测结果。

### 发布与回退

任一已接入路径出现目录丢失、进度被覆盖、错书显示或无法恢复时，停止扩大接入范围。按入口回退对应 PR，保留数据库和原始文件；已提交的地址变更先核对新旧书及缓存迁移状态，再决定重试或从已验证的备份恢复。**回退代码不会自动还原用户数据。**

每个任务完成后在下表补充证据，未执行项写明原因；未提供结果前保持待验证状态。

| 范围 | PR / 提交 | 环境与证据 | 结论 / 遗留事项 |
| --- | --- | --- | --- |
| T01～T02 基线 | — | — | 待执行 |
| T03～T04 同地址与并发 | — | — | 待执行 |
| T05 地址与缓存 | — | — | 待执行 |
| T06～T07 接入与复核 | — | — | 待执行 |
