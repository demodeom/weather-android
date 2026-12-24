#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
MSN/Bing 天气（https://www.msn.cn/zh-cn/weather）接口调用示例

功能：
1. 获取当前天气数据
2. 获取每小时天气数据
3. 获取当天详细信息（温度、云量等）
4. 获取月度天气信息（默认当前月）

说明：
- apikey / appId / ocid 等客户端配置：首次运行时从 MSN Resolver 配置接口动态获取，并保存到本地缓存；
  下次运行优先读取本地缓存。
- 位置信息（经纬度/城市）：首次运行时通过 IP 动态定位并保存到本地缓存；下次运行优先读取本地缓存。
- activityId 为客户端本地生成的 UUID，请求链路追踪 ID。
- 通过常见浏览器请求头模拟浏览器身份。
"""

from __future__ import annotations

import base64
import calendar
import json
import os
import sys
import uuid
from datetime import datetime, timedelta
from typing import Any, Dict, List

import requests

# Windows 控制台默认 GBK 时，避免中文/单位符号输出报错
try:
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")
    sys.stderr.reconfigure(encoding="utf-8", errors="replace")
except Exception:
    pass


# 本地缓存文件（保存动态获取到的客户端配置/位置信息）
PROJECT_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CONFIG_CACHE_FILE = os.path.join(PROJECT_ROOT, "data", "msn_weather_config.json")


def build_loc_param(loc: Dict[str, Any]) -> str:
    """构造页面使用的 loc 参数（Base64(JSON)），便于模拟页面来源。"""
    payload = {
        "l": loc.get("name", ""),
        "r": loc.get("province", ""),
        "r2": loc.get("city", ""),
        "c": loc.get("country", ""),
        "i": loc.get("countryCode", "CN"),
        "g": loc.get("locale", "zh-cn"),
        "x": str(loc["lon"]),
        "y": str(loc["lat"]),
    }
    raw = json.dumps(payload, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
    return base64.b64encode(raw).decode("ascii")


def make_headers(loc: Dict[str, Any], activity_id: str) -> Dict[str, str]:
    """模拟浏览器请求头。"""
    loc_param = build_loc_param(loc)
    referer = (
        "https://www.msn.cn/zh-cn/weather/forecast?"
        f"loc={requests.utils.quote(loc_param)}&weadegreetype=C"
    )
    return {
        "User-Agent": (
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) "
            "AppleWebKit/537.36 (KHTML, like Gecko) "
            "Chrome/131.0.0.0 Safari/537.36"
        ),
        "Accept": "application/json, text/plain, */*",
        "Accept-Language": "zh-CN,zh;q=0.9,en;q=0.8",
        "Origin": "https://www.msn.cn",
        "Referer": referer,
        "Connection": "keep-alive",
        # 常见客户端提示头（非必须，但更接近浏览器）
        "sec-ch-ua": '"Google Chrome";v="131", "Chromium";v="131", "Not_A Brand";v="24"',
        "sec-ch-ua-mobile": "?0",
        "sec-ch-ua-platform": '"Windows"',
        "Sec-Fetch-Dest": "empty",
        "Sec-Fetch-Mode": "cors",
        "Sec-Fetch-Site": "same-site",
        # 便于链路关联（服务端可能记录）
        "x-ms-client-request-id": activity_id,
    }


def new_activity_id() -> str:
    """生成 activityId（客户端 UUID）。"""
    return str(uuid.uuid4())


def get_json(session: requests.Session, url: str, params: Dict[str, Any], headers: Dict[str, str]) -> Dict[str, Any]:
    resp = session.get(url, params=params, headers=headers, timeout=20)
    resp.raise_for_status()
    return resp.json()


def load_cached_config(cache_file: str = CONFIG_CACHE_FILE) -> Dict[str, Any] | None:
    """读取本地缓存。"""
    if not os.path.exists(cache_file):
        return None
    try:
        with open(cache_file, "r", encoding="utf-8") as f:
            return json.load(f)
    except Exception:
        return None


def save_cached_config(config: Dict[str, Any], cache_file: str = CONFIG_CACHE_FILE) -> None:
    with open(cache_file, "w", encoding="utf-8") as f:
        json.dump(config, f, ensure_ascii=False, indent=2)


def fetch_dynamic_client_config(session: requests.Session, loc: Dict[str, Any]) -> Dict[str, Any]:
    """
    从 MSN Resolver 配置接口动态获取天气客户端配置。
    这是页面初始化时获取配置的同类接口（AppConfig/WeatherData）。
    """
    url = "https://assets.msn.cn/resolver/api/resolve/v3/config/"
    lang = (loc.get("locale") or "zh-cn").split("-")[0]
    market = (loc.get("locale") or "zh-cn").split("-")[-1]
    target_scope = {
        "audienceMode": "adult",
        "browser": {"browserType": "chrome", "version": "131", "ismobile": "false"},
        "deviceFormFactor": "desktop",
        "domain": "www.msn.cn",
        "locale": {
            "content": {"language": lang, "market": market},
            "display": {"language": lang, "market": market},
        },
        "os": "windows",
        "modes": {"audienceMode": "adult"},
        "platform": "web",
        "pageType": "weather::weathertoday",
        "pageExperiments": [],
    }
    params = {
        "expType": "AppConfig",
        "expInstance": "default",
        "apptype": "weather",
        "v": datetime.now().strftime("%Y%m01.100"),  # 动态版本参数（与页面类似）
        "targetScope": json.dumps(target_scope, ensure_ascii=False, separators=(",", ":")),
    }
    headers = {
        "User-Agent": (
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) "
            "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
        ),
        "Accept": "application/json, text/plain, */*",
        "Accept-Language": "zh-CN,zh;q=0.9,en;q=0.8",
        "Origin": "https://www.msn.cn",
        "Referer": "https://www.msn.cn/zh-cn/weather",
    }
    resp = session.get(url, params=params, headers=headers, timeout=20)
    resp.raise_for_status()
    data = resp.json()

    configs = (data.get("configs") or {})
    weather_data = ((configs.get("WeatherData/default") or {}).get("properties") or {})
    weather_api = weather_data.get("weatherApi") or {}

    config = {
        "weatherApiKey": weather_api.get("weatherAccess"),
        "weatherAppId": weather_api.get("appId"),
        "ocid": weather_api.get("ocid") or "msftweather",
        "weatherEndpoint": weather_api.get("endpoint", "https://api.msn.cn"),
        "weatherEndpointNonUser": weather_api.get("endpointNonUser", "https://assets.msn.cn"),
        "weatherPath": weather_api.get("path", "weather/overview"),
        "autoSuggestAppId": ((weather_data.get("autoSuggest") or {}).get("appId")),
        "fetchedAt": datetime.now().isoformat(timespec="seconds"),
        "source": "resolver_api_dynamic",
    }

    missing = [k for k in ["weatherApiKey", "weatherAppId", "ocid"] if not config.get(k)]
    if missing:
        raise RuntimeError(f"动态获取配置失败，缺少字段: {missing}")
    return config


def get_client_config(session: requests.Session, loc: Dict[str, Any], force_refresh: bool = False) -> Dict[str, Any]:
    """优先使用本地缓存；没有则动态获取并保存。"""
    cache = load_cached_config() or {}
    cached = cache.get("clientConfig")
    required = ["weatherApiKey", "weatherAppId", "ocid"]
    if not force_refresh and isinstance(cached, dict) and all(cached.get(k) for k in required):
        cached = dict(cached)
        cached["_from_cache"] = True
        return cached

    config = fetch_dynamic_client_config(session, loc)
    cache = load_cached_config() or {}
    cache["clientConfig"] = config
    save_cached_config(cache)
    config = dict(config)
    config["_from_cache"] = False
    return config


def normalize_location(loc: Dict[str, Any]) -> Dict[str, Any]:
    """规范化位置字段。"""
    return {
        "name": loc.get("name") or loc.get("city") or "当前位置",
        "city": loc.get("city") or loc.get("name") or "",
        "province": loc.get("province") or loc.get("region") or "",
        "country": loc.get("country") or "",
        "countryCode": str(loc.get("countryCode") or loc.get("country_code") or "CN").upper(),
        "locale": loc.get("locale") or "zh-cn",
        "lat": float(loc["lat"]),
        "lon": float(loc["lon"]),
        "source": loc.get("source") or "unknown",
    }


def fetch_location_by_ip(session: requests.Session) -> Dict[str, Any]:
    """通过公网 IP 自动定位（无需手填经纬度）。"""
    url = "https://ipwho.is/?lang=zh-CN"
    headers = {
        "User-Agent": (
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) "
            "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
        ),
        "Accept": "application/json, text/plain, */*",
        "Accept-Language": "zh-CN,zh;q=0.9,en;q=0.8",
    }
    resp = session.get(url, headers=headers, timeout=15)
    resp.raise_for_status()
    data = resp.json()
    if not data.get("success"):
        raise RuntimeError(f"IP定位失败: {data.get('message') or data}")

    lat = data.get("latitude")
    lon = data.get("longitude")
    if lat is None or lon is None:
        raise RuntimeError("IP定位结果缺少经纬度")

    country_code = str(data.get("country_code") or "CN").upper()
    locale = "zh-cn" if country_code == "CN" else "en-us"
    return normalize_location(
        {
            "name": data.get("city") or data.get("region") or "当前位置",
            "city": data.get("city") or "",
            "province": data.get("region") or "",
            "country": data.get("country") or "",
            "countryCode": country_code,
            "locale": locale,
            "lat": lat,
            "lon": lon,
            "source": "ipwho.is",
        }
    )


def get_location(session: requests.Session, force_refresh: bool = False) -> Dict[str, Any]:
    """优先使用本地缓存的位置；没有则通过 IP 动态定位并缓存。"""
    cache = load_cached_config() or {}
    cached_loc = cache.get("location")
    if not force_refresh and isinstance(cached_loc, dict):
        try:
            loc = normalize_location(cached_loc)
            loc["source"] = cached_loc.get("source") or "cache"
            return loc
        except Exception:
            pass

    loc = fetch_location_by_ip(session)
    cache = load_cached_config() or {}
    cache["location"] = loc
    save_cached_config(cache)
    return loc


def fetch_overview(session: requests.Session, loc: Dict[str, Any], cfg: Dict[str, Any], activity_id: str) -> Dict[str, Any]:
    """获取天气总览（当前/逐小时/逐日/预警/生活指数等）。"""
    base = cfg.get("weatherEndpointNonUser") or "https://assets.msn.cn"
    path = cfg.get("weatherPath") or "weather/overview"
    # 兼容 path 配置为 "weather/overview" 或 "service/weather/overview"
    path = path.lstrip("/")
    if path.startswith("service/"):
        url = f"{base.rstrip('/')}/{path}"
    else:
        url = f"{base.rstrip('/')}/service/{path}"

    params = {
        "apikey": cfg["weatherApiKey"],
        "activityId": activity_id,
        "ocid": cfg.get("ocid", "msftweather"),
        "cm": loc["locale"],
        "it": "web",
        "user": "m-1",  # 匿名用户占位标识
        "scn": "ANON",
        "appId": cfg["weatherAppId"],
        "wrapodata": "false",
        "includemapsmetadata": "true",
        "cuthour": "true",
        "lifeDays": "2",
        "lifeModes": "18",
        "includestorm": "true",
        "includeLifeActivity": "true",
        "lifeSubTypes": "1,3,4,10,26",
        "insights": "65536",
        "startDate": "-1",
        "endDate": "+9",
        "discardFutureInsightTimeseries": "true",
        "distanceinkm": "0",
        "regionDataCount": "20",
        "orderby": "distance",
        "days": "10",
        "pageOcid": "prime-weather::weathertoday-peregrine",
        "source": "weather_csr",
        "fdhead": "PRG-1SW-WXWPDEL,PRG-1SW-WXWPDS,PRG-1SW-WXWPTLI,prg-1sw-wxncvf,prg-1sw-wxtrlog,prg-1sw-wxtrlogp,prg-1sw-wxaqrci-c",
        "region": "cn",
        "market": loc["locale"],
        "locale": loc["locale"],
        "lat": loc["lat"],
        "lon": loc["lon"],
    }
    return get_json(session, url, params, make_headers(loc, activity_id))


def fetch_monthly_weather(
    session: requests.Session,
    loc: Dict[str, Any],
    cfg: Dict[str, Any],
    activity_id: str,
    year: int,
    month: int,
) -> Dict[str, Any]:
    """获取月度天气（日历/趋势）信息。"""
    url = "https://assets.msn.cn/service/weather/weathertrends"
    last_day = calendar.monthrange(year, month)[1]
    start_date = f"{year}{month:02d}01"
    end_date = f"{year}{month:02d}{last_day:02d}"
    # 日历视图通常需要补齐前后几天
    cal_start = (datetime(year, month, 1) - timedelta(days=7)).strftime("%Y%m%d")
    cal_end = (datetime(year, month, last_day) + timedelta(days=7)).strftime("%Y%m%d")

    params = {
        "apiKey": cfg["weatherApiKey"],  # 注意此接口参数名为 apiKey
        "cm": loc["locale"],
        "locale": loc["locale"],
        "lon": loc["lon"],
        "lat": loc["lat"],
        "units": "C",
        "user": "m-1",
        "ocid": cfg.get("ocid", "msftweather"),
        "includeWeatherTrends": "true",
        "includeCalendar": "true",
        "fdhead": "PRG-1SW-WXNCVF,PRG-1SW-WXTRLOG,PRG-1SW-WXTRLOGP,PRG-1SW-WXAQRCI-C",
        "weatherTrendsScenarios": "Calendar,TemperatureTrend,OverviewSummary,Summary,ClimateSummary",
        "days": "30",
        "insights": "1",
        "startDate": start_date,
        "endDate": end_date,
        "calendarStartDate": cal_start,
        "calendarEndDate": cal_end,
    }
    return get_json(session, url, params, make_headers(loc, activity_id))


def pick_weather_block(overview: Dict[str, Any]) -> Dict[str, Any]:
    responses = overview.get("responses") or []
    if not responses:
        raise ValueError("overview 响应中缺少 responses")
    weather_list = (responses[0].get("weather") or [])
    if not weather_list:
        raise ValueError("overview 响应中缺少 weather 数据")
    return weather_list[0]


def pick_source(overview: Dict[str, Any]) -> Dict[str, Any]:
    responses = overview.get("responses") or []
    if not responses:
        return {}
    return responses[0].get("source") or {}


def print_section(title: str) -> None:
    print("\n" + "=" * 80)
    print(title)
    print("=" * 80)


def print_kv(label: str, value: Any) -> None:
    print(f"{label}: {value}")


def print_current_weather(overview: Dict[str, Any], loc: Dict[str, Any]) -> None:
    weather = pick_weather_block(overview)
    current = weather.get("current") or {}
    source = pick_source(overview)
    units = overview.get("units") or {}
    temp_unit = units.get("temperature", "°C")
    speed_unit = units.get("speed", "km/h")

    print_section("1) 当前天气")
    print_kv("位置(本地/动态)", f"{loc.get('province','')}{loc.get('city','')}{loc.get('name','')} ({loc['lat']}, {loc['lon']})")
    loc_info = source.get("location") or {}
    if loc_info:
        print_kv(
            "位置(接口)",
            f"{loc_info.get('StateCode','')}{loc_info.get('Name','')} / {loc_info.get('CountryName','')} 时区:{loc_info.get('TimezoneName','')}",
        )
    print_kv("观测时间", current.get("created"))
    print_kv("天气现象", current.get("cap") or current.get("pvdrCap"))
    print_kv("温度", f"{current.get('temp')} {temp_unit}")
    print_kv("体感温度", f"{current.get('feels')} {temp_unit}")
    print_kv("湿度", f"{current.get('rh')} %")
    print_kv(
        "风向/风速",
        f"{current.get('pvdrWindDir', current.get('windDir'))} {current.get('pvdrWindSpd', current.get('windSpd'))} (风速 {current.get('windSpd')} {speed_unit})",
    )
    print_kv("气压", f"{current.get('baro')} {units.get('pressure','hPa')}")
    print_kv("能见度", f"{current.get('vis')} {units.get('distance','km')}")
    print_kv("UV", f"{current.get('uv')} ({current.get('uvDesc')})")
    print_kv("AQI", f"{current.get('aqi')} ({current.get('aqiSeverity')}) 主要污染物: {current.get('primaryPollutant')}")
    print_kv("云量", f"{current.get('cloudCover')} %")
    print_kv("露点", f"{current.get('dewPt')} {temp_unit}")


def print_hourly_weather(overview: Dict[str, Any], limit: int = 24) -> None:
    weather = pick_weather_block(overview)
    forecast = weather.get("forecast") or {}
    days = forecast.get("days") or []
    units = overview.get("units") or {}
    temp_unit = units.get("temperature", "°C")

    # 收集从当前时刻开始的小时数据（overview 已按 cuthour 处理；这里再兜底拼接）
    hourly_list: List[Dict[str, Any]] = []
    for day in days:
        for h in day.get("hourly") or []:
            hourly_list.append(h)
            if len(hourly_list) >= limit:
                break
        if len(hourly_list) >= limit:
            break

    print_section(f"2) 每小时天气（未来 {min(limit, len(hourly_list))} 小时）")
    if not hourly_list:
        print("无小时预报数据")
        return

    header = f"{'时间':<22}{'天气':<12}{'温度':<10}{'体感':<10}{'降水概率':<10}{'风速':<10}{'云量':<8}{'湿度':<8}"
    print(header)
    print("-" * len(header))
    for h in hourly_list:
        t = h.get("valid", "")
        cap = h.get("cap") or h.get("pvdrCap") or ""
        temp = f"{h.get('temp','')}{temp_unit}"
        feels = f"{h.get('feels','')}{temp_unit}"
        precip = f"{h.get('precip','')}%"
        wind = f"{h.get('windSpd','')}{units.get('speed','')}"
        cloud = f"{h.get('cloudCover','')}%"
        rh = f"{h.get('rh','')}%"
        print(f"{t:<22}{cap:<12}{temp:<10}{feels:<10}{precip:<10}{wind:<10}{cloud:<8}{rh:<8}")


def print_today_detail(overview: Dict[str, Any]) -> None:
    weather = pick_weather_block(overview)
    forecast = weather.get("forecast") or {}
    days = forecast.get("days") or []
    units = overview.get("units") or {}
    temp_unit = units.get("temperature", "°C")

    print_section("3) 当天天气详细信息")
    if not days:
        print("无逐日预报数据")
        return

    today = days[0]
    daily = today.get("daily") or {}
    almanac = today.get("almanac") or {}
    day_part = daily.get("day") or {}
    night_part = daily.get("night") or {}

    print_kv("日期", daily.get("valid"))
    print_kv("天气概况(白天)", day_part.get("cap") or day_part.get("pvdrCap"))
    print_kv("天气概况(夜间)", night_part.get("cap") or night_part.get("pvdrCap"))
    print_kv("白天摘要", day_part.get("summary"))
    print_kv("夜间摘要", night_part.get("summary"))
    print_kv("最高温/最低温", f"{daily.get('tempHi')} / {daily.get('tempLo')} {temp_unit}")
    print_kv("体感最高/最低", f"{daily.get('feelsHi')} / {daily.get('feelsLo')} {temp_unit}")
    print_kv("湿度(均值/高/低)", f"{daily.get('rh')}% / {daily.get('rhHi')}% / {daily.get('rhLo')}%")
    print_kv("云量(当前实时见第1节)", "逐日字段中无直接 cloudCover（小时/实时字段有）")
    print_kv("降水概率(白天/夜间)", f"{day_part.get('precip')}% / {night_part.get('precip')}%")
    print_kv("降水量/降雪量", f"{daily.get('rainAmount')} mm / {daily.get('snowAmount')} mm")
    print_kv("风(白天)", f"{day_part.get('pvdrWindDir')} 风速{day_part.get('windSpd')} {units.get('speed','')}")
    print_kv("风(夜间)", f"{night_part.get('pvdrWindDir')} 风速{night_part.get('windSpd')} {units.get('speed','')}")
    print_kv("紫外线", f"{daily.get('uv')} ({daily.get('uvDesc')})")
    print_kv("能见度", f"{daily.get('vis')} {units.get('distance','km')}")
    print_kv("气压", f"{daily.get('baro')} {units.get('pressure','hPa')}")
    print_kv("露点", f"{daily.get('dewPt')} {temp_unit}")
    print_kv("AQI(预报)", daily.get("aqi"))

    # 补充当天逐小时的云量/温度摘要（便于查看“云量等”）
    hourly = today.get("hourly") or []
    if hourly:
        clouds = [h.get("cloudCover") for h in hourly if isinstance(h.get("cloudCover"), (int, float))]
        temps = [h.get("temp") for h in hourly if isinstance(h.get("temp"), (int, float))]
        if clouds:
            print_kv("当天逐小时云量范围", f"{min(clouds)}% ~ {max(clouds)}%（共{len(clouds)}个时次）")
        if temps:
            print_kv("当天逐小时温度范围", f"{min(temps)} ~ {max(temps)} {temp_unit}（共{len(temps)}个时次）")

    if almanac:
        # almanac 字段结构可能随版本变化，直接展示关键内容
        print_kv("历书信息(原始字段)", json.dumps(almanac, ensure_ascii=False)[:800])


def extract_month_items(monthly_resp: Dict[str, Any]) -> List[Dict[str, Any]]:
    """从 weathertrends 响应中尽量提取月度日历/趋势条目。"""
    items: List[Dict[str, Any]] = []

    def walk(obj: Any) -> None:
        if isinstance(obj, dict):
            # 常见日历条目特征：包含 date/valid + 温度字段
            keys = set(obj.keys())
            if ("date" in keys or "valid" in keys) and (
                "tempHi" in keys or "tempLo" in keys or "highTemp" in keys or "lowTemp" in keys
            ):
                items.append(obj)
            for v in obj.values():
                walk(v)
        elif isinstance(obj, list):
            for v in obj:
                walk(v)

    walk(monthly_resp)
    # 去重（按日期）
    seen = set()
    uniq: List[Dict[str, Any]] = []
    for it in items:
        key = it.get("date") or it.get("valid") or json.dumps(it, ensure_ascii=False, sort_keys=True)
        if key in seen:
            continue
        seen.add(key)
        uniq.append(it)

    # 尝试按日期排序
    def sort_key(it: Dict[str, Any]) -> str:
        return str(it.get("date") or it.get("valid") or "")

    uniq.sort(key=sort_key)
    return uniq


def print_monthly_weather(monthly_resp: Dict[str, Any], year: int, month: int) -> None:
    print_section(f"4) 月度天气信息（{year}-{month:02d}）")

    # 先打印顶层概况
    top_keys = list(monthly_resp.keys()) if isinstance(monthly_resp, dict) else []
    print_kv("响应顶层字段", top_keys)

    items = extract_month_items(monthly_resp)
    if not items:
        # 兜底：打印截断后的原始响应，便于排查结构变化
        print("未自动识别到月度日历条目，以下为响应摘要（截断）：")
        print(json.dumps(monthly_resp, ensure_ascii=False)[:2000])
        return

    print_kv("识别到的月度条目数", len(items))
    # 打印表头（兼容不同字段命名）
    print(f"{'日期':<14}{'最高温':<10}{'最低温':<10}{'天气/说明':<16}{'降水概率':<10}")
    print("-" * 70)
    for it in items:
        date = it.get("date") or it.get("valid") or ""
        hi = it.get("tempHi", it.get("highTemp", it.get("tmax", "")))
        lo = it.get("tempLo", it.get("lowTemp", it.get("tmin", "")))
        cap = it.get("cap") or it.get("pvdrCap") or it.get("summary") or it.get("phrase") or ""
        precip = it.get("precip", it.get("precipChance", it.get("pop", "")))
        if precip != "":
            precip = f"{precip}%"
        print(f"{str(date):<14}{str(hi):<10}{str(lo):<10}{str(cap):<16}{str(precip):<10}")

    # 额外展示一条原始样本，便于字段对齐
    print("\n月度条目样本(第一条原始JSON)：")
    print(json.dumps(items[0], ensure_ascii=False, indent=2)[:1200])


def main() -> None:
    session = requests.Session()
    activity_id = new_activity_id()

    # 位置：优先本地缓存，首次通过 IP 动态定位并缓存
    loc = get_location(session, force_refresh=False)

    # 客户端配置：优先本地缓存，首次动态获取并缓存
    cfg = get_client_config(session, loc, force_refresh=False)

    print("MSN Weather API Demo")
    print_kv("activityId(本次生成)", activity_id)
    print_kv("位置来源", loc.get("source"))
    print_kv("当前位置", f"{loc.get('province','')}{loc.get('city','')}{loc.get('name','')} ({loc.get('lat')}, {loc.get('lon')})")
    print_kv("配置来源", "本地缓存" if cfg.get("_from_cache") else "动态获取(Resolver API)")
    print_kv("配置缓存文件", CONFIG_CACHE_FILE)
    print_kv("apikey(动态/缓存)", cfg.get("weatherApiKey"))
    print_kv("appId(动态/缓存)", cfg.get("weatherAppId"))
    print_kv("ocid(动态/缓存)", cfg.get("ocid"))

    # 1) 总览接口（包含当前/小时/逐日）
    overview = fetch_overview(session, loc, cfg, activity_id)

    # 1. 当前天气
    print_current_weather(overview, loc)

    # 2. 每小时天气
    print_hourly_weather(overview, limit=24)

    # 3. 当天详细信息
    print_today_detail(overview)

    # 4. 月度天气（当前月）
    now = datetime.now()
    monthly = fetch_monthly_weather(session, loc, cfg, new_activity_id(), now.year, now.month)
    print_monthly_weather(monthly, now.year, now.month)


if __name__ == "__main__":
    try:
        main()
    except requests.HTTPError as e:
        print(f"HTTP 错误: {e}")
        if e.response is not None:
            print(f"状态码: {e.response.status_code}")
            print(f"响应内容(截断): {e.response.text[:1000]}")
        # 如果是配置过期导致的失败，可删除缓存后重试
        if os.path.exists(CONFIG_CACHE_FILE):
            print(f"提示：若为 apikey/appId 或缓存信息失效，可删除缓存文件后重试：{CONFIG_CACHE_FILE}")
        raise
    except Exception as e:
        print(f"运行出错: {e}")
        if os.path.exists(CONFIG_CACHE_FILE):
            print(f"提示：若为 apikey/appId 或缓存信息失效，可删除缓存文件后重试：{CONFIG_CACHE_FILE}")
        raise
