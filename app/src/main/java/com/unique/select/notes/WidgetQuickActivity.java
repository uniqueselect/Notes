package com.unique.select.notes;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.biometrics.BiometricManager;
import android.hardware.biometrics.BiometricPrompt;
import android.os.Build;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Minimal single-field inline prompt for Home Screen Widget input (replicates Notification RemoteInput
 * with zero floating workspace card or extra UI) plus BAL-safe Notification Share trampoline.
 */
public final class WidgetQuickActivity extends Activity {
    private static final String LOCK_PREFS = "unique_select_locks";
    private static final int REQ_CRED = 4401;

    private LinearLayout rootBox;
    private boolean unlocked = false;
    private volatile boolean bioBusy = false;
    private int activeStage = 1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        if (NotesStealthManager.isWidgetsSuppressed(this)) {
            finish();
            return;
        }
        Intent initIntent = getIntent();
        if (initIntent != null && "share_direct".equals(initIntent.getStringExtra("native_action"))) {
            handleDirectShare(initIntent);
            finish();
            return;
        }

        if (initIntent != null && initIntent.hasExtra("stage")) {
            activeStage = initIntent.getIntExtra("stage", 1);
        } else {
            activeStage = NoteNotificationHelper.getDraftState(this).optInt("stage", 1);
        }
        if (activeStage < 1 || activeStage > 7) activeStage = 1;

        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE
                | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);

        rootBox = new LinearLayout(this);
        rootBox.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#F50B1728"));
        bg.setCornerRadius(dp(14));
        bg.setStroke(dp(1), Color.parseColor("#8838BDF8"));
        rootBox.setBackground(bg);
        rootBox.setPadding(dp(12), dp(10), dp(12), dp(10));
        setContentView(rootBox);

        if (getWindow() != null) {
            getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            getWindow().setGravity(Gravity.BOTTOM);
        }

        if (isLockRequired()) {
            renderLockBar();
            SharedPreferences lp = getSharedPreferences(LOCK_PREFS, Context.MODE_PRIVATE);
            if (lp.getBoolean("use_biometric", false)) {
                launchBiometricGate();
            }
        } else {
            unlocked = true;
            renderInlineInputBar();
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (intent != null && "share_direct".equals(intent.getStringExtra("native_action"))) {
            handleDirectShare(intent);
            finish();
            return;
        }
        if (intent != null && intent.hasExtra("stage")) {
            activeStage = intent.getIntExtra("stage", 1);
            if (activeStage < 1 || activeStage > 7) activeStage = 1;
        }
        if (unlocked) renderInlineInputBar();
    }

    private void handleDirectShare(Intent in) {
        String stTitle = in.getStringExtra("share_title");
        String stText = in.getStringExtra("share_text");
        if (stText != null && !stText.isEmpty()) {
            try {
                ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) cm.setPrimaryClip(ClipData.newPlainText(stTitle == null ? "Notes" : stTitle, stText));
            } catch (Exception ignored) { }
            Intent send = new Intent(Intent.ACTION_SEND)
                    .setType("text/plain")
                    .putExtra(Intent.EXTRA_SUBJECT, stTitle == null ? "Notes" : stTitle)
                    .putExtra(Intent.EXTRA_TEXT, stText);
            try { startActivity(Intent.createChooser(send, "Share Note")); } catch (Exception ignored) { }
        }
    }

    private boolean isLockRequired() {
        return getSharedPreferences(LOCK_PREFS, Context.MODE_PRIVATE).getBoolean("app_lock", false);
    }

    private void renderLockBar() {
        rootBox.removeAllViews();
        SharedPreferences lp = getSharedPreferences(LOCK_PREFS, Context.MODE_PRIVATE);
        boolean useBio = lp.getBoolean("use_biometric", false);
        String method = lp.getString("lock_method", "pin");
        boolean hasPin = lp.contains("sec_app_pin_hash");
        boolean hasPass = lp.contains("sec_app_password_hash");
        final boolean isPassMode = "password".equals(method) || (!hasPin && hasPass);

        TextView lbl = new TextView(this);
        lbl.setText("Unlock to Enter " + NoteNotificationHelper.stageFieldLabel(activeStage));
        lbl.setTextColor(Color.parseColor("#38BDF8"));
        lbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        lbl.setTypeface(null, Typeface.BOLD);
        lbl.setPadding(0, 0, 0, dp(6));
        rootBox.addView(lbl);

        if (hasPin || hasPass) {
            final EditText secretInp = makeFieldInput(isPassMode ? "Password..." : "PIN...", false);
            secretInp.setInputType(isPassMode
                    ? (InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD)
                    : (InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD));
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.addView(secretInp, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            Button okBtn = makeSendButton("Unlock");
            okBtn.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    String attempt = secretInp.getText().toString();
                    boolean ok = NotesBridge.verifySecretStatic(WidgetQuickActivity.this, "app", isPassMode ? "password" : "pin", attempt)
                            || NotesBridge.verifySecretStatic(WidgetQuickActivity.this, "app", isPassMode ? "pin" : "password", attempt);
                    if (ok) { unlocked = true; renderInlineInputBar(); }
                    else Toast.makeText(WidgetQuickActivity.this, "Incorrect credential.", Toast.LENGTH_SHORT).show();
                }
            });
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(40));
            blp.leftMargin = dp(8);
            row.addView(okBtn, blp);
            rootBox.addView(row);
        } else if (useBio) {
            Button bioBtn = makeSendButton("Authenticate");
            bioBtn.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { launchBiometricGate(); }
            });
            rootBox.addView(bioBtn);
        } else {
            unlocked = true;
            renderInlineInputBar();
        }
    }

    @SuppressWarnings("deprecation")
    private void launchBiometricGate() {
        if (bioBusy) return;
        if (Build.VERSION.SDK_INT >= 28) {
            try {
                BiometricPrompt.Builder b = new BiometricPrompt.Builder(this)
                        .setTitle("Unlock Notes Widget")
                        .setSubtitle("Verify to enter " + NoteNotificationHelper.stageFieldLabel(activeStage));
                if (Build.VERSION.SDK_INT >= 30) {
                    BiometricManager bm = (BiometricManager) getSystemService(Context.BIOMETRIC_SERVICE);
                    boolean ready = bm != null && bm.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG
                            | BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS;
                    if (ready) {
                        b.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG
                                | BiometricManager.Authenticators.BIOMETRIC_WEAK);
                        b.setNegativeButton("Use PIN / Password", getMainExecutor(), new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface dialog, int which) { bioBusy = false; }
                        });
                    } else {
                        b.setAllowedAuthenticators(BiometricManager.Authenticators.DEVICE_CREDENTIAL);
                    }
                } else {
                    b.setNegativeButton("Use PIN / Password", getMainExecutor(), new DialogInterface.OnClickListener() {
                        @Override public void onClick(DialogInterface dialog, int which) { bioBusy = false; }
                    });
                }
                bioBusy = true;
                b.build().authenticate(new CancellationSignal(), getMainExecutor(), new BiometricPrompt.AuthenticationCallback() {
                    @Override public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult result) {
                        bioBusy = false;
                        unlocked = true;
                        runOnUiThread(new Runnable() {
                            @Override public void run() { renderInlineInputBar(); }
                        });
                    }
                    @Override public void onAuthenticationError(int errorCode, CharSequence errString) {
                        bioBusy = false;
                    }
                });
                return;
            } catch (Exception ignored) { bioBusy = false; }
        }
        if (Build.VERSION.SDK_INT >= 21) {
            try {
                KeyguardManager km = (KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE);
                if (km != null && km.isKeyguardSecure()) {
                    Intent in = km.createConfirmDeviceCredentialIntent("Unlock Notes", "Verify credential");
                    if (in != null) startActivityForResult(in, REQ_CRED);
                }
            } catch (Exception ignored) { }
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_CRED && resultCode == RESULT_OK) {
            unlocked = true;
            renderInlineInputBar();
        }
    }

    private void renderInlineInputBar() {
        rootBox.removeAllViews();
        final String hint = NoteNotificationHelper.stageInputHint(activeStage);
        final String fieldName = NoteNotificationHelper.stageFieldLabel(activeStage);

        TextView head = new TextView(this);
        head.setText(fieldName + " (" + activeStage + "/7)");
        head.setTextColor(Color.parseColor("#38BDF8"));
        head.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        head.setTypeface(null, Typeface.BOLD);
        head.setPadding(0, 0, 0, dp(6));
        rootBox.addView(head);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        final EditText inp = makeFieldInput(hint, activeStage == 2);
        inp.setImeOptions(EditorInfo.IME_ACTION_SEND);
        inp.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_SEND || actionId == EditorInfo.IME_ACTION_DONE) {
                    submitCurrentField(inp.getText().toString());
                    return true;
                }
                return false;
            }
        });
        row.addView(inp, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button sendBtn = makeSendButton("Send");
        sendBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { submitCurrentField(inp.getText().toString()); }
        });
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(42));
        blp.leftMargin = dp(8);
        row.addView(sendBtn, blp);

        rootBox.addView(row);
        inp.requestFocus();
    }

    private void submitCurrentField(String val) {
        switch (activeStage) {
            case 2: NoteNotificationHelper.submitContent(this, val); break;
            case 3: NoteNotificationHelper.submitType(this, val); break;
            case 4: NoteNotificationHelper.submitSubsection(this, val); break;
            case 5: NoteNotificationHelper.submitFolder(this, val); break;
            case 6: NoteNotificationHelper.submitCategory(this, val); break;
            case 7: NoteNotificationHelper.submitTags(this, val); break;
            default: NoteNotificationHelper.submitTitle(this, val); break;
        }
        finish();
    }

    private EditText makeFieldInput(String hint, boolean multi) {
        EditText et = new EditText(this);
        et.setHint(hint);
        et.setHintTextColor(Color.parseColor("#7E97B5"));
        et.setTextColor(Color.parseColor("#F8FAFC"));
        et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#132640"));
        bg.setCornerRadius(dp(9));
        bg.setStroke(dp(1), Color.parseColor("#4775A3"));
        et.setBackground(bg);
        et.setPadding(dp(11), dp(9), dp(11), dp(9));
        if (multi) {
            et.setSingleLine(false);
            et.setMinLines(2);
            et.setMaxLines(5);
            et.setGravity(Gravity.TOP | Gravity.START);
        } else {
            et.setSingleLine(true);
        }
        return et;
    }

    private Button makeSendButton(String txt) {
        Button b = new Button(this);
        b.setText(txt);
        b.setAllCaps(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        b.setTypeface(null, Typeface.BOLD);
        b.setTextColor(Color.parseColor("#041527"));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#38BDF8"));
        bg.setCornerRadius(dp(9));
        bg.setStroke(dp(1), Color.WHITE);
        b.setBackground(bg);
        b.setPadding(dp(14), 0, dp(14), 0);
        return b;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
