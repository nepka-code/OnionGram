"""
OnionHub — Единый все-в-одном .exe лаунчер для:
  1. Onionresh Emergency Mode (Zero-Knowledge E2EE Relay + WebSockets, порт 8090)
  2. OnionHost Real Bot Runner (реальный запуск Python/Node.js ботов)
  3. Spark.exe (Сайт + Поиск + Telegram-бот + локальный прокси)
  4. Cloudflare Tunnel (https://spark-ai.us.ci -> Сайт + Onionresh + OnionHost)
  5. Веб-панель управления http://127.0.0.1:8090/hub
"""
import asyncio
import atexit
import os
import shutil
import socket
import subprocess
import sys
import threading
import time
import urllib.request
import webbrowser
from pathlib import Path

# Add bundled onionresh-server directory to sys.path
def _bundle_dir() -> Path:
    return Path(getattr(sys, "_MEIPASS", Path(__file__).resolve().parent))

def _exe_dir() -> Path:
    if getattr(sys, "frozen", False):
        return Path(sys.executable).resolve().parent
    return Path(__file__).resolve().parent

BUNDLE = _bundle_dir()
EXE_DIR = _exe_dir()
for _p in (str(BUNDLE), str(EXE_DIR)):
    if _p not in sys.path:
        sys.path.insert(0, _p)

# Force SQLite DB & bot sandboxes to persist in a stable folder on Desktop/dist/onionhub_data
DATA_DIR = Path(r"C:\Users\23\Desktop\dist\onionhub_data")
DATA_DIR.mkdir(parents=True, exist_ok=True)
os.environ.setdefault("ONIONRESH_DB", str(DATA_DIR / "onionresh_relay.db"))
os.environ.setdefault("ONIONHOST_SANDBOXES", str(DATA_DIR / "sandboxes"))
os.environ.setdefault("ONIONRESH_NODE", "RU-SPB")

from fastapi import Request, Response
from fastapi.responses import HTMLResponse
import uvicorn

# Import the real Onionresh + OnionHost FastAPI app
import server as onion_server

app = onion_server.app

SPARK_WEB_PORT = 8097
GATEWAY_PORT = 8090
SPARK_DOMAIN = "spark-ai.us.ci"

_spark_proc = None
_cf_proc = None
_lhr_proc = None
_stop_event = threading.Event()
_status_lock = threading.Lock()
_status = {
    "onionresh": "starting",
    "spark": "starting",
    "tunnel": "starting",
    "tunnel_url": f"https://{SPARK_DOMAIN}",
    "backup_url": "",
    "lan_ip": "127.0.0.1",
}


def get_lan_ip() -> str:
    try:
        s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        s.connect(("8.8.8.8", 80))
        ip = s.getsockname()[0]
        s.close()
        return ip
    except Exception:
        return "127.0.0.1"


def port_open(host: str, port: int, timeout: float = 0.6) -> bool:
    try:
        with socket.create_connection((host, port), timeout=timeout):
            return True
    except Exception:
        return False


def find_spark_exe() -> Path | None:
    candidates = [
        EXE_DIR / "Spark.exe",
        EXE_DIR / "dist" / "Spark.exe",
        Path(r"C:\Users\23\Desktop\dist\Spark.exe"),
        Path(r"C:\Users\23\Desktop\Spark.exe"),
    ]
    for c in candidates:
        if c.exists():
            return c
    return None


def find_cloudflared_exe() -> Path | None:
    candidates = [
        EXE_DIR / "cloudflared.exe",
        Path(r"C:\Users\23\Desktop\dist\cloudflared\cloudflared.exe"),
        Path(r"C:\Users\23\Desktop\tdata\data\cloudflared.exe"),
        Path(r"C:\Users\23\Desktop\cloudflared.exe"),
        BUNDLE / "cloudflared.exe",
    ]
    for c in candidates:
        if c.exists():
            return c
    found = shutil.which("cloudflared")
    return Path(found) if found else None


def find_cf_creds_dir() -> Path | None:
    candidates = [
        Path(r"C:\Users\23\Desktop\dist\cloudflared"),
        EXE_DIR / "cloudflared",
        Path(r"C:\Users\23\Desktop\tdata\data\cloudflared"),
    ]
    for d in candidates:
        if d.exists() and list(d.glob("*.json")):
            return d
    return None


def start_spark_worker():
    global _spark_proc
    spark_exe = find_spark_exe()
    if not spark_exe:
        _status["spark"] = "Spark.exe не найден"
        print("[OnionHub] Внимание: Spark.exe не найден!", flush=True)
        return

    # If Spark is already running on 8099 (previous session), use it directly!
    if port_open("127.0.0.1", 8099):
        _status["spark"] = "online (8099)"
        print("[OnionHub] Spark уже запущен на порту 8099.", flush=True)
        return

    env = os.environ.copy()
    env["SPARK_NO_BROWSER"] = "1"
    env["PAY_WEB_PORT"] = str(SPARK_WEB_PORT)
    env["PAY_BASE_URL"] = f"https://{SPARK_DOMAIN}"

    print(f"[OnionHub] Запуск Spark.exe ({spark_exe}) на порту {SPARK_WEB_PORT}...", flush=True)
    _spark_proc = subprocess.Popen(
        [str(spark_exe)],
        cwd=str(spark_exe.parent),
        env=env,
        creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0),
    )

    for _ in range(45):
        if _stop_event.is_set():
            return
        if port_open("127.0.0.1", SPARK_WEB_PORT):
            _status["spark"] = f"online ({SPARK_WEB_PORT})"
            print(f"[OnionHub] Spark (сайт + бот + поиск) запущен на 127.0.0.1:{SPARK_WEB_PORT}!", flush=True)
            return
        if port_open("127.0.0.1", 8099):
            _status["spark"] = "online (8099)"
            print("[OnionHub] Spark запущен на 127.0.0.1:8099!", flush=True)
            return
        time.sleep(0.7)

    _status["spark"] = "запускается..."


def _write_unified_cf_config(creds_dir: Path) -> Path:
    creds = sorted(creds_dir.glob("*.json"))[0]
    import json
    info = json.loads(creds.read_text(encoding="utf-8"))
    tunnel_id = str(info.get("TunnelID") or creds.stem)
    cfg_path = creds_dir / "onionhub_tunnel.yml"
    cfg_path.write_text(
        f"tunnel: {tunnel_id}\n"
        f"credentials-file: {str(creds).replace(chr(92), '/')}\n\n"
        f"ingress:\n"
        f"  - hostname: {SPARK_DOMAIN}\n"
        f"    service: http://127.0.0.1:{GATEWAY_PORT}\n"
        f"  - service: http_status:404\n",
        encoding="utf-8",
    )
    return cfg_path


def start_cloudflared_watchdog():
    global _cf_proc
    cf_exe = find_cloudflared_exe()
    creds_dir = find_cf_creds_dir()
    if not cf_exe or not creds_dir:
        _status["tunnel"] = "cloudflared/ключи не найдены"
        print("[OnionHub] cloudflared.exe или JSON-ключи не найдены.", flush=True)
        return

    # Give Spark a few seconds to start, then take over Cloudflare Tunnel cleanly
    time.sleep(3.5)

    # Stop any stale cloudflared.exe spawned by Spark with default QUIC so there is no conflict
    try:
        subprocess.run(
            ["taskkill", "/F", "/IM", "cloudflared.exe"],
            stdout=subprocess.DEVNULL,
            stderr=subprocess.DEVNULL,
        )
    except Exception:
        pass

    cfg_path = _write_unified_cf_config(creds_dir)
    env = os.environ.copy()
    for k in ("HTTPS_PROXY", "HTTP_PROXY", "ALL_PROXY", "https_proxy", "http_proxy", "all_proxy"):
        env.pop(k, None)
    env["NO_PROXY"] = "*"

    # Periodically kill any duplicate cloudflared.exe spawned by Spark pointing to runtime.yml
    def _kill_spark_cf_loop():
        while not _stop_event.is_set():
            try:
                subprocess.run(
                    [
                        "powershell", "-NoProfile", "-Command",
                        "Get-CimInstance Win32_Process -Filter \"Name='cloudflared.exe'\" | "
                        "Where-Object { $_.CommandLine -match 'runtime\\.yml' } | "
                        "ForEach-Object { Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue }",
                    ],
                    stdout=subprocess.DEVNULL,
                    stderr=subprocess.DEVNULL,
                    creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0),
                )
            except Exception:
                pass
            time.sleep(5)

    threading.Thread(target=_kill_spark_cf_loop, daemon=True, name="KillDupCF").start()

    protocols = ["http2", "quic"]
    idx = 0

    while not _stop_event.is_set():
        proto = protocols[idx % len(protocols)]
        idx += 1
        _status["tunnel"] = f"подключение ({proto})..."
        print(f"[OnionHub] Запуск Cloudflare Tunnel ({SPARK_DOMAIN} -> 127.0.0.1:{GATEWAY_PORT}, proto={proto})...", flush=True)
        cmd = [
            str(cf_exe),
            "tunnel",
            "--no-autoupdate",
            "--protocol",
            proto,
            "--edge-ip-version",
            "4",
            "--config",
            str(cfg_path),
            "run",
            "--dns-resolver-addrs",
            "1.1.1.1:53",
        ]
        try:
            _cf_proc = subprocess.Popen(
                cmd,
                env=env,
                stdout=subprocess.PIPE,
                stderr=subprocess.STDOUT,
                creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0),
            )
            for raw in iter(_cf_proc.stdout.readline, b""):
                if _stop_event.is_set():
                    break
                line = raw.decode("utf-8", "replace").strip()
                if "Registered tunnel connection" in line:
                    _status["tunnel"] = f"online ({proto})"
                    print(f"[OnionHub] Cloudflare Tunnel ПОДКЛЮЧЁН: https://{SPARK_DOMAIN}", flush=True)
                elif "ERR" in line and "connection with edge closed" in line:
                    _status["tunnel"] = "переподключение..."
            _cf_proc.wait()
        except Exception as e:
            _status["tunnel"] = f"ошибка: {e}"
            print(f"[OnionHub] Ошибка cloudflared: {e}", flush=True)

        if not _stop_event.is_set():
            time.sleep(3)


def start_lhr_backup_tunnel():
    """Instant public HTTPS tunnel (serveo.net primary -> localhost.run fallback). Connects in ~2s!"""
    global _lhr_proc
    ssh_exe = shutil.which("ssh") or r"C:\Windows\System32\OpenSSH\ssh.exe"
    if not os.path.exists(ssh_exe):
        return
    import re
    url_re = re.compile(r"https://[a-zA-Z0-9._-]+\.(?:serveousercontent\.com|serveo\.net|lhr\.life)")
    providers = [
        ("serveo.net", ["-R", f"80:127.0.0.1:{GATEWAY_PORT}", "serveo.net"]),
        ("localhost.run", ["-R", f"80:127.0.0.1:{GATEWAY_PORT}", "nokey@localhost.run"]),
    ]
    idx = 0
    while not _stop_event.is_set():
        name, extra = providers[idx % len(providers)]
        idx += 1
        try:
            _lhr_proc = subprocess.Popen(
                [
                    ssh_exe,
                    "-T",
                    "-o", "StrictHostKeyChecking=no",
                    "-o", "UserKnownHostsFile=NUL",
                    "-o", "ConnectTimeout=8",
                    "-o", "ServerAliveInterval=20",
                    "-o", "ServerAliveCountMax=3",
                    "-o", "ExitOnForwardFailure=yes",
                ] + extra,
                stdin=subprocess.DEVNULL,
                stdout=subprocess.PIPE,
                stderr=subprocess.STDOUT,
                creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0),
            )
            for raw in iter(_lhr_proc.stdout.readline, b""):
                if _stop_event.is_set():
                    break
                line = raw.decode("utf-8", "replace").strip()
                m = url_re.search(line)
                if m:
                    u = m.group(0)
                    if _status.get("backup_url") != u:
                        _status["backup_url"] = u
                        print(f"[OnionHub] Мгновенный HTTPS-туннель ({name}): {u}", flush=True)
            _lhr_proc.wait()
        except Exception:
            pass
        if not _stop_event.is_set():
            time.sleep(2)


def _active_spark_port() -> int:
    if port_open("127.0.0.1", SPARK_WEB_PORT, 0.25):
        return SPARK_WEB_PORT
    if port_open("127.0.0.1", 8099, 0.25):
        return 8099
    return SPARK_WEB_PORT


@app.get("/hub", response_class=HTMLResponse)
async def hub_dashboard():
    lan = _status["lan_ip"]
    return f"""<!DOCTYPE html>
<html lang="ru">
<head>
<meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>OnionHub Control Center</title>
<style>
  body{{margin:0;font-family:Inter,Segoe UI,sans-serif;background:#0e1015;color:#eef2f7;display:flex;justify-content:center;padding:32px 16px}}
  .wrap{{width:100%;max-width:680px}}
  h1{{margin:0 0 6px;font-size:26px}}
  .sub{{color:#8e96a5;margin-bottom:24px;font-size:14px}}
  .card{{background:#171a22;border:1px solid #262b38;border-radius:18px;padding:18px 20px;margin-bottom:14px}}
  .row{{display:flex;justify-content:space-between;align-items:center;padding:8px 0;border-bottom:1px solid #232836}}
  .row:last-child{{border:none}}
  .badge{{padding:4px 10px;border-radius:999px;font-size:12px;font-weight:600;background:#1e3a2f;color:#34d399}}
  .badge.warn{{background:#3b2d18;color:#fbbf24}}
  .btns{{display:flex;gap:10px;flex-wrap:wrap;margin-top:14px}}
  a.btn,button.btn{{background:#3a82c4;color:#fff;border:none;padding:10px 16px;border-radius:12px;text-decoration:none;font-weight:600;cursor:pointer;font-size:13px}}
  a.btn.sec,button.btn.sec{{background:#242936;color:#d6dce8}}
  code{{background:#0d0f14;padding:3px 7px;border-radius:6px;color:#7dd3fc}}
</style>
</head>
<body>
<div class="wrap">
  <h1>OnionHub — Единый центр управления</h1>
  <div class="sub">Всё запущено из одного .exe: Onionresh E2EE + OnionHost + Spark Бот/Сайт + Cloudflare Tunnel</div>
  <div class="card" id="st">Загрузка статуса...</div>
  <div class="card">
    <div style="font-weight:600;margin-bottom:8px">Адреса для OnionGram на телефоне:</div>
    <div class="row"><span>Через интернет (Cloudflare)</span><code>https://{SPARK_DOMAIN}</code></div>
    <div class="row"><span>Мгновенный HTTPS (4G+ работает сразу)</span><span><code id="burl">запуск...</code> <button class="btn" style="padding:5px 10px;margin-left:6px" onclick="navigator.clipboard.writeText(document.getElementById('burl').textContent)">Копировать</button></span></div>
    <div class="row"><span>По домашнему Wi-Fi (LAN)</span><code>http://{lan}:{GATEWAY_PORT}</code></div>
    <div class="btns">
      <a class="btn" href="/" target="_blank">Открыть сайт Spark</a>
      <a class="btn sec" href="/api/v1/health" target="_blank">Проверить Onionresh API</a>
      <button class="btn sec" onclick="fetch('/hub/restart_tunnel',{{method:'POST'}}).then(()=>setTimeout(load,1500))">Перезапустить туннель</button>
    </div>
  </div>
</div>
<script>
async function load(){{
  const r = await fetch('/hub/status').then(x=>x.json());
  const b = (v)=>`<span class="badge ${{String(v).includes('online')?'':'warn'}}">${{v}}</span>`;
  document.getElementById('st').innerHTML = `
    <div class="row"><span>Onionresh Emergency Relay (E2EE + WS)</span>${{b(r.onionresh)}}</div>
    <div class="row"><span>Spark (Сайт + Telegram-бот + Поиск)</span>${{b(r.spark)}}</div>
    <div class="row"><span>Cloudflare Tunnel (${{r.tunnel_url}})</span>${{b(r.tunnel)}}</div>
    <div class="row"><span>Мгновенный HTTPS (4G+ резерв)</span>${{b(r.backup_url ? 'online' : 'подключение...')}}</div>
    <div class="row"><span>Пользователей онлайн в Onionresh</span><code>${{r.online_users}}</code></div>
  `;
  document.getElementById('burl').textContent = r.backup_url || 'подключение...';
}}
load(); setInterval(load, 3000);
</script>
</body></html>"""


@app.get("/hub/status")
async def hub_status():
    return {
        **_status,
        "online_users": len(onion_server.active_ws),
        "running_bots": len(onion_server.running_bots),
    }


@app.post("/hub/restart_tunnel")
async def hub_restart_tunnel():
    if _cf_proc and _cf_proc.poll() is None:
        _cf_proc.terminate()
    return {"ok": True}


# Reverse-proxy all non-Onionresh paths to Spark web server so https://spark-ai.us.ci/ serves Spark site!
@app.api_route("/{full_path:path}", methods=["GET", "POST", "PUT", "DELETE", "PATCH", "OPTIONS"])
async def proxy_to_spark(full_path: str, request: Request):
    spark_port = _active_spark_port()
    qs = f"?{request.url.query}" if request.url.query else ""
    target = f"http://127.0.0.1:{spark_port}/{full_path}{qs}"
    body = await request.body()
    headers = {
        k: v for k, v in request.headers.items()
        if k.lower() not in ("host", "content-length", "connection", "accept-encoding")
    }

    def _do_req():
        req = urllib.request.Request(target, data=(body if body else None), headers=headers, method=request.method)
        try:
            with urllib.request.urlopen(req, timeout=20) as resp:
                return resp.status, resp.read(), resp.headers.get("Content-Type", "text/html; charset=utf-8")
        except urllib.error.HTTPError as he:
            return he.code, he.read(), he.headers.get("Content-Type", "text/html; charset=utf-8")

    try:
        code, data, ctype = await asyncio.get_event_loop().run_in_executor(None, _do_req)
        return Response(content=data, status_code=code, media_type=ctype)
    except Exception:
        return HTMLResponse(
            "<h2>Spark запускается...</h2><p>Обновите страницу через пару секунд или откройте <a href='/hub'>панель OnionHub</a>.</p>",
            status_code=503,
        )


def cleanup():
    _stop_event.set()
    for p in (_lhr_proc, _cf_proc, _spark_proc):
        if p and p.poll() is None:
            try:
                p.terminate()
            except Exception:
                pass


atexit.register(cleanup)


def main():
    _status["lan_ip"] = get_lan_ip()
    print("=" * 64, flush=True)
    print("  ONIONHUB — Единый запуск (Onionresh + OnionHost + Spark + CF)", flush=True)
    print(f"  Панель управления : http://127.0.0.1:{GATEWAY_PORT}/hub", flush=True)
    print(f"  Локальный LAN     : http://{_status['lan_ip']}:{GATEWAY_PORT}", flush=True)
    print(f"  Публичный домен   : https://{SPARK_DOMAIN}", flush=True)
    print("=" * 64, flush=True)

    # Free port 8090 if an old standalone server.py is holding it
    if port_open("127.0.0.1", GATEWAY_PORT):
        print(f"[OnionHub] Порт {GATEWAY_PORT} занят старым процессом, освобождаем...", flush=True)
        try:
            # Find PID listening on 8090 and terminate cleanly
            out = subprocess.check_output(
                ["powershell", "-NoProfile", "-Command",
                 f"(Get-NetTCPConnection -LocalPort {GATEWAY_PORT} -State Listen -ErrorAction SilentlyContinue).OwningProcess"],
                text=True,
            ).strip()
            for pid_str in out.splitlines():
                pid_str = pid_str.strip()
                if pid_str.isdigit() and int(pid_str) != os.getpid():
                    subprocess.run(["taskkill", "/F", "/PID", pid_str], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
            time.sleep(0.8)
        except Exception:
            pass

    _status["onionresh"] = f"online ({GATEWAY_PORT})"

    threading.Thread(target=start_spark_worker, daemon=True, name="SparkWorker").start()
    threading.Thread(target=start_cloudflared_watchdog, daemon=True, name="CFWatchdog").start()
    threading.Thread(target=start_lhr_backup_tunnel, daemon=True, name="LhrTunnel").start()

    def _open_dash():
        time.sleep(2.2)
        try:
            webbrowser.open(f"http://127.0.0.1:{GATEWAY_PORT}/hub")
        except Exception:
            pass

    threading.Thread(target=_open_dash, daemon=True).start()

    # Also listen on 127.0.0.1:8099 so remotely-managed Cloudflare Tunnel rules (spark-ai.us.ci -> 8099)
    # route ALL traffic (Onionresh /api/v1, OnionHost /api/host, /hub, and proxied Spark site /) cleanly!
    def _run_cf_port_8099():
        try:
            uvicorn.run(app, host="127.0.0.1", port=8099, log_level="warning")
        except Exception as e:
            print(f"[OnionHub] Порт 8099 занят: {e}", flush=True)

    threading.Thread(target=_run_cf_port_8099, daemon=True, name="Uvicorn8099").start()

    uvicorn.run(app, host="0.0.0.0", port=GATEWAY_PORT, log_level="warning")


if __name__ == "__main__":
    main()
