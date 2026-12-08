# Local wallpaper uploader

This helper runs a small Python-standard-library web page on `127.0.0.1` and uses ADB to copy a video to the TV's shared `Movies/GlassLauncher` folder. It does not write into the app's private data. Import the staged file on the TV through Glass Launcher's in-app video picker.

## Run

1. Connect the TV over USB, enable USB debugging, and approve the debugging prompt.
2. From this folder, run:

   ```powershell
   python server.py
   ```

   By default, ADB is resolved as `..\..\..\platform-tools\adb.exe` from this folder. To use another approved ADB executable, pass its path:

   ```powershell
   python server.py --adb "C:\path\to\adb.exe"
   ```

3. Open the one-time `http://127.0.0.1:PORT/?token=...` URL printed in the terminal. The server chooses an available port unless `--port` is specified.
4. The page checks ADB every three seconds and enables upload only when an authorized device is marked `device`. Select a supported video (`.mp4`, `.m4v`, `.webm`, `.mov`, or `.mkv`) and upload. The upload is limited to 1 GiB and requires a matching video MIME type.
5. After the page reports “Staging ready,” open **Launcher settings → Import wallpaper** on the TV and select the staged video. This TCL firmware's system document picker is a nonfunctional stub, so the launcher uses its in-app picker after you grant media access. Press Ctrl+C in the terminal to stop the server.

The server binds only to loopback, uses a random one-time URL and an HttpOnly same-site session cookie, checks same-origin uploads, and invokes ADB with argument arrays and bounded timeouts. It stages each upload in a private host temporary directory and removes that directory when the transfer finishes or fails.

## Tests

Run the focused standard-library tests from this folder:

```powershell
python -m unittest -v
```
