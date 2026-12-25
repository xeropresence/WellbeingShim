package com.google.android.apps.wellbeing;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;

/**
 * Digital Wellbeing's Wind Down API (content://com.google.android.apps.wellbeing.api),
 * limited to the methods the Pixel Watch app calls.
 */
public final class WindDownProvider extends ContentProvider {
    private static final int STATE_NO_ACCESS = -2;
    private static final int ERROR_UNAVAILABLE = -1;
    private static final int ERROR_NO_ACCESS = -2;
    private static final int ERROR_INVALID_ARGUMENT = -3;
    /** Wind Down reason the Pixel Watch app maps to its first known reason; only reported, never acted on. */
    private static final int REASON_MANUAL = 1;

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Bundle call(String method, String arg, Bundle extras) {
        boolean allowed = isAllowed(getCallingPackage());
        Bundle out = new Bundle();
        switch (method) {
            case "get_wind_down_state":
                out.putInt("state", allowed ? Bedtime.state(getContext()) : STATE_NO_ACCESS);
                return out;
            case "get_wind_down_state_with_reason":
                out.putInt("state", allowed ? Bedtime.state(getContext()) : STATE_NO_ACCESS);
                out.putInt("reason", REASON_MANUAL);
                return out;
            case "set_wind_down_mode":
                if (!allowed) {
                    out.putBoolean("success", false);
                    out.putInt("data", ERROR_NO_ACCESS);
                } else if (extras == null || !extras.containsKey("enabled")) {
                    out.putBoolean("success", false);
                    out.putInt("data", ERROR_INVALID_ARGUMENT);
                } else if (Bedtime.set(getContext(), extras.getBoolean("enabled"))) {
                    out.putBoolean("success", true);
                } else {
                    out.putBoolean("success", false);
                    out.putInt("data", ERROR_UNAVAILABLE);
                }
                return out;
            case "get_wind_down_schedule":
                out.putByteArray("bedtime_schedule",
                        allowed ? Bedtime.schedule(getContext()).toProto() : Schedule.noAccessProto());
                return out;
            default:
                return null;
        }
    }

    private static boolean isAllowed(String pkg) {
        return Bedtime.WATCH_PACKAGE.equals(pkg) || "com.android.shell".equals(pkg);
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        return null;
    }

    @Override
    public String getType(Uri uri) {
        return null;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        return 0;
    }
}
