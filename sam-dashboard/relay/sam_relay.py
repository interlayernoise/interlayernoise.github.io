#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""PC relay for the 교보 sam dashboard (optional).

Runs on a PC in the same Wi-Fi network as the sam e-reader, fetches every
source over the PC's normal HTTPS connection (no TLS 1.2 trouble on the old
Android 2.3 device) and serves one JSON document:

    http://<PC-IP>:8080/data.json

On the sam: tap the date/title area (or MENU -> "PC 중계 주소 설정") and enter
that URL. The app then reads everything from this relay instead of its own
BouncyCastle TLS client. Clear the field to go back to direct mode.

Usage:
    python3 sam_relay.py                 (port 8080)
    python3 sam_relay.py --port 8080 --interval 60

Only the Python 3 standard library is used. Keep this window open while the
dashboard refreshes.
"""
import argparse
import datetime
import json
import socket
import sys
import threading
import time
import urllib.parse
import urllib.request
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

WEATHER_URL = (
    "http://api.open-meteo.com/v1/forecast?latitude=37.526&longitude=126.866"
    "&current=temperature_2m,relative_humidity_2m,weather_code"
    "&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max,weather_code"
    "&timezone=Asia%2FSeoul&forecast_days=5"
)
AIR_URL = (
    "http://air-quality-api.open-meteo.com/v1/air-quality?latitude=37.526&longitude=126.866"
    "&current=pm10,pm2_5&timezone=Asia%2FSeoul"
)
FLOATRATES_URL = "http://www.floatrates.com/daily/usd.json"
UPBIT_URL = "https://api.upbit.com/v1/ticker?markets=KRW-BTC"
BINANCE_URL = "https://data-api.binance.vision/api/v3/ticker/24hr?symbol=BTCUSDT"
FNG_URL = "https://api.alternative.me/fng/?limit=2"
YAHOO_CHART = "https://query1.finance.yahoo.com/v8/finance/chart/{sym}?interval=1d&range=5d"

UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) samRelay/1.0"

WMO_KO = {
    0: "맑음", 1: "대체로 맑음", 2: "구름 조금", 3: "흐림", 45: "안개", 48: "짙은 안개",
    51: "이슬비", 53: "이슬비", 55: "강한 이슬비", 56: "어는 이슬비", 57: "어는 이슬비",
    61: "약한 비", 63: "비", 65: "강한 비", 66: "어는 비", 67: "어는 비",
    71: "약한 눈", 73: "눈", 75: "많은 눈", 77: "싸락눈", 80: "소나기", 81: "소나기",
    82: "강한 소나기", 85: "소낙눈", 86: "소낙눈", 95: "뇌우", 96: "뇌우", 99: "뇌우",
}
FNG_KO = {
    "Extreme Fear": "극단적 공포", "Fear": "공포", "Neutral": "중립",
    "Greed": "탐욕", "Extreme Greed": "극단적 탐욕",
}
DOW_KO = ["월", "화", "수", "목", "금", "토", "일"]


def http_get(url, timeout=12):
    req = urllib.request.Request(url, headers={
        "User-Agent": UA,
        "Accept": "application/json, text/plain, */*",
        "Accept-Encoding": "identity",
    })
    with urllib.request.urlopen(req, timeout=timeout) as r:
        return r.read().decode("utf-8")


def http_json(url, timeout=12):
    return json.loads(http_get(url, timeout))


def wmo_text(code):
    return WMO_KO.get(int(code), "흐림")


def pm10_grade(v):
    return "좋음" if v <= 30 else ("보통" if v <= 80 else ("나쁨" if v <= 150 else "매우나쁨"))


def pm25_grade(v):
    return "좋음" if v <= 15 else ("보통" if v <= 35 else ("나쁨" if v <= 75 else "매우나쁨"))


def yahoo_quote(sym):
    data = http_json(YAHOO_CHART.format(sym=urllib.parse.quote(sym, safe="")))
    res = data["chart"]["result"][0]
    meta = res.get("meta", {})
    price = meta.get("regularMarketPrice")
    closes = [c for c in res["indicators"]["quote"][0].get("close", []) if c is not None]
    if price is None:
        price = closes[-1]
    prev = closes[-2] if len(closes) >= 2 else meta.get("chartPreviousClose")
    chg = (price / prev - 1.0) * 100.0 if prev else None
    return float(price), chg


def fetch_weather():
    w = http_json(WEATHER_URL)
    cur, daily = w["current"], w["daily"]
    code = int(cur.get("weather_code", 0))
    out = {
        "weather": {
            "temp": cur["temperature_2m"],
            "humidity": int(round(cur.get("relative_humidity_2m") or 0)),
            "precip": int(round(daily["precipitation_probability_max"][0] or 0)),
            "code": code,
            "sky": wmo_text(code),
            "tmin": int(round(daily["temperature_2m_min"][0])),
            "tmax": int(round(daily["temperature_2m_max"][0])),
        },
        "forecast": [],
    }
    times = daily["time"]
    for i in range(1, min(5, len(times))):
        dt = datetime.date.fromisoformat(times[i])
        c = int(daily["weather_code"][i])
        out["forecast"].append({
            "date": "%d/%d(%s)" % (dt.month, dt.day, DOW_KO[dt.weekday()]),
            "sky": wmo_text(c)[:4],
            "tmin": int(round(daily["temperature_2m_min"][i])),
            "tmax": int(round(daily["temperature_2m_max"][i])),
        })
    return out


def fetch_air():
    a = http_json(AIR_URL)["current"]
    pm10, pm25 = a.get("pm10"), a.get("pm2_5")
    air = {}
    if pm10 is not None:
        air["pm10"] = pm10
        air["grade10"] = pm10_grade(pm10)
    if pm25 is not None:
        air["pm25"] = pm25
        air["grade25"] = pm25_grade(pm25)
    return {"air": air}


def fetch_fx_yahoo():
    usd, usd_c = yahoo_quote("KRW=X")
    gbpkrw, gbpkrw_c = yahoo_quote("GBPKRW=X")
    gbpusd, gbpusd_c = yahoo_quote("GBPUSD=X")
    jpykrw, jpy_c = yahoo_quote("JPYKRW=X")
    fx = {"source": "yahoo", "usd_krw": usd, "gbp_krw": gbpkrw,
          "gbp_usd": gbpusd, "jpy_krw_100": jpykrw * 100.0}
    if usd_c is not None:
        fx["usd_chg"] = usd_c
    if gbpkrw_c is not None:
        fx["gbp_krw_chg"] = gbpkrw_c
    if gbpusd_c is not None:
        fx["gbp_usd_chg"] = gbpusd_c
    if jpy_c is not None:
        fx["jpy_chg"] = jpy_c
    return {"fx": fx}


def fetch_fx_floatrates():
    d = http_json(FLOATRATES_URL)
    krw = float(d["krw"]["rate"])
    gbp = float(d["gbp"]["rate"])
    jpy = float(d["jpy"]["rate"])
    return {"fx": {"source": "floatrates", "usd_krw": krw, "gbp_krw": krw / gbp,
                   "gbp_usd": 1.0 / gbp, "jpy_krw_100": krw / jpy * 100.0}}


def fetch_stocks():
    ks, ks_c = yahoo_quote("^KS11")
    sp, sp_c = yahoo_quote("^GSPC")
    s = {"kospi": ks, "sp500": sp}
    if ks_c is not None:
        s["kospi_chg"] = ks_c
    if sp_c is not None:
        s["sp500_chg"] = sp_c
    return {"stocks": s}


def fetch_upbit():
    t = http_json(UPBIT_URL)[0]
    return {"crypto": {"upbit_krw": t["trade_price"],
                       "upbit_chg": t["signed_change_rate"] * 100.0}}


def fetch_binance():
    t = http_json(BINANCE_URL)
    return {"crypto": {"binance_usd": float(t["lastPrice"]),
                       "binance_chg": float(t["priceChangePercent"])}}


def fetch_fng():
    data = http_json(FNG_URL)["data"]
    fng = {"now": int(data[0]["value"]),
           "label": FNG_KO.get(data[0].get("value_classification", ""),
                               data[0].get("value_classification", ""))}
    if len(data) > 1:
        fng["yesterday"] = int(data[1]["value"])
    return {"fng": fng}


def deep_merge(base, part):
    for k, v in part.items():
        if isinstance(v, dict) and isinstance(base.get(k), dict):
            deep_merge(base[k], v)
        else:
            base[k] = v


SOURCES = [
    ("날씨", lambda: fetch_weather()),
    ("미세먼지", lambda: fetch_air()),
    ("환율", lambda: fetch_fx_yahoo()),
    ("코스피", lambda: fetch_stocks()),
    ("업비트", lambda: fetch_upbit()),
    ("바이낸스", lambda: fetch_binance()),
    ("공포탐욕", lambda: fetch_fng()),
]


class RelayState(object):
    def __init__(self, interval):
        self.interval = interval
        self.lock = threading.Lock()
        self.payload = {}
        self.errors = []
        self.built_at = 0.0

    def build(self, force=False):
        with self.lock:
            if not force and self.payload and (time.time() - self.built_at) < self.interval:
                return self.payload, self.errors
            merged = json.loads(json.dumps(self.payload)) if self.payload else {}
            errors = []
            for name, fn in SOURCES:
                try:
                    deep_merge(merged, fn())
                except Exception as e:  # noqa: BLE001 - keep other sources
                    errors.append(name)
                    sys.stderr.write("[relay] %s failed: %r\n" % (name, e))
            if not merged.get("fx"):
                try:
                    deep_merge(merged, fetch_fx_floatrates())
                except Exception as e:  # noqa: BLE001
                    sys.stderr.write("[relay] floatrates failed: %r\n" % (e,))
            merged["updated"] = time.strftime("%H:%M")
            merged["updated_epoch"] = int(time.time())
            merged["errors"] = errors
            self.payload = merged
            self.errors = errors
            self.built_at = time.time()
            return merged, errors


STATE = None


class Handler(BaseHTTPRequestHandler):
    server_version = "samRelay/1.0"

    def log_message(self, fmt, *args):
        sys.stderr.write("[relay] %s - %s\n" % (self.address_string(), fmt % args))

    def do_GET(self):  # noqa: N802
        parsed = urllib.parse.urlparse(self.path)
        if parsed.path in ("/data.json", "/data", "/"):
            payload, errors = STATE.build(force=(parsed.path == "/refresh"))
            body = json.dumps(payload, ensure_ascii=False).encode("utf-8")
            if parsed.path == "/":
                html = (
                    "<!doctype html><meta charset='utf-8'><title>sam relay</title>"
                    "<body style='font-family:sans-serif;max-width:640px'>"
                    "<h2>sam 대시보드 PC 중계</h2>"
                    "<p>기기에 넣을 주소: <b>http://%s/data.json</b></p>"
                    "<p>마지막 갱신: %s · 실패 항목: %s</p>"
                    "<pre style='white-space:pre-wrap'>%s</pre>"
                    "</body>" % (self.headers.get("Host", "localhost"), payload.get("updated", "-"),
                                 ", ".join(errors) if errors else "없음",
                                 json.dumps(payload, ensure_ascii=False, indent=1))
                ).encode("utf-8")
                self.send_response(200)
                self.send_header("Content-Type", "text/html; charset=utf-8")
                self.send_header("Content-Length", str(len(html)))
                self.end_headers()
                self.wfile.write(html)
                return
            self.send_response(200)
            self.send_header("Content-Type", "application/json; charset=utf-8")
            self.send_header("Content-Length", str(len(body)))
            self.send_header("Cache-Control", "no-store")
            self.end_headers()
            self.wfile.write(body)
            return
        self.send_response(404)
        self.send_header("Content-Length", "0")
        self.end_headers()


def local_ip():
    try:
        s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        try:
            s.connect(("8.8.8.8", 80))
            return s.getsockname()[0]
        finally:
            s.close()
    except Exception:  # noqa: BLE001
        try:
            return socket.gethostbyname(socket.gethostname())
        except Exception:  # noqa: BLE001
            return "127.0.0.1"


def main():
    global STATE
    ap = argparse.ArgumentParser(description="교보 sam 대시보드용 PC 중계 서버")
    ap.add_argument("--port", type=int, default=8080)
    ap.add_argument("--host", default="0.0.0.0")
    ap.add_argument("--interval", type=int, default=60, help="캐시 유지 시간(초), 기본 60")
    args = ap.parse_args()

    STATE = RelayState(args.interval)
    ip = local_ip()
    print("sam 대시보드 PC 중계 서버")
    print("  - PC 주소:  http://%s:%d/data.json" % (ip, args.port))
    print("  - sam 앱: 날짜(제목) 부분을 탭 -> 'PC 중계 주소'에 위 주소 입력")
    print("  - 종료: Ctrl+C")
    server = ThreadingHTTPServer((args.host, args.port), Handler)
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        print("\n종료합니다.")


if __name__ == "__main__":
    main()
