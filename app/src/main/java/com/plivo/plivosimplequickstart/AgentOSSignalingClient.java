package com.plivo.plivosimplequickstart;

import android.util.Log;

import org.java_websocket.client.WebSocketClient;
import org.java_websocket.handshake.ServerHandshake;
import org.json.JSONObject;

import java.net.URI;
import java.util.HashMap;
import java.util.Map;

public class AgentOSSignalingClient {
    private static final String TAG = "AgentOSSignaling";

    public interface SignalingListener {
        void onConnected();
        void onDisconnected(String reason);
        void onSdpOfferReceived(String sdp, String callSessionId);
        void onSdpAnswerReceived(String sdp, String callSessionId);
        void onIceCandidateReceived(String sdpMid, int sdpMLineIndex, String candidate);
        void onCallTerminated(String callSessionId, String reason);
        void onError(String error);
    }

    private WebSocketClient webSocketClient;
    private SignalingListener listener;
    private String serverUrl;
    private String token;

    public AgentOSSignalingClient(String serverUrl, String token, SignalingListener listener) {
        this.serverUrl = serverUrl;
        this.token = token;
        this.listener = listener;
    }

    public void connect() {
        try {
            String wsUrl = serverUrl.replace("http://", "ws://").replace("https://", "wss://");
            if (!wsUrl.endsWith("/ws/webrtc")) {
                wsUrl = wsUrl + "/ws/webrtc";
            }

            Map<String, String> headers = new HashMap<>();
            if (token != null && !token.isEmpty()) {
                headers.put("Authorization", "Bearer " + token);
            }

            webSocketClient = new WebSocketClient(new URI(wsUrl), headers) {
                @Override
                public void onOpen(ServerHandshake handshakedata) {
                    Log.d(TAG, "WebSocket connected to AgentOS backend");
                    if (listener != null) listener.onConnected();
                }

                @Override
                public void onMessage(String message) {
                    Log.d(TAG, "Received signaling message: " + message);
                    handleMessage(message);
                }

                @Override
                public void onClose(int code, String reason, boolean remote) {
                    Log.w(TAG, "WebSocket closed: code=" + code + ", reason=" + reason);
                    if (listener != null) listener.onDisconnected(reason);
                }

                @Override
                public void onError(Exception ex) {
                    Log.e(TAG, "WebSocket error", ex);
                    if (listener != null) listener.onError(ex.getMessage());
                }
            };
            webSocketClient.connect();
        } catch (Exception ex) {
            Log.e(TAG, "Failed to connect WebSocket", ex);
            if (listener != null) listener.onError("Invalid server URL or network error");
        }
    }

    public void disconnect() {
        if (webSocketClient != null) {
            webSocketClient.close();
            webSocketClient = null;
        }
    }

    public boolean isConnected() {
        return webSocketClient != null && webSocketClient.isOpen();
    }

    public void sendOffer(String sdp, String destination, String callSessionId) {
        try {
            JSONObject json = new JSONObject();
            json.put("type", "offer");
            json.put("sdp", sdp);
            json.put("destination", destination);
            json.put("callSessionId", callSessionId);
            sendJson(json);
        } catch (Exception e) {
            Log.e(TAG, "Failed to send SDP offer", e);
        }
    }

    public void sendAnswer(String sdp, String callSessionId) {
        try {
            JSONObject json = new JSONObject();
            json.put("type", "answer");
            json.put("sdp", sdp);
            json.put("callSessionId", callSessionId);
            sendJson(json);
        } catch (Exception e) {
            Log.e(TAG, "Failed to send SDP answer", e);
        }
    }

    public void sendIceCandidate(String sdpMid, int sdpMLineIndex, String candidate, String callSessionId) {
        try {
            JSONObject json = new JSONObject();
            json.put("type", "candidate");
            json.put("sdpMid", sdpMid);
            json.put("sdpMLineIndex", sdpMLineIndex);
            json.put("candidate", candidate);
            json.put("callSessionId", callSessionId);
            sendJson(json);
        } catch (Exception e) {
            Log.e(TAG, "Failed to send ICE candidate", e);
        }
    }

    public void sendHangup(String callSessionId) {
        try {
            JSONObject json = new JSONObject();
            json.put("type", "hangup");
            json.put("callSessionId", callSessionId);
            sendJson(json);
        } catch (Exception e) {
            Log.e(TAG, "Failed to send hangup", e);
        }
    }

    private void sendJson(JSONObject json) {
        if (webSocketClient != null && webSocketClient.isOpen()) {
            webSocketClient.send(json.toString());
        }
    }

    private void handleMessage(String message) {
        try {
            JSONObject json = new JSONObject(message);
            String type = json.optString("type", "");
            String callSessionId = json.optString("callSessionId", "");

            switch (type) {
                case "offer":
                    if (listener != null) listener.onSdpOfferReceived(json.optString("sdp"), callSessionId);
                    break;
                case "answer":
                    if (listener != null) listener.onSdpAnswerReceived(json.optString("sdp"), callSessionId);
                    break;
                case "candidate":
                    if (listener != null) {
                        listener.onIceCandidateReceived(
                                json.optString("sdpMid"),
                                json.optInt("sdpMLineIndex"),
                                json.optString("candidate")
                        );
                    }
                    break;
                case "hangup":
                    if (listener != null) listener.onCallTerminated(callSessionId, json.optString("reason", "Call ended"));
                    break;
                case "error":
                    if (listener != null) listener.onError(json.optString("message", "Signaling error"));
                    break;
            }
        } catch (Exception ex) {
            Log.e(TAG, "Error handling signaling message", ex);
        }
    }
}
