package com.plivo.plivosimplequickstart;

import android.util.Log;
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
    private Outgoing currentOutgoing;

    private static String getTimestamp() {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(new Date());
    }

    static PlivoBackEnd newInstance() {
        return new PlivoBackEnd();
    }

    public void init(boolean log) {
        String tsStart = getTimestamp();
        Log.d(LOG_TAG, "[" + tsStart + "] START: PlivoBackEnd.init");
        try {
            if (Utils.options.get("context") == null && App.getContext() != null) {
                Utils.options.put("context", App.getContext());
                Utils.options.put("sharedContext", App.getContext());
            }
            endpoint = Endpoint.newInstance(log, this, Utils.options);
            Log.d(LOG_TAG, "[" + getTimestamp() + "] END: Endpoint.newInstance returned endpoint=" + endpoint);
        } catch (Throwable t) {
            Log.e(LOG_TAG, "[" + getTimestamp() + "] EXCEPTION in Endpoint.newInstance", t);
        }
    }

    public void setListener(BackendListener listener) {
        this.listener = listener;
    }

    public void login(String username, String password, String newToken) {
        String ts = getTimestamp();
        Log.d(LOG_TAG, "[" + ts + "] START: endpoint.login for username: " + username);
        if (endpoint != null && username != null && password != null) {
            try {
                endpoint.login(username, password, newToken != null ? newToken : "");
                Utils.setDeviceToken(newToken);
                Log.d(LOG_TAG, "[" + getTimestamp() + "] END: endpoint.login invoked");
            } catch (Throwable t) {
                Log.e(LOG_TAG, "[" + getTimestamp() + "] EXCEPTION in endpoint.login", t);
            }
        } else {
            Log.e(LOG_TAG, "[" + ts + "] ERROR: endpoint, username or password is null");
        }
    }

    public boolean loginForIncoming(String username, String password, String newToken) {
        String ts = getTimestamp();
        Log.d(LOG_TAG, "[" + ts + "] START: loginForIncoming for username: " + username);
        if (endpoint != null && username != null && password != null) {
            try {
                boolean result = endpoint.login(username, password, newToken != null ? newToken : "");
                Log.d(LOG_TAG, "[" + getTimestamp() + "] END: loginForIncoming result=" + result);
                return result;
            } catch (Throwable t) {
                Log.e(LOG_TAG, "[" + getTimestamp() + "] EXCEPTION in loginForIncoming", t);
            }
        }
        return false;
    }

    public void logout() {
        String ts = getTimestamp();
        Log.d(LOG_TAG, "[" + ts + "] START: endpoint.logout()");
        if (endpoint != null) {
            try {
                endpoint.logout();
                Log.d(LOG_TAG, "[" + getTimestamp() + "] END: endpoint.logout() invoked");
            } catch (Throwable t) {
                Log.e(LOG_TAG, "[" + getTimestamp() + "] EXCEPTION in endpoint.logout()", t);
            }
        }
        Utils.setLoggedinStatus(false);
    }

    public boolean isRegistered() {
        String ts = getTimestamp();
        boolean registered = false;
        try {
            registered = (endpoint != null) && endpoint.getRegistered();
            Log.d(LOG_TAG, "[" + ts + "] isRegistered check: " + registered + " (logged in status: " + Utils.getLoggedinStatus() + ")");
        } catch (Throwable t) {
            Log.e(LOG_TAG, "[" + ts + "] EXCEPTION in isRegistered()", t);
        }
        return registered;
    }

    public Outgoing getOutgoing() {
        String ts = getTimestamp();
        Log.d(LOG_TAG, "[" + ts + "] START: endpoint.createOutgoingCall()");
        if (endpoint != null) {
            try {
                currentOutgoing = endpoint.createOutgoingCall();
                Log.d(LOG_TAG, "[" + getTimestamp() + "] END: endpoint.createOutgoingCall() returned: " + currentOutgoing);
                return currentOutgoing;
            } catch (Throwable t) {
                Log.e(LOG_TAG, "[" + getTimestamp() + "] EXCEPTION in endpoint.createOutgoingCall()", t);
            }
        }
        Log.e(LOG_TAG, "[" + ts + "] ERROR: getOutgoing failed because endpoint is null");
        return null;
    }

    public Outgoing getCurrentOutgoing() {
        return currentOutgoing;
    }

    public boolean initiateOutgoingCall(String rawDestination) {
        String ts0 = getTimestamp();
        Log.d(LOG_TAG, "[" + ts0 + "] START: initiateOutgoingCall(rawDestination='" + rawDestination + "')");

        if (endpoint == null) {
            Log.e(LOG_TAG, "[" + getTimestamp() + "] ERROR: initiateOutgoingCall failed because Endpoint is null");
            return false;
        }

        boolean isReg = false;
        try {
            isReg = endpoint.getRegistered();
            Log.d(LOG_TAG, "[" + getTimestamp() + "] endpoint.getRegistered() returned: " + isReg);
        } catch (Throwable t) {
            Log.e(LOG_TAG, "[" + getTimestamp() + "] EXCEPTION during endpoint.getRegistered()", t);
        }

        if (!isReg) {
            Log.e(LOG_TAG, "[" + getTimestamp() + "] ERROR: Cannot make call because endpoint.getRegistered() is false");
            return false;
        }

        String destination = normalizeDestination(rawDestination);
        Log.d(LOG_TAG, "[" + getTimestamp() + "] Normalized destination string: '" + destination + "'");

        Log.d(LOG_TAG, "[" + getTimestamp() + "] Invoking endpoint.createOutgoingCall()...");
        try {
            currentOutgoing = endpoint.createOutgoingCall();
            Log.d(LOG_TAG, "[" + getTimestamp() + "] endpoint.createOutgoingCall() returned: " + currentOutgoing);
        } catch (Throwable t) {
            Log.e(LOG_TAG, "[" + getTimestamp() + "] EXCEPTION in endpoint.createOutgoingCall()", t);
            return false;
        }

        if (currentOutgoing == null) {
            Log.e(LOG_TAG, "[" + getTimestamp() + "] ERROR: currentOutgoing is null after createOutgoingCall()");
            return false;
        }

        Log.d(LOG_TAG, "[" + getTimestamp() + "] Invoking currentOutgoing.call('" + destination + "')...");
        boolean callResult = false;
        try {
            callResult = currentOutgoing.call(destination);
            String callId = null;
            try { callId = currentOutgoing.getCallId(); } catch (Throwable ignored) {}
            Log.d(LOG_TAG, "[" + getTimestamp() + "] currentOutgoing.call() returned: " + callResult + " | CallId: " + callId);
        } catch (Throwable t) {
            Log.e(LOG_TAG, "[" + getTimestamp() + "] EXCEPTION during currentOutgoing.call()", t);
        }

        return callResult;
    }

    private String normalizeDestination(String raw) {
        if (raw == null) return "";
        String trimmed = raw.trim();
        if (trimmed.startsWith("sip:") || trimmed.contains("@")) {
            return trimmed;
        }
        // Remove whitespace, hyphens, and parentheses for phone numbers
        return trimmed.replaceAll("[\\s\\-()]", "");
    }

    public void relayIncomingPushData(HashMap<String, String> incomingData) {
        String ts = getTimestamp();
        if (endpoint != null && incomingData != null && !incomingData.isEmpty()) {
            Log.d(LOG_TAG, "[" + ts + "] relayIncomingPushData invoked");
            try {
                endpoint.relayVoipPushNotification(incomingData);
            } catch (Throwable t) {
                Log.e(LOG_TAG, "[" + getTimestamp() + "] EXCEPTION in relayVoipPushNotification", t);
            }
        }
    }

    public void sendDTMF(String digit, Object callData) {
        String ts = getTimestamp();
        try {
            Log.d(LOG_TAG, "[" + ts + "] Sending DTMF digit: " + digit);
            if (callData instanceof Outgoing) {
                ((Outgoing) callData).sendDigits(digit);
            } else if (callData instanceof Incoming) {
                ((Incoming) callData).sendDigits(digit);
            }
        } catch (Throwable t) {
            Log.e(LOG_TAG, "[" + getTimestamp() + "] EXCEPTION sending DTMF digit: " + digit, t);
        }
    }

    // Plivo SDK Callbacks
    @Override
    public void onLogin() {
        Log.d(LOG_TAG, "[" + getTimestamp() + "] CALLBACK onLogin: Registration SUCCESS with Plivo server");
        Utils.setLoggedinStatus(true);
        if (listener != null) listener.onLogin(true);
    }

    @Override
    public void onLogout() {
        Log.d(LOG_TAG, "[" + getTimestamp() + "] CALLBACK onLogout: Unregistered from Plivo server");
        Utils.setLoggedinStatus(false);
        if (listener != null) listener.onLogout();
    }

    @Override
    public void onLoginFailed() {
        Log.e(LOG_TAG, "[" + getTimestamp() + "] CALLBACK onLoginFailed: Registration FAILED with Plivo server");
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
        this.currentOutgoing = outgoing;
        if (listener != null) listener.onOutgoingCall(outgoing, STATE.PROGRESS);
    }

    @Override
    public void onOutgoingCallRinging(Outgoing outgoing) {
        Log.d(LOG_TAG, "[" + getTimestamp() + "] CALLBACK onOutgoingCallRinging (RINGING): CallId=" + (outgoing != null ? outgoing.getCallId() : "null"));
        this.currentOutgoing = outgoing;
        if (listener != null) listener.onOutgoingCall(outgoing, STATE.RINGING);
    }

    @Override
    public void onOutgoingCallAnswered(Outgoing outgoing) {
        Log.d(LOG_TAG, "[" + getTimestamp() + "] CALLBACK onOutgoingCallAnswered (ANSWERED): CallId=" + (outgoing != null ? outgoing.getCallId() : "null"));
        this.currentOutgoing = outgoing;
        if (listener != null) listener.onOutgoingCall(outgoing, STATE.ANSWERED);
    }

    @Override
    public void onOutgoingCallRejected(Outgoing outgoing) {
        Log.w(LOG_TAG, "[" + getTimestamp() + "] CALLBACK onOutgoingCallRejected (REJECTED): CallId=" + (outgoing != null ? outgoing.getCallId() : "null"));
        if (listener != null) listener.onOutgoingCall(outgoing, STATE.REJECTED);
        this.currentOutgoing = null;
    }

    @Override
    public void onOutgoingCallHangup(Outgoing outgoing) {
        Log.d(LOG_TAG, "[" + getTimestamp() + "] CALLBACK onOutgoingCallHangup (HANGUP): CallId=" + (outgoing != null ? outgoing.getCallId() : "null"));
        if (listener != null) listener.onOutgoingCall(outgoing, STATE.HANGUP);
        this.currentOutgoing = null;
    }

    @Override
    public void onOutgoingCallInvalid(Outgoing outgoing) {
        Log.e(LOG_TAG, "[" + getTimestamp() + "] CALLBACK onOutgoingCallInvalid (INVALID): CallId=" + (outgoing != null ? outgoing.getCallId() : "null"));
        if (listener != null) listener.onOutgoingCall(outgoing, STATE.INVALID);
        this.currentOutgoing = null;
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
