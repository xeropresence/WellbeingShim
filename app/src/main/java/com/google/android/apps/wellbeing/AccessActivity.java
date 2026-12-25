package com.google.android.apps.wellbeing;

import android.app.Activity;
import android.os.Bundle;

/** REQUEST_ACCESS / WITHDRAW_ACCESS: approve the Pixel Watch app, refuse everyone else. */
public final class AccessActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setResult(Bedtime.WATCH_PACKAGE.equals(getCallingPackage()) ? RESULT_OK : RESULT_CANCELED);
        finish();
    }
}
