package com.plivo.plivosimplequickstart;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

public class PrefManager {
    private static final String PREF_NAME = "agentos_dialer_prefs";
    private static final String KEY_USERNAME = "pref_username";
    private static final String KEY_ENCRYPTED_PASSWORD = "pref_encrypted_password";
    private static final String KEY_DOMAIN = "pref_domain";
    private static final String KEY_CALLER_ID = "pref_caller_id";
    private static final String KEY_AUTO_CONNECT = "pref_auto_connect";
    private static final String KEY_ENGINE_TYPE = "pref_engine_type";
    private static final String KEY_AGENTOS_SERVER_URL = "pref_agentos_server_url";

    public static final String DEFAULT_DOMAIN = "phone.plivo.com";
    public static final String DEFAULT_AGENTOS_SERVER_URL = "https://agentos.justlast.in";

    private static SharedPreferences getPrefs(Context context) {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public static void saveAccount(Context context, String username, String password, String domain, String callerId) {
        SharedPreferences.Editor editor = getPrefs(context).edit();
        editor.putString(KEY_USERNAME, username != null ? username.trim() : "");
        if (!TextUtils.isEmpty(password)) {
            String encryptedPass = SecurityUtils.encrypt(context, password);
            editor.putString(KEY_ENCRYPTED_PASSWORD, encryptedPass);
        } else {
            editor.remove(KEY_ENCRYPTED_PASSWORD);
        }
        editor.putString(KEY_DOMAIN, !TextUtils.isEmpty(domain) ? domain.trim() : DEFAULT_DOMAIN);
        editor.putString(KEY_CALLER_ID, callerId != null ? callerId.trim() : "");
        editor.putBoolean(KEY_AUTO_CONNECT, true);
        editor.apply();
    }

    public static String getUsername(Context context) {
        return getPrefs(context).getString(KEY_USERNAME, "");
    }

    public static String getDecryptedPassword(Context context) {
        String encrypted = getPrefs(context).getString(KEY_ENCRYPTED_PASSWORD, "");
        if (TextUtils.isEmpty(encrypted)) {
            return "";
        }
        return SecurityUtils.decrypt(context, encrypted);
    }

    public static String getDomain(Context context) {
        return getPrefs(context).getString(KEY_DOMAIN, DEFAULT_DOMAIN);
    }

    public static String getCallerId(Context context) {
        return getPrefs(context).getString(KEY_CALLER_ID, "");
    }

    public static boolean isAutoConnectEnabled(Context context) {
        return getPrefs(context).getBoolean(KEY_AUTO_CONNECT, true);
    }

    public static boolean isAccountConfigured(Context context) {
        return !TextUtils.isEmpty(getUsername(context)) && !TextUtils.isEmpty(getDecryptedPassword(context));
    }

    public static String getEngineType(Context context) {
        return getPrefs(context).getString(KEY_ENGINE_TYPE, "SIP_PLIVO");
    }

    public static void setEngineType(Context context, String engineType) {
        getPrefs(context).edit().putString(KEY_ENGINE_TYPE, engineType).apply();
    }

    public static String getAgentosServerUrl(Context context) {
        return getPrefs(context).getString(KEY_AGENTOS_SERVER_URL, DEFAULT_AGENTOS_SERVER_URL);
    }

    public static void setAgentosServerUrl(Context context, String url) {
        getPrefs(context).edit().putString(KEY_AGENTOS_SERVER_URL, url != null ? url.trim() : DEFAULT_AGENTOS_SERVER_URL).apply();
    }

    public static void clearAccount(Context context) {
        SharedPreferences.Editor editor = getPrefs(context).edit();
        editor.remove(KEY_USERNAME);
        editor.remove(KEY_ENCRYPTED_PASSWORD);
        editor.remove(KEY_DOMAIN);
        editor.remove(KEY_CALLER_ID);
        editor.putBoolean(KEY_AUTO_CONNECT, false);
        editor.apply();
    }
}
