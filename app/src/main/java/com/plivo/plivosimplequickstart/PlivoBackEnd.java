package com.plivo.plivosimplequickstart;

import android.text.TextUtils;
import android.util.Log;

import com.google.android.gms.tasks.OnSuccessListener;
import com.google.firebase.iid.FirebaseInstanceId;
import com.google.firebase.iid.InstanceIdResult;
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
    private BackendListener listener;
    private boolean isConnecting = false;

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

    public boolean isConnecting() {
        return isConnecting;
    }

    public void connect(final String username, final String password) {
        if (endpoint == null || TextUtils.isEmpty(username) || TextUtils.isEmpty(password)) {
            Log.e(LOG_TAG, "[" + getTimestamp() + "] connect failed: missing parameters");
            return;
        }
        isConnecting = true;
        Log.d(LOG_TAG, "[" + getTimestamp() + "] Requesting FCM token for connect");
        FirebaseInstanceId.getInstance().getInstanceId().addOnSuccessListener(new OnSuccessListener<InstanceIdResult>() {
            @Override
            public void onSuccess(InstanceIdResult instanceIdResult) {
                String token = instanceIdResult != null ? instanceIdResult.getToken() : "";
                Log.d(LOG_TAG, "[" + getTimestamp() + "] FCM token retrieved, calling login");
                login(username, password, token);
            }
        });
    }

    public void login(String username, String password, String newToken) {
        if (endpoint != null && !TextUtils.isEmpty(username) && !TextUtils.isEmpty(password)) {
            Log.d(LOG_TAG, "[" + getTimestamp() + "] Logging in as endpoint username: " + username);
            if (!TextUtils.isEmpty(newToken)) {
                endpoint.login(username, password, newToken);
            } else {
                endpoint.login(username, password);
            }
            Utils.setDeviceToken(newToken);
        } else {
            isConnecting = false;
            Log.e(LOG_TAG, "[" + getTimestamp() + "] login failed: endpoint, username or password is missing");
        }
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

    public void logout() {
        isConnecting = false;
        if (endpoint != null) {
            Log.d(LOG_TAG, "[" + getTimestamp() + "] endpoint.logout() invoked");
            endpoint.logout();
        }
        Utils.setLoggedinStatus(false);
    }

    public boolean isRegistered() {
        boolean loggedIn = Utils.getLoggedinStatus();
        boolean sdkRegistered = (endpoint != null) && endpoint.getRegistered();
        boolean result = loggedIn || sdkRegistered;
        Log.d(LOG_TAG, "[" + getTimestamp() + "] isRegistered check: " + result + " (loggedIn: " + loggedIn + ", sdkRegistered: " + sdkRegistered + ")");
        return result;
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
        isConnecting = false;
        Log.d(LOG_TAG, "[" + getTimestamp() + "] CALLBACK onLogin: Successful registration with Plivo");
        Utils.setLoggedinStatus(true);
        if (listener != null) listener.onLogin(true);
    }

    @Override
    public void onLogout() {
        isConnecting = false;
        Log.d(LOG_TAG, "[" + getTimestamp() + "] CALLBACK onLogout: Unregistered from Plivo");
        Utils.setLoggedinStatus(false);
        if (listener != null) listener.onLogout();
    }

    @Override
    public void onLoginFailed() {
        isConnecting = false;
        Log.e(LOG_TAG, "[" + getTimestamp() + "] CALLBACK onLoginFailed: Registration failed with Plivo");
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
        if (listener != null) listener.onIncomingCall(incoming, STATE.HANGUP);
    }

    @Override
    public void onIncomingCallInvalid(Incoming incoming) {
        Log.e(LOG_TAG, "[" + getTimestamp() + "] CALLBACK onIncomingCallInvalid");
    }

    @Override
    public void onIncomingCallRejected(Incoming incoming) {
        Log.d(LOG_TAG, "[" + getTimestamp() + "] CALLBACK onIncomingCallRejected");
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
