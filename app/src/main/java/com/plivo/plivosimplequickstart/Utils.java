package com.plivo.plivosimplequickstart;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;
import com.plivo.endpoint.Incoming;

import java.util.HashMap;

public class Utils {
    static final String HH_MM_SS = "%02d:%02d:%02d";
    static final String MM_SS = "%02d:%02d";

    private static SharedPreferences mSharedPreferences;
    private static Context context;
    private static PlivoBackEnd.BackendListener listener;
    private static Incoming incoming;
    private static boolean isLoggedIn = false;

    public static HashMap<String, Object> options = new HashMap<String, Object>()
    {{
        put("enableTracking", true);
    }};

    static String getUsername(Context ctx) {
        return PrefManager.getUsername(ctx);
    }

    static String getPassword(Context ctx) {
        return PrefManager.getDecryptedPassword(ctx);
    }

    static String getDeviceToken() {
        Context ctx = (Context) options.get("sharedContext");
        if (ctx == null) return "";
        mSharedPreferences = ctx.getSharedPreferences("plivo_refs", Context.MODE_PRIVATE);
        return mSharedPreferences.getString("token", "");
    }

    static void setDeviceToken(String newDeviceToken) {
        Context ctx = (Context) options.get("sharedContext");
        if (ctx == null) return;
        mSharedPreferences = ctx.getSharedPreferences("plivo_refs", Context.MODE_PRIVATE);
        mSharedPreferences.edit().putString("token", newDeviceToken).apply();
    }

    static PlivoBackEnd.BackendListener getBackendListener() {
        return (PlivoBackEnd.BackendListener) options.get("listener");
    }

    static void setBackendListener(PlivoBackEnd.BackendListener backendListener) {
        listener = backendListener;
        options.put("listener", listener);
    }

    static boolean getLoggedinStatus() {
        return isLoggedIn;
    }

    static void setLoggedinStatus(boolean status) {
        isLoggedIn = status;
    }

    static Incoming getIncoming() {
        return incoming;
    }

    static void setIncoming(Incoming data) {
        incoming = data;
    }

    static String from(String fromContact, String fromSip) {
        String from = TextUtils.isEmpty(fromContact) ?
                (TextUtils.isEmpty(fromSip) ? "" : fromSip) :
                fromContact;
        return from.contains("\"") ?
                from.substring(from.indexOf("\"") + 1, from.lastIndexOf("\"")) :
                from;
    }

    static String to(String toSip) {
        if (TextUtils.isEmpty(toSip)) return "";
        int colon = toSip.indexOf(":");
        int at = toSip.indexOf("@");
        if (colon != -1 && at != -1 && at > colon) {
            return toSip.substring(colon + 1, at);
        }
        return toSip;
    }
}
