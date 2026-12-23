package com.plivo.plivosimplequickstart;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class CallHistoryManager {
    private static final String PREF_NAME = "agentos_call_history";
    private static final String KEY_RECENT_CALLS = "recent_calls_json";
    private static final int MAX_RECENT_CALLS = 30;

    public static void addCall(Context context, String number, String type) {
        if (context == null || TextUtils.isEmpty(number)) return;
        List<CallItem> calls = getRecentCalls(context);

        String timeStr = new SimpleDateFormat("h:mm a", Locale.US).format(new Date());
        CallItem newItem = new CallItem(number, timeStr, type);

        // Remove duplicates if same number called recently, then add to top
        for (int i = 0; i < calls.size(); i++) {
            if (number.equals(calls.get(i).getNumber())) {
                calls.remove(i);
                break;
            }
        }
        calls.add(0, newItem);

        if (calls.size() > MAX_RECENT_CALLS) {
            calls = calls.subList(0, MAX_RECENT_CALLS);
        }

        saveRecentCalls(context, calls);
    }

    public static List<CallItem> getRecentCalls(Context context) {
        List<CallItem> list = new ArrayList<>();
        if (context == null) return list;

        SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        String jsonStr = prefs.getString(KEY_RECENT_CALLS, "");
        if (TextUtils.isEmpty(jsonStr)) return list;

        try {
            JSONArray array = new JSONArray(jsonStr);
            for (int i = 0; i < array.length(); i++) {
                JSONObject obj = array.getJSONObject(i);
                String num = obj.optString("number", "");
                String time = obj.optString("timestamp", "");
                String type = obj.optString("type", "OUTGOING");
                if (!TextUtils.isEmpty(num)) {
                    list.add(new CallItem(num, time, type));
                }
            }
        } catch (Exception e) {
            // Log or ignore parse error
        }
        return list;
    }

    private static void saveRecentCalls(Context context, List<CallItem> list) {
        try {
            JSONArray array = new JSONArray();
            for (CallItem item : list) {
                JSONObject obj = new JSONObject();
                obj.put("number", item.getNumber());
                obj.put("timestamp", item.getTimestamp());
                obj.put("type", item.getType());
                array.put(obj);
            }
            SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
            prefs.edit().putString(KEY_RECENT_CALLS, array.toString()).apply();
        } catch (Exception e) {
            // Ignore
        }
    }
}
