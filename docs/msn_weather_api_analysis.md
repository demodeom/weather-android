# MSN/Bing 天气（msn.cn）网页版接口分析

> 分析目标：`https://www.msn.cn/zh-cn/weather/places`（实际会跳转到天气预报页，如 `/zh-cn/weather/forecast/in-...`）  
> 分析方式：浏览器实际加载页面抓取网络请求 + 对关键接口进行响应结构探测 + Python 脚本实测  
> 分析日期：2026-12-23（示例定位：广东省广州市天河区）

---

## 1. 页面与定位参数

### 1.1 页面入口
- 入口 URL：`https://www.msn.cn/zh-cn/weather/places`
- 实际天气页示例：`https://www.msn.cn/zh-cn/weather/forecast/in-%E5%B9%BF%E4%B8%9C%E7%9C%81,%E5%B9%BF%E5%B7%9E%E5%B8%82?loc=...&weadegreetype=C`

### 1.2 `loc` 参数（Base64 JSON）
页面通过 `loc` 传递位置，值为 Base64 编码后的 JSON 字符串。

**示例（解码后）：**
```json
{
  "l": "天河区",
  "r": "广东省",
  "r2": "广州市",
  "c": "中华人民共和国",
  "i": "CN",
  "g": "zh-cn",
  "x": "113.37799835205078",
  "y": "23.216999053955078"
}
```

**字段含义（根据页面/接口行为推断）：**
- `l`：地点名（区/地点）
- `r`：一级行政区（省）
- `r2`：二级行政区（市）
- `c`：国家名称
- `i`：国家代码
- `g`：语言/地区
- `x`：经度（lon）
- `y`：纬度（lat）

### 1.3 其他页面参数
- `weadegreetype=C|F`：温度单位（摄氏/华氏）

---

## 2. 公共身份参数（apikey / appId / activityId）

### 2.1 `apikey` / `apiKey` / `appid` / `appId`
- **来源**：不是请求时现场计算，而是前端初始化时从 **MSN Resolver 配置接口**动态下发的客户端配置值（可缓存）。
- **Resolver 配置接口**：`GET https://assets.msn.cn/resolver/api/resolve/v3/config/`
- **实测观察到的配置路径**：`configs["WeatherData/default"].properties`

**实测示例（来自配置接口）：**
- `weatherApi.weatherAccess`（天气接口 apikey）：`j5i4gDqHL6nGYwx5wi5kRhXjtf2c5qgFX9fzfk0TOo`
- `weatherApi.appId`：`9e21380c-ff19-4c78-b4ea-19558e93a5d3`
- `weatherApi.ocid`：`msftweather`
- `autoSuggest.appId`（地点搜索 appid）：`EDEC3CB74CF190BBBE26DF7938F3D961E925F593`

> 不同接口族使用不同 key/appid（例如天气 overview/current/trends 与 AutoSuggest 不同；位置/社区类接口也可能使用其他 key）。

### 2.2 `activityId`
- **来源**：客户端本地生成的请求链路追踪 ID（UUID 格式）。
- **用途**：请求关联/埋点/日志链路关联（页面内多个请求常复用同一个值）。
- **格式示例**：`6b2b6bc9-4653-4212-a9f9-2a911e4dae2e`
- **生成方式（可确认粒度）**：前端本地生成 UUID（实现可能是 `crypto.randomUUID()` 或等价 UUIDv4）；脚本中可用 `uuid.uuid4()` 模拟。

---

## 3. 通用请求头（模拟浏览器示例）

> 以下为脚本实测可用的请求头示例（不同接口可按需裁剪）。

```http
User-Agent: Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36
Accept: application/json, text/plain, */*
Accept-Language: zh-CN,zh;q=0.9,en;q=0.8
Origin: https://www.msn.cn
Referer: https://www.msn.cn/zh-cn/weather/forecast?loc=<BASE64_LOC>&weadegreetype=C
Connection: keep-alive
sec-ch-ua: "Google Chrome";v="131", "Chromium";v="131", "Not_A Brand";v="24"
sec-ch-ua-mobile: ?0
sec-ch-ua-platform: "Windows"
Sec-Fetch-Dest: empty
Sec-Fetch-Mode: cors
Sec-Fetch-Site: same-site
x-ms-client-request-id: <uuid>
```

---

## 4. 接口列表（抓包/实测）

| 序号 | 用途 | 方法 | URL（域名+路径） | 备注 |
|---|---|---|---|---|
| 1 | 客户端配置下发（获取 apikey/appId） | GET | `https://assets.msn.cn/resolver/api/resolve/v3/config/` | 页面初始化获取 WeatherData 配置 |
| 2 | 天气总览（主接口） | GET | `https://assets.msn.cn/service/weather/overview` | 当前/逐小时/逐日/预警/生活指数等聚合 |
| 3 | 多点实时天气（地图/周边） | GET | `https://api.msn.cn/weatherfalcon/weather/current` | 支持多个经纬度批量查询 |
| 4 | 位置反查（经纬度→地点） | GET | `https://assets.msn.cn/service/weather/locations/search` | OData 风格响应 |
| 5 | 地点联想/搜索（AutoSuggest） | GET | `https://assets.msn.cn/service/weather/api/v6/Places/AutoSuggest` | 实测可访问；可能被规范化到 pages 路径 |
| 6 | 月度趋势/日历 | GET | `https://assets.msn.cn/service/weather/weathertrends` | 日历+趋势场景 |
| 7 | 地图元数据 | GET | `https://assets.msn.cn/service/weatherfalcon/weather/metadata/maps` | 地图图层版本/元数据 |
| 8 | 地图瓦片 | GET | `https://api.msn.cn/weather/waze/tile` | 瓦片资源（X/Y/Z） |

---

## 5. 接口详情

## 5.1 Resolver 配置接口（动态获取客户端配置）

### 请求
- **Method**: `GET`
- **URL**: `https://assets.msn.cn/resolver/api/resolve/v3/config/`

### 请求参数（示例）
| 参数 | 示例值 | 说明 |
|---|---|---|
| expType | `AppConfig` | 配置类型 |
| expInstance | `default` | 实例 |
| apptype | `weather` | 应用类型 |
| v | `20261217.100`（页面）/`20261201.100`（脚本可动态生成） | 版本参数 |
| targetScope | URL 编码 JSON | 设备/语言/页面上下文（browser/os/locale/pageType 等） |

**`targetScope` 示例（未编码前 JSON）：**
```json
{
  "audienceMode": "adult",
  "browser": { "browserType": "chrome", "version": "131", "ismobile": "false" },
  "deviceFormFactor": "desktop",
  "domain": "www.msn.cn",
  "locale": {
    "content": { "language": "zh", "market": "cn" },
    "display": { "language": "zh", "market": "cn" }
  },
  "os": "windows",
  "modes": { "audienceMode": "adult" },
  "platform": "web",
  "pageType": "weather::weathertoday",
  "pageExperiments": []
}
```

### 请求头示例
```http
User-Agent: Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36
Accept: application/json, text/plain, */*
Accept-Language: zh-CN,zh;q=0.9,en;q=0.8
Origin: https://www.msn.cn
Referer: https://www.msn.cn/zh-cn/weather
```

### 响应字段结构（关键路径）
- `configs`（对象）
  - `WeatherData/default`
    - `properties`
      - `weatherApi`
        - `weatherAccess`（apikey）
        - `appId`
        - `ocid`
        - `endpoint` / `endpointNonUser` / `path`
        - `days` / `startDate` / `endDate` / `lifeDays` 等默认参数
      - `autoSuggest`
        - `appId`
        - `endpoint`
      - `dailyTrend` / `monthlyTrend`（也含 weatherAccess/appId）

### 响应示例（节选）
```json
{
  "configs": {
    "WeatherData/default": {
      "properties": {
        "weatherApi": {
          "weatherAccess": "j5i4gDqHL6nGYwx5wi5kRhXjtf2c5qgFX9fzfk0TOo",
          "appId": "9e21380c-ff19-4c78-b4ea-19558e93a5d3",
          "ocid": "msftweather",
          "endpoint": "https://api.msn.cn",
          "endpointNonUser": "https://assets.msn.cn",
          "path": "weather/overview"
        },
        "autoSuggest": {
          "appId": "EDEC3CB74CF190BBBE26DF7938F3D961E925F593",
          "endpoint": "https://cn.bing.com",
          "useV6": true
        }
      }
    }
  }
}
```

---

## 5.2 天气总览接口（主接口）

### 请求
- **Method**: `GET`
- **URL**: `https://assets.msn.cn/service/weather/overview`
- **用途**：一次返回当前天气、逐小时/逐日预报、分钟级降水（nowcasting）、AQI、预警、生活指数、地图元数据等。

### 请求参数（实测示例）
| 参数 | 示例值 | 说明 |
|---|---|---|
| apikey | `j5i4gDqHL6nGYwx5wi5kRhXjtf2c5qgFX9fzfk0TOo` | 天气 API key（来自 Resolver 配置） |
| activityId | `6b2b6bc9-4653-4212-a9f9-2a911e4dae2e` | 客户端 UUID |
| ocid | `msftweather` | 来源标识 |
| cm | `zh-cn` | 客户端市场/语言标识 |
| it | `web` | 终端类型 |
| user | `m-1`（脚本可用）/`m-...`（页面观测） | 匿名用户标识 |
| scn | `ANON` | 场景 |
| appId | `9e21380c-ff19-4c78-b4ea-19558e93a5d3` | 天气应用 ID |
| wrapodata | `false` | 是否 OData 包装 |
| includemapsmetadata | `true` | 包含地图元数据 |
| cuthour | `true` | 从当前小时截断 |
| lifeDays | `2` | 生活指数天数 |
| lifeModes | `18` | 生活指数模式 |
| includestorm | `true` | 包含风暴 |
| includeLifeActivity | `true` | 包含生活指数 |
| lifeSubTypes | `1,3,4,10,26` | 生活指数子类型 |
| insights | `65536` | 洞察位标记 |
| startDate | `-1` | 相对开始日期 |
| endDate | `+9` | 相对结束日期 |
| discardFutureInsightTimeseries | `true` | 丢弃未来洞察时序 |
| distanceinkm | `0` | 距离参数 |
| regionDataCount | `20` | 周边区域数量 |
| orderby | `distance` | 排序 |
| days | `10` | 预报天数 |
| pageOcid | `prime-weather::weathertoday-peregrine` | 页面标识 |
| source | `weather_csr` | 来源 |
| fdhead | `PRG-1SW-WXWPDEL,...` | 功能开关/飞行标记（可随版本变化） |
| region | `cn` | 区域 |
| market | `zh-cn` | 市场 |
| locale | `zh-cn` | 语言 |
| lat | `23.216999053955078` | 纬度 |
| lon | `113.37799835205078` | 经度 |

### 请求头示例
```http
User-Agent: Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36
Accept: application/json, text/plain, */*
Accept-Language: zh-CN,zh;q=0.9,en;q=0.8
Origin: https://www.msn.cn
Referer: https://www.msn.cn/zh-cn/weather/forecast?loc=<BASE64_LOC>&weadegreetype=C
x-ms-client-request-id: <uuid>
```

### 响应字段结构（顶层）
```json
{
  "responses": [
    {
      "weather": [ { /* 天气主对象 */ } ],
      "source": { /* 位置/数据源 */ }
    }
  ],
  "units": { /* 单位 */ },
  "userProfile": { /* 用户配置 */ },
  "copyright": "..."
}
```

### 响应字段结构（关键字段）
- `responses[0].source`
  - `id`：位置 ID（如 `101280109`）
  - `coordinates`：`{ lat, lon }`
  - `location`：`{ CountryCode, CountryName, Name, StateCode, TimezoneName, TimezoneOffset }`
  - `utcOffset`

- `responses[0].weather[0]`
  - `current`（实时天气）
    - `temp`, `feels`, `dewPt`, `rh`, `baro`, `vis`, `uv`, `uvDesc`, `cloudCover`
    - `cap`, `capAbbr`, `pvdrCap`, `wx`, `sky`, `icon`, `symbol`, `pvdrIcon`, `urlIcon`
    - `windDir`, `windSpd`, `windGust`, `windTh`, `pvdrWindDir`, `pvdrWindSpd`
    - `aqi`, `aqiSeverity`, `aqLevel`, `primaryPollutant`, `aqiValidTime`
    - `created`, `daytime`
  - `forecast`
    - `days[]`
      - `daily`（逐日）
        - `tempHi`, `tempLo`, `feelsHi`, `feelsLo`
        - `rh`, `rhHi`, `rhLo`, `uv`, `uvDesc`
        - `precip`, `rainAmount`, `snowAmount`
        - `windMax`, `windMaxDir`
        - `day` / `night`（时段对象：`cap`, `summary`, `summaries`, `icon`, `symbol`, `windDir`, `windSpd`, `precip` 等）
      - `hourly[]`（逐小时）
        - `valid`, `temp`, `feels`, `cap`, `precip`, `rh`, `windSpd`, `windDir`, `cloudCover`, `uv`, `vis`, `baro`, `aqi` 等
      - `almanac`（历书，结构可能变化）
  - `nowcasting`（分钟级降水）
    - `summary`, `shortSummary`, `taskbarSummary`
    - `precipitation[]`, `precipitationRate[]`, `precipitationAccumulation[]`
    - `horrizonCount`, `minutesBetweenHorrizons`, `templateType`, `raintype`, `timestamp`
  - `alerts[]`（预警）
  - `insights`（天气洞察）
  - `mapsmetadata`（地图元数据）
  - `LifeActivityResp`（生活指数）
  - `provider` / `aqiProvider` / `contentdata` / `wazes`

### 响应示例（节选，已缩略）
```json
{
  "responses": [
    {
      "weather": [
        {
          "current": {
            "temp": 20.0,
            "feels": 27.0,
            "cap": "大部晴朗",
            "rh": 72.0,
            "windDir": 346,
            "windSpd": 6.0,
            "uv": 5.0,
            "uvDesc": "中",
            "vis": 30.0,
            "baro": 1019.0,
            "cloudCover": 19.0,
            "aqi": 45.0,
            "aqiSeverity": "空气优",
            "primaryPollutant": "PM10 43 μg/m³",
            "created": "2026-12-23T14:28:55+08:00"
          },
          "forecast": {
            "days": [
              {
                "daily": {
                  "valid": "2026-12-23T00:00:00+08:00",
                  "tempHi": 21.0,
                  "tempLo": 14.0,
                  "rh": 80.0,
                  "day": { "cap": "大部晴朗", "precip": 1.0, "summary": "大部分地区天气晴朗。" },
                  "night": { "cap": "以晴为主", "precip": 6.0, "summary": "大部分地区天气晴朗。" }
                },
                "hourly": [
                  {
                    "valid": "2026-12-23T15:00:00+08:00",
                    "temp": 21.0,
                    "feels": 27.0,
                    "cap": "大部晴朗",
                    "precip": 0.0,
                    "rh": 71.0,
                    "windSpd": 7.0,
                    "cloudCover": 21.0
                  }
                ]
              }
            ]
          },
          "nowcasting": {
            "templateType": "NoRain",
            "summary": "至少 2 小时内没有降水。",
            "horrizonCount": 52,
            "minutesBetweenHorrizons": 4,
            "precipitation": [0, 0, 0]
          }
        }
      ],
      "source": {
        "id": "101280109",
        "coordinates": { "lat": 23.124433517456055, "lon": 113.36199188232422 },
        "location": {
          "CountryCode": "CN",
          "CountryName": "china",
          "Name": "天河",
          "StateCode": "广东",
          "TimezoneName": "Asia/Shanghai"
        }
      }
    }
  ],
  "units": {
    "system": "Metric",
    "pressure": "hPa",
    "temperature": "°C",
    "speed": "公里/小时",
    "height": "毫米",
    "distance": "公里"
  }
}
```

---

## 5.3 多点实时天气接口

### 请求
- **Method**: `GET`
- **URL**: `https://api.msn.cn/weatherfalcon/weather/current`
- **用途**：批量获取多个点的实时天气（地图/周边城市）。

### 请求参数（关键）
| 参数 | 示例值 | 说明 |
|---|---|---|
| apikey | `j5i4gDqHL6nGYwx5wi5kRhXjtf2c5qgFX9fzfk0TOo` | 天气 API key |
| activityId | UUID | 客户端追踪 ID |
| ocid | `msftweather` | 来源 |
| cm / locale | `zh-cn` | 语言市场 |
| it | `web` | 终端 |
| user / scn | `m-...` / `ANON` | 用户/场景 |
| latLongList | `23.12908,113.26436|31.230282,121.473748` | 多点列表（`lat,lon` 用 `|` 分隔） |
| units | `C` | 单位 |
| appId | `9e21380c-ff19-4c78-b4ea-19558e93a5d3` | 应用 ID |
| wrapOData | `false` | OData 包装 |
| includenowcasting | `true` | 包含分钟级降水 |
| usemscloudcover | `true` | 使用云量增强 |
| getCmaAlert | `true` | 获取 CMA 预警（中国） |

### 响应字段结构（示例）
```json
{
  "responses": [
    { "source": { "id": "...", "coordinates": {"lat": 0, "lon": 0}, "location": {} }, "weather": { "0": { "current": {} } } }
  ],
  "units": { "temperature": "°C" },
  "copyright": "...",
  "latLongIdMap": {
    "23.12908,113.26436": "106284170"
  }
}
```

**说明：** `latLongIdMap` 用于将请求中的经纬度映射到位置 ID。

---

## 5.4 位置反查接口（经纬度 → 位置）

### 请求
- **Method**: `GET`
- **URL**: `https://assets.msn.cn/service/weather/locations/search`
- **用途**：根据经纬度反查位置（页面加载时会调用）。

### 请求参数（关键）
| 参数 | 示例值 | 说明 |
|---|---|---|
| apikey | `0QfOX3Vn51YCzitbLaRkTTBadtWpgTN8NZLW0C1SEM` | 该接口使用的 key（与 overview 不同） |
| activityId | UUID | 追踪 ID |
| ocid | `localizelocation-peregrine` | 来源 |
| cm / locale | `zh-cn` | 语言 |
| it | `web` | 终端 |
| user / scn | `m-...` / `ANON` | 用户/场景 |
| lat | `23.216999053955078` | 纬度 |
| lon | `113.37799835205078` | 经度 |

### 响应字段结构（OData 风格）
```json
{
  "@odata.context": "...",
  "value": [
    {
      "responses": [
        {
          "source": {
            "id": "101280109",
            "coordinates": { "lat": 23.1244, "lon": 113.3620 },
            "location": { "Name": "天河", "StateCode": "广东", "CountryCode": "CN" }
          }
        }
      ],
      "units": {},
      "copyright": "..."
    }
  ]
}
```

---

## 5.5 地点搜索/联想接口（AutoSuggest）

### 请求
- **Method**: `GET`
- **URL（观测到的原始接口）**: `https://assets.msn.cn/service/weather/api/v6/Places/AutoSuggest`
- **实测访问后返回的规范化 URL（示例）**:
  `https://assets.msn.cn/service/msn/v0/pages/weather/locations/autosuggest/?...`

### 请求参数（以“内乡县”为例）
| 参数 | 示例值 | 说明 |
|---|---|---|
| appid | `EDEC3CB74CF190BBBE26DF7938F3D961E925F593` | AutoSuggest appid（Resolver 配置） |
| count | `5` | 返回条数 |
| q | `内乡县` | 搜索关键字（URL 编码） |
| localcircularview | `40,116,100` | 本地偏向（lat,lon,radius） |
| setmkt | `zh-cn` | 市场 |
| setlang | `zh-cn` | 语言 |
| types | `Place,Address,Business` | 类型 |
| abbrtext | `1` | 缩写文本 |
| structuredaddress | `true` | 结构化地址 |
| strucaddrread | `1` | 结构化地址读取 |
| setflight | 空字符串 | 预留 |
| activityId | UUID | 追踪 ID |

### 请求头示例
```http
User-Agent: Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36
Accept: application/json, text/plain, */*
Accept-Language: zh-CN,zh;q=0.9,en;q=0.8
Origin: https://www.msn.cn
Referer: https://www.msn.cn/zh-cn/weather
```

### 响应字段结构（关键字段）
- `_type`：如 `Suggestions`
- `queryContext`：查询上下文
- `value[]`：候选结果数组
  - `_type`：`Place` / `LocalBusiness` 等
  - `name`：名称
  - `geo.latitude` / `geo.longitude`：坐标
  - `address`：地址信息（`addressCountry`/`addressRegion`/`addressSubregion`/`countryIso`/`text`）
  - `entityPresentationInfo`：展示信息
  - `id`：部分结果可能为空
- `formattingRules` / `instrumentation`

### 响应示例（实测，节选）
```json
{
  "_type": "Suggestions",
  "queryContext": { "originalQuery": "内乡县" },
  "value": [
    {
      "_type": "Place",
      "id": "",
      "name": "内乡县",
      "entityPresentationInfo": {
        "entityScenario": "ListItem",
        "entitySubTypeHints": ["Other"]
      },
      "geo": { "latitude": 33.04483, "longitude": 111.84926 },
      "address": {
        "addressSubregion": "南阳市",
        "addressRegion": "河南省",
        "addressCountry": "中华人民共和国",
        "countryIso": "cn",
        "text": "河南省"
      },
      "formattingRuleId": "cn"
    }
  ],
  "formattingRules": {}
}
```

**实测结果（2026-12-23）**：HTTP 200，返回 5 条结果，可正常访问。

---

## 5.6 月度趋势/日历接口

### 请求
- **Method**: `GET`
- **URL**: `https://assets.msn.cn/service/weather/weathertrends`
- **用途**：月历/趋势数据（可按场景返回日历、温度趋势、气候摘要等）。

### 请求参数（关键）
| 参数 | 示例值 | 说明 |
|---|---|---|
| apiKey | `j5i4gDqHL6nGYwx5wi5kRhXjtf2c5qgFX9fzfk0TOo` | 注意参数名为 `apiKey` |
| cm / locale | `zh-cn` | 语言 |
| lon / lat | `113.3779...` / `23.2169...` | 经纬度 |
| units | `C` | 单位 |
| user | `m-1` | 匿名用户标识 |
| ocid | `msftweather` | 来源 |
| includeWeatherTrends | `true` / `false` | 是否包含趋势 |
| includeCalendar | `true` / `false` | 是否包含日历 |
| weatherTrendsScenarios | `Calendar,TemperatureTrend,OverviewSummary,Summary,ClimateSummary` | 场景 |
| days | `30` | 天数 |
| insights | `1` | 洞察开关/级别 |
| startDate / endDate | `20261201` / `20261231` | 查询范围 |
| calendarStartDate / calendarEndDate | `20261124` / `20270107`（示例） | 日历补齐范围 |
| fdhead | `PRG-1SW-WXNCVF,...` | 功能标记 |

### 响应字段结构（顶层）
```json
{
  "@odata.context": "...",
  "value": [
    {
      "responses": [ /* 趋势/日历数据 */ ],
      "units": { /* 单位 */ },
      "userProfile": { /* 用户配置 */ },
      "copyright": "..."
    }
  ]
}
```

### 响应示例（月度日历条目样本，实测提取）
```json
{
  "valid": "2026-11-24T00:00:00-08:00",
  "icon": 79,
  "symbol": "d310",
  "precip": 100.0,
  "windMax": 18.7,
  "windMaxDir": 189,
  "rhHi": 72.56,
  "tempHi": 20.7,
  "tempLo": 16.2
}
```

---

## 5.7 地图元数据 / 瓦片接口（补充）

### 地图元数据
- **Method**: `GET`
- **URL**: `https://assets.msn.cn/service/weatherfalcon/weather/metadata/maps`
- **常见参数**：`activityid`, `ids=LatestAvailableVersions`, `ocid`, `apiKey`
- **用途**：返回地图图层元数据（overview 响应中也可能包含 `mapsmetadata`）。

### 地图瓦片
- **Method**: `GET`
- **URL 示例**: `https://api.msn.cn/weather/waze/tile?X=104&Y=55&Z=7&apikey=...`
- **用途**：地图瓦片（如路况/天气相关图层瓦片），具体内容由 `Z/X/Y` 决定。

---

## 6. 本地脚本与产物（本次已生成）

- `tools/msn_weather.py`：天气接口调用脚本
  - 动态获取并缓存 `apikey/appId/ocid`（Resolver 配置接口）
  - 动态获取并缓存当前位置（IP 定位）
  - 输出：当前天气、24小时逐小时、当天详情、当月月度天气
- `data/msn_weather_config.json`：脚本运行后生成的本地缓存（配置/位置）
- `tools/msn_weather_search_test.py`：地点搜索（AutoSuggest）接口测试脚本（关键字“内乡县”实测通过）
- `tools/download_msn_weather_icons.py`：天气图标抓取脚本
- `resources/msn_weather_icons/`：下载的天气图标资源（含 `manifest.json`）

---

## 7. 复现建议与注意事项

1. **优先动态获取 key/appId**：从 Resolver 配置接口拉取并缓存，不要硬编码。
2. **`activityId` 每次生成**：使用 UUID；同一请求链可复用。
3. **请求头模拟**：至少带 `User-Agent`、`Accept`、`Accept-Language`、`Origin/Referer`。
4. **参数可能变化**：`fdhead`、部分接口路径规范化、字段结构会随版本/AB 实验调整。
5. **单位/语言**：通过 `units/locale/cm/market/region/weadegreetype` 控制，响应中也会回显 `units`。
6. **定位参数**：`loc` 是 Base64(JSON)，其中 `x=lon`、`y=lat`，可用于构造页面 Referer 或复现页面请求。

---

## 8. 快速验证命令（本地）

```bash
# 天气接口脚本（当前/小时/当天/月度）
python tools/msn_weather.py

# 地点搜索接口测试（内乡县）
python tools/msn_weather_search_test.py

# 抓取天气图标
python tools/download_msn_weather_icons.py
``` 
