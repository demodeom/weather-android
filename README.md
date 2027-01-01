# 云境天气 · HTML 高保真交互原型

> 仅供学习交流，非 MSN / Microsoft 官方应用，与 Microsoft 无任何关联。

**项目官网：** [云境天气](https://demodeom.github.io/weather-android/)

官网源码位于 `website/`。GitHub Pages 使用 GitHub Actions 发布；推送官网、部署流程或启动器图标的变更到 `main` 会自动部署。

## 打开方式

直接双击 `ui-design/index.html`，用 Chrome / Edge 打开即可，**无需构建、无需联网、无外部依赖**。

- 桌面端：居中展示 412×880 手机设备框，并附带原型说明。
- 窄屏（≤560px）：自动切换为全屏 App 布局，可直接在手机浏览器中体验。
- 首次打开模拟手机定位到广州；之后优先显示设为首页的城市，否则显示最后查看的城市。演示数据内嵌在 `ui-design/ui-assets/js/data.js` 中。
- 新版交互与待开发的 Android 需求见 [`docs/android_weather_ui_requirements.md`](docs/android_weather_ui_requirements.md)。

## 文件结构

```
ui-design/
  index.html                页面结构、SVG symbol 图标精灵
  ui-assets/
    css/base.css            主题色与白天/夜间、设备框、滑动提示、Toast、雨雪星空特效
    css/home.css            首页顶栏、Hero、逐小时、10 日预报、AQI、详情网格、生活指数
    css/pages.css           城市页、关于页、搜索面板、骨架屏、每日详情底部弹层
    js/data.js              演示数据：10 个城市，字段对齐 MSN 天气 overview 接口
    js/render.js            纯函数视图模板（数据 → HTML）
    js/app.js               状态管理、渲染调度、全部交互与 localStorage 持久化
    icons/*.svg             20 个天气图标（复制自 resources/msn_weather_icons，版权归 Microsoft）
tools/
  msn_weather.py            天气接口调用示例
  msn_weather_search_test.py 地点搜索接口测试
  download_msn_weather_icons.py 天气图标抓取工具
docs/
  msn_weather_api_analysis.md MSN 天气接口分析
data/
  msn_weather_config.json   接口配置与位置缓存（运行脚本后生成/更新）
resources/
  msn_weather_icons/        下载的 MSN 天气图标与 manifest
android-app/                 Android 11+ 原生应用工程（Kotlin/Compose）
docs/android_app_architecture.md Android 技术选型、架构与设备验证计划
```

Android 工程进度与构建要求见 `docs/android_app_architecture.md`。Android 已包含天气首页、城市搜索与管理、逐小时/逐日预报 UI、Resolver/overview/AutoSuggest 接口、Room 缓存、WorkManager 和 Glance 小组件。Debug APK 已构建；MSN 字段映射和设备界面仍待网络/模拟器实测。

Python 工具需要 Python 3.10+ 和 `requests`。在项目根目录执行 `python tools/msn_weather.py`、`python tools/msn_weather_search_test.py` 或 `python tools/download_msn_weather_icons.py`。

## 已实现交互

**天气首页**
- 当前天气 Hero：温度、天气图标、体感、最高/最低、分钟级降水提示。
- 逐小时预报：未来 24 小时，点击任意小时高亮并更新下方详情；支持触摸滑动与鼠标拖拽横向滚动。
- 10 日预报：温度区间条，点击任意一天弹出底部详情（降水概率/降水量/最大风速/湿度/紫外线/能见度、白天与夜间概况）。
- 空气质量：AQI 数值、等级、首要污染物、彩色刻度与标记。
- 当前详情 6 宫格：湿度、风速（风向罗盘）、紫外线、能见度、气压、云量。
- 生活指数 6 项：穿衣、雨伞、紫外线、运动、洗车、感冒。
- 下拉刷新：在天气页顶部向下拉（桌面可用鼠标拖动），超过阈值后松手刷新当前城市。
- 首页底部固定展示数据来源与免责声明入口。

**城市管理**
- 天气页左右滑动切换城市，最后一个城市之后是「关于」；桌面也支持拖动和方向键。默认首页城市的天气页在顶栏正中显示「首页」标识。
- 从「关于 → 偏好设置」进入城市管理。城市卡片可设置或取消默认首页；手动添加的城市可以移除或撤销移除。

**城市搜索**
- 天气页右上角 `+` 打开毛玻璃搜索页；天气背景模糊，搜索框和结果保持清晰。
- 支持中文城市名、区县、拼音与缩写（如 `hangzhou`、`杭州`、`neixiang`、`nx`、`dongjing`）。
- 输入防抖 + 骨架屏；无结果空状态；回车直接选择第一条。
- 展示「我的城市」「热门城市」「最近搜索」；点击结果自动添加到城市列表并切换。

**设置与偏好**
- 温度单位 °C / °F 切换，所有页面与弹层即时联动（范围条仍按摄氏计算位置）。
- 夜间模式：深色夜空背景 + 星光点缀。
- 自动刷新开关（开启后每 30 分钟演示一次自动更新）。
- 清除本地数据，恢复默认城市与设置。
- 设置通过 `localStorage` 持久化（异常时自动忽略，不影响使用）。

**免责声明与数据来源**
- 关于页顶部为醒目的「免责声明」卡片，标注「仅供学习」，明确：
  - 非 MSN / Microsoft 官方应用，与 Microsoft 及其关联公司无任何关联；
  - 数据仅用于功能演示与技术学习，不构成专业气象建议，实际天气以当地气象部门为准；
  - 不得用于商业用途。
- 数据来源卡片列出：MSN 天气（Microsoft）、MSN 地点联想 AutoSuggest、MSN 天气图标库，并注明相关权利归属。

## 演示 / 测试深链

| 参数 | 示例 | 说明 |
| --- | --- | --- |
| `city` | `?city=shanghai` | 指定初始城市（guangzhou / shenzhen / shanghai / beijing / chengdu / harbin / hangzhou / neixiang / tokyo / london） |
| `unit` | `?unit=f` | 华氏度 |
| `night` | `?night=1` | 夜间模式 |
| `search` | `?search=hangzhou` | 打开搜索面板并预填关键词 |
| `location` | `?location=denied` / `?location=off` | 在无历史设置时预览未授权或系统定位关闭，以及 MSN 估算回退 |
| `sheet` | `?city=chengdu&sheet=3` | 打开指定日期（0–9）的详情弹层 |
| `#cities` / `#about` | `ui-design/index.html#about` | 直接进入城市 / 关于页 |

`window.__ui` 也暴露了 `selectCity / pickCity / setTab / openSearch / openSheet / setUnit / setNight / setAuto / refreshWeather / resetAll / getState` 等方法，便于自动化演示。

## 数据说明与 Android 落地

- `ui-design/ui-assets/js/data.js` 为**静态演示数据**，字段结构参照 `docs/msn_weather_api_analysis.md` 中 MSN 天气 overview 响应设计（current、forecast.days、hourly、nowcasting、生活指数等），不发起任何网络请求。
- Android 版本按 `tools/msn_weather.py` 与 `tools/msn_weather_search_test.py` 的方案接入：
  1. 从 Resolver 配置接口动态获取 `apikey`、`market` 等参数；
  2. 天气总览 `https://assets.msn.cn/service/weather/overview`；
  3. 地点搜索 AutoSuggest；
  4. 月度趋势 `weathertrends`。
- 建议将 `data.js` 替换为 Repository / Retrofit 数据源，`render.js` 的字段映射与 UI 状态机可直接迁移到 Compose / ViewModel。
