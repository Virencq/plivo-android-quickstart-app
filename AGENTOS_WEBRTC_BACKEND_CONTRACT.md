# AgentOS WebRTC Media Bridge Backend Integration Contract

## 1. Overview & Architecture

This contract specifies the WebRTC signaling protocols, API endpoints, authentication mechanisms, and call lifecycle event schemas for integrating the **AgentOS Android Softphone** with the **AgentOS Media Bridge Backend**.

```
+------------------+         WebSocket / REST         +----------------------+         PSTN / SIP          +------------------+
|                  |  ----------------------------->  |                      |  ----------------------->   |                  |
|  AgentOS Android |                                  | AgentOS Media Bridge |                               |  Customer Phone  |
|  APK (WebRTC)    |  <-----------------------------  | Backend              |  <-----------------------   |  (PSTN Network)  |
|                  |         Bi-directional Audio     |                      |                             |                  |
+------------------+         via Opus / SRTP          +----------------------+                             +------------------+
                                                                 |
                                                                 v
                                                      +----------------------+
                                                      | RustFS Recording /   |
                                                      | AI Summary & WACRM   |
                                                      +----------------------+
```

---

## 2. Authentication & Multi-Tenancy Headers

All HTTPS REST endpoints and WebSocket upgrade handshakes require JWT Bearer Authentication.

```http
Authorization: Bearer <JWT_EMPLOYEE_ACCESS_TOKEN>
X-Tenant-ID: <ORGANIZATION_UUID>
X-Employee-ID: <EMPLOYEE_UUID>
```

---

## 3. WebSocket Signaling Endpoint

- **URL**: `wss://agentos.justlast.in/ws/webrtc`
- **Protocol**: JSON-over-WebSocket

### 3.1 Client -> Server Signaling Messages

#### A. Send SDP Offer (Initiate Outbound Call)
```json
{
  "type": "offer",
  "callSessionId": "550e8400-e29b-41d4-a716-446655440000",
  "destination": "+919876543210",
  "tenantId": "org_tenant_12345",
  "sdp": "v=0\r\no=- 123456 2 IN IP4 127.0.0.1\r\ns=-\r\nt=0 0\r\nm=audio 9 UDP/TLS/RTP/SAVPF 111 0 8 106\r\na=rtpmap:111 opus/48000/2\r\n..."
}
```

#### B. Send ICE Candidate
```json
{
  "type": "candidate",
  "callSessionId": "550e8400-e29b-41d4-a716-446655440000",
  "sdpMid": "0",
  "sdpMLineIndex": 0,
  "candidate": "candidate:1 1 UDP 2122260223 192.168.1.100 54321 typ host"
}
```

#### C. Hangup Call
```json
{
  "type": "hangup",
  "callSessionId": "550e8400-e29b-41d4-a716-446655440000",
  "reason": "USER_TERMINATED"
}
```

---

### 3.2 Server -> Client Signaling Messages

#### A. Send SDP Answer (Media Bridge Negotiated)
```json
{
  "type": "answer",
  "callSessionId": "550e8400-e29b-41d4-a716-446655440000",
  "sdp": "v=0\r\no=- 654321 2 IN IP4 35.200.100.50\r\ns=-\r\nt=0 0\r\nm=audio 10004 UDP/TLS/RTP/SAVPF 111\r\na=rtpmap:111 opus/48000/2\r\n..."
}
```

#### B. Remote ICE Candidate
```json
{
  "type": "candidate",
  "callSessionId": "550e8400-e29b-41d4-a716-446655440000",
  "sdpMid": "0",
  "sdpMLineIndex": 0,
  "candidate": "candidate:2 1 UDP 1686052607 35.200.100.50 3478 typ srflx raddr 0.0.0.0 rport 0"
}
```

#### C. Incoming Call Notification (FCM Push / WS Event)
```json
{
  "type": "incoming_call",
  "callSessionId": "987e6543-e29b-41d4-a716-112233445566",
  "fromNumber": "+919876543210",
  "customerName": "Ritesh Sharma",
  "leadId": "lead_9921"
}
```

---

## 4. FCM Push Payload Specification (WACRM Click-To-Call)

When a salesperson clicks "Call" in WACRM on PC, AgentOS sends an FCM high-priority data push to the Android APK:

```json
{
  "to": "/topics/employee_uuid_12345",
  "priority": "high",
  "data": {
    "action": "WACRM_CLICK_TO_CALL",
    "callSessionId": "550e8400-e29b-41d4-a716-446655440000",
    "number": "+919876543210",
    "customerName": "Ritesh Sharma",
    "engine": "WEBRTC_AGENTOS",
    "serverUrl": "https://agentos.justlast.in"
  }
}
```

---

## 5. Media Credentials & STUN/TURN Discovery Endpoint

- **Endpoint**: `GET /api/v1/webrtc/media-credentials`

### Response Schema:
```json
{
  "status": "success",
  "data": {
    "stunServers": [
      "stun:stun.l.google.com:19302",
      "stun:agentos.justlast.in:3478"
    ],
    "turnServers": [
      {
        "urls": "turn:turn.agentos.justlast.in:3478?transport=udp",
        "username": "temp_user_8f2a",
        "credential": "secure_secret_token"
      }
    ],
    "preferredCodec": "Opus",
    "maxBitrateKbps": 64
  }
}
```

---

## 6. Call Recording & Both-Party Audio Synchronization

1. Both salesperson microphone audio (uplink) and customer PSTN audio (downlink) are recorded directly on the AgentOS Media Bridge.
2. Recordings are streamed directly to RustFS bucket `s3://agentos-recordings/tenants/{tenant_id}/{call_session_id}.wav`.
3. Post-call pipeline triggers automatic Whisper transcription, AI summarization, and updates WACRM lead activity timeline.
