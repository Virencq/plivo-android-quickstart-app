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
import android.net.Uri;
import androidx.appcompat.app.AlertDialog;
import android.os.Build;
import android.os.Bundle;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.text.TextUtils;
import android.util.Log;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.Button;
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
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.plivo.endpoint.Incoming;
import com.plivo.endpoint.Outgoing;
import com.plivo.plivosimplequickstart.PlivoBackEnd.STATE;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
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
    private boolean isSpeakerOn = false, isHoldOn = false, isMuteOn = false;
    private Object callData;
    private int previousAudioMode = AudioManager.MODE_NORMAL;
    private boolean previousSpeaker;
    private boolean audioInUse;
    private String lastDestination = "";
    private String pendingDialNumber;
    private boolean resumed;
    private AlertDialog dialConfirmation;
    private Vibrator vibrator;
    private RecentCallsAdapter recentsAdapter;

    private static String getTimestamp() {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(new Date());
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        setupDialerControls();
        if (savedInstanceState != null) pendingDialNumber = savedInstanceState.getString("pendingDialNumber");
        receiveDialIntent(getIntent());
        ActionBar actionBar = getSupportActionBar();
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

    private void setupDialerControls() {
        EditText callText = findViewById(R.id.call_text);
        if (callText != null) {
            // Permanently suppress Android soft QWERTY keyboard from opening over the keypad
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                callText.setShowSoftInputOnFocus(false);
            }
            if (!TextUtils.isEmpty(pendingDialNumber)) {
                callText.setText(pendingDialNumber);
                callText.setSelection(pendingDialNumber.length());
            }
        }

        // Setup Recent Calls RecyclerView
        RecyclerView recyclerRecents = findViewById(R.id.recycler_recents);
        if (recyclerRecents != null) {
            recyclerRecents.setLayoutManager(new LinearLayoutManager(this));
            List<CallItem> recentCalls = CallHistoryManager.getRecentCalls(this);
            recentsAdapter = new RecentCallsAdapter(recentCalls, item -> {
                EditText field = findViewById(R.id.call_text);
                if (field != null) {
                    field.setText(item.getNumber());
                    field.setSelection(item.getNumber().length());
                }
            });
            recyclerRecents.setAdapter(recentsAdapter);
        }

        ImageButton btnBackspace = findViewById(R.id.btn_backspace);
        if (btnBackspace != null) {
            btnBackspace.setOnClickListener(v -> {
                EditText field = findViewById(R.id.call_text);
                if (field != null) {
                    int selectionStart = field.getSelectionStart();
                    int selectionEnd = field.getSelectionEnd();
                    if (selectionStart != selectionEnd) {
                        field.getText().delete(selectionStart, selectionEnd);
                    } else if (selectionStart > 0) {
                        field.getText().delete(selectionStart - 1, selectionStart);
                    }
                }
            });
            btnBackspace.setOnLongClickListener(v -> {
                EditText field = findViewById(R.id.call_text);
                if (field != null) {
                    field.setText("");
                }
                return true;
            });
        }

        ImageButton btnOpenSettings = findViewById(R.id.btn_open_settings);
        if (btnOpenSettings != null) {
            btnOpenSettings.setOnClickListener(v -> {
                if (callData != null) {
                    Toast.makeText(MainActivity.this, "End the current call before changing settings.", Toast.LENGTH_SHORT).show();
                    return;
                }
                startActivity(new Intent(MainActivity.this, AccountSettingsActivity.class));
            });
        }

        Button btnZero = findViewById(R.id.btn_key_0);
        if (btnZero != null) {
            btnZero.setOnLongClickListener(v -> {
                EditText field = findViewById(R.id.call_text);
                if (field != null) {
                    int start = Math.max(field.getSelectionStart(), 0);
                    int end = Math.max(field.getSelectionEnd(), 0);
                    field.getText().replace(Math.min(start, end), Math.max(start, end), "+", 0, 1);
                }
                return true;
            });
        }
    }

    private void refreshRecentCalls() {
        if (recentsAdapter != null) {
            recentsAdapter.updateData(CallHistoryManager.getRecentCalls(this));
        }
    }

    public void onKeypadClick(View view) {
        if (!(view instanceof Button)) return;
        String text = ((Button) view).getText().toString();
        String key = text.split("\n")[0];
        EditText field = findViewById(R.id.call_text);
        if (field != null) {
            int start = Math.max(field.getSelectionStart(), 0);
            int end = Math.max(field.getSelectionEnd(), 0);
            field.getText().replace(Math.min(start, end), Math.max(start, end), key, 0, key.length());
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (intent != null && Intent.ACTION_VIEW.equals(intent.getAction())) {
            receiveDialIntent(intent);
            presentPendingDial();
            return;
        }
        String action = intent != null ? intent.getAction() : null;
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

    /** Handles deep-link intents (wacrm-dialer://dial?number=...) safely. */
    private void receiveDialIntent(Intent intent) {
        if (intent == null || !Intent.ACTION_VIEW.equals(intent.getAction())) return;
        // Consume intent so re-entry or orientation changes do not re-trigger
        setIntent(new Intent(this, MainActivity.class));

        Uri uri = intent.getData();
        if (uri == null) return;

        String scheme = uri.getScheme();
        if (!"wacrm-dialer".equalsIgnoreCase(scheme) && !"newaydialer".equalsIgnoreCase(scheme)) return;
        if (!"dial".equalsIgnoreCase(uri.getHost())) return;

        if (callData != null) {
            Toast.makeText(this, "Active call in progress. Deep-link number not applied.", Toast.LENGTH_SHORT).show();
            return;
        }

        try {
            String rawNumber = uri.getQueryParameter("number");
            if (TextUtils.isEmpty(rawNumber)) {
                Toast.makeText(this, "No number provided in deep link.", Toast.LENGTH_SHORT).show();
                return;
            }
            String parsedNumber = DialDestination.parse(rawNumber);
            pendingDialNumber = parsedNumber;

            EditText field = findViewById(R.id.call_text);
            if (field != null) {
                field.setText(parsedNumber);
                field.setSelection(parsedNumber.length());
            }
            Log.d(LOG_TAG, "[" + getTimestamp() + "] Deep link populated number: " + parsedNumber);
        } catch (IllegalArgumentException ex) {
            Log.w(LOG_TAG, "[" + getTimestamp() + "] Invalid deep link number", ex);
            Toast.makeText(this, "Invalid number received from deep link.", Toast.LENGTH_LONG).show();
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
            if (callData != null) {
                Toast.makeText(this, "End the current call before changing settings.", Toast.LENGTH_SHORT).show();
                return true;
            }
            startActivity(new Intent(this, AccountSettingsActivity.class));
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        refreshRecentCalls();
        if (PermissionChecker.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) return;
        registerBackendListener();
        if (callData != null) return; // Never discard an active call on foreground resume.
        if (((App) getApplication()).backend().isRegistered()) {
            updateUI(STATE.IDLE, null);
            Incoming incoming = Utils.getIncoming();
            if (incoming != null) updateUI(STATE.RINGING, incoming);
            presentPendingDial();
        } else if (PrefManager.isAccountConfigured(this)) {
            loginWithToken();
        } else {
            updateUnconfiguredUI();
        }
    }

    @Override
    protected void onPause() {
        resumed = false;
        super.onPause();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString("pendingDialNumber", pendingDialNumber);
    }

    private void presentPendingDial() {
        if (!resumed || pendingDialNumber == null || callData != null || isFinishing()
                || (dialConfirmation != null && dialConfirmation.isShowing())) return;
        if (PermissionChecker.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED
                || !((App) getApplication()).backend().isRegistered()) return;
        final String number = pendingDialNumber;
        dialConfirmation = new AlertDialog.Builder(this)
                .setTitle("Call from WACRM")
                .setMessage(number)
                .setNegativeButton(android.R.string.cancel, (dialog, which) -> pendingDialNumber = null)
                .setPositiveButton("Call", (dialog, which) -> {
                    pendingDialNumber = null;
                    beginDial(number);
                })
                .setOnCancelListener(dialog -> pendingDialNumber = null)
                .create();
        dialConfirmation.show();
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
            return;
        }
        PlivoBackEnd backend = ((App) getApplication()).backend();
        if (backend.isRegistered()) {
            updateUI(STATE.IDLE, null);
            presentPendingDial();
        } else {
            View callButton = findViewById(R.id.call_btn);
            if (callButton != null) callButton.setEnabled(false);
            TextView status = findViewById(R.id.logged_in_as);
            if (status != null) status.setText("Registering with Plivo...");
            backend.connect(PrefManager.getUsername(this), PrefManager.getDecryptedPassword(this));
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
        TextView callerState = findViewById(R.id.caller_state);
        switch (state) {
            case PROGRESS:
                if (callerState != null) callerState.setText("Connecting...");
                break;
            case RINGING:
                if (callerState != null) callerState.setText(Constants.RINGING_LABEL);
                break;
            case ANSWERED:
                Log.d(LOG_TAG, "[" + getTimestamp() + "] Call ANSWERED, starting call timer");
                startTimer();
                break;
            case REJECTED:
                Log.w(LOG_TAG, "[" + getTimestamp() + "] Call REJECTED by recipient or server");
                Toast.makeText(this, "Call rejected. Check Plivo call logs, endpoint application and authorized caller ID.", Toast.LENGTH_LONG).show();
                resetCallUI();
                break;
            case INVALID:
                Log.e(LOG_TAG, "[" + getTimestamp() + "] Call INVALID - destination or SDK error");
                Toast.makeText(this, "Call failed. Check SIP routing and destination in Plivo call logs.", Toast.LENGTH_LONG).show();
                resetCallUI();
                break;
            case HANGUP:
                Log.d(LOG_TAG, "[" + getTimestamp() + "] Call HANGUP / Ended");
                resetCallUI();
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
                prepareCallAudio();
                setContentView(R.layout.call);
                TextView callerName = (TextView) findViewById(R.id.caller_name);
                if (callerName != null) callerName.setText(title);
                startTimer();
                CallHistoryManager.addCall(this, title, "INCOMING");
                break;

            case RINGING:
                notificationDialog(title, incoming);
                break;
            case HANGUP:
            case REJECTED:
            case INVALID:
                removeNotification(Constants.NOTIFICATION_ID);
                resetCallUI();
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
        if (callTimer != null) {
            callTimer.cancel();
            callTimer = null;
        }
        tick = 0;
    }

    private void prepareCallAudio() {
        AudioManager manager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        if (manager == null || audioInUse) return;
        previousAudioMode = manager.getMode();
        previousSpeaker = manager.isSpeakerphoneOn();
        audioInUse = true;
        manager.setMode(AudioManager.MODE_IN_COMMUNICATION);
        manager.setSpeakerphoneOn(false);
        isSpeakerOn = false;
    }

    private void resetCallUI() {
        cancelTimer();
        callData = null;
        isHoldOn = isMuteOn = isSpeakerOn = false;
        AudioManager manager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        if (manager != null && audioInUse) {
            manager.setSpeakerphoneOn(previousSpeaker);
            manager.setMode(previousAudioMode);
        }
        audioInUse = false;
        setContentView(R.layout.activity_main);
        setupDialerControls();
        EditText number = findViewById(R.id.call_text);
        if (number != null) number.setText(lastDestination);
        if (((App) getApplication()).backend().isRegistered()) {
            updateUI(STATE.IDLE, null);
        } else {
            updateUnconfiguredUI();
        }
        refreshRecentCalls();
    }

    private void makeCall(String destination) {
        try {
            Outgoing outgoing = ((App) getApplication()).backend().getOutgoing();
            if (outgoing == null) {
                throw new IllegalStateException("No outgoing call object");
            }
            callData = outgoing;
            CallHistoryManager.addCall(this, destination, "OUTGOING");
            boolean result = outgoing.call(destination);
            Log.d(LOG_TAG, "Dial request accepted locally=" + result + "; CallId=" + outgoing.getCallId());
            if (result) return;
        } catch (RuntimeException ex) {
            Log.w(LOG_TAG, "Could not initiate SIP call", ex);
        }
        Toast.makeText(this, "SIP call could not start. Check endpoint registration and routing.", Toast.LENGTH_LONG).show();
        resetCallUI();
    }

    public void onClickBtnMakeCall(View view) {
        if (callData != null) return;
        EditText phone = findViewById(R.id.call_text);
        if (phone == null) return;
        final String destination;
        try {
            destination = DialDestination.parse(phone.getText().toString());
        } catch (IllegalArgumentException ex) {
            phone.setError(ex.getMessage());
            return;
        }
        pendingDialNumber = null;
        beginDial(destination);
    }

    private void beginDial(String destination) {
        if (callData != null) return;
        if (PermissionChecker.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "Allow microphone access before calling.", Toast.LENGTH_LONG).show();
            return;
        }
        if (!((App) getApplication()).backend().isRegistered()) {
            Toast.makeText(this, "Endpoint is not registered with Plivo. Check Account Settings.", Toast.LENGTH_LONG).show();
            return;
        }
        lastDestination = destination;
        prepareCallAudio();
        setContentView(R.layout.call);
        TextView callerName = findViewById(R.id.caller_name);
        TextView callerState = findViewById(R.id.caller_state);
        if (callerName != null) callerName.setText(destination);
        if (callerState != null) callerState.setText("Connecting...");
        makeCall(destination);
    }

    public void onClickBtnEndCall(View view) {
        try {
            endCall();
            resetCallUI();
        } catch (RuntimeException ex) {
            Log.w(LOG_TAG, "SDK hangup failed", ex);
            Toast.makeText(this, "Hangup failed. Retry or verify the call in Plivo.", Toast.LENGTH_LONG).show();
        }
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
            audioManager.setMode(AudioManager.MODE_IN_COMMUNICATION);
        } else {
            isSpeakerOn = true;
            btn.setImageResource(R.drawable.speaker_selected);
            audioManager.setMode(AudioManager.MODE_IN_COMMUNICATION);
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
                    if (callData == null) updateUI(STATE.IDLE, null);
                    presentPendingDial();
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
                if (callData instanceof Outgoing || data == null) return;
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
                if (!(callData instanceof Outgoing) || data == null) return;
                Object activeCallId = ((Outgoing) callData).getCallId();
                Object callbackCallId = data.getCallId();
                String activeId = activeCallId != null ? activeCallId.toString() : "";
                String eventId = callbackCallId != null ? callbackCallId.toString() : "";
                if (!TextUtils.isEmpty(activeId) && !TextUtils.isEmpty(eventId)
                        && !activeId.equals(eventId)) return;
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
