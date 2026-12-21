# Plivo Voice Quickstart for Android


### Introduction

The Plivo Android SDK v2 allows you to make outgoing and receive incoming calls in your Android application.
To get started with this quickstart application follow these steps.
- **Outgoing Call:** Follow the below steps to start making outbound calls
    - [Install the Plivo Android SDK using gradle](#bullet1)
    - [Create Endpoints](#bullet2)
    - [Register and Unregister Endpoint](#bullet3)
    - [Run the app](#bullet4)
    - [Making an outgoing call](#bullet5)
- **Incoming Call:** You can enable the application to receive incoming calls in the form of push notifications using Firebase.
    
    
### System Requirements

   - Android SDK supports x86, x86_64, arm64-v8a, armeabi-v7a architectures and Android OS 6 & above.
   - You can use Android Studio or Eclipse to build this quickstart app.
   - Plivo Android SDK supports IPv6 networks. Users can make and receive calls when their device is connected to a network that uses IPv4, IPv6, or both versions of the protocol.


### <a name="bullet1"></a> Install the Plivo Android SDK using gradle

It's easy to install the Android sdk if you manage your dependencies using gradle. Simply add the following to your build.gradle under app folder and remove the aar file under plivo-android-quickstart-app/app/libs:
```
// Replace 2.0.16 with latest version
implementation 'com.plivo.endpoint:endpoint:2.0.16@aar'
```
If you don't want to use gradle, simply build project since we already have aar file by default under plivo-android-quickstart-app/app/libs. 

[SDK Reference](https://www.plivo.com/docs/sdk/client/android/reference) - More documentation related to the Voice Android SDK


### Sign up for an account
Register [here](https://console.plivo.com/accounts/register/) to get your free Plivo account today.

Below are the steps that are to be followed to successfully Sign up for a free trial account.
1. Sign up with your corporate email address
2. You will receive an activation email from Plivo. Click on the link mentioned in the email to activate your account.
3. Enter an sms enabled, non-VOIP number to complete the phone verification.

Sign up with your corporate email address

![plivo-android-quickstart-app](ReadMeImages/signup.png)

If you are facing any issues while creating a Plivo account, you can reach out to our [Support Team](https://support.plivo.com/support/home)


### <a name="bullet2"></a> Create Endpoints

You can create an endpoint from the Plivo Console and assign an application to make and receive calls after configuring the endpoint in the quickstart app.
![plivo-android-quickstart-app](ReadMeImages/endpoints.png)

**Note:** You can make use of the demo 'Direct Dial' app in your account for the endpoint which will allow you to make and receive calls for testing purposes.


### <a name="bullet3"></a> Register and Unregister Endpoints

Implement SIP register to Plivo Communication Server

To register with Plivo's SIP and Media server , use a valid sip uri account from plivo web console 
```
private Endpoint endpoint;
Endpoint endpoint = Endpoint.newInstance(true, this);

// To register with SIP Server
public void login(String username, String password) {
   endpoint.login(username, password);
}

// To register with SIP Server using device token for getting Push Notifications
public void login(String username, String password, String fcmToken) {
   endpoint.login(username, password, fcmToken);
}

// To register with SIP Server using device token and certificate id
public void login(String username, String password, String fcmToken, String certificateId) {
   endpoint.login(username, password, fcmToken, certificateId);
}

// To register with SIP Server using registration timeout
public void login(String username, String password, String regTimeout) {
   endpoint.login(username, password, regTimeout);
}

//To unregister with SIP Server
public void logout() {
   endpoint.logout();
}
```

If the registration to an endpoint succeeds the following delegate gets called 
```
@Override
public void onLogin() {
   if (loginListener != null) loginListener.onLogin(true);
}
```

If the registration to an endpoint fails the following delegate gets called 
```
@Override
public void onLoginFailed() {
   if (loginListener != null) loginListener.onLogin(false);
}
```


### <a name="bullet4"></a> Run the app
   - Clone the [repo](https://github.com/plivo/plivo-android-quickstart-app) and open plivo-android-quickstart-app.
   - Configure the SIP endpoint username and password in the app's Account Settings screen.
   - Build and run the app.  
   - After successful login make VoiceCalls.


### <a name="bullet5"></a> Making an outgoing call

###### Make an outgoing call with destination & headers:
Create PlivoOutgoingCall object , then make a call with destination and headers 
```
public Outgoing getOutgoing() {
    return endpoint.createOutgoingCall();
}
    
private void makeCall(String phoneNum) {
    Outgoing outgoing = ((App) getApplication()).backend().getOutgoing();
    if (outgoing != null) {
        outgoing.call(phoneNum);
    }
}
```

###### Make an outgoing call with destination:
Calling this method on the PlivoOutgoing object with the SIP URI would initiate an outbound call.
```
public boolean call(String dest);
```

###### Make an outgoing call with destination & custom SIP headers:
Calling this method on the PlivoOutgoing object with the SIP URI would initiate an outbound call with custom SIP headers.
```
public boolean callH(String dest, Map<String, String> headers);
```
![plivo-android-quickstart-app](ReadMeImages/outgoing.png)


### Receive an incoming call

To enable Pushkit Integration in the SDK:
Login with registerToken, create FirebaseMessagingService class and implement relayVoipPushNotification method
```
//Register pushkit token using the login method as mentioned above
public void login(String username, String password, String fcmToken) {
   endpoint.login(username, password, fcmToken);
}

//Create a FirebaseMessagingService class and call relayIncomingPushData method
public class PlivoFCMService extends FirebaseMessagingService {
    @Override
    public void onMessageReceived(RemoteMessage remoteMessage) {
        super.onMessageReceived(remoteMessage);
        if (remoteMessage.getData() != null) {
            ((App) getApplication()).backend().relayIncomingPushData(new HashMap<>(remoteMessage.getData()));
            startActivity(new Intent(this, MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            );
        }
    }
}

//receive and pass on (incoming call information or a message) to SDK using relayVoipPushNotification method.
public void relayIncomingPushData(HashMap<String, String> incomingData) {
    if (incomingData != null && !incomingData.isEmpty()) {
        endpoint.relayVoipPushNotification(incomingData);
    }
}

incomingData is the Map object forwarded by the firebase push notification. This will enable the application to receive incoming calls even the app is not in foreground.
```
incomingData is the Map object forwarded by the firebase push notification. This will enable the application to receive incoming calls even if the app is not in the foreground.

Please refer to this [guide](https://www.plivo.com/docs/sdk/client/android/reference#setting-up-push-notification) to learn about Generating VoIP Certificate

![plivo-android-quickstart-app](ReadMeImages/incoming.png)


## Native dialer outbound test (India)

This branch still uses the **bundled legacy Plivo Android SDK**, which Plivo no longer supports. This is a routing and diagnostics update, not a migration to PJSIP or proof of native calling success.

### 1. Test Direct Dial first

1. In your India-region Plivo organization, edit or create a dedicated test SIP endpoint. Assign **Direct Dial** as its application. Keep the existing inbound phone number's Flow or AgentOS application unchanged.
2. Open Account Settings in the APK and enter the full generated endpoint username (or its `sip:username@phone.plivo.com` address) and endpoint password. Do not use the account Auth ID or Auth Token.
3. Save & Connect and wait for Registered. Firebase push token acquisition has a 2.5-second fallback to ordinary SIP registration; a missing push token no longer prevents an outbound test. Background incoming calls may not work without push.
4. Enter your own authorized Indian test phone number and press Call. National numbers and formatted +91 numbers are normalized to E.164; the APK dials once without a mobile callback. Check that the destination rings, an authorized caller ID appears, and two-way earpiece audio works.
5. Inspect Plivo Call Logs for the call UUID and hangup cause. The APK's `PLIVO_CALL` log distinguishes local request submission from asynchronous ringing, answered and failed events.

### 2. Optional fixed-destination Flow test

If the console exposes a published application SIP URI for a dedicated test Flow, and that Flow forwards to your own authorized test phone, enter `sip:APP_ID@app.plivo.com` (replace APP_ID with the numeric ID) in the dialer. The Flow must be reachable by the registered endpoint and appropriately SIP-authenticated.

This is a fixed-destination diagnostic, not dynamic dialing. In the browser Test Flow, `Start.call.to` contains an application URI, not the customer number. Custom header mappings in the new Flow builder remain unverified; the dialer does not guess them or send an untrusted caller ID.

### 3. Production routing (requires AgentOS integration)

Create a separate Plivo XML Application for staff outbound calls. Its proposed HTTPS Answer URL is `https://agentos.justlast.in/api/v1/telephony/softphone/answer` (verify it is implemented and deployed first). Assign the application to each employee's SIP endpoint, not the public inbound number.

Plivo supplies the dialed destination in its `To` parameter when using number dialing from an endpoint. AgentOS must verify webhook signatures, authorize the endpoint against active staff and organization, normalize the destination, enforce permitted destinations and caller ID/consent rules, and return Plivo Dial XML. Client-side checks are not an authorization boundary. Session recording and recording/completion callbacks should update WACRM via AgentOS.

For India, both call legs must comply with media anchoring requirements, and the authorized number series must match the call purpose; fixed-line numbers cannot be used for promotional calls under Plivo's published India rules.

### WACRM mobile handoff

The existing Android APK is a thin SIP media client. WACRM owns customer details, lead status, and call history. The APK does not record or transcribe calls locally and does not receive Plivo account API credentials. Recording, transcription and persistence, when enabled and appropriately disclosed, remain server-side responsibilities.

From an Android Chrome user click, navigate to:

```text
intent://dial?number=%2B919876543210#Intent;scheme=wacrm-dialer;package=com.plivo.plivosimplequickstart;end
```

The APK receives the encoded customer number, validates it, waits for microphone permission and SIP registration if needed, and displays a native Call/Cancel confirmation. A custom URI is not proof of WACRM identity, so it must not silently place billable calls. If single-tap immediate dialing is required later, use an authenticated, short-lived, single-use server-authorized dial ticket instead. Do not put auth tokens, SIP passwords or customer contact history into links.

The APK does not use a callback to the employee's SIM. It handles SIP media, earpiece, speaker, mute and hangup. PJSIP migration is only necessary if the existing legacy SDK fails the Android interoperability tests.

### Troubleshooting and migration

- **Registration failed:** verify the SIP endpoint's enabled state, credentials, account region and network.
- **Dial failed or no ring:** check Plivo call logs for the exact failure reason and actual From/To; local request acceptance is not proof of connection.
- **Answered but no audio:** verify earpiece, speaker, microphone permission, network, and two-way media.
- Modern Android production release should migrate the legacy SDK to a supported SIP stack (PJSIP or Linphone SDK), then verify Telecom integration, earpiece/Bluetooth routing, background calling and current Android versions. That migration is separate from this diagnostic update.

### Build and test

Use JDK 11 or 17, Android SDK 33 and the repository's Gradle wrapper:

```sh
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

On Windows use `gradlew.bat`. APKs are under `app/build/outputs/apk/debug/`. Unit tests cover destination/username parsing only, not actual Plivo calls.

Official references:
- [Plivo SIP endpoints and Direct Dial](https://www.plivo.com/docs/voice/concepts/sip-endpoint)
- [Dial XML](https://www.plivo.com/docs/voice/xml/routing)
- [Record XML](https://www.plivo.com/docs/voice/xml/record)
- [Deprecated mobile SDKs and alternatives](https://docs.plivo.com/docs/voice/client/androidios/overview)
- [India calling regulations](https://www.plivo.com/docs/voice/concepts/india-calling)

License: MIT
