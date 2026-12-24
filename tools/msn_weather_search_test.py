#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
MSN Weather 地点搜索接口测试脚本

示例：搜索关键字“内乡县”
接口（抓包观测）：GET https://assets.msn.cn/service/weather/api/v6/Places/AutoSuggest
"""

from __future__ import annotations

import json
import sys
import uuid
from typing import Any, Dict

import requests

# Windows 控制台编码兼容
try:
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")
    sys.stderr.reconfigure(encoding="utf-8", errors="replace")
except Exception:
    pass


def search_places(keyword: str, count: int = 5) -> Dict[str, Any]:
    url = "https://assets.msn.cn/service/weather/api/v6/Places/AutoSuggest"
    params = {
        "appid": "EDEC3CB74CF190BBBE26DF7938F3D961E925F593",  # AutoSuggest appid（页面配置观测值）
        "count": str(count),
        "q": keyword,
        "localcircularview": "40,116,100",  # 本地偏向范围（lat,lon,radius），可按需调整
        "setmkt": "zh-cn",
        "setlang": "zh-cn",
        "types": "Place,Address,Business",
        "abbrtext": "1",
        "structuredaddress": "true",
        "strucaddrread": "1",
        "setflight": "",
        "activityId": str(uuid.uuid4()),
    }
    headers = {
        "User-Agent": (
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) "
            "AppleWebKit/537.36 (KHTML, like Gecko) "
            "Chrome/131.0.0.0 Safari/537.36"
        ),
        "Accept": "application/json, text/plain, */*",
        "Accept-Language": "zh-CN,zh;q=0.9,en;q=0.8",
        "Origin": "https://www.msn.cn",
        "Referer": "https://www.msn.cn/zh-cn/weather",
    }

    resp = requests.get(url, params=params, headers=headers, timeout=20)
    print("HTTP Status:", resp.status_code)
    print("Request URL:", resp.url)
    resp.raise_for_status()
    return resp.json()


def print_results(data: Dict[str, Any]) -> None:
    values = data.get("value") or []
    print("\n搜索结果数量:", len(values))
    for i, item in enumerate(values, 1):
        geo = item.get("geo") or {}
        addr = item.get("address") or {}
        print("-" * 60)
        print(f"[{i}] name: {item.get('name')}")
        print(f"    type: {item.get('_type')}")
        print(f"    lat/lon: {geo.get('latitude')}, {geo.get('longitude')}")
        print(f"    country: {addr.get('addressCountry')}")
        print(f"    region: {addr.get('addressRegion')}")
        print(f"    text: {addr.get('text')}")
        print(f"    placeId/freeform: {item.get('id','')}")

    # 打印首条原始JSON便于对齐字段
    if values:
        print("\n首条原始JSON:")
        print(json.dumps(values[0], ensure_ascii=False, indent=2))


def main() -> None:
    keyword = "内乡县"
    print("测试 MSN 天气地点搜索接口")
    print("搜索关键字:", keyword)
    data = search_places(keyword, count=5)
    print("响应顶层字段:", list(data.keys()))
    print_results(data)


if __name__ == "__main__":
    main()
