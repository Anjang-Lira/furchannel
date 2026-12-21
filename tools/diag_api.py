"""
接口探测脚本（只在 CI 里跑）。

本地 curl 拿不到开放平台数据：它背后是别人的站点，裸请求会返回一段 JS 挑战页。
但 CI 里有仓库 Secret，可以换到令牌，于是能直接看到真实响应。

只打印结构信息，不打印令牌本身：
  - 根字段
  - 每条用户对象的全部字段名
  - 疑似头像字段的原值
  - 该图片带站点头 / 裸请求两种方式下的 HTTP 状态
"""

import json
import subprocess
import time

BASE = "https://open-global.vdsentnet.com"


def curl(args):
    r = subprocess.run(["curl", "-sS"] + args, capture_output=True, text=True)
    if r.returncode != 0:
        print("CURL_ERR", r.returncode, (r.stderr or "").strip()[:200])
    return r.stdout


def status(url, referer=None):
    args = ["-o", "/dev/null", "-w", "%{http_code} %{content_type}", "-L", "--max-time", "30",
            "-A", "Mozilla/5.0 (Linux; Android 15) FurchannelWear/diag", url]
    if referer:
        args = ["-H", "Referer: " + referer] + args
    out = subprocess.run(["curl", "-s"] + args, capture_output=True, text=True).stdout
    return out.strip() or "no-response"


def main():
    import os
    app_id = os.environ.get("VDP_APP_ID", "")
    secret = os.environ.get("VDP_APP_SECRET", "")
    print("APP_ID_SET", bool(app_id), "SECRET_SET", bool(secret))
    if not (app_id and secret):
        print("NO_CREDENTIALS")
        return

    # 先确认这台机器能不能连到这个域名，连不上后面全是空
    reach = subprocess.run(
        ["curl", "-sS", "-o", "/dev/null", "-w", "%{http_code} %{remote_ip} %{time_total}",
         "-L", "--max-time", "25",
         "-A", "Mozilla/5.0 (Linux; Android 15) FurchannelWear/diag",
         BASE + "/"], capture_output=True, text=True)
    print("REACH", reach.returncode, (reach.stdout or "").strip(), (reach.stderr or "").strip()[:160])

    body = json.dumps({"appId": app_id, "clientSecret": secret})
    # 网关是 Cloudflare，偶发 5xx（522 上游连接超时）。重试几次，别把偶发当成失败。
    tok_raw = ""
    for attempt in range(1, 6):
        tok_raw = curl(["-X", "POST", BASE + "/api/auth/token",
                        "-w", "\nSTATUS=%{http_code}",
                        "--http1.1", "--max-time", "40",
                        "-H", "Content-Type: application/json",
                        "-H", "Accept: application/json",
                        "-A", "Mozilla/5.0 (Linux; Android 15) FurchannelWear/diag",
                        "-d", body])
        code = tok_raw.rsplit("STATUS=", 1)[-1].strip() if "STATUS=" in tok_raw else "?"
        print("TOKEN_TRY", attempt, "status", code, "len", len(tok_raw))
        if code == "200":
            break
        time.sleep(3)
    # 令牌响应尾部被我们加了 STATUS= 行，剥掉再解析
    tok_body = tok_raw.split("\nSTATUS=")[0].strip()
    try:
        t = json.loads(tok_body)
    except Exception:
        print("TOKEN_JSON_FAIL", tok_raw[:200])
        return
    print("TOKEN_FIELDS", sorted(t.keys()))
    token = t.get("accessToken") or t.get("token") or t.get("apiKey") or ""
    print("TOKEN_OK", bool(token), "LEN", len(token))
    if not token:
        print("TOKEN_BODY", json.dumps(t, ensure_ascii=False)[:300])
        return

    raw = curl([BASE + "/api/proxy/furtv/popular?limit=3", "-H", "X-Api-Key: " + token])
    print("POP_LEN", len(raw))
    try:
        d = json.loads(raw)
    except Exception:
        print("POP_JSON_FAIL", raw[:300])
        return

    print("ROOT", sorted(d.keys()) if isinstance(d, dict) else type(d).__name__)
    users = d.get("users") if isinstance(d, dict) else None
    if not isinstance(users, list):
        for k in ("data", "list", "items", "result"):
            v = d.get(k) if isinstance(d, dict) else None
            if isinstance(v, list):
                users = v
                print("USERS_UNDER", k)
                break
            if isinstance(v, dict) and isinstance(v.get("users"), list):
                users = v["users"]
                print("USERS_UNDER", k + ".users")
                break
    users = users or []
    print("USERS_N", len(users))
    if not users:
        print("POP_BODY", json.dumps(d, ensure_ascii=False)[:500])
        return

    first = users[0]
    print("USER_KEYS", sorted(first.keys()) if isinstance(first, dict) else type(first).__name__)
    if not isinstance(first, dict):
        print("USER_RAW", json.dumps(first, ensure_ascii=False)[:200])
        return

    pics = []
    for k, v in first.items():
        s = json.dumps(v, ensure_ascii=False)
        low = k.lower()
        hit = any(w in low for w in ("avatar", "head", "img", "image", "photo", "pic", "portrait", "icon"))
        if hit or "http" in s or s.startswith('"/'):
            print("FIELD", k, "=", s[:200])
            if hit and isinstance(v, str) and v.strip():
                pics.append(v.strip())

    for p in pics[:3]:
        url = p if p.startswith("http") else ("https://fursuit.tv" + p if p.startswith("/") else "https://fursuit.tv/" + p)
        print("PIC", url[:120])
        print("  WITH_REFERER", status(url, "https://fursuit.tv/"))
        print("  BARE        ", status(url))

    # 详情端点候选：拿头像最可能是这里
    name = first.get("username") or ""
    if name:
        for path in ("/api/proxy/furtv/user/", "/api/proxy/furtv/users/", "/api/proxy/furtv/profile/"):
            out = curl([BASE + path + name, "-H", "X-Api-Key: " + token])
            tag = path.rsplit("/", 2)[-2]
            print("DETAIL", tag, "LEN", len(out), "HEAD", out[:160].replace("\n", " "))
            try:
                dd = json.loads(out)
                u = dd.get("user") or (dd.get("data") or {}).get("user") if isinstance(dd, dict) else None
                if isinstance(u, dict):
                    print("  DETAIL_KEYS", sorted(u.keys()))
                    for k, v in u.items():
                        if any(w in k.lower() for w in ("avatar", "head", "image", "portrait")):
                            print("  DETAIL_FIELD", k, "=", json.dumps(v, ensure_ascii=False)[:160])
            except Exception:
                pass


if __name__ == "__main__":
    main()
