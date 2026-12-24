package com.plivo.plivosimplequickstart;

public class WebRTCDiagnostics {
    public String engineType = "WEBRTC_AGENTOS";
    public String signalingState = "DISCONNECTED";
    public String iceState = "NEW";
    public String iceCandidateType = "srflx";
    public String codec = "Opus (48kHz/Stereo)";
    public long rttMs = 0;
    public long jitterMs = 0;
    public double packetLossPercent = 0.0;
    public int micAudioLevel = 0;
    public int receivedAudioLevel = 0;
    public long packetsSent = 0;
    public long packetsReceived = 0;
    public String audioOutputDevice = "Speaker";
    public String callSessionId = "N/A";
    public String lastSanitizedError = "None";
    public boolean oneWayAudioDetected = false;

    public void updateAudioLevels(int mic, int rx) {
        this.micAudioLevel = mic;
        this.receivedAudioLevel = rx;
        // One-way audio warning if packets arrive but rx volume is 0 or vice versa during active call
        if (packetsReceived > 50 && rx == 0 && mic > 5) {
            this.oneWayAudioDetected = true;
            this.lastSanitizedError = "Possible One-Way Audio: Remote audio level is zero.";
        } else {
            this.oneWayAudioDetected = false;
        }
    }
}
