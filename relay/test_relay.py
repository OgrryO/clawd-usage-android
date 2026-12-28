import json
import sys
import tempfile
import unittest
from pathlib import Path
from dot_usage_relay import normalize, read_codex, make_handler
from http.server import ThreadingHTTPServer
import threading
import urllib.request
import urllib.error

class Tests(unittest.TestCase):
    def test_map_swapped(self):
        r=normalize({"rateLimits":{"planType":"plus","primary":{"usedPercent":73,"windowDurationMins":10080,"resetsAt":1700000000},"secondary":{"usedPercent":20,"windowDurationMins":300,"resetsAt":1700000000},"accountId":"private","email":"a@b.c"}},123)
        self.assertEqual({w["duration_minutes"]:w["used_percent"] for w in r["windows"]},{10080:73,300:20})
        self.assertNotIn("private",json.dumps(r))
        self.assertNotIn("a@b.c",json.dumps(r))
    def test_week_only(self):
        r=normalize({"rateLimits":{"primary":{"usedPercent":0,"windowDurationMins":10080,"resetsAt":None}}})
        self.assertEqual(len(r["windows"]),1); self.assertIsNone(r["windows"][0]["resets_at"])
    def test_missing_is_not_zero(self):
        with self.assertRaises(ValueError): normalize({"rateLimits":{"primary":{"windowDurationMins":300}}})
    def test_rpc(self):
        with tempfile.TemporaryDirectory() as d:
            f=Path(d)/"fake.py"
            f.write_text("""import json,sys
for line in sys.stdin:
 m=json.loads(line)
 if m['method']=='initialize': print(json.dumps({'id':m['id'],'result':{}}),flush=True)
 elif m['method']=='account/rateLimits/read':
  print(json.dumps({'id':m['id'],'result':{'rateLimits':{'primary':{'usedPercent':48,'windowDurationMins':300}}}}),flush=True)
 elif m['method']!='initialized': raise RuntimeError('unexpected RPC '+m['method'])
""")
            self.assertEqual(read_codex((sys.executable,str(f)),5)["windows"][0]["used_percent"],48)
    def test_auth(self):
        key="x"*40
        class Cache:
            def get(self): return {"windows":[{"used_percent":42}]}
        srv=ThreadingHTTPServer(("127.0.0.1",0),make_handler(key,Cache()))
        t=threading.Thread(target=srv.serve_forever,daemon=True);t.start()
        url="http://127.0.0.1:"+str(srv.server_address[1])+"/usage"
        try:
            with self.assertRaises(urllib.error.HTTPError) as e: urllib.request.urlopen(url,timeout=2)
            self.assertEqual(e.exception.code,401)
            req=urllib.request.Request(url,headers={"Authorization":"Bearer "+key})
            with urllib.request.urlopen(req,timeout=2) as r: self.assertEqual(json.load(r)["windows"][0]["used_percent"],42)
        finally: srv.shutdown(); srv.server_close();t.join()

if __name__=="__main__": unittest.main()
