package com.ruger.glasslauncher;

import android.app.Activity;
import android.media.tv.TvContract;
import android.media.tv.TvInputInfo;
import android.media.tv.TvView;
import android.net.Uri;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Toast;

public final class TvInputActivity extends Activity {
    static final String EXTRA_INPUT_ID = "com.ruger.glasslauncher.extra.INPUT_ID";

    private TvView tvView;
    private String inputId;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        inputId = getIntent().getStringExtra(EXTRA_INPUT_ID);
        if (inputId == null || inputId.trim().isEmpty()) {
            finish();
            return;
        }

        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        tvView = new TvView(this);
        tvView.setFocusable(true);
        tvView.setFocusableInTouchMode(true);
        tvView.setCallback(new TvView.TvInputCallback() {
            @Override
            public void onConnectionFailed(String failedInputId) {
                if (inputId.equals(failedInputId)) {
                    Toast.makeText(TvInputActivity.this,
                            "Could not open this TV input.", Toast.LENGTH_LONG).show();
                    finish();
                }
            }

            @Override
            public void onDisconnected(String disconnectedInputId) {
                if (inputId.equals(disconnectedInputId)) {
                    Toast.makeText(TvInputActivity.this,
                            "The TV input disconnected.", Toast.LENGTH_LONG).show();
                    finish();
                }
            }
        });
        setContentView(tvView);
        tvView.requestFocus();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (tvView == null || inputId == null) return;
        Uri channel = TvContract.buildChannelUriForPassthroughInput(inputId);
        tvView.tune(inputId, channel);
    }

    @Override
    protected void onStop() {
        if (tvView != null) tvView.reset();
        super.onStop();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getKeyCode() == KeyEvent.KEYCODE_BACK
                && event.getAction() == KeyEvent.ACTION_UP) {
            finish();
            return true;
        }
        return super.dispatchKeyEvent(event);
    }
}
