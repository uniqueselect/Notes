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
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Lightweight Foreground Bridge Activity for:
 * 1) Notification Share actions ("share_direct", required by Android 10-17 background launch restrictions)
 * 2) Resizable Home Screen Widget quick text/clipboard entry aligned 1:1 with Notification Session fields
 *    (respecting App Lock Biometric/PIN/Password and scaling multi-line input height to resized widget dimensions).
 */
public final class WidgetQuickActivity extends Activity {
    private static final String LOCK_PREFS = "unique_select_locks";
    private static final int REQ_CRED = 4401;

    private LinearLayout cardRoot;
    private boolean unlocked = false;
    private volatile boolean bioBusy = false;
    private boolean autoPasteDone = false;

    private String mode = "session_body"; // share_direct | paste_clip | session_title | session_body | session_folder_sub | session_meta
    private int widgetHeightDp = 180;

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

        resolveMode(initIntent);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        int pad = dp(12);
        scroll.setPadding(pad, pad, pad, pad);

        cardRoot = new LinearLayout(this);
        cardRoot.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#F20B1728"));
        bg.setCornerRadius(dp(16));
        bg.setStroke(dp(1), Color.parseColor("#6638BDF8"));
        cardRoot.setBackground(bg);
        cardRoot.setPadding(dp(14), dp(12), dp(14), dp(12));

        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cardLp.gravity = Gravity.CENTER_VERTICAL;
        scroll.addView(cardRoot, cardLp);
        setContentView(scroll);

        if (getWindow() != null) {
            getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        }

        if (isLockRequired()) {
            renderLockScreen();
            SharedPreferences lp = getSharedPreferences(LOCK_PREFS, Context.MODE_PRIVATE);
            if (lp.getBoolean("use_biometric", false)) {
                launchBiometricGate();
            }
        } else {
            unlocked = true;
            if (!"paste_clip".equals(mode)) renderFieldInput();
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && unlocked && "paste_clip".equals(mode) && !autoPasteDone) {
            autoPasteDone = true;
            String clip = readClipboardText();
            if (clip.isEmpty()) {
                Toast.makeText(this, "Clipboard is empty.", Toast.LENGTH_SHORT).show();
                mode = "session_body";
                renderFieldInput();
            } else {
                NoteNotificationHelper.setSessionBody(this, clip, true);
                Toast.makeText(this, "Pasted clipboard into Session.", Toast.LENGTH_SHORT).show();
                finish();
            }
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        autoPasteDone = false;
        if (intent != null && "share_direct".equals(intent.getStringExtra("native_action"))) {
            handleDirectShare(intent);
            finish();
            return;
        }
        resolveMode(intent);
        if (unlocked && !"paste_clip".equals(mode)) renderFieldInput();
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

    private void resolveMode(Intent in) {
        if (in == null) return;
        String na = in.getStringExtra("native_action");
        widgetHeightDp = in.getIntExtra("widget_height_dp", 180);
        if ("session_title".equals(na) || "session_body".equals(na) || "session_folder_sub".equals(na)
                || "session_meta".equals(na) || "paste_clip".equals(na)) {
            mode = na;
        } else {
            mode = "session_body";
        }
    }

    private boolean isLockRequired() {
        return getSharedPreferences(LOCK_PREFS, Context.MODE_PRIVATE).getBoolean("app_lock", false);
    }

    private String readClipboardText() {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip() != null && cm.getPrimaryClip().getItemCount() > 0) {
                CharSequence cs = cm.getPrimaryClip().getItemAt(0).coerceToText(this);
                return cs == null ? "" : cs.toString().trim();
            }
        } catch (Exception ignored) { }
        return "";
    }

    private void renderLockScreen() {
        cardRoot.removeAllViews();
        SharedPreferences lp = getSharedPreferences(LOCK_PREFS, Context.MODE_PRIVATE);
        boolean useBio = lp.getBoolean("use_biometric", false);
        String method = lp.getString("lock_method", "pin");
        boolean hasPin = lp.contains("sec_app_pin_hash");
        boolean hasPass = lp.contains("sec_app_password_hash");
        boolean isPassMode = "password".equals(method) || (!hasPin && hasPass);

        cardRoot.addView(headerBar("Session Widget Locked"));
        TextView hint = new TextView(this);
        hint.setText("Authenticate to modify or paste into this capture session.");
        hint.setTextColor(Color.parseColor("#CBD5E1"));
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        hint.setPadding(0, 0, 0, dp(8));
        cardRoot.addView(hint);

        if (hasPin || hasPass) {
            final EditText secretInput = makeInput(isPassMode ? "Enter App Lock Password..." : "Enter App Lock PIN...", false);
            secretInput.setInputType(isPassMode
                    ? (InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD)
                    : (InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD));
            cardRoot.addView(secretInput);

            LinearLayout row = rowLayout(0);
            row.setPadding(0, dp(8), 0, 0);
            Button verifyBtn = makeActionButton("Unlock", true);
            verifyBtn.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    String attempt = secretInput.getText().toString();
                    boolean ok = NotesBridge.verifySecretStatic(WidgetQuickActivity.this, "app", isPassMode ? "password" : "pin", attempt)
                            || NotesBridge.verifySecretStatic(WidgetQuickActivity.this, "app", isPassMode ? "pin" : "password", attempt);
                    if (ok) {
                        unlocked = true;
                        if (!"paste_clip".equals(mode)) renderFieldInput();
                    } else {
                        Toast.makeText(WidgetQuickActivity.this, "Incorrect credential.", Toast.LENGTH_SHORT).show();
                    }
                }
            });
            row.addView(verifyBtn, weightLp(1, 0));
            if (useBio) {
                Button bioBtn = makeActionButton("Biometric", false);
                bioBtn.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { launchBiometricGate(); }
                });
                row.addView(bioBtn, weightLp(1, dp(8)));
            }
            cardRoot.addView(row);
        } else if (useBio) {
            Button bioBtn = makeActionButton("Unlock with Biometric", true);
            bioBtn.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { launchBiometricGate(); }
            });
            cardRoot.addView(bioBtn);
        } else {
            unlocked = true;
            if (!"paste_clip".equals(mode)) renderFieldInput();
        }
    }

    @SuppressWarnings("deprecation")
    private void launchBiometricGate() {
        if (bioBusy) return;
        if (Build.VERSION.SDK_INT >= 28) {
            try {
                BiometricPrompt.Builder b = new BiometricPrompt.Builder(this)
                        .setTitle("Unlock Session Capture")
                        .setSubtitle("Verify to write or paste into Session");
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
                            @Override public void run() {
                                if (!"paste_clip".equals(mode)) renderFieldInput();
                            }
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
                    Intent in = km.createConfirmDeviceCredentialIntent("Unlock Session Capture", "Verify device credential");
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
            if (!"paste_clip".equals(mode)) renderFieldInput();
        }
    }

    private void renderFieldInput() {
        cardRoot.removeAllViews();
        final JSONObject sess = NoteNotificationHelper.getSessionState(this);
        int seq = sess.optInt("sessionNum", 1);

        if ("session_title".equals(mode)) {
            cardRoot.addView(headerBar("Session #" + seq + " · Title"));
            final EditText titleInp = makeInput("Enter Title for this session...", false);
            titleInp.setText(sess.optString("title", ""));
            cardRoot.addView(titleInp);

            LinearLayout btns = rowLayout(0);
            btns.setPadding(0, dp(10), 0, 0);
            Button pasteBtn = makeActionButton("Paste Title", false);
            pasteBtn.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    String clip = readClipboardText();
                    if (!clip.isEmpty()) titleInp.setText(clip);
                }
            });
            btns.addView(pasteBtn, weightLp(1, 0));

            Button okBtn = makeActionButton("Update Session", true);
            okBtn.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    NoteNotificationHelper.setSessionTitle(WidgetQuickActivity.this, titleInp.getText().toString());
                    finish();
                }
            });
            btns.addView(okBtn, weightLp(1, dp(8)));
            cardRoot.addView(btns);
            return;
        }

        if ("session_folder_sub".equals(mode)) {
            cardRoot.addView(headerBar("Session #" + seq + " · Folder & Subsection"));
            JSONObject snap = NotesWidgetStorage.getSnapshot(this);

            final List<String> folNames = new ArrayList<>();
            folNames.add("Existing Folders (optional)...");
            JSONArray fArr = snap.optJSONArray("folders");
            if (fArr != null) {
                for (int i = 0; i < fArr.length(); i++) {
                    JSONObject fo = fArr.optJSONObject(i);
                    if (fo != null) folNames.add(fo.optString("title", "Folder"));
                }
            }
            final List<String> subNames = new ArrayList<>();
            subNames.add("Existing Subsections (optional)...");
            JSONArray sArr = snap.optJSONArray("subsections");
            if (sArr != null) {
                for (int i = 0; i < sArr.length(); i++) {
                    JSONObject so = sArr.optJSONObject(i);
                    if (so != null) subNames.add(so.optString("name", "Subsection"));
                }
            }

            final Spinner fSp = makeSpinner(folNames);
            final Spinner sSp = makeSpinner(subNames);
            final EditText folInp = makeInput("Folder name or #number (blank = Root)...", false);
            folInp.setText(sess.optString("folder", ""));
            final EditText subInp = makeInput("Subsection name or #number (blank = Root)...", false);
            subInp.setText(sess.optString("sub", ""));

            fSp.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
                @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                    if (pos > 0) folInp.setText(folNames.get(pos));
                }
                @Override public void onNothingSelected(AdapterView<?> p) { }
            });
            sSp.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
                @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                    if (pos > 0) subInp.setText(subNames.get(pos));
                }
                @Override public void onNothingSelected(AdapterView<?> p) { }
            });

            cardRoot.addView(fSp);
            folInp.setLayoutParams(topMarginLp(dp(5)));
            cardRoot.addView(folInp);
            LinearLayout spWrap = new LinearLayout(this);
            spWrap.setOrientation(LinearLayout.VERTICAL);
            spWrap.setPadding(0, dp(8), 0, 0);
            spWrap.addView(sSp);
            subInp.setLayoutParams(topMarginLp(dp(5)));
            spWrap.addView(subInp);
            cardRoot.addView(spWrap);

            LinearLayout btns = rowLayout(0);
            btns.setPadding(0, dp(10), 0, 0);
            Button pinBtn = makeActionButton("Pin As Target", false);
            pinBtn.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    NoteNotificationHelper.setSessionFolderAndSubDirect(WidgetQuickActivity.this,
                            folInp.getText().toString(), subInp.getText().toString());
                    String msg = NoteNotificationHelper.togglePinOrClearTarget(WidgetQuickActivity.this);
                    Toast.makeText(WidgetQuickActivity.this, msg, Toast.LENGTH_SHORT).show();
                    finish();
                }
            });
            btns.addView(pinBtn, weightLp(1, 0));

            Button okBtn = makeActionButton("Set For Session", true);
            okBtn.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    NoteNotificationHelper.setSessionFolderAndSubDirect(WidgetQuickActivity.this,
                            folInp.getText().toString(), subInp.getText().toString());
                    finish();
                }
            });
            btns.addView(okBtn, weightLp(1, dp(8)));
            cardRoot.addView(btns);
            return;
        }

        if ("session_meta".equals(mode)) {
            cardRoot.addView(headerBar("Session #" + seq + " · Type, Category & Tag"));
            final String[] kindHolder = new String[]{sess.optString("kind", "note")};
            final boolean[] privHolder = new boolean[]{sess.optBoolean("isPrivate", false)};

            final LinearLayout typeRow = rowLayout(dp(6));
            final TextView bNote = makeChoicePill("Note", "note".equals(kindHolder[0]));
            final TextView bArt = makeChoicePill("Article", "article".equals(kindHolder[0]));
            final TextView bFile = makeChoicePill("File", "file".equals(kindHolder[0]));
            View.OnClickListener kClk = new View.OnClickListener() {
                @Override public void onClick(View v) {
                    kindHolder[0] = (v == bArt) ? "article" : (v == bFile ? "file" : "note");
                    styleChoicePill(bNote, "note".equals(kindHolder[0]));
                    styleChoicePill(bArt, "article".equals(kindHolder[0]));
                    styleChoicePill(bFile, "file".equals(kindHolder[0]));
                }
            };
            bNote.setOnClickListener(kClk); bArt.setOnClickListener(kClk); bFile.setOnClickListener(kClk);
            typeRow.addView(bNote, weightLp(1, 0));
            typeRow.addView(bArt, weightLp(1, dp(6)));
            typeRow.addView(bFile, weightLp(1, dp(6)));
            cardRoot.addView(typeRow);

            final LinearLayout spaceRow = rowLayout(dp(8));
            final TextView bStd = makeChoicePill("Standard Space", !privHolder[0]);
            final TextView bPriv = makeChoicePill("Private Space", privHolder[0]);
            bStd.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    privHolder[0] = false;
                    styleChoicePill(bStd, true); styleChoicePill(bPriv, false);
                }
            });
            bPriv.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    privHolder[0] = true;
                    styleChoicePill(bStd, false); styleChoicePill(bPriv, true);
                }
            });
            spaceRow.addView(bStd, weightLp(1, 0));
            spaceRow.addView(bPriv, weightLp(1, dp(8)));
            cardRoot.addView(spaceRow);

            final EditText catInp = makeInput("Category (optional)...", false);
            catInp.setText(sess.optString("cat", ""));
            final EditText tagInp = makeInput("Tags (optional, comma separated)...", false);
            tagInp.setText(sess.optString("tag", ""));
            cardRoot.addView(catInp);
            tagInp.setLayoutParams(topMarginLp(dp(6)));
            cardRoot.addView(tagInp);

            LinearLayout btns = rowLayout(0);
            btns.setPadding(0, dp(10), 0, 0);
            Button applyBtn = makeActionButton("Apply to Session", true);
            applyBtn.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    NoteNotificationHelper.setSessionMetaDirect(WidgetQuickActivity.this,
                            kindHolder[0], privHolder[0], catInp.getText().toString(), tagInp.getText().toString());
                    finish();
                }
            });
            btns.addView(applyBtn, weightLp(1, 0));
            cardRoot.addView(btns);
            return;
        }

        // Default: "session_body" — scales writing / pasting canvas based on widget height!
        cardRoot.addView(headerBar("Session #" + seq + " · Write or Paste Content"));
        int minLines = widgetHeightDp >= 280 ? 12 : (widgetHeightDp >= 200 ? 8 : 5);
        int maxLines = widgetHeightDp >= 280 ? 22 : (widgetHeightDp >= 200 ? 15 : 10);

        final EditText bodyInp = makeInput("Write or paste content for this session...", true);
        bodyInp.setMinLines(minLines);
        bodyInp.setMaxLines(maxLines);
        String curBody = sess.optString("body", "");
        bodyInp.setText(curBody);
        bodyInp.setSelection(curBody.length());
        cardRoot.addView(bodyInp);

        LinearLayout row1 = rowLayout(dp(6));
        row1.setPadding(0, dp(8), 0, 0);
        Button pasteBtn = makeActionButton("Append Clipboard", false);
        pasteBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String clip = readClipboardText();
                if (clip.isEmpty()) { Toast.makeText(WidgetQuickActivity.this, "Clipboard is empty.", Toast.LENGTH_SHORT).show(); return; }
                String prev = bodyInp.getText().toString().trim();
                String next = prev.isEmpty() ? clip : (prev + "\n\n" + clip);
                bodyInp.setText(next);
                bodyInp.setSelection(next.length());
            }
        });
        row1.addView(pasteBtn, weightLp(1, 0));

        Button updBtn = makeActionButton("Update Session", false);
        updBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                NoteNotificationHelper.setSessionBody(WidgetQuickActivity.this, bodyInp.getText().toString(), false);
                finish();
            }
        });
        row1.addView(updBtn, weightLp(1, dp(8)));
        cardRoot.addView(row1);

        Button saveNowBtn = makeActionButton("Save Complete Session Now", true);
        saveNowBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                NoteNotificationHelper.setSessionBody(WidgetQuickActivity.this, bodyInp.getText().toString(), false);
                String msg = NoteNotificationHelper.commitSession(WidgetQuickActivity.this);
                Toast.makeText(WidgetQuickActivity.this, msg == null ? "Nothing to save yet." : msg, Toast.LENGTH_SHORT).show();
                finish();
            }
        });
        cardRoot.addView(saveNowBtn);
    }

    private LinearLayout headerBar(String title) {
        LinearLayout bar = rowLayout(dp(8));
        bar.setGravity(Gravity.CENTER_VERTICAL);
        TextView tv = new TextView(this);
        tv.setText(title);
        tv.setTextColor(Color.parseColor("#38BDF8"));
        tv.setTypeface(null, Typeface.BOLD);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        bar.addView(tv, weightLp(1, 0));

        Button closeBtn = new Button(this);
        closeBtn.setText("Close");
        closeBtn.setAllCaps(false);
        closeBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        closeBtn.setTextColor(Color.parseColor("#E0F2FE"));
        closeBtn.setMinimumHeight(0); closeBtn.setMinHeight(0);
        closeBtn.setMinimumWidth(0); closeBtn.setMinWidth(0);
        GradientDrawable d = new GradientDrawable();
        d.setColor(Color.parseColor("#2A38BDF8"));
        d.setCornerRadius(dp(8));
        d.setStroke(dp(1), Color.parseColor("#667DD3FC"));
        closeBtn.setBackground(d);
        closeBtn.setPadding(dp(10), dp(5), dp(10), dp(5));
        closeBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        bar.addView(closeBtn);
        return bar;
    }

    private TextView makeChoicePill(String label, boolean active) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setGravity(Gravity.CENTER);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setPadding(dp(6), dp(9), dp(6), dp(9));
        styleChoicePill(tv, active);
        return tv;
    }

    private void styleChoicePill(TextView tv, boolean active) {
        tv.setTextColor(active ? Color.parseColor("#041527") : Color.parseColor("#E0F2FE"));
        GradientDrawable d = new GradientDrawable();
        d.setColor(active ? Color.parseColor("#38BDF8") : Color.parseColor("#1D3354"));
        d.setCornerRadius(dp(10));
        d.setStroke(dp(active ? 2 : 1), Color.parseColor(active ? "#FFFFFF" : "#557DD3FC"));
        tv.setBackground(d);
    }

    private EditText makeInput(String hint, boolean multiline) {
        EditText et = new EditText(this);
        et.setHint(hint);
        et.setHintTextColor(Color.parseColor("#64748B"));
        et.setTextColor(Color.parseColor("#F8FAFC"));
        et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        GradientDrawable d = new GradientDrawable();
        d.setColor(Color.parseColor("#111D30"));
        d.setCornerRadius(dp(10));
        d.setStroke(dp(1), Color.parseColor("#4438BDF8"));
        et.setBackground(d);
        et.setPadding(dp(10), dp(8), dp(10), dp(8));
        if (multiline) {
            et.setGravity(Gravity.TOP | Gravity.START);
            et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        } else {
            et.setSingleLine(true);
        }
        return et;
    }

    private Button makeActionButton(String label, boolean primary) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTypeface(null, Typeface.BOLD);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        b.setTextColor(primary ? Color.parseColor("#041322") : Color.parseColor("#E0F2FE"));
        GradientDrawable d = new GradientDrawable();
        d.setColor(primary ? Color.parseColor("#38BDF8") : Color.parseColor("#2438BDF8"));
        d.setCornerRadius(dp(11));
        d.setStroke(dp(primary ? 2 : 1), Color.parseColor(primary ? "#FFFFFF" : "#557DD3FC"));
        b.setBackground(d);
        b.setPadding(dp(10), dp(9), dp(10), dp(9));
        return b;
    }

    private Spinner makeSpinner(List<String> labels) {
        Spinner sp = new Spinner(this);
        ArrayAdapter<String> ad = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, labels);
        ad.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        sp.setAdapter(ad);
        GradientDrawable d = new GradientDrawable();
        d.setColor(Color.parseColor("#111D30"));
        d.setCornerRadius(dp(10));
        d.setStroke(dp(1), Color.parseColor("#4438BDF8"));
        sp.setBackground(d);
        sp.setPadding(dp(6), dp(5), dp(6), dp(5));
        return sp;
    }

    private LinearLayout rowLayout(int bottomMarginPx) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = bottomMarginPx;
        l.setLayoutParams(lp);
        return l;
    }

    private LinearLayout.LayoutParams weightLp(float w, int leftMarginPx) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, w);
        lp.leftMargin = leftMarginPx;
        return lp;
    }

    private LinearLayout.LayoutParams topMarginLp(int topPx) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = topPx;
        return lp;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
