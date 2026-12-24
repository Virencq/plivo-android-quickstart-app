package com.plivo.plivosimplequickstart;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.view.MenuItem;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AppCompatActivity;

import com.plivo.endpoint.Incoming;
import com.plivo.endpoint.Outgoing;

import java.util.HashMap;

public class AccountSettingsActivity extends AppCompatActivity implements PlivoBackEnd.BackendListener {

    private EditText editUsername;
    private EditText editPassword;
    private EditText editAgentosUrl;
    private RadioGroup radioGroupEngine;
    private RadioButton radioEngineSip;
    private RadioButton radioEngineWebrtc;
    private ImageButton btnTogglePassword;
    private Button btnSaveConnect;
    private Button btnOpenDiagnostics;
    private Button btnDisconnect;
    private View statusIndicatorDot;
    private TextView statusTitleText;
    private TextView statusDetailText;

    private boolean isPasswordVisible = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_account_settings);

        ActionBar actionBar = getSupportActionBar();
        if (actionBar != null) {
            actionBar.setDisplayHomeAsUpEnabled(true);
            actionBar.setTitle(R.string.account_settings);
        }

        editUsername = findViewById(R.id.edit_username);
        editPassword = findViewById(R.id.edit_password);
        editAgentosUrl = findViewById(R.id.edit_agentos_url);
        radioGroupEngine = findViewById(R.id.radio_group_engine);
        radioEngineSip = findViewById(R.id.radio_engine_sip);
        radioEngineWebrtc = findViewById(R.id.radio_engine_webrtc);
        btnTogglePassword = findViewById(R.id.btn_toggle_password);
        btnSaveConnect = findViewById(R.id.btn_save_connect);
        btnOpenDiagnostics = findViewById(R.id.btn_open_diagnostics);
        btnDisconnect = findViewById(R.id.btn_disconnect);
        statusIndicatorDot = findViewById(R.id.status_indicator_dot);
        statusTitleText = findViewById(R.id.status_title_text);
        statusDetailText = findViewById(R.id.status_detail_text);

        // Load saved credentials & engine settings
        String savedUsername = PrefManager.getUsername(this);
        String savedPassword = PrefManager.getDecryptedPassword(this);
        String savedEngine = PrefManager.getEngineType(this);
        String savedUrl = PrefManager.getAgentosServerUrl(this);

        if (!TextUtils.isEmpty(savedUsername)) {
            editUsername.setText(savedUsername);
        }
        if (!TextUtils.isEmpty(savedPassword)) {
            editPassword.setText(savedPassword);
        }
        if (editAgentosUrl != null) {
            editAgentosUrl.setText(savedUrl);
        }

        if ("WEBRTC_AGENTOS".equalsIgnoreCase(savedEngine)) {
            if (radioEngineWebrtc != null) radioEngineWebrtc.setChecked(true);
        } else {
            if (radioEngineSip != null) radioEngineSip.setChecked(true);
        }

        // Password visibility toggle
        btnTogglePassword.setOnClickListener(v -> {
            isPasswordVisible = !isPasswordVisible;
            if (isPasswordVisible) {
                editPassword.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
            } else {
                editPassword.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
            }
            editPassword.setSelection(editPassword.getText().length());
        });

        // Technical Diagnostics Button
        if (btnOpenDiagnostics != null) {
            btnOpenDiagnostics.setOnClickListener(v -> {
                startActivity(new Intent(AccountSettingsActivity.this, DiagnosticsActivity.class));
            });
        }

        btnSaveConnect.setOnClickListener(v -> saveAndConnect());
        btnDisconnect.setOnClickListener(v -> disconnectAccount());

        registerBackendListener();
        updateStatusUI();
    }

    private void registerBackendListener() {
        ((App) getApplication()).backend().setListener(this);
        Utils.setBackendListener(this);
    }

    private void updateStatusUI() {
        PlivoBackEnd backend = ((App) getApplication()).backend();
        boolean loggedIn = backend.isRegistered();
        btnSaveConnect.setEnabled(!backend.isConnecting());
        if (loggedIn) {
            statusIndicatorDot.setBackgroundColor(Color.parseColor("#10B981")); // Green
            statusTitleText.setText("Status: Registered");
            statusDetailText.setText("Connected as " + PrefManager.getUsername(this));
        } else {
            statusIndicatorDot.setBackgroundColor(Color.parseColor("#EF4444")); // Red
            statusTitleText.setText("Status: Disconnected");
            statusDetailText.setText("Enter credentials to connect");
        }
    }

    private void saveAndConnect() {
        final String username;
        try {
            username = DialDestination.endpointUsername(editUsername.getText().toString());
        } catch (IllegalArgumentException ex) {
            editUsername.setError(ex.getMessage());
            return;
        }
        String password = editPassword.getText().toString();

        if (TextUtils.isEmpty(username) || TextUtils.isEmpty(password)) {
            Toast.makeText(this, "Username and password are required", Toast.LENGTH_SHORT).show();
            return;
        }

        // Save selected engine & AgentOS server URL
        String selectedEngine = (radioGroupEngine != null && radioGroupEngine.getCheckedRadioButtonId() == R.id.radio_engine_webrtc) ?
                "WEBRTC_AGENTOS" : "SIP_PLIVO";
        PrefManager.setEngineType(this, selectedEngine);

        if (editAgentosUrl != null) {
            PrefManager.setAgentosServerUrl(this, editAgentosUrl.getText().toString());
        }

        PlivoBackEnd backend = ((App) getApplication()).backend();
        if (backend.isConnecting()) return;
        if (backend.isRegistered()) {
            if (username.equals(PrefManager.getUsername(this))
                    && password.equals(PrefManager.getDecryptedPassword(this))) {
                updateStatusUI();
            } else {
                Toast.makeText(this, "Disconnect current account before changing credentials.", Toast.LENGTH_LONG).show();
            }
            return;
        }

        PrefManager.saveAccount(this, username, password, PrefManager.DEFAULT_DOMAIN, "");
        if (!PrefManager.isAccountConfigured(this)) {
            Toast.makeText(this, "Could not securely save credentials.", Toast.LENGTH_LONG).show();
            return;
        }

        statusIndicatorDot.setBackgroundColor(Color.parseColor("#F59E0B")); // Amber
        statusTitleText.setText("Status: Connecting...");
        statusDetailText.setText("Authenticating with " + selectedEngine + "...");

        btnSaveConnect.setEnabled(false);
        backend.connect(username, password);
    }

    private void disconnectAccount() {
        PrefManager.clearAccount(this);
        ((App) getApplication()).backend().logout();
        editUsername.setText("");
        editPassword.setText("");
        updateStatusUI();
        Toast.makeText(this, R.string.logout_success, Toast.LENGTH_SHORT).show();
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    @Override
    public void onLogin(boolean success) {
        runOnUiThread(() -> {
            btnSaveConnect.setEnabled(true);
            if (success) {
                updateStatusUI();
                Toast.makeText(AccountSettingsActivity.this, "Registration Successful", Toast.LENGTH_SHORT).show();
            } else {
                statusIndicatorDot.setBackgroundColor(Color.parseColor("#EF4444"));
                statusTitleText.setText("Status: Registration Failed");
                statusDetailText.setText("Check credentials and network.");
                Toast.makeText(AccountSettingsActivity.this, R.string.login_failed, Toast.LENGTH_SHORT).show();
            }
        });
    }

    @Override
    public void onLogout() {
        runOnUiThread(this::updateStatusUI);
    }

    @Override
    public void onIncomingCall(Incoming data, PlivoBackEnd.STATE callState) {}

    @Override
    public void onOutgoingCall(Outgoing data, PlivoBackEnd.STATE callState) {}

    @Override
    public void onIncomingDigit(String digit) {}

    @Override
    public void mediaMetrics(HashMap messageTemplate) {}
}
