// TV-Plus · Built by Zlopii
package com.tvplus.ui;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.ViewTreeObserver;

/** What the TV starts: only the opening picture (its window background), on screen at once. Home is built behind it. */
public final class Open extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setFlags(1024, 1024);
        if (!isTaskRoot() && b == null) { finish(); return; }
        final View v = new View(this);
        setContentView(v);
        v.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                v.getViewTreeObserver().removeOnPreDrawListener(this);
                // two frames later the picture is really on the screen
                v.postOnAnimation(() -> v.postOnAnimation(() -> {
                    Intent i = new Intent(Open.this, com.example.idan.box.ui.MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION);
                    if (getIntent().getExtras() != null) i.putExtras(getIntent().getExtras());
                    startActivity(i);
                    Preview.warm(getApplicationContext());
                    overridePendingTransition(0, 0);
                }));
                return true;
            }
        });
    }

    private boolean gone;
    @Override protected void onStop() { super.onStop(); if (!gone) { gone = true; finish(); overridePendingTransition(0, 0); } }
}
