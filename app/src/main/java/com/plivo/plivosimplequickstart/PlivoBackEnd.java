package com.plivo.plivosimplequickstart;

import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.Log;
import com.google.firebase.iid.FirebaseInstanceId;
import com.plivo.endpoint.Endpoint;
import com.plivo.endpoint.EventListener;
import com.plivo.endpoint.Incoming;
import com.plivo.endpoint.Outgoing;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;

public class PlivoBackEnd implements EventListener {

    private static final String LOG_TAG = "PLIVO_CALL";

    public enum STATE { IDLE, PROGRESS, RINGING, ANSWERED, HANGUP, REJECTED, INVALID }

    private Endpoint endpoint;
    private volatile BackendListener listener;
    private volatile boolean connecting;
    private int connectGeneration;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private static String getTimestamp() {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(new Date());
    }

    static PlivoBackEnd newInstance() {
        return new PlivoBackEnd();
    }

    public void init(boolean log) {
        Log.d(LOG_TAG, "[" + getTimestamp() + "] Endpoint.newInstance(log, this) initiating...");
        endpoint = Endpoint.newInstance(log, this);
        Log.d(LOG_TAG, "[" + getTimestamp() + "] Endpoint.newInstance created: " + (endpoint != null));
    }

    public void setListener(BackendListener listener) {
        this.listener = listener;
    }

    /** Push registration is best effort; it must not block an outbound SIP login. */
    public synchronized void connect(String username, String password) {
        if (connecting || isRegistered()) return;
        if (endpoint == null || TextUtils.isEmpty(username) || TextUtils.isEmpty(password)) {
            onLoginFailed();
            return;
        }
        connecting = true;
        final int generation = ++connectGeneration;
        final Runnable fallback = () -> beginLogin(generation, username, password, "");
        mainHandler.postDelayed(fallback, 2500);
        try {
            FirebaseInstanceId.getInstance().getInstanceId().addOnCompleteListener(task -> {
                mainHandler.removeCallbacks(fallback);
                String token = task.isSuccessful() && task.getResult() != null
                        ? task.getResult().getToken() : "";
                beginLogin(generation, username, password, token);
            });
        } catch (RuntimeException ex) {
            mainHandler.removeCallbacks(fallback);
            fallback.run();
        }
    }

    private synchronized void beginLogin(int generation, String username, String password, String token) {
        // Only one path wins, and callbacks from a disconnected account are ignored.
        if (!connecting || generation != connectGeneration) return;
        ++connectGeneration;
        boolean accepted;
        try {
            if (TextUtils.isEmpty(token)) {
                Log.i(LOG_TAG, "SIP registration without a push token (outbound enabled on success)");
                accepted = endpoint.login(username, password);
            } else {
                accepted = endpoint.login(username, password, token);
            }
            if (accepted) Utils.setDeviceToken(token);
        } catch (RuntimeException ex) {
            Log.w(LOG_TAG, "SIP registration could not be started");
            accepted = false;
        }
        if (!accepted && connecting) onLoginFailed();
    }

    public boolean isConnecting() {
        return connecting;
    }

    public boolean loginForIncoming(String username, String password, String newToken) {
        if (endpoint != null && !TextUtils.isEmpty(username) && !TextUtils.isEmpty(password)) {
            Log.d(LOG_TAG, "[" + getTimestamp() + "] loginForIncoming as username: " + username);
            if (!TextUtils.isEmpty(newToken)) {
                return endpoint.login(username, password, newToken);
            } else {
                return endpoint.login(username, password);
            }
        }
        return false;
    }

    public synchronized void logout() {
        ++connectGeneration;
        connecting = false;
        if (endpoint != null) {
            Log.d(LOG_TAG, "[" + getTimestamp() + "] endpoint.logout() invoked");
            endpoint.logout();
        }
        Utils.setLoggedinStatus(false);
    }

    public boolean isRegistered() {
        boolean registered = (endpoint != null) && endpoint.getRegistered();
        Log.d(LOG_TAG, "[" + getTimestamp() + "] isRegistered check: " + registered + " (loggedin status: " + Utils.getLoggedinStatus() + ")");
        return registered;
    }

    public Outgoing getOutgoing() {
        if (endpoint != null) {
            Outgoing outgoing = endpoint.createOutgoingCall();
            Log.d(LOG_TAG, "[" + getTimestamp() + "] endpoint.createOutgoingCall() returned: " + outgoing);
            return outgoing;
        }
        Log.e(LOG_TAG, "[" + getTimestamp() + "] getOutgoing failed: endpoint is null");
        return null;
    }

    public void relayIncomingPushData(HashMap<String, String> incomingData) {
        if (endpoint != null && incomingData != null && !incomingData.isEmpty()) {
            Log.d(LOG_TAG, "[" + getTimestamp() + "] relayVoipPushNotification invoked");
            endpoint.relayVoipPushNotification(incomingData);
        }
    }

    public void sendDTMF(String digit, Object callData) {
        try {
            Log.d(LOG_TAG, "[" + getTimestamp() + "] sendDigits: " + digit);
            if (callData instanceof Outgoing) {
                ((Outgoing) callData).sendDigits(digit);
            } else if (callData instanceof Incoming) {
                ((Incoming) callData).sendDigits(digit);
            }
        } catch (Exception e) {
            Log.e(LOG_TAG, "Error sending DTMF digit: " + digit, e);
        }
    }

    // Plivo SDK Callbacks
    @Override
    public void onLogin() {
        Log.d(LOG_TAG, "[" + getTimestamp() + "] CALLBACK onLogin: Successful registration with Plivo");
        connecting = false;
        Utils.setLoggedinStatus(true);
        if (listener != null) listener.onLogin(true);
    }

    @Override
    public void onLogout() {
        Log.d(LOG_TAG, "[" + getTimestamp() + "] CALLBACK onLogout: Unregistered from Plivo");
        connecting = false;
        Utils.setLoggedinStatus(false);
        if (listener != null) listener.onLogout();
    }

    @Override
    public void onLoginFailed() {
        Log.e(LOG_TAG, "[" + getTimestamp() + "] CALLBACK onLoginFailed: Registration failed with Plivo");
        connecting = false;
        Utils.setLoggedinStatus(false);
        if (listener != null) listener.onLogin(false);
    }

    @Override
    public void onIncomingDigitNotification(String s) {
        Log.d(LOG_TAG, "[" + getTimestamp() + "] CALLBACK onIncomingDigitNotification: " + s);
        if (listener != null) listener.onIncomingDigit(s);
    }

    @Override
    public void onIncomingCall(Incoming incoming) {
        Log.d(LOG_TAG, "[" + getTimestamp() + "] CALLBACK onIncomingCall: Ringing from " + (incoming != null ? incoming.getFromContact() : "unknown"));
        Utils.setIncoming(incoming);
        if (listener != null) listener.onIncomingCall(incoming, STATE.RINGING);
    }

    @Override
    public void onIncomingCallHangup(Incoming incoming) {
        Log.d(LOG_TAG, "[" + getTimestamp() + "] CALLBACK onIncomingCallHangup");
        Utils.setIncoming(null);
        if (listener != null) listener.onIncomingCall(incoming, STATE.HANGUP);
    }

    @Override
    public void onIncomingCallInvalid(Incoming incoming) {
        Log.e(LOG_TAG, "[" + getTimestamp() + "] CALLBACK onIncomingCallInvalid");
    }

    @Override
    public void onIncomingCallRejected(Incoming incoming) {
        Log.d(LOG_TAG, "[" + getTimestamp() + "] CALLBACK onIncomingCallRejected");
        Utils.setIncoming(null);
        if (listener != null) listener.onIncomingCall(incoming, STATE.REJECTED);
    }

    @Override
    public void onOutgoingCall(Outgoing outgoing) {
        Log.d(LOG_TAG, "[" + getTimestamp() + "] CALLBACK onOutgoingCall (PROGRESS): CallId=" + (outgoing != null ? outgoing.getCallId() : "null"));
        if (listener != null) listener.onOutgoingCall(outgoing, STATE.PROGRESS);
    }

    @Override
    public void onOutgoingCallRinging(Outgoing outgoing) {
        Log.d(LOG_TAG, "[" + getTimestamp() + "] CALLBACK onOutgoingCallRinging (RINGING): CallId=" + (outgoing != null ? outgoing.getCallId() : "null"));
        if (listener != null) listener.onOutgoingCall(outgoing, STATE.RINGING);
    }

    @Override
    public void onOutgoingCallAnswered(Outgoing outgoing) {
        Log.d(LOG_TAG, "[" + getTimestamp() + "] CALLBACK onOutgoingCallAnswered (ANSWERED): CallId=" + (outgoing != null ? outgoing.getCallId() : "null"));
        if (listener != null) listener.onOutgoingCall(outgoing, STATE.ANSWERED);
    }

    @Override
    public void onOutgoingCallRejected(Outgoing outgoing) {
        Log.w(LOG_TAG, "[" + getTimestamp() + "] CALLBACK onOutgoingCallRejected (REJECTED): CallId=" + (outgoing != null ? outgoing.getCallId() : "null"));
        if (listener != null) listener.onOutgoingCall(outgoing, STATE.REJECTED);
    }

    @Override
    public void onOutgoingCallHangup(Outgoing outgoing) {
        Log.d(LOG_TAG, "[" + getTimestamp() + "] CALLBACK onOutgoingCallHangup (HANGUP): CallId=" + (outgoing != null ? outgoing.getCallId() : "null"));
        if (listener != null) listener.onOutgoingCall(outgoing, STATE.HANGUP);
    }

    @Override
    public void onOutgoingCallInvalid(Outgoing outgoing) {
        Log.e(LOG_TAG, "[" + getTimestamp() + "] CALLBACK onOutgoingCallInvalid (INVALID): CallId=" + (outgoing != null ? outgoing.getCallId() : "null"));
        if (listener != null) listener.onOutgoingCall(outgoing, STATE.INVALID);
    }

    @Override
    public void mediaMetrics(HashMap messageTemplate){
        Log.d(LOG_TAG, "[" + getTimestamp() + "] CALLBACK mediaMetrics: " + (messageTemplate != null ? messageTemplate.toString() : "null"));
        if (listener != null ) listener.mediaMetrics(messageTemplate);
    }

    public interface BackendListener {
        void onLogin(boolean success);
        void onLogout();
        void onIncomingCall(Incoming data, STATE callState);
        void onOutgoingCall(Outgoing data, STATE callState);
        void onIncomingDigit(String digit);
        void mediaMetrics(HashMap messageTemplate);
    }
}
