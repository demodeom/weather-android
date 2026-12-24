# 云境天气 Android App 技术选型与架构

## 目标与约束

- 基于现有 MSN 天气接口分析和采集脚本开发 Android 天气 App。
- **兼容 Android 11 及以上版本（minSdk 30）**。
- 当前无实际 Android 设备可供调试；先完成项目和功能开发，使用静态检查、单元测试及可构建性检查，后续接入模拟器或真机调试。
- Gradle 插件和依赖优先使用阿里云 Maven 镜像；保留 Google/Maven Central 官方仓库作为回退。
- 接口和图标存在第三方服务条款及使用限制，发布前需核实授权；客户端内的 API key 不应视作秘密。

## 技术选型

| 层 | 选型 | 职责 |
| --- | --- | --- |
| 语言/UI | Kotlin、Jetpack Compose、Material 3 | 天气首页、城市管理、设置及详情 |
| 网络 | Retrofit、OkHttp、Gson | 请求 overview、地点搜索接口，处理超时与错误 |
| 数据流 | Coroutines、Flow | 暴露缓存与刷新状态，驱动 UI 和小组件 |
| 本地缓存 | Room | 持久化天气快照与城市列表，离线显示最近数据 |
| 用户偏好 | Preferences DataStore | 温度单位、刷新周期等轻量设置 |
| 后台任务 | WorkManager | 系统允许时周期刷新，具备约束和重试能力 |
| 桌面小组件 | Jetpack Glance | 从本地缓存展示天气；点击进入 App |

## 分层与数据流

```text
Compose UI / Glance Widget
          ↓ Flow              ↑ Room observation
       Repository ←→ Room database
          ↓
    Retrofit API service
          ↑
 WorkManager refresh worker
```

Repository 是唯一的数据入口：界面优先读取 Room 快照；主动刷新或 WorkManager 执行网络请求后，将成功结果写回 Room。Room 的 Flow 驱动页面刷新，后台任务再请求 Glance 更新。网络失败时保留最近成功数据并展示更新时间/状态。

## 后台刷新策略

- 由 WorkManager 执行周期刷新，默认计划每 30 分钟；Android 系统可延后执行，周期任务不保证准点。
- 仅在网络可用时执行，采用指数退避重试，避免网络失败时持续请求。
- 对所有已保存城市批量刷新；任务需幂等，写入以城市标识为键。
- 用户前台刷新使用同一 Repository，避免与后台请求逻辑分叉。
- 不使用精确闹钟实现天气刷新；小组件显示最近缓存和更新时间。

## Android 版本与权限

- `minSdk = 30`，对应 Android 11；目标 SDK 随发布要求更新。
- 仅申请网络和网络状态权限。定位采用可选能力，须在用户授权后启用；无定位权限时仍可用默认城市和城市搜索。
- Android 11 及以上的后台执行限制由 WorkManager 处理。

## 无设备开发阶段的验证

1. 检查 Kotlin/Gradle 工程配置和资源引用。
2. 编写数据解析、温度转换、Repository 映射等单元测试。
3. 官方 Android command-line tools 20.0 已安装到 `%LOCALAPPDATA%\Android\Sdk\cmdline-tools\latest`；经用户授权接受 SDK 许可后，API 35、Build Tools 和 platform-tools 已安装。
4. `clean assembleDebug` 已成功，APK 位于 `android-app/app/build/outputs/apk/debug/app-debug.apk`；Java/Kotlin 字节码目标为 Java 17，构建使用本机 JDK 21。
5. 后续在 Android 11+ 模拟器和至少一台真机验证网络、后台刷新、重启恢复、小组件尺寸和系统省电限制。

## 开发环境下载

`android-app/settings.gradle.kts` 将阿里云 Google、Gradle Plugin、公共仓库镜像放在优先位置，同时配置官方源回退。Gradle Wrapper 指向本机已下载的 `C:\users\administrator\Downloads\gradle-8.9-bin.zip`；在其他电脑使用前需将 `android-app/gradle/wrapper/gradle-wrapper.properties` 的 `distributionUrl` 改为可访问的 Gradle 8.9 分发包。SDK 安装后可用 `android-app\gradlew.bat -p android-app assembleDebug` 构建 APK。当前工程路径含中文，`gradle.properties` 已打开 Android Gradle Plugin 路径兼容项。

## 当前接口接入边界

现有 `tools/msn_weather.py` 用于接口研究，不直接在 Android 端复用 Python。Android 侧需实现 Kotlin DTO 和响应映射。Resolver 返回的 API key 可能过期且可从客户端提取；上线前应确认服务条款、密钥策略、速率限制与商业使用许可，必要时由自有后端代理。

## 当前工程进度

- 已建立 `android-app/` Gradle 工程，最低 Android 版本为 API 30，仓库优先配置阿里云镜像。
- 已建立 Compose 天气首页、Room 快照/城市存储、WorkManager 周期任务和 Glance 小组件。
- 已完成城市搜索弹窗、城市添加/切换/删除、当前天气详情卡、逐小时横向列表和逐日预报列表。
- Room 缓存当前天气和逐日/逐小时 forecast JSON；天气页包含体感、湿度、风速/风向、UV、能见度、气压、云量和 AQI 字段。
- 已实现 Resolver、overview 和 AutoSuggest 请求映射；后台任务遍历已保存城市刷新。接口响应结构仍需用实际网络响应验证。
- 第一次启动空缓存时显示载入状态；刷新失败时保留已有数据库快照。
- 当前已通过 Gradle 8.9 完成 Debug APK 编译；无模拟器或真机，网络接口运行状态和小组件实际布局尚未设备验证。
