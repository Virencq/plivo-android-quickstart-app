package com.plivo.plivosimplequickstart;

import android.content.Context;
import android.media.AudioManager;
import android.util.Log;

import org.webrtc.AudioSource;
import org.webrtc.AudioTrack;
import org.webrtc.DataChannel;
import org.webrtc.DefaultVideoDecoderFactory;
import org.webrtc.DefaultVideoEncoderFactory;
import org.webrtc.IceCandidate;
import org.webrtc.MediaConstraints;
import org.webrtc.MediaStream;
import org.webrtc.PeerConnection;
import org.webrtc.PeerConnectionFactory;
import org.webrtc.RtpReceiver;

import org.webrtc.SessionDescription;

import java.util.ArrayList;

import java.util.List;
import java.util.UUID;

public class AgentOSWebRTCEngine implements CallingEngine, AgentOSSignalingClient.SignalingListener {
    private static final String TAG = "AgentOSWebRTC";

    private Context context;
    private EngineListener listener;
    private PeerConnectionFactory peerConnectionFactory;
    private PeerConnection peerConnection;
    private AudioTrack localAudioTrack;
    private AgentOSSignalingClient signalingClient;
    private WebRTCDiagnostics diagnostics = new WebRTCDiagnostics();

    private boolean isRegistered = false;
    private String currentCallSessionId;
    private String activeDestination;
    private String serverUrl = "https://agentos.justlast.in";

    @Override
    public void init(Context context, EngineListener listener) {
        this.context = context.getApplicationContext();
        this.listener = listener;
        initWebRTC();
    }

    private void initWebRTC() {
        try {
            PeerConnectionFactory.InitializationOptions initializationOptions =
                    PeerConnectionFactory.InitializationOptions.builder(context)
                            .setEnableInternalTracer(true)
                            .createInitializationOptions();
            PeerConnectionFactory.initialize(initializationOptions);

            PeerConnectionFactory.Options options = new PeerConnectionFactory.Options();
            peerConnectionFactory = PeerConnectionFactory.builder()
                    .setOptions(options)
                            .createPeerConnectionFactory();

            Log.d(TAG, "PeerConnectionFactory initialized successfully");
        } catch (Exception ex) {
            Log.e(TAG, "WebRTC Initialization Error", ex);
        }
    }

    @Override
    public void connect(String username, String password, String serverUrl) {
        if (serverUrl != null && !serverUrl.trim().isEmpty()) {
            this.serverUrl = serverUrl;
        }
        diagnostics.engineType = "WEBRTC_AGENTOS";
        diagnostics.signalingState = "CONNECTING";

        signalingClient = new AgentOSSignalingClient(this.serverUrl, password, this);
        signalingClient.connect();
    }

    @Override
    public void disconnect() {
        if (signalingClient != null) {
            signalingClient.disconnect();
            signalingClient = null;
        }
        isRegistered = false;
        diagnostics.signalingState = "DISCONNECTED";
        if (listener != null) listener.onRegistrationStateChanged(false, "Disconnected");
    }

    @Override
    public boolean isRegistered() {
        return isRegistered;
    }

    @Override
    public void makeCall(String destination, String callSessionId) {
        this.activeDestination = destination;
        this.currentCallSessionId = (callSessionId != null && !callSessionId.isEmpty()) ?
                callSessionId : UUID.randomUUID().toString();

        diagnostics.callSessionId = this.currentCallSessionId;
        diagnostics.iceState = "CHECKING";

        createPeerConnection();

        MediaConstraints audioConstraints = new MediaConstraints();
        audioConstraints.mandatory.add(new MediaConstraints.KeyValuePair("googEchoCancellation", "true"));
        audioConstraints.mandatory.add(new MediaConstraints.KeyValuePair("googAutoGainControl", "true"));
        audioConstraints.mandatory.add(new MediaConstraints.KeyValuePair("googNoiseSuppression", "true"));

        AudioSource audioSource = peerConnectionFactory.createAudioSource(audioConstraints);
        localAudioTrack = peerConnectionFactory.createAudioTrack("ARDAMSa0", audioSource);
        localAudioTrack.setEnabled(true);

        List<String> mediaStreamLabels = new ArrayList<>();
        mediaStreamLabels.add("ARDAMS");
        peerConnection.addTrack(localAudioTrack, mediaStreamLabels);

        MediaConstraints sdpConstraints = new MediaConstraints();
        sdpConstraints.mandatory.add(new MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"));
        sdpConstraints.mandatory.add(new MediaConstraints.KeyValuePair("OfferToReceiveVideo", "false"));

        peerConnection.createOffer(new SimpleSdpObserver() {
            @Override
            public void onCreateSuccess(SessionDescription sdp) {
                peerConnection.setLocalDescription(new SimpleSdpObserver(), sdp);
                if (signalingClient != null) {
                    signalingClient.sendOffer(sdp.description, destination, currentCallSessionId);
                }
                if (listener != null) {
                    listener.onCallStateChanged(CallState.CONNECTING, destination, "Negotiating WebRTC SDP");
                }
            }
        }, sdpConstraints);
    }

    private void createPeerConnection() {
        List<PeerConnection.IceServer> iceServers = new ArrayList<>();
        iceServers.add(PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer());
        iceServers.add(PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer());

        PeerConnection.RTCConfiguration rtcConfig = new PeerConnection.RTCConfiguration(iceServers);
        rtcConfig.sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN;

        peerConnection = peerConnectionFactory.createPeerConnection(rtcConfig, new PeerConnectionObserverAdapter() {
            @Override
            public void onIceCandidate(IceCandidate candidate) {
                if (signalingClient != null) {
                    signalingClient.sendIceCandidate(candidate.sdpMid, candidate.sdpMLineIndex, candidate.sdp, currentCallSessionId);
                }
            }

            @Override
            public void onIceConnectionChange(PeerConnection.IceConnectionState newState) {
                Log.d(TAG, "ICE Connection State: " + newState.name());
                diagnostics.iceState = newState.name();
                if (newState == PeerConnection.IceConnectionState.CONNECTED || newState == PeerConnection.IceConnectionState.COMPLETED) {
                    if (listener != null) {
                        listener.onCallStateChanged(CallState.CONNECTED, activeDestination, "WebRTC Audio Active");
                    }
                } else if (newState == PeerConnection.IceConnectionState.FAILED) {
                    diagnostics.lastSanitizedError = "ICE Connection Failed";
                    if (listener != null) {
                        listener.onCallStateChanged(CallState.FAILED, activeDestination, "ICE Failed");
                    }
                }
            }
        });
    }

    @Override
    public void answerCall() {
        if (listener != null) listener.onCallStateChanged(CallState.CONNECTED, activeDestination, "Call Answered");
    }

    @Override
    public void rejectCall() {
        endCall();
    }

    @Override
    public void endCall() {
        if (currentCallSessionId != null && signalingClient != null) {
            signalingClient.sendHangup(currentCallSessionId);
        }
        if (peerConnection != null) {
            peerConnection.close();
            peerConnection = null;
        }
        diagnostics.iceState = "IDLE";
        if (listener != null) listener.onCallStateChanged(CallState.DISCONNECTED, activeDestination, "Call Ended");
    }

    @Override
    public void toggleMute(boolean mute) {
        if (localAudioTrack != null) {
            localAudioTrack.setEnabled(!mute);
        }
    }

    @Override
    public void toggleSpeaker(boolean speaker) {
        AudioManager audioManager = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        if (audioManager != null) {
            audioManager.setSpeakerphoneOn(speaker);
            diagnostics.audioOutputDevice = speaker ? "Speaker" : "Earpiece";
        }
    }

    @Override
    public void toggleHold(boolean hold) {
        toggleMute(hold);
    }

    @Override
    public EngineType getType() {
        return EngineType.WEBRTC_AGENTOS;
    }

    @Override
    public WebRTCDiagnostics getDiagnostics() {
        return diagnostics;
    }

    // SignalingListener Callbacks
    @Override
    public void onConnected() {
        isRegistered = true;
        diagnostics.signalingState = "CONNECTED";
        if (listener != null) listener.onRegistrationStateChanged(true, "Registered with AgentOS WebRTC");
    }

    @Override
    public void onDisconnected(String reason) {
        isRegistered = false;
        diagnostics.signalingState = "DISCONNECTED";
        if (listener != null) listener.onRegistrationStateChanged(false, "Disconnected: " + reason);
    }

    @Override
    public void onSdpOfferReceived(String sdp, String callSessionId) {
        this.currentCallSessionId = callSessionId;
        createPeerConnection();
        peerConnection.setRemoteDescription(new SimpleSdpObserver(), new SessionDescription(SessionDescription.Type.OFFER, sdp));
    }

    @Override
    public void onSdpAnswerReceived(String sdp, String callSessionId) {
        if (peerConnection != null) {
            peerConnection.setRemoteDescription(new SimpleSdpObserver(), new SessionDescription(SessionDescription.Type.ANSWER, sdp));
        }
    }

    @Override
    public void onIceCandidateReceived(String sdpMid, int sdpMLineIndex, String candidate) {
        if (peerConnection != null) {
            peerConnection.addIceCandidate(new IceCandidate(sdpMid, sdpMLineIndex, candidate));
        }
    }

    @Override
    public void onCallTerminated(String callSessionId, String reason) {
        endCall();
    }

    @Override
    public void onError(String error) {
        diagnostics.lastSanitizedError = error;
        if (listener != null) listener.onRegistrationStateChanged(false, error);
    }

    // Helper Adapters for WebRTC Callbacks
    private static class SimpleSdpObserver implements org.webrtc.SdpObserver {
        @Override public void onCreateSuccess(SessionDescription sessionDescription) {}
        @Override public void onSetSuccess() {}
        @Override public void onCreateFailure(String s) {}
        @Override public void onSetFailure(String s) {}
    }

    private static class PeerConnectionObserverAdapter implements PeerConnection.Observer {
        @Override public void onSignalingChange(PeerConnection.SignalingState signalingState) {}
        @Override public void onIceConnectionChange(PeerConnection.IceConnectionState iceConnectionState) {}
        @Override public void onIceConnectionReceivingChange(boolean b) {}
        @Override public void onIceGatheringChange(PeerConnection.IceGatheringState iceGatheringState) {}
        @Override public void onIceCandidate(IceCandidate iceCandidate) {}
        @Override public void onIceCandidatesRemoved(IceCandidate[] iceCandidates) {}
        @Override public void onAddStream(MediaStream mediaStream) {}
        @Override public void onRemoveStream(MediaStream mediaStream) {}
        @Override public void onDataChannel(DataChannel dataChannel) {}
        @Override public void onRenegotiationNeeded() {}
        @Override public void onAddTrack(RtpReceiver rtpReceiver, MediaStream[] mediaStreams) {}
    }
}
