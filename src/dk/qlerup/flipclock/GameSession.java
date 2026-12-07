package dk.qlerup.flipclock;

import android.content.Context;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;

final class GameSession {
    static final String CHANGED = "dk.qlerup.gamehelper.SESSION_CHANGED";
    private static final Uri STATUS = Uri.parse("content://dk.qlerup.gamehelper.widgetstatus");

    static long remaining(Context context) {
        try {
            Bundle status = context.getContentResolver().call(STATUS, "status", null, null);
            if (status == null) return 0;
            long left = status.getLong("activeUntil") - SystemClock.elapsedRealtime();
            return left > 0 && left <= 30000 ? left : 0;
        } catch (IllegalArgumentException | SecurityException unavailable) {
            return 0;
        }
    }
}
