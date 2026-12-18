#!/usr/bin/env python3
"""Local web server for NmcWeather (stdlib only, no dependencies).

Serves the static frontend and proxies /api/rest/* to https://www.nmc.cn/rest/*,
adding the browser User-Agent and Referer headers that NMC requires.

Why a proxy is needed:
- NMC returns an empty payload unless the request carries a browser UA and
  Referer: https://www.nmc.cn/ — both are forbidden headers that browser JS
  cannot set.
- NMC sends no CORS headers, so a cross-origin fetch would be blocked anyway.

Usage:
    python3 web/server.py [--port 8000] [--web-root PATH]
Then open http://localhost:8000/

Default web root: ~/Documents/NmcWeather (where index.html lives).
"""

import argparse
import json
import re
import threading
import urllib.error
import urllib.request
from datetime import datetime, timedelta
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import parse_qs, urlparse

BASE_URL = "https://www.nmc.cn"
UPSTREAM_HEADERS = {
    "User-Agent": (
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 "
        "(KHTML, like Gecko) Chrome/120.0 Safari/537.36"
    ),
    "Referer": BASE_URL + "/",
    "Accept": "application/json",
}
UPSTREAM_TIMEOUT_S = 20

# Only forward NMC REST paths; reject anything else so this is not an open proxy.
ALLOWED_PATH = re.compile(r"^/rest/[A-Za-z0-9_/\-]*(\?[A-Za-z0-9_=&\-]*)?$")

# National precipitation forecast maps: one publish page per forecast day.
PRECIP_PAGES = ["1-day", "2-day", "3-day", "day4", "day5", "day6", "day7"]
PRECIP_IMG_RE = re.compile(r'https://image\.nmc\.cn/product/[^"\'\s<>]*ER24[^"\'\s<>]*')
PRECIP_TTL_S = 600  # maps are reissued a few times a day; 10 min cache keeps refresh responsive
_precip_cache = {"ts": 0.0, "maps": None}
_precip_lock = threading.Lock()


def fetch_precip_maps():
    """Scrape the current main forecast map from each of the 7 publish pages.

    The first ER24 product URL on a page is that day's map. The filename ends
    with YYYYMMDDHH + hours*100 (e.g. 20261215070002400 = issued 07:00, 24 h),
    from which the forecast day's date is derived.
    """
    with _precip_lock:
        now = datetime.now().timestamp()
        if _precip_cache["maps"] is not None and now - _precip_cache["ts"] < PRECIP_TTL_S:
            return _precip_cache["maps"]
        maps = []
        for day, page in enumerate(PRECIP_PAGES, start=1):
            req = urllib.request.Request(
                BASE_URL + "/publish/precipitation/" + page + ".html",
                headers=UPSTREAM_HEADERS,
            )
            with urllib.request.urlopen(req, timeout=UPSTREAM_TIMEOUT_S) as resp:
                html = resp.read().decode("utf-8", "replace")
            m = PRECIP_IMG_RE.search(html)
            if not m:
                continue
            url = m.group(0).split("?")[0]
            date, hours = "", day * 24
            try:
                suffix = url.rsplit("_", 1)[-1].split(".")[0]
                base = datetime.strptime(suffix[:10], "%Y%m%d%H")
                hours = int(suffix[10:]) // 100
                date = (base + timedelta(hours=hours - 24)).strftime("%m-%d")
            except (ValueError, IndexError):
                pass
            maps.append({"day": day, "hours": hours, "date": date, "url": url})
        if not maps:
            raise RuntimeError("no forecast map images found on NMC pages")
        _precip_cache["ts"] = now
        _precip_cache["maps"] = maps
        return maps


class Handler(SimpleHTTPRequestHandler):
    def do_GET(self):
        if self.path == "/api/precip-maps":
            self._precip_maps()
        elif self.path.startswith("/api/precip-img?"):
            self._precip_img()
        elif self.path.startswith("/api/"):
            self._proxy(self.path[len("/api"):])
        else:
            super().do_GET()

    def _precip_maps(self):
        try:
            maps = fetch_precip_maps()
        except Exception as e:
            self._send_json(502, {"error": f"precipitation maps unavailable: {e}"})
            return
        self._send_json(200, {"maps": maps})

    def _precip_img(self):
        """Forward a forecast map image so the page needs no direct internet.

        Strictly whitelisted to NMC ER24 product images — not a general proxy.
        """
        qs = parse_qs(urlparse(self.path).query)
        url = (qs.get("u") or [""])[0]
        if not (
            url.startswith("https://image.nmc.cn/product/")
            and "ER24" in url
            and re.fullmatch(r"https://image\.nmc\.cn/product/[A-Za-z0-9/._\-]+", url)
        ):
            self._send_json(400, {"error": "image url not allowed"})
            return
        req = urllib.request.Request(url, headers=UPSTREAM_HEADERS)
        try:
            with urllib.request.urlopen(req, timeout=UPSTREAM_TIMEOUT_S) as resp:
                body = resp.read()
                ctype = resp.headers.get("Content-Type", "image/jpeg")
        except Exception as e:
            self._send_json(502, {"error": f"image fetch failed: {e}"})
            return
        self.send_response(200)
        self.send_header("Content-Type", ctype)
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Cache-Control", "public, max-age=600")
        self.end_headers()
        self.wfile.write(body)

    # ---- Proxy ---------------------------------------------------------------

    def _proxy(self, path: str):
        if not ALLOWED_PATH.match(path):
            self._send_json(400, {"error": "path not allowed"})
            return
        req = urllib.request.Request(BASE_URL + path, headers=UPSTREAM_HEADERS)
        try:
            with urllib.request.urlopen(req, timeout=UPSTREAM_TIMEOUT_S) as resp:
                body = resp.read()
        except urllib.error.HTTPError as e:
            self._send_json(502, {"error": f"HTTP {e.code} from NMC"})
            return
        except Exception as e:  # network error, timeout, DNS, ...
            self._send_json(502, {"error": f"upstream request failed: {e}"})
            return
        self.send_response(200)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Cache-Control", "no-store")
        self.end_headers()
        self.wfile.write(body)

    def _send_json(self, status: int, obj: dict):
        body = json.dumps(obj, ensure_ascii=False).encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def log_message(self, fmt, *args):
        # Quieter logs: one line per request, no stderr noise for static files.
        print(f"[nmc-web] {self.address_string()} {fmt % args}")


def main():
    parser = argparse.ArgumentParser(description="NmcWeather local web server")
    parser.add_argument("--port", type=int, default=8000)
    parser.add_argument(
        "--web-root",
        type=Path,
        default=Path.home() / "Documents" / "NmcWeather",
        help="directory containing index.html",
    )
    args = parser.parse_args()

    web_root = args.web_root.expanduser().resolve()
    if not (web_root / "index.html").is_file():
        raise SystemExit(f"index.html not found in {web_root} (use --web-root)")

    handler = lambda *a, **kw: Handler(*a, directory=str(web_root), **kw)
    # Bind to loopback only: this is a personal local tool, not a public service.
    server = ThreadingHTTPServer(("127.0.0.1", args.port), handler)
    print(f"[nmc-web] serving {web_root} at http://localhost:{args.port}/")
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        pass


if __name__ == "__main__":
    main()