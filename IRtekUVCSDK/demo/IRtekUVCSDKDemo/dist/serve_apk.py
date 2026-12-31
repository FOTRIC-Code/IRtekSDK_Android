"""Serve the demo APK. Large writes plus Range so a phone can resume."""
import os
import re
import socket
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

PORT = 8765
APK_NAME = "IRtekUVCSDKDemo.apk"
ROOT = os.path.dirname(os.path.abspath(__file__))
APK_PATH = os.path.join(ROOT, APK_NAME)
RANGE_RE = re.compile(r"bytes=(\d*)-(\d*)$")


class Handler(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def setup(self):
        super().setup()
        self.request.setsockopt(socket.IPPROTO_TCP, socket.TCP_NODELAY, 1)
        self.request.setsockopt(socket.SOL_SOCKET, socket.SO_SNDBUF, 4 * 1024 * 1024)

    def do_HEAD(self):
        self._serve(include_body=False)

    def do_GET(self):
        self._serve(include_body=True)

    def _serve(self, include_body):
        path = self.path.split("?", 1)[0].split("#", 1)[0]
        if path not in ("/" + APK_NAME,):
            self._send_text(404, b"not found\n", include_body)
            return
        if not os.path.isfile(APK_PATH):
            self._send_text(404, b"apk missing\n", include_body)
            return

        size = os.path.getsize(APK_PATH)
        start, end, status = 0, size - 1, 200
        range_header = self.headers.get("Range")
        if range_header:
            parsed = self._parse_range(range_header.strip(), size)
            if parsed is None:
                self.close_connection = True
                self.send_response(416)
                self.send_header("Content-Range", f"bytes */{size}")
                self.send_header("Content-Length", "0")
                self.send_header("Connection", "close")
                self.end_headers()
                return
            start, end = parsed
            status = 206

        length = end - start + 1
        self.close_connection = True
        self.send_response(status)
        self.send_header("Content-Type", "application/vnd.android.package-archive")
        self.send_header(
            "Content-Disposition",
            f'attachment; filename="{APK_NAME}"',
        )
        self.send_header("Accept-Ranges", "bytes")
        self.send_header("Content-Length", str(length))
        self.send_header("Cache-Control", "no-store")
        self.send_header("Connection", "close")
        if status == 206:
            self.send_header("Content-Range", f"bytes {start}-{end}/{size}")
        self.end_headers()
        if not include_body:
            return

        started = time.perf_counter()
        sent = self._send_file(start, length)
        elapsed = max(time.perf_counter() - started, 1e-6)
        self.log_message(
            "sent %d/%d bytes in %.2fs (%.1f MB/s) ua=%s",
            sent,
            length,
            elapsed,
            sent / elapsed / (1024 * 1024),
            self.headers.get("User-Agent", "-"),
        )

    def _parse_range(self, header, size):
        match = RANGE_RE.match(header)
        if not match or size <= 0:
            return None
        start_text, end_text = match.group(1), match.group(2)
        if start_text == "" and end_text == "":
            return None
        if start_text == "":
            suffix = int(end_text)
            if suffix <= 0:
                return None
            return max(0, size - suffix), size - 1
        start = int(start_text)
        end = int(end_text) if end_text else size - 1
        if start < 0 or start >= size or start > end:
            return None
        return start, min(end, size - 1)

    def _send_text(self, status, body, include_body):
        self.close_connection = True
        self.send_response(status)
        self.send_header("Content-Type", "text/plain")
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Connection", "close")
        self.end_headers()
        if include_body:
            self.wfile.write(body)

    def _send_file(self, start, length):
        self.wfile.flush()
        sent = 0
        try:
            with open(APK_PATH, "rb") as apk:
                apk.seek(start)
                remaining = length
                while remaining > 0:
                    chunk = apk.read(min(1024 * 1024, remaining))
                    if not chunk:
                        break
                    self.connection.sendall(chunk)
                    sent += len(chunk)
                    remaining -= len(chunk)
        except (ConnectionResetError, ConnectionAbortedError, BrokenPipeError):
            pass
        return sent


if __name__ == "__main__":
    ThreadingHTTPServer.allow_reuse_address = True
    server = ThreadingHTTPServer(("0.0.0.0", PORT), Handler)
    print(f"serving {APK_PATH} on 0.0.0.0:{PORT}", flush=True)
    server.serve_forever()
