# Personal Schedule（我的课程表）

一款面向个人日常使用的轻量级 Android 原生课程表应用，基于 Jetpack Compose 与 Material 3 构建。支持通过内置 WebView 登录学校教务系统自动抓取课表、响应式周视图展示、课程颜色自定义，以及上课前 15 分钟前台/后台/锁屏弹窗提醒。

## 核心功能

### 1. 课表展示
- **今日课表**：按当前日期与开学周一自动计算当前教学周，展示当天课程列表与「接下来」的下一门未结束课程；首次使用未配置开学日期时顶部给出引导提示。
- **周视图网格**：采用绝对节次坐标网格，顶部星期栏与左侧节次/开课时间轴固定不随滑动移出，星期栏与课程区同步横向滚动；窄屏手机支持顺滑横滑、宽屏设备自动均分铺满；同日冲突/重叠课程自动分泳道并排显示。

### 2. 教务官网课表导入
- **内置 WebView 登录**：在应用内手动登录教务系统（兼容验证码、校园 SSO 跳转及桌面端菜单），**不读取也不保存账号密码**。
- **双通道抓取与解析**：同源拦截 `fetch`/`XMLHttpRequest` JSON 响应（优先），失败时递归收集主页面与多层 `iframe` 的 HTML 表格进行 Jsoup 解析（支持 `colspan`/`rowspan` 合并单元格、带空格课程名、分段单双周表达式）；解析全部在 `Dispatchers.Default` 后台线程执行。
- **学校适配器路由**：内置 `QiangzhiJsxsdAdapter`（兼容 `/jsxsd` 强智教务入口与登录垫片）与 `GenericSchoolScheduleAdapter`，按教务网址及重定向后的捕获页面 URL 自动匹配。
- **幂等合并与手动保护**：按 `(termId, sourceKey)` 事务同步，重新导入时保留用户手动新建和手动编辑过的课程；JSON 存在未识别记录时拒绝覆盖导入。

### 3. 课程管理
- 支持手动新增、编辑与删除课程（课程名、教师、教室、星期、节次、起止时间、周次及单门课提醒开关）。
- 内置 6 色莫兰迪调色板，支持在课程详情/编辑页自定义课程卡片颜色。

### 4. 上课前 15 分钟手机弹窗提醒
- **可靠调度链路**：复用 14 天滚动对账（`ReminderScheduler`）+ `AlarmManager` 精确闹钟（`setAlarmClock`，无权限时降级 `setAndAllowWhileIdle`）+ WorkManager 15 分钟周期兜底 + 开机/应用升级/修改时间/修改时区自动重建；通过 5 分钟数据库租约（`claim`）防止重复弹窗。
- **完整信息展示**：弹窗与通知均包含 **课程名称、上课时间（如 `08:00 - 09:40`）、教室、教师** 4 项内容（空教室/空教师自动友好占位）。
- **分场景弹窗策略**：
  - **应用在前台（亮屏解锁）**：直接弹出应用内 Material 3 对话框，提供「知道了」关闭与「查看课程」跳转。
  - **应用在后台（亮屏）**：通过 `IMPORTANCE_HIGH` 通知渠道弹出顶部 Heads-up 横幅，正文包含完整 4 项信息。
  - **手机锁屏 / 息屏**：通过 `fullScreenIntent` 唤醒屏幕并弹出全屏提醒卡片 `ReminderAlertActivity`；点击通知或卡片中的「查看课程」支持 `singleTop` + `onNewIntent` 平滑热启动直达课程详情页。

### 5. 多学期管理与节次设置
- 支持在设置页顶部创建与一键切换多个学期（兼容老数据默认归入“默认学期”）；每个学期独立维护开学周一、总周数和课程列表，切换学期时今日课表、周视图与课前提醒自动隔离并重建；教务网址、节次时间表和提前提醒分钟数跨学期共享。
- 支持配置第一周周一、总周数（1–30）、提前提醒分钟数（0–120，默认 `15`）及学校教务网址。
- 默认提供 **1–12 节**（含晚间 11 节 `19:00-19:45`、12 节 `19:55-20:40`），支持在设置页动态新增至最多 **20 节**或从末节删减，修改后自动重算提醒时间。

---

## 技术栈与环境要求

- **语言与构建**：Kotlin `2.0.21` · AGP `8.7.3` · Gradle `8.9` · KSP · Version Catalog
- **UI**：Jetpack Compose (BOM `2024.12.01`) · Material 3（Android 12+ 动态取色）· Navigation Compose
- **数据与后台**：Room `2.6.1`（含 v1 Schema 导出）· Preferences DataStore · WorkManager `2.10.0` · AlarmManager
- **网页与解析**：AndroidX WebKit · Jsoup `1.18.3` · `kotlinx.serialization`
- **系统版本**：`minSdk = 26`（Android 8.0）· `compileSdk = 35` · `targetSdk = 35`（Android 15）

### 项目目录结构

```text
app/src/main/java/com/personal/schedule/
├── MainActivity.kt                  # 单 Activity 入口与热启动深链转发
├── ScheduleApplication.kt           # 初始化容器、前台追踪与周期对账任务
├── data/
│   ├── AppContainer.kt              # 手动依赖注入容器
│   ├── CourseRepository.kt          # 课程数据仓库
│   ├── db/                          # Room 数据库、Course/ReminderRecord 实体、DAO、TypeConverters
│   ├── import/                      # 抓取脚本、JSON/HTML 解析器、学校适配器、幂等导入仓库
│   └── settings/                    # DataStore 学期设置与节次时间推算
├── domain/
│   └── TermCalculator.kt            # 教学周与课程场次计算
├── reminder/
│   ├── AlarmScheduler.kt            # AlarmManager 精确/降级闹钟调度
│   ├── ReminderScheduler.kt         # 14 天对账与租约防重投递
│   ├── ReminderAlertDispatcher.kt   # 前后台状态判断与弹窗/通知分发
│   ├── ReminderAlertActivity.kt     # 锁屏全屏提醒页与前台 Dialog 组件
│   ├── NotificationHelper.kt        # 高优先级渠道与 fullScreenIntent 通知构建
│   └── *Receiver / *Worker          # 闹钟接收、系统重启/改时重建、WorkManager 兜底
└── ui/
    ├── navigation/                  # 底部 3 Tab 导航与深链路由（今日 / 周视图 / 设置）
    ├── today/                       # 今日课表
    ├── week/                        # 响应式周视图网格与冲突泳道布局
    ├── course/                      # 课程卡片、详情编辑与 6 色选择器
    ├── imports/                     # 内置 WebView 教务导入与预览
    ├── settings/                    # 学期、节次时间表与系统权限管理
    └── theme/                       # Material 3 主题
```

---

## 本地构建与测试

需要 **JDK 17** 与 **Android SDK 35**（`platforms;android-35`、`build-tools;35.0.0`）。

```bash
# 运行全部单元测试（当前 47 个用例）
./gradlew :app:testDebugUnitTest

# 运行 Android Lint 检查
./gradlew :app:lintDebug

# 构建 Debug APK（无需额外签名文件，自动回退 AGP 默认 debug.keystore）
./gradlew :app:assembleDebug

# 构建 Release APK（未配置签名时产出 app-release-unsigned.apk）
./gradlew :app:assembleRelease
```

### Release 正式签名配置

方式一：在项目根目录创建 `keystore.properties`（已加入 `.gitignore`，兼容 UTF-8 BOM）：

```properties
RELEASE_STORE_FILE=path/to/release.keystore
RELEASE_STORE_PASSWORD=your_store_password
RELEASE_KEY_ALIAS=your_key_alias
RELEASE_KEY_PASSWORD=your_key_password
```

方式二：在 GitHub Actions Secrets 中配置以下 4 项后，CI（`.github/workflows/android.yml`）会自动构建、使用 `apksigner` 验签并上传正式包 `personal-schedule-release`：
- `RELEASE_KEYSTORE_BASE64`
- `RELEASE_STORE_PASSWORD`
- `RELEASE_KEY_ALIAS`
- `RELEASE_KEY_PASSWORD`

---

## 权限与隐私安全

| 权限 | 用途说明 |
|---|---|
| `INTERNET` | 仅用于在「官网导入」WebView 中加载用户配置的学校教务页面 |
| `POST_NOTIFICATIONS` | Android 13+ 显示课前提醒横幅与通知 |
| `SCHEDULE_EXACT_ALARM` | Android 12+ 准点触发课前提醒（未开启时降级非精确闹钟） |
| `USE_FULL_SCREEN_INTENT` | Android 14+ 锁屏/息屏时弹出全屏课前提醒卡片（未开启时降级普通锁屏通知） |
| `RECEIVE_BOOT_COMPLETED` | 手机重启后自动恢复未来 14 天的课前闹钟 |

- **隐私与安全**：全部课表数据仅保存在本机 Room/DataStore 且关闭系统云备份（`android:allowBackup="false"`）；不采集任何账号密码或遥测数据；访问明文 `http://` 教务网站时展示风险提示并仅放行本校 Host，拦截非本校明文 HTTP 跳转；网页 `confirm()` 弹窗均转由原生对话框交由用户自行确认。
- **国产定制 ROM 提示**：小米、华为、OPPO、vivo 等机型如需稳定收到锁屏弹窗，请在「设置」页开启通知、精确闹钟与锁屏弹窗权限，并在系统应用管理中将省电策略设为「无限制」、开启「允许自启动 / 锁屏显示」。

---

## 当前限制

- 暂不支持导入本地 `.ics` / Excel / CSV 文件或扫码导入。
- 暂未提供桌面小组件（App Widget）；Release 构建暂未启用 R8 混淆。
