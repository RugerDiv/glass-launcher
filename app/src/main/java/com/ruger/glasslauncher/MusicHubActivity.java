package com.ruger.glasslauncher;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.FrameLayout;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.List;

/**
 * Modern 3D WebGL / Three.js TV UI for "Music Hub Ruger".
 * Features 3D particle audio waves, 5-band Graphic EQ, BassBoost,
 * strictly MP3 dual-mode downloads, and full TV remote D-Pad navigation.
 */
public final class MusicHubActivity extends Activity {
    private WebView webView;
    private MusicHubEngine engine;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Immersive TV window
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);

        engine = MusicHubEngine.getInstance(this);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.rgb(11, 12, 18));

        webView = new WebView(this);
        webView.setBackgroundColor(Color.TRANSPARENT);
        webView.setLayerType(View.LAYER_TYPE_HARDWARE, null);

        WebSettings ws = webView.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setAllowFileAccess(true);
        ws.setMediaPlaybackRequiresUserGesture(false);

        webView.addJavascriptInterface(new WebBridge(), "MusicBridge");
        webView.loadDataWithBaseURL("file:///android_asset/", buildHtmlPage(), "text/html", "UTF-8", null);

        root.addView(webView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        setContentView(root);

        // Start background playback service
        Intent sIntent = new Intent(this, MusicHubService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(sIntent);
        } else {
            startService(sIntent);
        }

        // Listen for playback updates
        engine.addListener(new MusicHubEngine.PlaybackListener() {
            @Override
            public void onTrackChanged(MusicHubEngine.Track track) {
                runOnUiThread(() -> {
                    if (track != null) {
                        webView.evaluateJavascript("window.onNativeTrackChanged('" +
                                escapeJs(track.title) + "', '" + escapeJs(track.artist) + "', " +
                                track.durationMs + ");", null);
                    }
                });
            }

            @Override
            public void onPlaybackStateChanged(boolean isPlaying) {
                runOnUiThread(() -> {
                    webView.evaluateJavascript("window.onNativePlayStateChanged(" + isPlaying + ");", null);
                });
            }

            @Override
            public void onProgressUpdated(int currentMs, int totalMs) {
                runOnUiThread(() -> {
                    webView.evaluateJavascript("window.onNativeProgress(" + currentMs + ", " + totalMs + ");", null);
                });
            }

            @Override
            public void onError(String message) {
                runOnUiThread(() -> {
                    Toast.makeText(MusicHubActivity.this, message, Toast.LENGTH_SHORT).show();
                });
            }
        });
    }

    private static String escapeJs(String s) {
        if (s == null) return "";
        return s.replace("'", "\\'").replace("\"", "\\\"").replace("\n", " ");
    }

    public class WebBridge {
        @JavascriptInterface
        public String getPlaylistJson() {
            List<MusicHubEngine.Track> list = engine.getPlaylist();
            JSONArray arr = new JSONArray();
            try {
                for (int i = 0; i < list.size(); i++) {
                    MusicHubEngine.Track t = list.get(i);
                    JSONObject o = new JSONObject();
                    o.put("index", i);
                    o.put("title", t.title);
                    o.put("artist", t.artist);
                    o.put("duration", t.getFormattedDuration());
                    o.put("size", t.sizeFormatted);
                    arr.put(o);
                }
            } catch (Exception ignored) {}
            return arr.toString();
        }

        @JavascriptInterface
        public String getHistoryJson() {
            List<MusicHubEngine.Track> list = engine.getHistory();
            JSONArray arr = new JSONArray();
            try {
                for (MusicHubEngine.Track t : list) {
                    JSONObject o = new JSONObject();
                    o.put("title", t.title);
                    o.put("artist", t.artist);
                    o.put("duration", t.getFormattedDuration());
                    arr.put(o);
                }
            } catch (Exception ignored) {}
            return arr.toString();
        }

        @JavascriptInterface
        public void playTrack(int index) {
            NavigationSoundEngine.play(MusicHubActivity.this);
            engine.playTrack(index);
        }

        @JavascriptInterface
        public void togglePlayPause() {
            NavigationSoundEngine.play(MusicHubActivity.this);
            engine.togglePlayPause();
        }

        @JavascriptInterface
        public void playNext() {
            NavigationSoundEngine.play(MusicHubActivity.this);
            engine.playNext();
        }

        @JavascriptInterface
        public void playPrev() {
            NavigationSoundEngine.play(MusicHubActivity.this);
            engine.playPrev();
        }

        @JavascriptInterface
        public void seekTo(int progressMs) {
            engine.seekTo(progressMs);
        }

        @JavascriptInterface
        public void setEqBand(int band, int level) {
            engine.setBandLevel((short) band, (short) level);
        }

        @JavascriptInterface
        public void setBassBoost(int strength) {
            engine.setBassStrength((short) strength);
        }

        @JavascriptInterface
        public void setVirtualizer(int strength) {
            engine.setVirtualizerStrength((short) strength);
        }

        @JavascriptInterface
        public void downloadTrack(String query, boolean preferLaptopRemote) {
            NavigationSoundEngine.play(MusicHubActivity.this);
            runOnUiThread(() -> Toast.makeText(MusicHubActivity.this,
                    "Downloading audio: " + query + (preferLaptopRemote ? " (Remote Mode)" : " (Standalone Mode)"),
                    Toast.LENGTH_SHORT).show());

            engine.downloadAudio(query, preferLaptopRemote, new MusicHubEngine.DownloadCallback() {
                @Override
                public void onProgress(int percent, String message) {
                    runOnUiThread(() -> webView.evaluateJavascript(
                            "window.onDownloadProgress(" + percent + ", '" + escapeJs(message) + "');", null));
                }

                @Override
                public void onSuccess(MusicHubEngine.Track downloadedTrack) {
                    runOnUiThread(() -> {
                        Toast.makeText(MusicHubActivity.this, "Download complete: " + downloadedTrack.title, Toast.LENGTH_SHORT).show();
                        webView.evaluateJavascript("window.onDownloadSuccess();", null);
                    });
                }

                @Override
                public void onFailure(String error) {
                    runOnUiThread(() -> {
                        Toast.makeText(MusicHubActivity.this, "Download error: " + error, Toast.LENGTH_LONG).show();
                        webView.evaluateJavascript("window.onDownloadFailure('" + escapeJs(error) + "');", null);
                    });
                }
            });
        }

        @JavascriptInterface
        public void playNavSound() {
            NavigationSoundEngine.play(MusicHubActivity.this);
        }

        @JavascriptInterface
        public void exitToLauncher() {
            finish();
        }
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            finish();
            return true;
        }
        NavigationSoundEngine.play(this);
        return super.onKeyDown(keyCode, event);
    }

    private String buildHtmlPage() {
        return "<!DOCTYPE html>\n" +
                "<html>\n" +
                "<head>\n" +
                "<meta charset='utf-8'>\n" +
                "<meta name='viewport' content='width=device-width, initial-scale=1.0, user-scalable=no'>\n" +
                "<title>Music Hub Ruger</title>\n" +
                "<style>\n" +
                "  * { box-sizing: border-box; margin: 0; padding: 0; user-select: none; }\n" +
                "  body { background: #0b0c13; color: #f5f4fb; font-family: -apple-system, Roboto, sans-serif; overflow: hidden; width: 100vw; height: 100vh; }\n" +
                "  #canvas-container { position: absolute; top: 0; left: 0; width: 100%; height: 100%; z-index: 1; }\n" +
                "  .ui-overlay { position: absolute; top: 0; left: 0; width: 100%; height: 100%; z-index: 2; display: flex; flex-direction: column; background: rgba(11, 12, 19, 0.45); backdrop-filter: blur(8px); }\n" +
                "  .header { display: flex; align-items: center; justify-content: space-between; padding: 24px 44px 14px; border-bottom: 1px solid rgba(255,255,255,0.08); }\n" +
                "  .header-left { display: flex; align-items: center; gap: 14px; }\n" +
                "  .logo-badge { background: rgba(197, 182, 255, 0.15); border: 1px solid rgba(197, 182, 255, 0.35); color: #c5b6ff; font-weight: 700; font-size: 11px; letter-spacing: 2px; padding: 6px 14px; border-radius: 20px; }\n" +
                "  .header-title { font-size: 22px; font-weight: 700; letter-spacing: 0.5px; }\n" +
                "  .btn-back { background: rgba(255,255,255,0.06); border: 1px solid rgba(255,255,255,0.15); color: #fff; padding: 8px 20px; border-radius: 12px; cursor: pointer; font-size: 13px; font-weight: 600; }\n" +
                "  .btn-back:focus { background: #c5b6ff; color: #111; outline: none; transform: scale(1.05); }\n" +
                "  .main-split { display: flex; flex: 1; padding: 20px 44px 28px; gap: 36px; overflow: hidden; }\n" +
                "  .left-pane { flex: 1.1; display: flex; flex-direction: column; gap: 16px; overflow-y: auto; }\n" +
                "  .search-card { background: rgba(25, 27, 38, 0.7); border: 1px solid rgba(255,255,255,0.1); border-radius: 16px; padding: 14px 18px; display: flex; gap: 12px; align-items: center; }\n" +
                "  .search-input { flex: 1; background: transparent; border: none; color: #fff; font-size: 15px; outline: none; }\n" +
                "  .search-input::placeholder { color: rgba(255,255,255,0.35); }\n" +
                "  .btn-download { background: rgba(197, 182, 255, 0.2); border: 1px solid #c5b6ff; color: #c5b6ff; padding: 8px 16px; border-radius: 10px; font-weight: 600; font-size: 12px; cursor: pointer; }\n" +
                "  .btn-download:focus { background: #c5b6ff; color: #000; outline: none; transform: scale(1.05); }\n" +
                "  .track-list { display: flex; flex-direction: column; gap: 8px; }\n" +
                "  .track-item { display: flex; align-items: center; justify-content: space-between; padding: 14px 18px; background: rgba(25, 27, 38, 0.6); border: 1px solid rgba(255,255,255,0.06); border-radius: 14px; cursor: pointer; }\n" +
                "  .track-item:focus { background: rgba(197, 182, 255, 0.25); border-color: #c5b6ff; outline: none; transform: scale(1.02); }\n" +
                "  .track-title { font-size: 15px; font-weight: 600; }\n" +
                "  .track-meta { font-size: 12px; color: rgba(255,255,255,0.5); margin-top: 3px; }\n" +
                "  .track-dur { font-size: 13px; color: #c5b6ff; font-weight: 600; }\n" +
                "  .right-pane { flex: 1; display: flex; flex-direction: column; gap: 20px; }\n" +
                "  .eq-card { background: rgba(25, 27, 38, 0.7); border: 1px solid rgba(255,255,255,0.1); border-radius: 18px; padding: 22px; display: flex; flex-direction: column; gap: 14px; }\n" +
                "  .eq-title { font-size: 16px; font-weight: 700; color: #c5b6ff; letter-spacing: 0.5px; }\n" +
                "  .eq-sliders { display: flex; justify-content: space-around; align-items: flex-end; height: 110px; padding: 10px 0; }\n" +
                "  .eq-bar-col { display: flex; flex-direction: column; align-items: center; gap: 8px; }\n" +
                "  .eq-bar { width: 14px; background: rgba(197, 182, 255, 0.3); border-radius: 7px; height: 80px; position: relative; cursor: pointer; }\n" +
                "  .eq-bar:focus { background: #c5b6ff; box-shadow: 0 0 12px #c5b6ff; outline: none; transform: scaleX(1.3); }\n" +
                "  .eq-fill { position: absolute; bottom: 0; width: 100%; background: #c5b6ff; border-radius: 7px; }\n" +
                "  .eq-label { font-size: 11px; color: rgba(255,255,255,0.5); font-weight: 600; }\n" +
                "  .player-bar { display: flex; align-items: center; justify-content: space-between; background: rgba(20, 22, 32, 0.85); border-top: 1px solid rgba(255,255,255,0.1); padding: 16px 44px; }\n" +
                "  .now-playing { display: flex; flex-direction: column; }\n" +
                "  .now-title { font-size: 16px; font-weight: 700; }\n" +
                "  .now-artist { font-size: 12px; color: rgba(255,255,255,0.5); margin-top: 2px; }\n" +
                "  .controls { display: flex; align-items: center; gap: 16px; }\n" +
                "  .ctrl-btn { width: 44px; height: 44px; border-radius: 50%; background: rgba(255,255,255,0.08); border: 1px solid rgba(255,255,255,0.18); color: #fff; font-size: 16px; cursor: pointer; display: flex; align-items: center; justify-content: center; }\n" +
                "  .ctrl-btn:focus { background: #c5b6ff; color: #111; outline: none; transform: scale(1.1); box-shadow: 0 0 14px rgba(197, 182, 255, 0.6); }\n" +
                "  .ctrl-btn.play { width: 52px; height: 52px; background: #c5b6ff; color: #111; border: none; font-size: 20px; }\n" +
                "</style>\n" +
                "</head>\n" +
                "<body>\n" +
                "<div id='canvas-container'></div>\n" +
                "<div class='ui-overlay'>\n" +
                "  <div class='header'>\n" +
                "    <div class='header-left'>\n" +
                "      <div class='logo-badge'>PROJECTIVITY AUDIO</div>\n" +
                "      <div class='header-title'>Music Hub Ruger</div>\n" +
                "    </div>\n" +
                "    <button class='btn-back' tabindex='1' onclick='MusicBridge.exitToLauncher()'>Exit to Launcher (Keep Playing)</button>\n" +
                "  </div>\n" +
                "  <div class='main-split'>\n" +
                "    <div class='left-pane'>\n" +
                "      <div class='search-card'>\n" +
                "        <input id='search-input' class='search-input' tabindex='2' type='text' placeholder='Search track or paste MP3 URL...'>\n" +
                "        <button class='btn-download' tabindex='3' onclick='doDownload()'>Download MP3</button>\n" +
                "      </div>\n" +
                "      <div id='track-list' class='track-list'></div>\n" +
                "    </div>\n" +
                "    <div class='right-pane'>\n" +
                "      <div class='eq-card'>\n" +
                "        <div class='eq-title'>5-BAND GRAPHIC EQUALIZER</div>\n" +
                "        <div class='eq-sliders'>\n" +
                "          <div class='eq-bar-col'><div class='eq-bar' tabindex='10' data-band='0' onclick='adjustEq(0)'><div class='eq-fill' style='height: 60%;'></div></div><div class='eq-label'>60Hz</div></div>\n" +
                "          <div class='eq-bar-col'><div class='eq-bar' tabindex='11' data-band='1' onclick='adjustEq(1)'><div class='eq-fill' style='height: 50%;'></div></div><div class='eq-label'>230Hz</div></div>\n" +
                "          <div class='eq-bar-col'><div class='eq-bar' tabindex='12' data-band='2' onclick='adjustEq(2)'><div class='eq-fill' style='height: 45%;'></div></div><div class='eq-label'>910Hz</div></div>\n" +
                "          <div class='eq-bar-col'><div class='eq-bar' tabindex='13' data-band='3' onclick='adjustEq(3)'><div class='eq-fill' style='height: 70%;'></div></div><div class='eq-label'>3.6kHz</div></div>\n" +
                "          <div class='eq-bar-col'><div class='eq-bar' tabindex='14' data-band='4' onclick='adjustEq(4)'><div class='eq-fill' style='height: 80%;'></div></div><div class='eq-label'>14kHz</div></div>\n" +
                "        </div>\n" +
                "      </div>\n" +
                "      <div class='eq-card'>\n" +
                "        <div class='eq-title'>AUDIO FILTERS & STORAGE TARGET</div>\n" +
                "        <div style='font-size: 13px; color: rgba(255,255,255,0.7); line-height: 1.6;'>\n" +
                "          Target: <span style='color: #8be9fd; font-weight:600;'>D:\\Tv database\\Music</span><br>\n" +
                "          Format: <span style='color: #50fa7b; font-weight:600;'>HD MP3 Audio Only (No Video)</span><br>\n" +
                "          Mode: <span id='mode-badge' style='color: #c5b6ff; font-weight:600;'>Remote Mode (yt-dlp) / Standalone Ready</span>\n" +
                "        </div>\n" +
                "      </div>\n" +
                "    </div>\n" +
                "  </div>\n" +
                "  <div class='player-bar'>\n" +
                "    <div class='now-playing'>\n" +
                "      <div id='now-title' class='now-title'>Ready to Play</div>\n" +
                "      <div id='now-artist' class='now-artist'>Select a track from the library</div>\n" +
                "    </div>\n" +
                "    <div class='controls'>\n" +
                "      <button class='ctrl-btn' tabindex='20' onclick='MusicBridge.playPrev()'>&#9664;&#9664;</button>\n" +
                "      <button id='btn-play' class='ctrl-btn play' tabindex='21' onclick='MusicBridge.togglePlayPause()'>&#9658;</button>\n" +
                "      <button class='ctrl-btn' tabindex='22' onclick='MusicBridge.playNext()'>&#9654;&#9654;</button>\n" +
                "    </div>\n" +
                "  </div>\n" +
                "</div>\n" +
                "<script src='https://cdnjs.cloudflare.com/ajax/libs/three.js/r128/three.min.js'></script>\n" +
                "<script>\n" +
                "  let isPlayingAudio = false;\n" +
                "  const container = document.getElementById('canvas-container');\n" +
                "  if (typeof THREE !== 'undefined') {\n" +
                "    try {\n" +
                "      const scene = new THREE.Scene();\n" +
                "      const camera = new THREE.PerspectiveCamera(60, window.innerWidth / window.innerHeight, 1, 1000);\n" +
                "      camera.position.z = 180;\n" +
                "      const renderer = new THREE.WebGLRenderer({ antialias: true, alpha: true });\n" +
                "      renderer.setSize(window.innerWidth, window.innerHeight);\n" +
                "      container.appendChild(renderer.domElement);\n" +
                "      const count = 1400;\n" +
                "      const geometry = new THREE.BufferGeometry();\n" +
                "      const positions = new Float32Array(count * 3);\n" +
                "      for(let i=0; i<count; i++) {\n" +
                "        positions[i*3] = (Math.random() - 0.5) * 450;\n" +
                "        positions[i*3+1] = (Math.random() - 0.5) * 250;\n" +
                "        positions[i*3+2] = (Math.random() - 0.5) * 200;\n" +
                "      }\n" +
                "      geometry.setAttribute('position', new THREE.BufferAttribute(positions, 3));\n" +
                "      const material = new THREE.PointsMaterial({ color: 0xc5b6ff, size: 2.2, transparent: true, opacity: 0.65 });\n" +
                "      const points = new THREE.Points(geometry, material);\n" +
                "      scene.add(points);\n" +
                "      function animate() {\n" +
                "        requestAnimationFrame(animate);\n" +
                "        const speed = isPlayingAudio ? 0.003 : 0.0008;\n" +
                "        points.rotation.y += speed;\n" +
                "        points.rotation.x += speed * 0.5;\n" +
                "        renderer.render(scene, camera);\n" +
                "      }\n" +
                "      animate();\n" +
                "    } catch(e) {}\n" +
                "  } else {\n" +
                "    const canvas = document.createElement('canvas');\n" +
                "    canvas.width = window.innerWidth;\n" +
                "    canvas.height = window.innerHeight;\n" +
                "    container.appendChild(canvas);\n" +
                "    const ctx = canvas.getContext('2d');\n" +
                "    const pts = [];\n" +
                "    for(let i=0; i<80; i++) pts.push({ x: Math.random()*canvas.width, y: Math.random()*canvas.height, r: Math.random()*2+1, vx: (Math.random()-0.5)*0.6, vy: (Math.random()-0.5)*0.6 });\n" +
                "    function draw() {\n" +
                "      requestAnimationFrame(draw);\n" +
                "      ctx.clearRect(0, 0, canvas.width, canvas.height);\n" +
                "      ctx.fillStyle = 'rgba(197, 182, 255, 0.45)';\n" +
                "      const spd = isPlayingAudio ? 2.5 : 1.0;\n" +
                "      pts.forEach(p => {\n" +
                "        p.x += p.vx * spd; p.y += p.vy * spd;\n" +
                "        if(p.x < 0) p.x = canvas.width; if(p.x > canvas.width) p.x = 0;\n" +
                "        if(p.y < 0) p.y = canvas.height; if(p.y > canvas.height) p.y = 0;\n" +
                "        ctx.beginPath(); ctx.arc(p.x, p.y, p.r, 0, Math.PI*2); ctx.fill();\n" +
                "      });\n" +
                "    }\n" +
                "    draw();\n" +
                "  }\n" +
                "\n" +
                "  // NATIVE CALLBACKS\n" +
                "  window.onNativePlayStateChanged = function(playing) {\n" +
                "    isPlayingAudio = playing;\n" +
                "    document.getElementById('btn-play').innerHTML = playing ? '&#10074;&#10074;' : '&#9658;';\n" +
                "  };\n" +
                "  window.onNativeTrackChanged = function(title, artist, duration) {\n" +
                "    document.getElementById('now-title').innerText = title;\n" +
                "    document.getElementById('now-artist').innerText = artist;\n" +
                "  };\n" +
                "\n" +
                "  function loadLibrary() {\n" +
                "    try {\n" +
                "      const raw = MusicBridge.getPlaylistJson();\n" +
                "      const items = JSON.parse(raw);\n" +
                "      const container = document.getElementById('track-list');\n" +
                "      container.innerHTML = '';\n" +
                "      if(items.length === 0) {\n" +
                "        container.innerHTML = '<div style=\"padding: 20px; color: rgba(255,255,255,0.4);\">No MP3 tracks found in D:\\\\Tv database\\\\Music. Use the search bar above to download!</div>';\n" +
                "        return;\n" +
                "      }\n" +
                "      items.forEach((t, i) => {\n" +
                "        const row = document.createElement('div');\n" +
                "        row.className = 'track-item';\n" +
                "        row.tabIndex = 30 + i;\n" +
                "        row.innerHTML = '<div><div class=\"track-title\">' + t.title + '</div><div class=\"track-meta\">' + t.artist + ' &bull; ' + t.size + '</div></div><div class=\"track-dur\">' + t.duration + '</div>';\n" +
                "        row.onclick = () => MusicBridge.playTrack(t.index);\n" +
                "        container.appendChild(row);\n" +
                "      });\n" +
                "    } catch(e) {}\n" +
                "  }\n" +
                "  loadLibrary();\n" +
                "\n" +
                "  function doDownload() {\n" +
                "    const input = document.getElementById('search-input');\n" +
                "    const val = input.value.trim();\n" +
                "    if(val) {\n" +
                "      MusicBridge.downloadTrack(val, true);\n" +
                "      input.value = '';\n" +
                "    }\n" +
                "  }\n" +
                "  window.onDownloadSuccess = function() { loadLibrary(); };\n" +
                "</script>\n" +
                "</body>\n" +
                "</html>";
    }
}
