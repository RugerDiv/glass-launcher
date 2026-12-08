import io
import hashlib
import http.cookiejar
import json
from pathlib import Path
import subprocess
import threading
import unittest
from unittest.mock import patch
from urllib.error import HTTPError
from urllib.request import HTTPCookieProcessor, Request, build_opener, urlopen

import server


class ValidateUploadTests(unittest.TestCase):
    def test_accepts_safe_matching_video(self):
        server.validate_upload("Sample-wall.mp4", "video/mp4", 12)

    def test_rejects_unsafe_filename(self):
        for filename in ("../wall.mp4", "C:\\wall.mp4", "-option.mp4", "bad\nname.mp4"):
            with self.subTest(filename=filename), self.assertRaises(server.UploadError):
                server.validate_upload(filename, "video/mp4", 12)

    def test_rejects_mime_mismatch_and_oversize(self):
        with self.assertRaises(server.UploadError):
            server.validate_upload("wall.webm", "video/mp4", 12)
        with self.assertRaises(server.UploadError):
            server.validate_upload("wall.mp4", "video/mp4", server.MAX_UPLOAD_BYTES + 1)


class DeviceTests(unittest.TestCase):
    def test_distinguishes_online_offline_and_unauthorized(self):
        output = "List of devices attached\nonline-1 device product:x\noffline-1 offline\nunauthorized-1 unauthorized\n"
        self.assertEqual(
            server.parse_devices(output),
            [
                {"serial": "online-1", "state": "device"},
                {"serial": "offline-1", "state": "offline"},
                {"serial": "unauthorized-1", "state": "unauthorized"},
            ],
        )

    @patch.object(server, "get_devices")
    def test_offline_device_gets_specific_error(self, get_devices):
        get_devices.return_value = [{"serial": "tv-1", "state": "offline"}]
        with self.assertRaisesRegex(server.UploadError, "offline"):
            server._require_online_device("adb.exe", "tv-1")

    @patch.object(server, "get_devices")
    def test_unauthorized_device_gets_specific_error(self, get_devices):
        get_devices.return_value = [{"serial": "tv-1", "state": "unauthorized"}]
        with self.assertRaisesRegex(server.UploadError, "unauthorized"):
            server._require_online_device("adb.exe", "tv-1")


class TransferTests(unittest.TestCase):
    def test_safe_argument_arrays_size_check_and_final_rename(self):
        calls = []

        def run(command, **kwargs):
            calls.append((command, kwargs))
            if command[-3:] == ["shell", "wc", "-c"] or "wc" in command:
                return subprocess.CompletedProcess(command, 0, "4 /sdcard/Movies/GlassLauncher/wall.mp4.part\n", "")
            if "sha256sum" in command:
                import hashlib
                return subprocess.CompletedProcess(command, 0, f"{hashlib.sha256(b'data').hexdigest()}  file\n", "")
            return subprocess.CompletedProcess(command, 0, "", "")

        with patch.object(server, "get_devices", return_value=[{"serial": "tv-1", "state": "device"}]), \
                patch.object(server.subprocess, "run", side_effect=run):
            result = server.transfer_video(
                Path("adb.exe"), "tv-1", "wall.mp4", "video/mp4", 4, io.BytesIO(b"data")
            )

        self.assertEqual(result, "/sdcard/Movies/GlassLauncher/wall.mp4")
        for command, kwargs in calls:
            self.assertIsInstance(command, list)
            self.assertFalse(kwargs["shell"])
            self.assertEqual(command[0], "adb.exe")
        self.assertIn(["adb.exe", "-s", "tv-1", "shell", "mv",
                       "/sdcard/Movies/GlassLauncher/wall.mp4.part",
                       "/sdcard/Movies/GlassLauncher/wall.mp4"], [call[0] for call in calls])
        self.assertTrue(all("/sdcard/Movies/GlassLauncher" in " ".join(call[0]) for call in calls if "push" in call[0]))

    def test_size_mismatch_prevents_final_rename(self):
        commands = []

        def run(command, **kwargs):
            commands.append(command)
            if "wc" in command:
                return subprocess.CompletedProcess(command, 0, "3\n", "")
            return subprocess.CompletedProcess(command, 0, "", "")

        with patch.object(server, "get_devices", return_value=[{"serial": "tv-1", "state": "device"}]), \
                patch.object(server.subprocess, "run", side_effect=run):
            with self.assertRaisesRegex(server.UploadError, "size check failed"):
                server.transfer_video("adb.exe", "tv-1", "wall.mp4", "video/mp4", 4, io.BytesIO(b"data"))
        self.assertFalse(any("mv" in command for command in commands))
        self.assertIn(
            ["adb.exe", "-s", "tv-1", "shell", "rm", "-f",
             "/sdcard/Movies/GlassLauncher/wall.mp4.part"],
            commands,
        )

    def test_host_temp_file_is_cleaned_after_adb_error(self):
        staged_paths = []

        def run(command, **kwargs):
            if "push" in command:
                staged_paths.append(Path(command[command.index("push") + 1]))
                return subprocess.CompletedProcess(command, 1, "", "simulated push failure")
            return subprocess.CompletedProcess(command, 0, "", "")

        with patch.object(server, "get_devices", return_value=[{"serial": "tv-1", "state": "device"}]), \
                patch.object(server.subprocess, "run", side_effect=run):
            with self.assertRaisesRegex(server.UploadError, "simulated push failure"):
                server.transfer_video("adb.exe", "tv-1", "wall.mp4", "video/mp4", 4, io.BytesIO(b"data"))
        self.assertEqual(len(staged_paths), 1)
        self.assertFalse(staged_paths[0].exists())


class LocalWebFlowTests(unittest.TestCase):
    def test_token_session_and_upload_flow_use_mocked_adb(self):
        token = "test-token"
        session_id = "test-session"
        listener = server.HTTPServer(("127.0.0.1", 0), server.make_handler("adb.exe", token, session_id, 0))
        port = listener.server_address[1]
        listener.RequestHandlerClass = server.make_handler("adb.exe", token, session_id, port)
        thread = threading.Thread(target=listener.serve_forever, daemon=True)
        thread.start()
        self.addCleanup(listener.server_close)
        self.addCleanup(thread.join, 2)
        self.addCleanup(listener.shutdown)
        self.assertEqual(listener.server_address[0], "127.0.0.1")

        payload = b"data"
        payload_hash = hashlib.sha256(payload).hexdigest()

        def run(command, **kwargs):
            if command[-2:] == ["devices", "-l"]:
                return subprocess.CompletedProcess(command, 0, "List of devices attached\ntv-1 device\n", "")
            if "wc" in command:
                return subprocess.CompletedProcess(command, 0, "4\n", "")
            if "sha256sum" in command:
                return subprocess.CompletedProcess(command, 0, f"{payload_hash}  staged-file\n", "")
            return subprocess.CompletedProcess(command, 0, "", "")

        with patch.object(server.subprocess, "run", side_effect=run) as adb_run:
            jar = http.cookiejar.CookieJar()
            client = build_opener(HTTPCookieProcessor(jar))
            root = f"http://127.0.0.1:{port}"
            with client.open(f"{root}/?token={token}") as response:
                self.assertEqual(response.status, 200)
                page = response.read()
                self.assertIn(b"Stage a wallpaper video", page)
                self.assertIn(b"setInterval(refreshDevices, 3000)", page)
                self.assertIn(b'id="upload" type="button" disabled', page)
            self.assertTrue(any(cookie.name == "wallpaper_session" for cookie in jar))

            with client.open(f"{root}/api/devices") as response:
                self.assertEqual(json.load(response)["devices"], [{"serial": "tv-1", "state": "device"}])

            calls_before_cross_origin = adb_run.call_count
            cross_origin_upload = Request(
                f"{root}/api/upload",
                data=payload,
                headers={
                    "Origin": "http://example.invalid",
                    "Content-Type": "video/mp4",
                    "X-Filename": "wall.mp4",
                    "X-Device": "tv-1",
                },
                method="POST",
            )
            with self.assertRaises(HTTPError) as error:
                client.open(cross_origin_upload)
            self.assertEqual(error.exception.code, 403)
            self.assertEqual(adb_run.call_count, calls_before_cross_origin)

            upload = Request(
                f"{root}/api/upload",
                data=payload,
                headers={
                    "Origin": root,
                    "Content-Type": "video/mp4",
                    "X-Filename": "wall.mp4",
                    "X-Device": "tv-1",
                },
                method="POST",
            )
            with client.open(upload) as response:
                self.assertEqual(json.load(response)["path"], f"{server.REMOTE_DIRECTORY}/wall.mp4")

            with self.assertRaises(HTTPError) as error:
                urlopen(f"{root}/?token={token}")
            self.assertEqual(error.exception.code, 403)


if __name__ == "__main__":
    unittest.main()
