import argparse
import hashlib
import http.cookies
import json
from pathlib import Path
import re
import secrets
import subprocess
import tempfile
from http.server import BaseHTTPRequestHandler, HTTPServer
from urllib.parse import parse_qs, urlsplit


MAX_UPLOAD_BYTES = 1024 * 1024 * 1024
COMMAND_TIMEOUT_SECONDS = 12
UPLOAD_TIMEOUT_SECONDS = 180
REMOTE_DIRECTORY = "/sdcard/Movies/GlassLauncher"
FILENAME_PATTERN = re.compile(r"[A-Za-z0-9][A-Za-z0-9._-]{0,119}\.(mp4|m4v|webm|mov|mkv)", re.IGNORECASE)
SERIAL_PATTERN = re.compile(r"[A-Za-z0-9._:-]{1,128}")
SHA256_PATTERN = re.compile(r"^([0-9a-fA-F]{64})(?:\s|$)")
VIDEO_TYPES = {
    ".mp4": {"video/mp4"},
    ".m4v": {"video/mp4", "video/x-m4v"},
    ".webm": {"video/webm"},
    ".mov": {"video/quicktime"},
    ".mkv": {"video/x-matroska"},
}


class UploadError(Exception):
    pass


def default_adb_path():
    return Path(__file__).resolve().parent.joinpath("..", "..", "..", "platform-tools", "adb.exe").resolve()


def validate_upload(filename, content_type, size):
    if not isinstance(filename, str) or not FILENAME_PATTERN.fullmatch(filename):
        raise UploadError("Use a simple filename with an allowed video extension: mp4, m4v, webm, mov, or mkv.")
    if ".." in filename or filename.endswith(".") or filename.endswith(" "):
        raise UploadError("The filename is not safe.")
    suffix = Path(filename).suffix.lower()
    if suffix not in VIDEO_TYPES:
        raise UploadError("Use a supported video filename extension.")
    media_type = content_type.split(";", 1)[0].strip().lower() if isinstance(content_type, str) else ""
    if media_type not in VIDEO_TYPES[suffix]:
        raise UploadError("The video MIME type does not match its filename extension.")
    if not isinstance(size, int) or size <= 0 or size > MAX_UPLOAD_BYTES:
        raise UploadError(f"Upload size must be between 1 byte and {MAX_UPLOAD_BYTES} bytes.")


def _run_adb(adb_path, *arguments, timeout=COMMAND_TIMEOUT_SECONDS):
    try:
        return subprocess.run(
            [str(adb_path), *arguments],
            capture_output=True,
            text=True,
            timeout=timeout,
            check=False,
            shell=False,
        )
    except subprocess.TimeoutExpired as exc:
        raise UploadError("ADB did not respond before the command timed out.") from exc
    except OSError as exc:
        raise UploadError(f"Could not start ADB: {exc}") from exc


def parse_devices(output):
    devices = []
    for line in output.splitlines():
        fields = line.strip().split()
        if len(fields) >= 2 and fields[0] != "List" and fields[1] in {"device", "offline", "unauthorized"}:
            devices.append({"serial": fields[0], "state": fields[1]})
    return devices


def get_devices(adb_path):
    result = _run_adb(adb_path, "devices", "-l")
    if result.returncode:
        raise UploadError("ADB could not list devices. Check the ADB installation and try again.")
    return parse_devices(result.stdout)


def _require_online_device(adb_path, serial):
    if not isinstance(serial, str) or not SERIAL_PATTERN.fullmatch(serial):
        raise UploadError("Select an online device from the device list.")
    devices = get_devices(adb_path)
    states = {device["serial"]: device["state"] for device in devices}
    state = states.get(serial)
    if state == "offline":
        raise UploadError("The selected device is offline. Reconnect it and try again.")
    if state == "unauthorized":
        raise UploadError("The selected device is unauthorized. Approve the USB debugging prompt on the TV.")
    if state != "device":
        raise UploadError("The selected device is no longer connected. Refresh the device list.")


def _run_checked(adb_path, serial, label, *arguments, timeout=COMMAND_TIMEOUT_SECONDS):
    result = _run_adb(adb_path, "-s", serial, *arguments, timeout=timeout)
    if result.returncode:
        detail = (result.stderr or result.stdout or "").strip()
        if detail:
            detail = " ".join(detail.split())[:300]
            raise UploadError(f"{label} failed: {detail}")
        raise UploadError(f"{label} failed.")
    return result


def transfer_video(adb_path, serial, filename, content_type, size, source):
    validate_upload(filename, content_type, size)
    _require_online_device(adb_path, serial)
    remote_part = f"{REMOTE_DIRECTORY}/{filename}.part"
    remote_final = f"{REMOTE_DIRECTORY}/{filename}"

    with tempfile.TemporaryDirectory(prefix="wallpaper-uploader-") as staging_dir:
        staged_file = Path(staging_dir) / "upload.bin"
        digest = hashlib.sha256()
        written = 0
        with staged_file.open("wb") as target:
            while written < size:
                chunk = source.read(min(1024 * 1024, size - written))
                if not chunk:
                    raise UploadError("The upload ended before all declared bytes arrived.")
                target.write(chunk)
                digest.update(chunk)
                written += len(chunk)

        part_may_exist = False
        try:
            _run_checked(adb_path, serial, "Creating the TV staging folder", "shell",
                         "mkdir", "-p", REMOTE_DIRECTORY)
            part_may_exist = True
            _run_checked(
                adb_path,
                serial,
                "Copying the video to the TV",
                "push",
                str(staged_file),
                remote_part,
                timeout=UPLOAD_TIMEOUT_SECONDS,
            )

            size_result = _run_checked(
                adb_path, serial, "Checking the copied file", "shell", "wc", "-c", remote_part
            )
            try:
                remote_size = int(size_result.stdout.strip().split()[0])
            except (ValueError, IndexError):
                raise UploadError("ADB returned an invalid size for the staged TV file.") from None
            if remote_size != size:
                raise UploadError(
                    f"TV file size check failed (expected {size} bytes, found {remote_size})."
                )

            hash_result = _run_adb(adb_path, "-s", serial, "shell", "sha256sum", remote_part)
            if hash_result.returncode == 0:
                match = SHA256_PATTERN.match(hash_result.stdout.strip())
                if not match:
                    raise UploadError("ADB returned an invalid SHA256 for the staged TV file.")
                if match.group(1).lower() != digest.hexdigest():
                    raise UploadError("TV file SHA256 check failed.")
            else:
                hash_error = f"{hash_result.stdout}\n{hash_result.stderr}".lower()
                if "not found" not in hash_error and "inaccessible" not in hash_error:
                    raise UploadError("Could not verify the staged TV file's SHA256.")

            _run_checked(
                adb_path, serial, "Finalizing the TV staging file",
                "shell", "mv", remote_part, remote_final
            )
        except UploadError as error:
            if part_may_exist:
                try:
                    cleanup = _run_adb(adb_path, "-s", serial, "shell", "rm", "-f", remote_part)
                    if cleanup.returncode:
                        raise UploadError("Could not remove the incomplete TV staging file.")
                except UploadError as cleanup_error:
                    raise UploadError(f"{error} {cleanup_error}") from error
            raise

    return remote_final


PAGE = """<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <title>GlassLauncher wallpaper staging</title>
  <style>
    body { font: 16px system-ui, sans-serif; max-width: 42rem; margin: 3rem auto; padding: 0 1rem; color: #17212b; }
    main { border: 1px solid #d5dde5; border-radius: 12px; padding: 1.5rem; }
    label, button { display: block; margin-top: 1rem; }
    select, input, button { font: inherit; padding: .6rem; max-width: 100%; }
    #status { white-space: pre-wrap; min-height: 1.5em; }
    .note { color: #455566; }
  </style>
</head>
<body>
  <main>
    <h1>Stage a wallpaper video</h1>
    <p>Connect the TV by USB, enable USB debugging, and approve its debugging prompt.</p>
    <label for="device">Connected TV</label>
    <select id="device"><option value="">Checking devices…</option></select>
    <button id="refresh" type="button">Refresh devices</button>
    <label for="video">Video file</label>
    <input id="video" type="file" accept=".mp4,.m4v,.webm,.mov,.mkv,video/mp4,video/webm,video/quicktime,video/x-matroska">
    <button id="upload" type="button" disabled>Copy to TV staging folder</button>
    <p id="status" role="status" aria-live="polite"></p>
    <p class="note">After staging succeeds, import the video on the TV using the app’s system file picker (SAF). This helper does not write to app-private data.</p>
  </main>
  <script>
    const device = document.querySelector("#device");
    const status = document.querySelector("#status");
    const upload = document.querySelector("#upload");
    const video = document.querySelector("#video");
    let uploading = false;
    let onlineDevices = new Set();
    function updateUploadState() {
      upload.disabled = uploading || !onlineDevices.has(device.value) || !video.files[0];
    }
    async function refreshDevices() {
      try {
        const response = await fetch("/api/devices", { credentials: "same-origin" });
        const data = await response.json();
        if (!response.ok) throw new Error(data.error || "Could not check devices.");
        const previous = device.value;
        onlineDevices = new Set(data.devices
          .filter(item => item.state === "device").map(item => item.serial));
        device.replaceChildren();
        if (!data.devices.length) {
          device.add(new Option("No devices detected", ""));
        } else {
          for (const item of data.devices) {
            const option = new Option(`${item.serial} — ${item.state}`, item.serial);
            option.disabled = item.state !== "device";
            device.add(option);
          }
          if (onlineDevices.has(previous)) {
            device.value = previous;
          } else {
            const firstOnline = data.devices.findIndex(item => item.state === "device");
            device.selectedIndex = firstOnline >= 0 ? firstOnline : 0;
          }
        }
        updateUploadState();
        if (!uploading && onlineDevices.size === 0) {
          status.textContent = data.devices.length
            ? "Waiting for an authorized device marked “device.”"
            : "No devices detected. Connect the TV; checking again automatically…";
        }
      } catch (error) {
        if (!uploading) status.textContent = error.message;
      }
    }
    document.querySelector("#refresh").addEventListener("click", refreshDevices);
    device.addEventListener("change", updateUploadState);
    video.addEventListener("change", updateUploadState);
    upload.addEventListener("click", async () => {
      const file = video.files[0];
      if (!file || !device.value) {
        status.textContent = "Choose a video and wait for an authorized device marked “device.”";
        return;
      }
      uploading = true;
      updateUploadState();
      status.textContent = "Uploading and verifying…";
      try {
        const response = await fetch("/api/upload", {
          method: "POST",
          credentials: "same-origin",
          headers: {
            "Content-Type": file.type,
            "X-Filename": file.name,
            "X-Device": device.value
          },
          body: file
        });
        const data = await response.json();
        if (!response.ok) throw new Error(data.error || "Upload failed.");
        status.textContent = `Staging ready at ${data.path}\nOn the TV, import it with the app’s system file picker (SAF).`;
      } catch (error) {
        status.textContent = error.message;
      } finally {
        uploading = false;
        updateUploadState();
      }
    });
    refreshDevices();
    window.setInterval(refreshDevices, 3000);
  </script>
</body>
</html>
"""


def make_handler(adb_path, token, session_id, port):
    expected_host = f"127.0.0.1:{port}"
    expected_origin = f"http://{expected_host}"
    token_used = False

    class Handler(BaseHTTPRequestHandler):
        server_version = "WallpaperUploader/1.0"

        def _send(self, status, body, content_type="application/json; charset=utf-8", headers=None):
            encoded = body.encode("utf-8")
            self.send_response(status)
            self.send_header("Content-Type", content_type)
            self.send_header("Content-Length", str(len(encoded)))
            self.send_header("Cache-Control", "no-store")
            self.send_header("X-Content-Type-Options", "nosniff")
            self.send_header("Referrer-Policy", "no-referrer")
            self.send_header("Content-Security-Policy", "default-src 'self'; style-src 'unsafe-inline'; script-src 'unsafe-inline'; connect-src 'self'; base-uri 'none'; frame-ancestors 'none'")
            for name, value in (headers or {}).items():
                self.send_header(name, value)
            self.end_headers()
            self.wfile.write(encoded)

        def _json(self, status, value):
            self._send(status, json.dumps(value), headers={"X-Frame-Options": "DENY"})

        def _host_is_local(self):
            return self.headers.get("Host", "").lower() == expected_host

        def _has_session(self):
            cookie = http.cookies.SimpleCookie()
            try:
                cookie.load(self.headers.get("Cookie", ""))
                return cookie.get("wallpaper_session") is not None and secrets.compare_digest(
                    cookie["wallpaper_session"].value, session_id
                )
            except http.cookies.CookieError:
                return False

        def _authorized_post(self):
            return self._host_is_local() and self.headers.get("Origin") == expected_origin and self._has_session()

        def do_GET(self):
            nonlocal token_used
            if not self._host_is_local():
                self._json(403, {"error": "Use the local 127.0.0.1 address shown in the terminal."})
                return
            parsed = urlsplit(self.path)
            if parsed.path == "/" and not self._has_session():
                supplied = parse_qs(parsed.query).get("token", [""])[0]
                if token_used or not secrets.compare_digest(supplied, token):
                    self._json(403, {"error": "Open the one-time local URL printed by the server."})
                    return
                token_used = True
                self._send(
                    303,
                    "",
                    headers={
                        "Location": "/",
                        "Set-Cookie": f"wallpaper_session={session_id}; HttpOnly; SameSite=Strict; Path=/",
                    },
                )
                return
            if not self._has_session():
                self._json(403, {"error": "Open the one-time local URL printed by the server."})
                return
            if parsed.path == "/":
                self._send(200, PAGE, "text/html; charset=utf-8", {"X-Frame-Options": "DENY"})
            elif parsed.path == "/api/devices":
                try:
                    self._json(200, {"devices": get_devices(adb_path)})
                except UploadError as exc:
                    self._json(503, {"error": str(exc)})
            else:
                self._json(404, {"error": "Not found."})

        def do_POST(self):
            if not self._authorized_post():
                self._json(403, {"error": "This request must come from the local uploader page."})
                return
            if urlsplit(self.path).path != "/api/upload":
                self._json(404, {"error": "Not found."})
                return
            try:
                raw_length = self.headers.get("Content-Length", "")
                if not raw_length.isdigit():
                    raise UploadError("A valid upload size is required.")
                size = int(raw_length)
                filename = self.headers.get("X-Filename", "")
                content_type = self.headers.get("Content-Type", "")
                validate_upload(filename, content_type, size)
                self.connection.settimeout(UPLOAD_TIMEOUT_SECONDS)
                remote_path = transfer_video(
                    adb_path,
                    self.headers.get("X-Device", ""),
                    filename,
                    content_type,
                    size,
                    self.rfile,
                )
                self._json(200, {"path": remote_path})
            except UploadError as exc:
                self._json(400, {"error": str(exc)})
            except (BrokenPipeError, ConnectionResetError):
                return

        def log_message(self, format_string, *args):
            print(f"[wallpaper-uploader] {self.address_string()} - {format_string % args}")

    return Handler


def main(argv=None):
    parser = argparse.ArgumentParser(description="Stage a wallpaper video on a connected Android TV over local ADB.")
    parser.add_argument("--adb", type=Path, default=default_adb_path(), help="ADB executable path")
    parser.add_argument("--port", type=int, default=0, help="Local port (default: choose an available port)")
    args = parser.parse_args(argv)
    adb_path = args.adb.expanduser().resolve()
    if not adb_path.is_file():
        parser.error(f"ADB executable not found: {adb_path}. Supply it with --adb.")
    if not 0 <= args.port <= 65535:
        parser.error("--port must be between 0 and 65535.")

    token = secrets.token_urlsafe(32)
    session_id = secrets.token_urlsafe(32)
    server = HTTPServer(("127.0.0.1", args.port), make_handler(adb_path, token, session_id, args.port))
    server.timeout = COMMAND_TIMEOUT_SECONDS + 1
    actual_port = server.server_address[1]
    server.RequestHandlerClass = make_handler(adb_path, token, session_id, actual_port)
    print(f"Wallpaper uploader: http://127.0.0.1:{actual_port}/?token={token}")
    print(f"Using ADB: {adb_path}")
    print("Press Ctrl+C to stop.")
    try:
        server.serve_forever(poll_interval=0.5)
    except KeyboardInterrupt:
        print("\nStopping wallpaper uploader.")
    finally:
        server.server_close()


if __name__ == "__main__":
    main()
