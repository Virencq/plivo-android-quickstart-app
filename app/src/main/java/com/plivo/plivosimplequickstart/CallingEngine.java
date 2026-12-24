package com.plivo.plivosimplequickstart;

import android.content.Context;

public interface CallingEngine {
    enum EngineType {
        SIP_PLIVO,
        WEBRTC_AGENTOS
    }

    enum CallState {
        IDLE,
        CONNECTING,
        RINGING,
        CONNECTED,
        DISCONNECTED,
        FAILED
    }

    interface EngineListener {
        void onRegistrationStateChanged(boolean registered, String message);
        void onCallStateChanged(CallState state, String destination, String message);
        void onIncomingCall(String fromNumber, String callSessionId);
        void onDiagnosticsUpdated(WebRTCDiagnostics stats);
    }

    void init(Context context, EngineListener listener);
    void connect(String username, String password, String serverUrl);
    void disconnect();
    boolean isRegistered();
    void makeCall(String destination, String callSessionId);
    void answerCall();
    void rejectCall();
    void endCall();
    void toggleMute(boolean mute);
    void toggleSpeaker(boolean speaker);
    void toggleHold(boolean hold);
    EngineType getType();
    WebRTCDiagnostics getDiagnostics();
}
