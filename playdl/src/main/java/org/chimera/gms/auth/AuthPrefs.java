package org.chimera.gms.auth;

import android.content.Context;

public class AuthPrefs {
    public static boolean shouldIncludeAndroidId(Context context) {
        return true;
    }

    public static boolean shouldStripDeviceName(Context context) {
        return false;
    }
}
