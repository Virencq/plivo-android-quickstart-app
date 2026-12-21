package com.plivo.plivosimplequickstart;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.media.AudioManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.text.TextUtils;
import android.util.Log;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.AppCompatTextView;
import androidx.core.app.NotificationCompat;
import androidx.core.content.PermissionChecker;

import com.google.android.gms.tasks.OnSuccessListener;
import com.google.firebase.iid.FirebaseInstanceId;
import com.google.firebase.iid.InstanceIdResult;
import com.plivo.endpoint.Incoming;
import com.plivo.endpoint.Outgoing;
import com.plivo.plivosimplequickstart.PlivoBackEnd.STATE;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Timer;
import java.util.TimerTask;
import java.util.concurrent.TimeUnit;

import static com.plivo.plivosimplequickstart.Utils.HH_MM_SS;
import static com.plivo.plivosimplequickstart.Utils.MM_SS;

public class MainActivity extends AppCompatActivity implements PlivoBackEnd.BackendListener {
    private static final String LOG_TAG = "PLIVO_CALL";
    private static final int PERMISSIONS_REQUEST_CODE = 21;

    private Timer callTimer;
    private int tick;
    private ActionBar actionBar;
    private boolean isSpeakerOn = false, isHoldOn = false, isMuteOn = false;
    private Object callData;
    private Vibrator vibrator;

    private static String getTimestamp() {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(new Date());
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        actionBar = getSupportActionBar();
        if (actionBar != null) {
            actionBar.setDisplayHomeAsUpEnabled(false);
        }
        vibrator = (Vibrator) this.getSystemService(Context.VIBRATOR_SERVICE);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            if (PermissionChecker.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                init();
            } else {
                requestPermissions(new String[] { Manifest.permission.RECORD_AUDIO }, PERMISSIONS_REQUEST_CODE);
            }
        } else {
            init();
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        String action = intent.getAction();
        NotificationManager notificationManager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (Constants.ANSWER_ACTION.equals(action)) {
            answerCall();
            if (notificationManager != null) {
                notificationManager.cancel(Constants.NOTIFICATION_ID);
            }
            if (vibrator != null) {
                vibrator.cancel();
            }

        } else if(Constants.REJECT_ACTION.equals(action)) {
            rejectCall();
            if (notificationManager != null) {
                notificationManager.cancel(Constants.NOTIFICATION_ID);
            }
            if (vibrator != null) {
                vibrator.cancel();
            }
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);

        switch (requestCode) {
            case PERMISSIONS_REQUEST_CODE:
                if (grantResults != null && grantResults.length > 0 &&
                        grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                    init();
                } else {
                    Log.w(LOG_TAG, "[" + getTimestamp() + "] Record Audio permission denied by user");
                    Toast.makeText(this, "Audio permission is required for VoIP calls", Toast.LENGTH_LONG).show();
                }
                break;
        }
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.main_menu, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == R.id.action_settings) {
            startActivity(new Intent(this, AccountSettingsActivity.class));
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        if (getCurrentFocus() != null) {
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) {
                imm.hideSoftInputFromWindow(getCurrentFocus().getWindowToken(), 0);
            }
        }
        return super.dispatchTouchEvent(ev);
    }

    @Override
    protected void onResume() {
        super.onResume();
        registerBackendListener();
        if (Utils.getLoggedinStatus()) {
            updateUI(STATE.IDLE, null);
        } else if (PrefManager.isAccountConfigured(this)) {
            loginWithToken();
        } else {
            updateUnconfiguredUI();
        }
    }

    private void init() {
        registerBackendListener();
        if (!PrefManager.isAccountConfigured(this)) {
            Log.d(LOG_TAG, "[" + getTimestamp() + "] Account not configured on init, opening AccountSettingsActivity");
            updateUnconfiguredUI();
            startActivity(new Intent(this, AccountSettingsActivity.class));
        } else {
            loginWithToken();
        }
    }

    private void registerBackendListener() {
        ((App) getApplication()).backend().setListener(this);
        Utils.setBackendListener(this);
    }

    private void loginWithToken() {
        if (!PrefManager.isAccountConfigured(this)) {
            updateUnconfiguredUI();
            startActivity(new Intent(this, AccountSettingsActivity.class));
            return;
        }

        final String username = PrefManager.getUsername(this);
        final String password = PrefManager.getDecryptedPassword(this);

        if (Utils.getLoggedinStatus()) {
            Log.d(LOG_TAG, "[" + getTimestamp() + "] Already logged in as " + username);
            updateUI(STATE.IDLE, null);
            callData = Utils.getIncoming();
            if (callData != null) {
                showInCallUI(STATE.RINGING, Utils.getIncoming());
            }
        } else {
            Log.d(LOG_TAG, "[" + getTimestamp() + "] Requesting FCM token for login with username: " + username);
            FirebaseInstanceId.getInstance().getInstanceId().addOnSuccessListener(this, new OnSuccessListener<InstanceIdResult>() {
                @Override
                public void onSuccess(InstanceIdResult instanceIdResult) {
                    String token = instanceIdResult != null ? instanceIdResult.getToken() : "";
                    Log.d(LOG_TAG, "[" + getTimestamp() + "] FCM token retrieved. Logging in...");
                    ((App) getApplication()).backend().login(username, password, token);
                }
            });
        }
    }

    private void updateUnconfiguredUI() {
        View callBtn = findViewById(R.id.call_btn);
        if (callBtn != null) {
            callBtn.setEnabled(false);
        }
        TextView loggingInLabel = findViewById(R.id.logging_in_label);
        if (loggingInLabel != null) {
            loggingInLabel.setText("Status:");
        }
        TextView loggedInAs = findViewById(R.id.logged_in_as);
        if (loggedInAs != null) {
            loggedInAs.setText("Account Not Configured");
        }
    }

    /**
     * Display & Handle Outgoing Calls
     * @param state Call State
     * @param outgoing Outgoing instance
     */
    private void showOutCallUI(STATE state, Outgoing outgoing) {
        Log.d(LOG_TAG, "[" + getTimestamp() + "] showOutCallUI: state=" + state.name() + ", outgoing=" + outgoing);
        TextView callerState;
        switch (state) {
            case IDLE:
                // Handled in onClickBtnMakeCall
                break;
            case PROGRESS:
            case RINGING:
                callerState = (TextView) findViewById(R.id.caller_state);
                if (callerState != null) callerState.setText(Constants.RINGING_LABEL);
                break;
            case ANSWERED:
                Log.d(LOG_TAG, "[" + getTimestamp() + "] Call ANSWERED, starting call timer");
                startTimer();
                break;
            case REJECTED:
                cancelTimer();
                Log.w(LOG_TAG, "[" + getTimestamp() + "] Call REJECTED by recipient or server");
                Toast.makeText(this, "Call Rejected: Ensure Endpoint is assigned to an App in Plivo Console", Toast.LENGTH_LONG).show();
                setContentView(R.layout.activity_main);
                updateUI(STATE.IDLE, null);
                break;
            case INVALID:
                cancelTimer();
                Log.e(LOG_TAG, "[" + getTimestamp() + "] Call INVALID - destination or SDK error");
                Toast.makeText(this, "Call Failed: Invalid Number or Destination", Toast.LENGTH_LONG).show();
                setContentView(R.layout.activity_main);
                updateUI(STATE.IDLE, null);
                break;
            case HANGUP:
                cancelTimer();
                Log.d(LOG_TAG, "[" + getTimestamp() + "] Call HANGUP / Ended");
                setContentView(R.layout.activity_main);
                updateUI(STATE.IDLE, null);
                break;
        }
    }

    /**
     * Display & Handle Incoming Calls
     * @param state Call State
     * @param incoming Incoming instance
     */
    private void showInCallUI(STATE state, Incoming incoming) {
        Log.d(LOG_TAG, "[" + getTimestamp() + "] showInCallUI: state=" + state.name() + ", incoming=" + incoming);
        String title = (incoming != null ? Utils.from(incoming.getFromContact(), incoming.getFromSip()) : "");

        switch (state) {
            case ANSWERED:
                EditText phoneNumberText = (EditText) findViewById(R.id.call_text);
                String phoneNum = phoneNumberText != null ? phoneNumberText.getText().toString() : "";
                setContentView(R.layout.call);
                TextView callerName = (TextView) findViewById(R.id.caller_name);
                if (callerName != null) callerName.setText(phoneNum);
                startTimer();
                break;

            case RINGING:
                notificationDialog(title, incoming);
                break;
            case HANGUP:
                cancelTimer();
                setContentView(R.layout.activity_main);
                updateUI(STATE.IDLE, null);
                break;
            case REJECTED:
                removeNotification(Constants.NOTIFICATION_ID);
                break;
        }
    }

    private void notificationDialog(String title, Incoming incoming) {
        NotificationManager notificationManager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        String NOTIFICATION_CHANNEL_ID = Constants.NOTIFICATION_CHANNEL;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            @SuppressLint("WrongConstant") NotificationChannel notificationChannel = new NotificationChannel(NOTIFICATION_CHANNEL_ID, "My Notifications", NotificationManager.IMPORTANCE_MAX);
            notificationChannel.setDescription(Constants.NOTIFICATION_DESCRIPTION);
            notificationChannel.enableLights(true);
            notificationChannel.setLightColor(Color.RED);
            notificationChannel.setVibrationPattern(new long[]{0, 1000, 500, 1000});
            notificationChannel.enableVibration(true);
            if (notificationManager != null) {
                notificationManager.createNotificationChannel(notificationChannel);
            }
        }

        Intent answerIntent = new Intent(this, MainActivity.class);
        answerIntent.setAction(Constants.ANSWER_ACTION);
        int pendingIntentFlags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_ONE_SHOT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            pendingIntentFlags |= PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent AcceptIntent = PendingIntent.getActivity(this, 0, answerIntent, pendingIntentFlags);
        Intent rejectIntent = new Intent(this, MainActivity.class);
        rejectIntent.setAction(Constants.REJECT_ACTION);
        PendingIntent RejectIntent = PendingIntent.getActivity(this, 0, rejectIntent, pendingIntentFlags);

        NotificationCompat.Builder notificationBuilder = new NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID);
        notificationBuilder.setAutoCancel(true)
                .setDefaults(Notification.DEFAULT_SOUND | Notification.DEFAULT_VIBRATE)
                .setCategory(Notification.CATEGORY_CALL)
                .setWhen(System.currentTimeMillis())
                .setSmallIcon(R.mipmap.ic_launcher)
                .setTicker(Constants.NOTIFICATION_CHANNEL)
                .setPriority(Notification.PRIORITY_MAX)
                .setContentTitle(Constants.NOTIFICATION_DESCRIPTION)
                .setContentText(title)
                .addAction(android.R.drawable.ic_menu_delete, getString(R.string.reject), RejectIntent)
                .addAction(android.R.drawable.ic_menu_call, getString(R.string.answer), AcceptIntent)
                .setOngoing(true)
                .setVibrate(new long[] { 0, 100, 500, 100, 500, 100, 500, 100, 500, 100, 500})
                .setContentInfo(Constants.NOTIFICATION_DESCRIPTION);
        if (notificationManager != null) {
            notificationManager.notify(0, notificationBuilder.build());
        }

        if (vibrator != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createWaveform(new long[] { 1000, 1000, 1000, 1000, 1000 }, 3));
            } else {
                vibrator.vibrate(new long[] { 1000, 1000, 1000, 1000, 1000 }, 3);
            }
        }
    }

    private void removeNotification(int id) {
        if (vibrator != null) {
            vibrator.cancel();
        }
        NotificationManager notificationManager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (notificationManager != null) {
            notificationManager.cancel(id);
        }
    }

    private void startTimer() {
        cancelTimer();

        callTimer = new Timer(false);
        callTimer.scheduleAtFixedRate(new TimerTask() {
            @Override
            public void run() {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        int totalSeconds = tick;
                        int hours = (int) TimeUnit.SECONDS.toHours(totalSeconds);
                        int minutes = (int) TimeUnit.SECONDS.toMinutes(totalSeconds - TimeUnit.HOURS.toSeconds(hours));
                        int seconds = (int) (totalSeconds - TimeUnit.HOURS.toSeconds(hours) - TimeUnit.MINUTES.toSeconds(minutes));
                        String text = hours > 0 ? String.format(HH_MM_SS, hours, minutes, seconds) : String.format(MM_SS, minutes, seconds);
                        TextView timerTextView = (TextView) findViewById(R.id.caller_state);
                        if (timerTextView != null) {
                            timerTextView.setVisibility(View.VISIBLE);
                            timerTextView.setText(text);
                            tick++;
                        }
                    }
                });
            }
        }, 100, TimeUnit.SECONDS.toMillis(1));
    }

    private void cancelTimer() {
        if (callTimer != null) callTimer.cancel();
        tick = 0;
    }

    public void onClickBtnMakeCall(View view) {
        final String ts0 = getTimestamp();
        Log.d(LOG_TAG, "[" + ts0 + "] onClickBtnMakeCall invoked");
        EditText phoneNumberText = (EditText) findViewById(R.id.call_text);
        if (phoneNumberText == null) {
            Log.e(LOG_TAG, "[" + getTimestamp() + "] ERROR: call_text view not found");
            return;
        }

        final String rawNumber = phoneNumberText.getText().toString().trim();
        Log.d(LOG_TAG, "[" + getTimestamp() + "] Read rawNumber from call_text: '" + rawNumber + "'");

        if (TextUtils.isEmpty(rawNumber)) {
            Log.w(LOG_TAG, "[" + getTimestamp() + "] Phone number / SIP URI input is empty");
            Toast.makeText(this, Constants.OUTGOING_CALL_DIAL_HINT, Toast.LENGTH_SHORT).show();
            return;
        }

        final PlivoBackEnd backend = ((App) getApplication()).backend();
        boolean isRegistered = false;
        try {
            isRegistered = backend.isRegistered();
            Log.d(LOG_TAG, "[" + getTimestamp() + "] backend.isRegistered() returned: " + isRegistered);
        } catch (Throwable t) {
            Log.e(LOG_TAG, "[" + getTimestamp() + "] EXCEPTION checking backend.isRegistered()", t);
        }

        if (!isRegistered) {
            Log.e(LOG_TAG, "[" + getTimestamp() + "] Cannot make call: Plivo Endpoint is NOT registered");
            Toast.makeText(this, "Endpoint is not registered with Plivo. Please check settings.", Toast.LENGTH_LONG).show();
            return;
        }

        Log.d(LOG_TAG, "[" + getTimestamp() + "] Switching content view to R.layout.call...");
        setContentView(R.layout.call);

        TextView callerName = (TextView) findViewById(R.id.caller_name);
        TextView callerState = (TextView) findViewById(R.id.caller_state);
        if (callerName != null) callerName.setText(rawNumber);
        if (callerState != null) callerState.setText("Calling...");

        new Handler(Looper.getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
                String tsPost = getTimestamp();
                Log.d(LOG_TAG, "[" + tsPost + "] Executing backend.initiateOutgoingCall on main thread queue...");
                boolean initiated = false;
                try {
                    initiated = backend.initiateOutgoingCall(rawNumber);
                } catch (Throwable t) {
                    Log.e(LOG_TAG, "[" + getTimestamp() + "] EXCEPTION in backend.initiateOutgoingCall", t);
                }

                if (initiated) {
                    callData = backend.getCurrentOutgoing();
                    Log.d(LOG_TAG, "[" + getTimestamp() + "] Outgoing call initiated successfully. Active Outgoing object: " + callData);
                } else {
                    Log.e(LOG_TAG, "[" + getTimestamp() + "] Failed to initiate outgoing call. Resetting UI to main screen.");
                    Toast.makeText(MainActivity.this, "Failed to initiate call. Check registration / destination format.", Toast.LENGTH_LONG).show();
                    setContentView(R.layout.activity_main);
                    updateUI(STATE.IDLE, null);
                }
            }
        });
    }

    public void onClickBtnEndCall(View view) {
        Log.d(LOG_TAG, "[" + getTimestamp() + "] onClickBtnEndCall invoked");
        AudioManager audioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        cancelTimer();
        endCall();
        isSpeakerOn = false;
        isHoldOn = false;
        isMuteOn = false;
        if (audioManager != null) {
            audioManager.setSpeakerphoneOn(isSpeakerOn);
        }
        setContentView(R.layout.activity_main);
        updateUI(STATE.IDLE, null);
    }

    public void endCall() {
        Log.d(LOG_TAG, "[" + getTimestamp() + "] endCall invoked, callData=" + callData);
        if (callData != null) {
            if (callData instanceof Outgoing) {
                ((Outgoing) callData).hangup();
            } else if (callData instanceof Incoming) {
                ((Incoming) callData).hangup();
            }
        }
    }

    public void answerCall() {
        Log.d(LOG_TAG, "[" + getTimestamp() + "] answerCall invoked, callData=" + callData);
        if (callData != null) {
            if (callData instanceof Incoming) {
                ((Incoming) callData).answer();
                updateUI(STATE.ANSWERED, callData);
            }
        }
    }

    public void rejectCall() {
        Log.d(LOG_TAG, "[" + getTimestamp() + "] rejectCall invoked, callData=" + callData);
        if (callData != null) {
            if (callData instanceof Incoming) {
                ((Incoming) callData).reject();
            }
        }
    }

    public void onClickBtnSpeaker(View view) {
        AudioManager audioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        ImageButton btn = (ImageButton) findViewById(R.id.speaker);
        if (audioManager == null || btn == null) return;
        if (isSpeakerOn) {
            isSpeakerOn = false;
            btn.setImageResource(R.drawable.speaker);
            audioManager.setMode(AudioManager.MODE_IN_CALL);
            audioManager.setMode(AudioManager.MODE_NORMAL);
        } else {
            isSpeakerOn = true;
            btn.setImageResource(R.drawable.speaker_selected);
            audioManager.setMode(AudioManager.MODE_NORMAL);
            audioManager.setMode(AudioManager.MODE_IN_CALL);
        }
        audioManager.setSpeakerphoneOn(isSpeakerOn);
        Log.d(LOG_TAG, "[" + getTimestamp() + "] Speaker toggled: " + isSpeakerOn);
    }

    public void onClickBtnHold(View view) {
        ImageButton btn = (ImageButton) findViewById(R.id.hold);
        if (btn == null) return;
        if (isHoldOn) {
            isHoldOn = false;
            btn.setImageResource(R.drawable.hold);
            unHoldCall();
        } else {
            isHoldOn = true;
            btn.setImageResource(R.drawable.hold_selected);
            holdCall();
        }
        Log.d(LOG_TAG, "[" + getTimestamp() + "] Hold toggled: " + isHoldOn);
    }

    public void holdCall() {
        Log.d(LOG_TAG, "[" + getTimestamp() + "] holdCall invoked");
        if (callData != null) {
            if (callData instanceof Outgoing) {
                ((Outgoing) callData).hold();
            } else if (callData instanceof Incoming) {
                ((Incoming) callData).hold();
            }
        }
    }

    public void unHoldCall() {
        Log.d(LOG_TAG, "[" + getTimestamp() + "] unHoldCall invoked");
        if (callData != null) {
            if (callData instanceof Outgoing) {
                ((Outgoing) callData).unhold();
            } else if (callData instanceof Incoming) {
                ((Incoming) callData).unhold();
            }
        }
    }

    public void onClickBtnMute(View view) {
        ImageButton btn = (ImageButton) findViewById(R.id.mute);
        if (btn == null) return;
        if (isMuteOn) {
            isMuteOn = false;
            btn.setImageResource(R.drawable.mute);
            unMuteCall();
        } else {
            isMuteOn = true;
            btn.setImageResource(R.drawable.mute_selected);
            muteCall();
        }
        Log.d(LOG_TAG, "[" + getTimestamp() + "] Mute toggled: " + isMuteOn);
    }

    public void muteCall() {
        Log.d(LOG_TAG, "[" + getTimestamp() + "] muteCall invoked");
        if (callData != null) {
            if (callData instanceof Outgoing) {
                ((Outgoing) callData).mute();
            } else if (callData instanceof Incoming) {
                ((Incoming) callData).mute();
            }
        }
    }

    public void unMuteCall() {
        Log.d(LOG_TAG, "[" + getTimestamp() + "] unMuteCall invoked");
        if (callData != null) {
            if (callData instanceof Outgoing) {
                ((Outgoing) callData).unmute();
            } else if (callData instanceof Incoming) {
                ((Incoming) callData).unmute();
            }
        }
    }

    private void updateUI(PlivoBackEnd.STATE state, Object data) {
        callData = data;
        Log.d(LOG_TAG, "[" + getTimestamp() + "] updateUI: state=" + state.name() + ", callData=" + callData);

        if (state.equals(STATE.REJECTED) || state.equals(STATE.HANGUP) || state.equals(STATE.INVALID)) {
            if (data != null) {
                if (data instanceof Outgoing) {
                    showOutCallUI(state, (Outgoing) data);
                } else {
                    showInCallUI(state, (Incoming) data);
                }
            }
        } else {
            if (findViewById(R.id.call_btn) == null || findViewById(R.id.logged_in_as) == null || findViewById(R.id.logging_in_label) == null) {
                if (data != null) {
                    if (data instanceof Outgoing) {
                        showOutCallUI(state, (Outgoing) data);
                    } else {
                        showInCallUI(state, (Incoming) data);
                    }
                }
            } else {
                ((AppCompatTextView) findViewById(R.id.logging_in_label)).setText(Constants.LOGGED_IN_LABEL);
                ((AppCompatTextView) findViewById(R.id.logged_in_as)).setText(PrefManager.getUsername(this));
                findViewById(R.id.call_btn).setEnabled(true);

                if (data != null) {
                    if (data instanceof Outgoing) {
                        showOutCallUI(state, (Outgoing) data);
                    } else {
                        showInCallUI(state, (Incoming) data);
                    }
                }
            }
        }
    }

    @Override
    public void onLogin(boolean success) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                Log.d(LOG_TAG, "[" + getTimestamp() + "] onLogin callback in MainActivity: success=" + success);
                if (success) {
                    updateUI(STATE.IDLE, null);
                } else {
                    if (findViewById(R.id.call_btn) != null) {
                        findViewById(R.id.call_btn).setEnabled(false);
                    }
                    if (findViewById(R.id.logging_in_label) != null) {
                        ((AppCompatTextView) findViewById(R.id.logging_in_label)).setText("Status:");
                    }
                    if (findViewById(R.id.logged_in_as) != null) {
                        ((AppCompatTextView) findViewById(R.id.logged_in_as)).setText("Registration Failed");
                    }
                    Toast.makeText(MainActivity.this, R.string.login_failed, Toast.LENGTH_SHORT).show();
                }
            }
        });
    }

    @Override
    public void onLogout() {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                Log.d(LOG_TAG, "[" + getTimestamp() + "] onLogout callback in MainActivity");
                updateUnconfiguredUI();
            }
        });
    }

    @Override
    public void onIncomingCall(Incoming data, PlivoBackEnd.STATE callState) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                Log.d(LOG_TAG, "[" + getTimestamp() + "] onIncomingCall in MainActivity: state=" + callState);
                updateUI(callState, data);
            }
        });
    }

    @Override
    public void onOutgoingCall(Outgoing data, PlivoBackEnd.STATE callState) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                Log.d(LOG_TAG, "[" + getTimestamp() + "] onOutgoingCall in MainActivity: state=" + callState);
                updateUI(callState, data);
            }
        });
    }

    @Override
    public void onIncomingDigit(String digit) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                Log.d(LOG_TAG, "[" + getTimestamp() + "] onIncomingDigit: " + digit);
                Toast.makeText(MainActivity.this, String.format(getString(R.string.dtmf_received), digit), Toast.LENGTH_SHORT).show();
            }
        });
    }

    @Override
    public void mediaMetrics(HashMap messageTemplate) {
        Log.d(LOG_TAG, "[" + getTimestamp() + "] mediaMetrics in MainActivity");
    }
}
