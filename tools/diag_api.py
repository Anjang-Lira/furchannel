"""
接口探测（只在 CI 里跑）。

本地 curl 拿不到开放平台数据：网关是 Cloudflare，偶发 522，而且裸请求会被反爬挡住。
CI 里有仓库 Secret，能换到令牌，于是直接看真实响应。

只打印结构，不打印令牌：
  - 热门列表每条对象的字段（已知：没有任何头像字段）
  - /users/{name} 详情里每个字段的值（找头像到底藏在哪）
  - 找到的图片地址在「带站点头 / 裸请求」两种方式下的状态
"""

import json
import os
import subprocess
import time

BASE = "https://open-global.vdsentnet.com"
UA = "Mozilla/5.0 (Linux; Android 15) FurchannelWear/diag"


def curl(args):
    r = subprocess.run(["curl", "-sS"] + args, capture_output=True, text=True)
    if r.returncode != 0:
        print("CURL_ERR", r.returncode, (r.stderr or "").strip()[:160])
    return r.stdout


def status(url, referer=None):
    args = ["-o", "/dev/null", "-w", "%{http_code} %{content_type} %{size_download}",
            "-L", "--max-time", "30", "-A", UA]
    if referer:
        args = ["-H", "Referer: " + referer] + args
    out = subprocess.run(["curl", "-s"] + args + [url], capture_output=True, text=True).stdout
    return out.strip() or "no-response"


def dump(obj, tag, depth=0):
    """把一层对象的字段全打出来，值截断 220"""
    if not isinstance(obj, dict):
        print(tag, json.dumps(obj, ensure_ascii=False)[:220])
        return
    for k, v in obj.items():
        s = json.dumps(v, ensure_ascii=False)
        print(tag, k, "=", s[:220])


def token():
    app_id = os.environ.get("VDP_APP_ID", "")
    secret = os.environ.get("VDP_APP_SECRET", "")
    print("APP_ID_SET", bool(app_id), "SECRET_SET", bool(secret))
    if not (app_id and secret):
        return ""
    body = json.dumps({"appId": app_id, "clientSecret": secret})
    for attempt in range(1, 7):
        raw = curl(["-X", "POST", BASE + "/api/auth/token", "-w", "\nSTATUS=%{http_code}",
                    "--http1.1", "--max-time", "40", "-H", "Content-Type: application/json",
                    "-H", "Accept: application/json", "-A", UA, "-d", body])
        code = raw.rsplit("STATUS=", 1)[-1].strip() if "STATUS=" in raw else "?"
        print("TOKEN_TRY", attempt, "status", code)
        if code == "200":
            d = json.loads(raw.split("\nSTATUS=")[0])
            t = d.get("accessToken") or d.get("token") or d.get("apiKey") or ""
            print("TOKEN_OK", bool(t), "LEN", len(t))
            return t
        time.sleep(3)
    return ""


def main():
    t = token()
    if not t:
        return
    hdr = ["-H", "X-Api-Key: " + t, "-A", UA, "-H", "Accept: application/json"]

    raw = curl([BASE + "/api/proxy/furtv/popular?limit=2"] + hdr)
    d = json.loads(raw)
    users = d.get("users") or []
    print("POP_N", len(users))
    if users:
        print("POP_ITEM_KEYS", sorted(users[0].keys()))

    name = (users[0].get("username") if users else "") or ""
    if not name:
        return
    print("TARGET", name)

    raw2 = curl([BASE + "/api/proxy/furtv/users/" + name] + hdr)
    d2 = json.loads(raw2)
    u = d2.get("user") or {}
    print("DETAIL_FIELDS")
    dump(u, "  U")

    ch = (u.get("characters") or [{}])[0]
    print("CHARACTER0_FIELDS")
    dump(ch, "  C")

    fi = (u.get("fursuit_images") or [{}])[0]
    print("FURSUIT_IMAGE0_FIELDS")
    dump(fi, "  I")

    # 找一切像图片地址的字符串，实测能不能取
    found = []

    def walk(o, path=""):
        if isinstance(o, dict):
            for k, v in o.items():
                walk(v, path + "." + k)
        elif isinstance(o, list):
            for i, v in enumerate(o[:3]):
                walk(v, path + "[" + str(i) + "]")
        elif isinstance(o, str):
            low = path.lower()
            pic = any(w in low for w in ("avatar", "head", "image", "img", "photo", "pic", "thumb", "banner", "portrait", "icon"))
            if (pic or o.startswith("http") or o.startswith("/")) and len(o) < 300 and ("." in o):
                found.append((path, o))

    walk(u)
    seen = set()
    for path, val in found[:8]:
        if val in seen:
            continue
        seen.add(val)
        url = val if val.startswith("http") else ("https://fursuit.tv" + val if val.startswith("/") else None)
        if not url:
            continue
        print("PIC", path, url[:110])
        print("  WITH_REFERER", status(url, "https://fursuit.tv/"))
        print("  BARE        ", status(url))


if __name__ == "__main__":
    main()
