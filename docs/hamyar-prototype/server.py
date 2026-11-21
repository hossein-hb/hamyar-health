"""Tiny demo server: serves index.html and POST /api/parse (B2-12 + B2-13 demo).
Run: python server.py  ->  http://localhost:8000  (use Chrome/Edge for voice)
"""
import json
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from reminder_parser import parse_reminder

PAGE = Path(__file__).with_name("index.html").read_bytes()


class H(BaseHTTPRequestHandler):
    def _send(self, code, body, ctype):
        self.send_response(code)
        self.send_header("Content-Type", ctype)
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self):
        self._send(200, PAGE, "text/html; charset=utf-8")

    def do_POST(self):
        if self.path != "/api/parse":
            return self._send(404, b"{}", "application/json")
        n = int(self.headers.get("Content-Length", 0))
        text = json.loads(self.rfile.read(n) or b"{}").get("text", "").strip()
        if not text:
            return self._send(400, b'{"error":"empty text"}', "application/json")
        out = json.dumps(parse_reminder(text), ensure_ascii=False).encode()
        self._send(200, out, "application/json; charset=utf-8")


if __name__ == "__main__":
    print("http://localhost:8000")
    ThreadingHTTPServer(("", 8000), H).serve_forever()
