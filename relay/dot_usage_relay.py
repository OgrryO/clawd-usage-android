#!/usr/bin/env python3
"""Read only Codex account quota and serve a redacted snapshot on loopback.
No inference requests, no auth.json reads; Codex handles its own login.
Expose through a private, authenticated HTTPS reverse proxy, not plain HTTP.
"""
import argparse
import hmac
import json
import os
import queue
import secrets
import subprocess
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

def normalize(result, now_ms=None):
    if not isinstance(result, dict):
        raise ValueError("invalid result")
    windows = []
    main = result.get("rateLimits")
    by_id = result.get("rateLimitsByLimitId") or {}
    snapshots = []
    if isinstance(by_id, dict):
        snapshots.extend((str(k), v) for k, v in by_id.items() if isinstance(v, dict))
    if isinstance(main, dict) and not any(k == "codex" for k, _ in snapshots):
        snapshots.insert(0, ("codex", main))
    seen = set()
    plan = None
    for name, snap in snapshots:
        if name == "codex":
            plan = snap.get("planType")
        for slot in ("primary", "secondary"):
            w = snap.get(slot)
            if not isinstance(w, dict):
                continue
            p, d, reset = w.get("usedPercent"), w.get("windowDurationMins"), w.get("resetsAt")
            if type(p) not in (int, float) or not 0 <= p <= 100 or type(d) is not int or d <= 0:
                continue
            if type(reset) is not int or not 0 < reset < 10_000_000_000:
                reset = None
            if (name, d) not in seen:
                windows.append({"name": name, "used_percent": round(p), "duration_minutes": d, "resets_at": reset})
                seen.add((name, d))
    if not windows:
        raise ValueError("no rate-limit windows supplied")
    return {"at_ms": now_ms if now_ms is not None else int(time.time()*1000),
            "plan": plan if isinstance(plan,str) else None, "windows": windows}

def read_codex(command=("codex", "app-server", "--listen", "stdio://"), timeout=25):
    """One bounded JSON-RPC session. Only account/rateLimits/read is requested."""
    p = subprocess.Popen(command, stdin=subprocess.PIPE, stdout=subprocess.PIPE,
                         stderr=subprocess.DEVNULL, text=True, bufsize=1)
    q = queue.Queue()
    def reader():
        try:
            for line in p.stdout:
                try: q.put(json.loads(line))
                except (ValueError,TypeError): continue
        finally: q.put(None)
    t = threading.Thread(target=reader, daemon=True); t.start()
    deadline = time.monotonic() + timeout
    def send(msg):
        p.stdin.write(json.dumps(msg, separators=(",",":"))+"\n"); p.stdin.flush()
    def wait_id(request_id):
        while True:
            left = deadline - time.monotonic()
            if left <= 0: raise TimeoutError("Codex did not return quota")
            try: response = q.get(timeout=left)
            except queue.Empty: raise TimeoutError("Codex did not return quota") from None
            if response is None: raise RuntimeError("Codex stopped")
            if isinstance(response,dict) and response.get("id") == request_id:
                if "error" in response: raise RuntimeError("Codex quota unavailable")
                return response.get("result")
    try:
        send({"id":1,"method":"initialize","params":{"clientInfo":{"name":"dot-usage-relay","version":"0.1.0"}}})
        wait_id(1)
        send({"method":"initialized"})
        send({"id":2,"method":"account/rateLimits/read"})
        return normalize(wait_id(2))
    finally:
        try: p.stdin.close()
        except OSError: pass
        try: p.wait(timeout=2)
        except subprocess.TimeoutExpired:
            p.terminate()
            try: p.wait(timeout=2)
            except subprocess.TimeoutExpired: p.kill(); p.wait()
        p.stdout.close()

class CachedQuota:
    def __init__(self, min_interval=60):
        self.lock=threading.Lock(); self.result=None; self.min_interval=min_interval
        self.last_attempt=0.; self.failed=False
    def get(self):
        with self.lock:
            now=time.monotonic()
            if self.last_attempt and now-self.last_attempt<self.min_interval:
                if self.failed: raise RuntimeError("quota unavailable")
                return self.result
            self.last_attempt=now
            try:
                self.result=read_codex(); self.failed=False
                return self.result
            except Exception:
                self.failed=True; raise

def make_handler(key, cache):
    class Handler(BaseHTTPRequestHandler):
        def log_message(self, fmt, *args): pass # don't log URLs, keys, or payloads
        def respond(self, code, payload):
            data=json.dumps(payload,separators=(",",":")).encode()
            self.send_response(code)
            self.send_header("Content-Type","application/json")
            self.send_header("Cache-Control","no-store")
            self.send_header("Content-Length",str(len(data))); self.end_headers(); self.wfile.write(data)
        def do_GET(self):
            if self.path!="/usage": return self.respond(404,{"error":"not found"})
            token=self.headers.get("Authorization","")
            if not hmac.compare_digest(token.encode(), ("Bearer "+key).encode()):
                return self.respond(401,{"error":"unauthorized"})
            try: self.respond(200,cache.get())
            except Exception: self.respond(503,{"error":"quota unavailable"})
    return Handler

def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--port",type=int,default=8751)
    parser.add_argument("--new-key",action="store_true",help="Generate a dedicated relay key, not an OpenAI token")
    args=parser.parse_args()
    if args.new_key:
        print(secrets.token_urlsafe(32)); return
    key=os.environ.get("DOT_USAGE_RELAY_KEY","")
    if len(key)<32: parser.error("Set DOT_USAGE_RELAY_KEY to a dedicated random key (at least 32 characters)")
    server=ThreadingHTTPServer(("127.0.0.1",args.port),make_handler(key,CachedQuota()))
    print("Serving only on 127.0.0.1; use an HTTPS reverse proxy on your own secure network.",flush=True)
    server.serve_forever()

if __name__=="__main__": main()
