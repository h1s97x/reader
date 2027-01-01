# 工程化基线（ZenKit Reader）

更新于 2027-01-01。记录本仓 CI、测试、覆盖率与静态检查的现状。

构建环境：Gradle `9.8.2`、AGP `9.4.1`、Kotlin `2.4.21`、KSP `2.3.12`、JVM `17`、compileSdk / targetSdk `36`、minSdk `26`。

## CI（CNB）

`.cnb.yml` 在 `main.push` 下包含 `build-and-test` 与 `sync-to-github`，在 `main.pull_request` 下包含 `pull-request-check`：

- `main.push`：`build-and-test` 运行单测、构建 debug APK、ktlint 检查、Kover XML 报告与覆盖率门槛验证；全部通过后由 `sync-to-github` 同步到 GitHub 同名仓库（`sync-to-github` 只在 `main.push` 执行）。
- `main.pull_request`：PR 创建、重新打开或源分支推送时触发 `pull-request-check`，运行同样的单测、构建、ktlint 与覆盖率检查；不引用密钥仓库、不同步 GitHub。
- 构建环境：`ci/android.Dockerfile`（`eclipse-temurin:17-jdk-jammy` + Android cmdline-tools + `platforms;android-36`、`build-tools;36.0.0`、`platform-tools`），由 CNB 的 `docker.build` 构建并缓存。
- 公共库：通过 JitPack 坐标 `com.github.h1s97x:common:v0.1.0` 解析（首次需要联网），`settings.gradle.kts` 将 JitPack 仓库放在首位，避免其他镜像源抢先解析 `com.github.h1s97x` 坐标；流水线不克隆 `zenkit-common`。本地如需源码联调，仍可通过 `-PzenkitCommonPath=<zenkit-common 目录>` 走 composite build。
- 命令（`build-and-test` 与 `pull-request-check` 相同）：

  ```bash
  chmod +x ./gradlew
  ./gradlew :app:testDebugUnitTest :app:assembleDebug :app:ktlintCheck \
    :app:koverXmlReportDebug :app:koverVerifyDebug \
    --no-daemon --console=plain
  ```

- Gradle 缓存：声明 `gradle:/root/.gradle:copy-on-write` 数据卷。
- 同步：`tencentcom/git-sync` 将 `main` 同步到 `https://github.com/h1s97x/reader.git`，凭据来自密钥仓库 `secret-env`，仅由 `main.push` 的 `sync-to-github` 引用。
- 实跑状态：本轮仅在本地按同等命令验证，流水线尚未在 CNB 上实际触发（待首次推送后确认，见 `TODO.md` 待验证清单）。

## 本地基线（2027-01-01，0.0.8）

- `:app:testDebugUnitTest`：35 个测试类、292 项单元测试全部通过（0 失败 / 0 错误 / 0 跳过）。0.0.8 新增 `BackupManagerTest`（6 项）、`backup.ReadingBackupCodecTest`（8 项）、`BookReaderOverridesTest`（6 项）、`ShelfPagingTest`（3 项）、`ImportProgressTest`（4 项），并扩充 `SettingsStoreTest`（8 → 12 项）、`SourceRepositoryTest`（8 → 9 项）、`TxtBookImporterTest`（8 → 10 项）、`EpubBookImporterTest`（11 → 13 项），净增 36 项；备份、导入进度与按书设置等领域 / 数据层采用 Fake DAO / Fake DataStore 做 JVM 单测，亮度遮罩、翻页动画、音量键、SAF 备份读写与界面引导未做 JVM 自动化测试（待上机验收，见 `TODO.md`）。
  - `domain`（195）：`CharsetDetectorTest` 13、`ChapterRulesTest` 6、`TxtBookIndexerTest` 14、`TxtChapterReaderTest` 5、`ParagraphsTest` 8、`BookMetaParserTest` 4、`ProgressCalculatorTest` 3、`ShelfSorterTest` 5、`ShelfFilterTest` 6、`BookReaderOverridesTest` 6、`ShelfPagingTest` 3、`ContentBlockTest` 8、`EpubParserTest` 14、`FontSnifferTest` 4、`BookSearcherTest` 6、`PaginatorTest` 11、`BookSourceParserTest` 12、`SourceSelectorsTest` 12、`SourceEncodingTest` 6、`SourceEngineTest` 15、`TtsTextSegmenterTest` 6、`TtsControllerTest` 20、`ReadingBackupCodecTest` 8。
  - `data`（97）：`BookRepositoryTest` 7、`EntityMappingTest` 8、`SettingsStoreTest` 12、`TxtBookImporterTest` 10、`EpubBookImporterTest` 13、`ChapterContentLoaderTest` 9、`FontImporterTest` 5、`GroupRepositoryTest` 3、`SourceRepositoryTest` 9、`OnlineLibraryServiceTest` 11、`BackupManagerTest` 6、`ImportProgressTest` 4。
- `:app:assembleDebug`：构建成功，产物 `app/build/outputs/apk/debug/app-debug.apk`（12,837,326 字节，versionCode `8` / versionName `0.0.8`）。
- `:app:ktlintCheck`：主源码、单测源码与 Kotlin 脚本均通过，0 项告警。
- `:app:koverXmlReportDebug` + `:app:koverVerifyDebug`：报告生成成功，行覆盖率 33.37% 通过不低于 27% 的门槛校验（门槛未下调）。
- 本地命令：`./gradlew :app:testDebugUnitTest :app:assembleDebug :app:ktlintCheck :app:koverXmlReportDebug :app:koverVerifyDebug --no-daemon --console=plain`（未运行 `gradlew --stop`，未启动模拟器）。

## 覆盖率（Kover）

- 已接入 Kover Gradle 插件 `0.9.11`（`org.jetbrains.kotlinx.kover`，Apache-2.0）：版本写在 `gradle/libs.versions.toml`，根 `build.gradle.kts` 声明 `apply false`，`app/build.gradle.kts` 应用插件；未新增运行时依赖。
- 最低门槛：`app/build.gradle.kts` 中为 `debug` 变体配置 Kover `verify` 规则 `minBound(27)`（默认 `CoverageUnit.LINE`、`AggregationType.COVERED_PERCENTAGE`），即 `:app` debug 变体行覆盖率不得低于 27%；低于门槛时 `:app:koverVerifyDebug` 失败。已本地验证：把门槛临时调到 99 时任务报 `Rule violated: lines covered percentage is 31.067200, but expected minimum is 99` 并失败，恢复 27 后通过；该任务已纳入 CNB 的 `main.push` 与 `main.pull_request` 流水线。
- 门槛取值：首次在 0.0.7 基线行覆盖率 31.07%（3048 / 9811）时设定为 27% 保留约 4 个百分点余量；0.0.8 行覆盖率升至 33.37%（3754 / 11250），门槛保持 27% 不降。
- 生成报告：

  ```bash
  ./gradlew :app:koverHtmlReportDebug :app:koverXmlReportDebug
  ```

  报告位置：`app/build/reports/kover/htmlDebug/index.html`、`app/build/reports/kover/reportDebug.xml`。报告与验证任务会自动触发该构建变体的单元测试。
- 基线（2027-01-01，0.0.8，`:app` debug 变体，292 项 JVM 单元测试）：

  | 指标 | 已覆盖 / 总数 | 覆盖率 |
  | --- | --- | --- |
  | 行（LINE） | 3754 / 11250 | 33.37% |
  | 指令（INSTRUCTION） | 27651 / 98535 | 28.06% |
  | 分支（BRANCH） | 1826 / 5637 | 32.39% |
  | 方法（METHOD） | 567 / 1404 | 40.38% |
  | 类（CLASS） | 209 / 386 | 54.15% |

  上一基线（0.0.7 / 256 项测试）行覆盖率为 31.07%（3048 / 9811）；0.0.8 新增备份编解码与恢复、分页策略、导入进度、按书设置等领域 / 数据层代码（多数已被新增单测覆盖）及亮度 / 动画 / 空态 / 备份界面等 Compose 代码（无 JVM 自动化测试覆盖），覆盖分母随应用代码增加。更早基线：0.0.5 / M3.5（229 项测试）行覆盖率为 31.37%（2726 / 8691）；M3.6 新增听书领域层（已被 26 项单测覆盖）与 `AndroidTtsEngine`、听书界面等 Compose / 框架代码（无 JVM 自动化测试覆盖），覆盖分母随应用代码增加。更早基线：0.0.4 / M3（229 项测试）36.65%（2726 / 7438）；0.0.3（165 项测试）35.91%（1837 / 5115）；0.0.2（136 项测试）42.12%（1580 / 3751）；0.0.1（80 项测试）27.01%（646 / 2392）。

- 说明：只统计本地 JVM 单元测试（不含 `androidTest` / 真机插桩测试），范围包含 Compose UI、Room/KSP 生成代码与 `BuildConfig` 等；`koverVerifyDebug` 按 27% 行覆盖率门槛做回归保护。

## 静态检查（ktlint）

- 已接入 ktlint Gradle 插件 `15.0.1`（`org.jlleitschuh.gradle.ktlint`，使用插件默认 ktlint `1.5.0`）：版本写在 `gradle/libs.versions.toml`，根 `build.gradle.kts` 声明 `apply false`，`app/build.gradle.kts` 应用插件；未额外接入 detekt。
- 配置（根 `.editorconfig`）：采用 `ktlint_code_style = intellij_idea` 对齐现有写法；`ktlint_function_naming_ignore_when_annotated_with = Composable` 允许 Compose 组件首字母大写；关闭当前代码未遵循的规则：`argument-list-wrapping`、`class-signature`、`comment-wrapping`、`condition-wrapping`、`function-signature`、`multiline-if-else`。其余规则全部启用。
- 当前基线：`./gradlew :app:ktlintCheck` **0 项告警**；已纳入 CNB 的 `build-and-test` 与 `pull-request-check` 流水线。
- 后续可逐步开启上述关闭的规则并在 CI 中收紧，不建议使用 `ignoreFailures` 掩盖新告警。

## 版本与依赖

- 版本号：`gradle.properties` 中 `VERSION_NAME=0.0.8`、`VERSION_CODE=8`、`APP_ID=com.zenkit.reader`。
- 数据库：Room `reader.db` 版本 4，提供 1 → 2、2 → 3 与 3 → 4 迁移（v3 新增书签备注列、书架分组表、分组关联表与自定义字体表；v4 为 `books` 新增 `sourceId`、`bookUrl` 列，新增 `book_sources` 与 `online_chapters` 表）；M3.5、M3.6、0.0.7 与 0.0.8 均未改动数据库结构（0.0.8 仅新增只读查询与备份管理类）；DataStore 在 0.0.6 新增 `tts_speed`、`tts_voice` 的基础上，0.0.8 新增 `brightness`、`page_turn_animation`、`volume_key_paging` 与按书前缀 `book_overrides_<书籍 id>`（缺省 / 非法值回退默认）。
- 依赖：Compose（activity-compose 1.13.0、foundation/ui 1.7.8、material3 1.4.0）、Lifecycle 2.10.0、Room 2.8.5（KSP）、DataStore Preferences 1.3.0、Coroutines 1.11.0、Jsoup 1.24.1（MIT，HTML 解析）、Gson 2.15.0（Apache-2.0，书源 JSON 解析）、`com.github.h1s97x:common:v0.1.0`；单测使用 `kotlin("test-junit")` 与 `kotlinx-coroutines-test`，全部为宽松许可（Apache-2.0 / MIT / BSD 等），未引入 GPL / AGPL 代码。M3.6 听书直接使用 Android 框架的 `TextToSpeech` 与 `AudioManager` 音频焦点，未新增任何依赖或权限；0.0.7 为工程化迭代，未新增运行时依赖；0.0.8 使用既有 Gson 做备份 JSON 与按书设置编解码，同样未新增任何依赖或权限。
- 应用未引入 `material-icons`，界面图标由 `ReaderIcons.kt` 以 `ImageVector` 自绘（M3.6 共 27 枚）；统一设计令牌见 `ui/theme/ReaderTheme.kt` 与 [VISUAL_DESIGN.md](VISUAL_DESIGN.md)；启动图标目前为占位矢量资源，待替换正式资产。
