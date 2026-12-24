package com.plivo.plivosimplequickstart;

import android.content.Context;
import android.util.Log;

import com.plivo.endpoint.Incoming;
import com.plivo.endpoint.Outgoing;

import java.util.HashMap;

public class PlivoSipEngine implements CallingEngine, PlivoBackEnd.BackendListener {
    private static final String TAG = "PlivoSipEngine";

    private Context context;
    private EngineListener listener;
    private PlivoBackEnd backend;
    private WebRTCDiagnostics diagnostics = new WebRTCDiagnostics();

    @Override
    public void init(Context context, EngineListener listener) {
        this.context = context.getApplicationContext();
        this.listener = listener;
        this.backend = ((App) this.context).backend();
        this.backend.setListener(this);
        diagnostics.engineType = "SIP_PLIVO";
        diagnostics.codec = "PCMU / G.711a";
    }

    @Override
    public void connect(String username, String password, String serverUrl) {
        diagnostics.signalingState = "CONNECTING";
        backend.connect(username, password);
    }

    @Override
    public void disconnect() {
        backend.logout();
        diagnostics.signalingState = "DISCONNECTED";
        if (listener != null) listener.onRegistrationStateChanged(false, "Disconnected");
    }

    @Override
    public boolean isRegistered() {
        return backend.isRegistered();
    }

    @Override
    public void makeCall(String destination, String callSessionId) {
        try {
            Outgoing outgoing = backend.getOutgoing();
            if (outgoing != null) {
                boolean result = outgoing.call(destination);
                if (result) {
                    diagnostics.iceState = "CONNECTED";
                    if (listener != null) {
                        listener.onCallStateChanged(CallState.CONNECTING, destination, "Initiating SIP Call");
                    }
                    return;
                }
            }
        } catch (Exception ex) {
            Log.e(TAG, "SIP makeCall error", ex);
        }
        if (listener != null) listener.onCallStateChanged(CallState.FAILED, destination, "SIP Call Failed");
    }

    @Override
    public void answerCall() {
        // Handled via MainActivity incoming call logic
    }

    @Override
    public void rejectCall() {
        // Handled via MainActivity incoming call logic
    }

    @Override
    public void endCall() {
        diagnostics.iceState = "IDLE";
        if (listener != null) listener.onCallStateChanged(CallState.DISCONNECTED, "", "Call Ended");
    }

    @Override
    public void toggleMute(boolean mute) {
        // Mute handled via active Outgoing / Incoming instance in MainActivity
    }

    @Override
    public void toggleSpeaker(boolean speaker) {
        diagnostics.audioOutputDevice = speaker ? "Speaker" : "Earpiece";
    }

    @Override
    public void toggleHold(boolean hold) {
        // Hold handled via active Outgoing / Incoming instance in MainActivity
    }

    @Override
    public EngineType getType() {
        return EngineType.SIP_PLIVO;
    }

    @Override
    public WebRTCDiagnostics getDiagnostics() {
        return diagnostics;
    }

    // PlivoBackEnd.BackendListener Callbacks
    @Override
    public void onLogin(boolean success) {
        diagnostics.signalingState = success ? "CONNECTED" : "FAILED";
        if (listener != null) {
            listener.onRegistrationStateChanged(success, success ? "SIP Registered" : "SIP Login Failed");
        }
    }

    @Override
    public void onLogout() {
        diagnostics.signalingState = "DISCONNECTED";
        if (listener != null) listener.onRegistrationStateChanged(false, "SIP Logged Out");
    }

    @Override
    public void onIncomingCall(Incoming data, PlivoBackEnd.STATE callState) {
        if (listener != null) {
            listener.onIncomingCall(data != null ? data.getFromContact() : "Unknown", "SIP_INC");
        }
    }

    @Override
    public void onOutgoingCall(Outgoing data, PlivoBackEnd.STATE callState) {
        if (listener != null) {
            CallState mappedState = CallState.CONNECTING;
            if (callState == PlivoBackEnd.STATE.ANSWERED) mappedState = CallState.CONNECTED;
            else if (callState == PlivoBackEnd.STATE.HANGUP || callState == PlivoBackEnd.STATE.REJECTED) mappedState = CallState.DISCONNECTED;
            else if (callState == PlivoBackEnd.STATE.INVALID) mappedState = CallState.FAILED;
            listener.onCallStateChanged(mappedState, "", callState.name());
        }
    }

    @Override
    public void onIncomingDigit(String digit) {}

    @Override
    public void mediaMetrics(HashMap messageTemplate) {}
}
