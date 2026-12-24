#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""抓取 MSN/Bing 天气图标并保存到本地。"""

from __future__ import annotations

import json
import re
from pathlib import Path
from typing import Iterable

import requests

HEADERS = {
    "User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36",
    "Accept": "*/*",
    "Accept-Language": "zh-CN,zh;q=0.9,en;q=0.8",
    "Referer": "https://www.msn.cn/zh-cn/weather/forecast",
}

BASE_PAGE = "https://www.msn.cn/zh-cn/weather/forecast"
PROJECT_ROOT = Path(__file__).resolve().parent.parent
OUT_DIR = PROJECT_ROOT / "resources" / "msn_weather_icons"
MANIFEST = OUT_DIR / "manifest.json"

# 常见 Bing/MSN 天气 Condition_Card 图标名（用于补全探测）
KNOWN_NAMES = [
    # day
    "SunnyDayV3", "SunnyDay", "MostlySunnyDay", "D200PartlySunnyV2", "PartlySunnyDayV3",
    "PartlyCloudyDayV3", "PartlyCloudyDay", "MostlyCloudyDayV2", "MostlyCloudyDayV3", "MostlyCloudyDay",
    "CloudyV3", "Cloudy",
    "LightRainShowerDay", "LightRainShowerDayV2", "RainShowersDayV2", "RainShowersDay", "D310LightRainShowersV2",
    "D210LightRainShowersV2", "D211LightRainShowersV2", "D220RainShowersV2", "D221RainShowersV2",
    "LightRainV3", "LightRain", "Rain", "ModerateRainV2", "HeavyRainV2", "HeavyDrizzle",
    "Thunderstorms", "ThunderstormsV2", "D240TstormsV2", "D340TstormsV2",
    "SnowShowersDay", "SnowShowersDayV2", "LightSnowShowersDayV2", "LightSnowV2", "LightSnow",
    "Snow", "ModerateSnowV2", "HeavySnowV2", "BlowingSnowV2",
    "RainSnowV2", "FreezingRainV2", "FreezingDrizzleV2", "SleetV2", "HailDayV2", "IcePelletsV2", "BlowingHailV2",
    "FogV2", "HazySmokeV2", "HazeSmokeV2", "SmokeDustV2", "DustV2", "WindyV2",
    # night
    "ClearNightV3", "ClearNight", "MostlyClearNight",
    "PartlyCloudyNightV3", "PartlyCloudyNightV2", "PartlyCloudyNight",
    "MostlyCloudyNightV2", "MostlyCloudyNightV3", "MostlyCloudyNight", "D210PartlyCloudyNightV2",
    "LightRainShowerNight", "LightRainShowerNightV2", "RainShowersNightV2", "RainShowersNight", "D311LightRainShowersNightV2",
    "D321RainShowersDayV2", "D340TstormsV2",
    "ThunderstormsV2Night", "D240TstormsV2Night",
    "SnowShowersNightV2", "LightSnowShowersNightV2",
    "HazySmokeNightV2", "FogV2Night", "HailNightV2",
    # generic/fallback
    "Unknown", "N_A",
]

ICON_BASES = [
    "https://assets.msn.cn/weathermapdata/1/static/weather/Icons/taskbar_v10/Condition_Card/",
    "https://assets.msn.cn/weathermapdata/1/static/weather/Icons/taskbar_v10/Condition/",
    "https://assets.msn.cn/weathermapdata/1/static/weather/Icons/taskbar_v10/Teaser/",
    "https://assets.msn.cn/weathermapdata/1/static/weather/Icons/taskbar_v9/Condition_Card/",
]


def uniq(items: Iterable[str]) -> list[str]:
    seen = set()
    out = []
    for x in items:
        if x not in seen:
            seen.add(x)
            out.append(x)
    return out


def fetch_text(session: requests.Session, url: str) -> str:
    r = session.get(url, headers=HEADERS, timeout=30)
    r.raise_for_status()
    return r.text


def collect_urls_from_js(session: requests.Session) -> tuple[set[str], set[str]]:
    urls: set[str] = set()
    names: set[str] = set()
    try:
        html = fetch_text(session, BASE_PAGE)
    except Exception as e:
        print(f"[WARN] 页面抓取失败: {e}")
        return urls, names

    js_urls = re.findall(r'https://assets\.msn\.cn[^\"]+?\.js', html)
    # 补充一些常见 bundle（页面动态加载时可能漏）
    js_urls += [
        "https://assets.msn.cn/bundles/v1/weather/latest/weather-data-lazy-services.88e45521ad1154fe.js",
        "https://assets.msn.cn/bundles/v1/weather/latest/common.278072c634eeec4c.js",
        "https://assets.msn.cn/bundles/v1/weather/latest/experience.ef1d8132be6a4e8f.js",
        "https://assets.msn.cn/bundles/v1/weather/latest/weather-overview-v2.b362c98da6645ba5.js",
        "https://assets.msn.cn/bundles/v1/weather/latest/weather-daily-forecast.7e57077138538289.js",
        "https://assets.msn.cn/bundles/v1/weather/latest/weather-details-section.ec1d54288b04d7c8.js",
    ]
    js_urls = uniq(js_urls)
    print(f"[INFO] JS bundles: {len(js_urls)}")

    for u in js_urls:
        try:
            t = fetch_text(session, u)
        except Exception:
            continue
        for m in re.findall(r'https://assets\.msn\.cn/weathermapdata/[^"\')\s\\]+?\.(?:svg|png|jpg|jpeg|webp|gif)', t):
            urls.add(m.replace('\\/', '/'))
        for m in re.findall(r'(/weathermapdata/[^"\')\s\\]+?\.(?:svg|png|jpg|jpeg|webp|gif))', t):
            urls.add(("https://assets.msn.cn" + m).replace('\\/', '/'))
        for m in re.findall(r'Condition_Card/([A-Za-z0-9_\-]+)\.(?:svg|png)', t):
            names.add(m)
        # 也抓 Condition/ 下名字
        for m in re.findall(r'/Condition/([A-Za-z0-9_\-]+)\.(?:svg|png)', t):
            names.add(m)
    return urls, names


def probe_condition_icons(session: requests.Session, names: Iterable[str]) -> set[str]:
    found: set[str] = set()
    name_list = uniq(list(names) + KNOWN_NAMES)
    print(f"[INFO] 探测图标名称数: {len(name_list)}")
    for base in ICON_BASES:
        for name in name_list:
            for ext in (".svg", ".png"):
                url = base + name + ext
                try:
                    r = session.head(url, headers=HEADERS, timeout=10, allow_redirects=True)
                except Exception:
                    continue
                if r.status_code == 200:
                    found.add(url)
                    break
    return found


def collect_extra_static_icons(session: requests.Session) -> set[str]:
    # 一些固定的天气相关静态图标（从页面资源中常见）
    candidates = [
        "https://assets.msn.cn/weathermapdata/1/static/weather/Icons/static/arrow-down-black.svg",
        "https://assets.msn.cn/weathermapdata/1/static/weather/Icons/static/arrow-up-black.svg",
        "https://assets.msn.cn/weathermapdata/1/static/weather/Icons/taskbar_v10/Condition_Card/MostlySunnyDay.svg",
    ]
    found = set()
    for url in candidates:
        try:
            r = session.head(url, headers=HEADERS, timeout=10, allow_redirects=True)
            if r.status_code == 200:
                found.add(url)
        except Exception:
            pass
    return found


def safe_relpath_from_url(url: str) -> Path:
    # 保留 weathermapdata 后的目录结构，便于分类记录
    m = re.search(r"/weathermapdata/(.+)$", url)
    if m:
        rel = m.group(1)
    else:
        rel = url.split("/")[-1]
    rel = rel.split("?")[0]
    return Path(rel)


def download_icons(session: requests.Session, urls: Iterable[str]) -> list[dict]:
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    records = []
    for url in sorted(set(urls)):
        rel = safe_relpath_from_url(url)
        dest = OUT_DIR / rel
        dest.parent.mkdir(parents=True, exist_ok=True)
        status = "skipped"
        size = dest.stat().st_size if dest.exists() else 0
        if not dest.exists() or size == 0:
            try:
                r = session.get(url, headers=HEADERS, timeout=30)
                if r.status_code == 200 and r.content:
                    dest.write_bytes(r.content)
                    status = "downloaded"
                    size = len(r.content)
                else:
                    status = f"http_{r.status_code}"
            except Exception as e:
                status = f"error:{e.__class__.__name__}"
        records.append({
            "url": url,
            "file": str(dest.relative_to(OUT_DIR)).replace("\\", "/"),
            "status": status,
            "bytes": size,
        })
        print(f"[{status}] {dest.relative_to(OUT_DIR)}")
    return records


def main() -> None:
    session = requests.Session()
    discovered_urls, discovered_names = collect_urls_from_js(session)

    # 只保留天气图标相关资源 + 探测 Condition 图标
    weather_urls = {u for u in discovered_urls if "/weather/Icons/" in u}
    weather_urls |= collect_extra_static_icons(session)
    weather_urls |= probe_condition_icons(session, discovered_names)

    print(f"[INFO] 待下载天气图标 URL 数: {len(weather_urls)}")
    records = download_icons(session, weather_urls)

    summary = {
        "page": BASE_PAGE,
        "total": len(records),
        "downloaded": sum(1 for r in records if r["status"] == "downloaded"),
        "existing_or_other": sum(1 for r in records if r["status"] != "downloaded"),
        "names_discovered_from_js": sorted(discovered_names),
        "items": records,
    }
    MANIFEST.write_text(json.dumps(summary, ensure_ascii=False, indent=2), encoding="utf-8")
    print(f"[DONE] 保存目录: {OUT_DIR}")
    print(f"[DONE] manifest: {MANIFEST}")
    print(f"[DONE] 总数: {summary['total']} 下载: {summary['downloaded']}")


if __name__ == "__main__":
    main()
