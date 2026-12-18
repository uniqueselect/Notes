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
 * Full-Size In-Place Expandable Widget Canvas rendered directly over the Home Screen
 * (isolated taskAffinity, zero redirect or link into the main app) PLUS BAL-safe Notification Share.
 * Mirrors every Notification Bar capability with spacious in-place typing, pasting & moving:
 *   Title, Content (+ Paste Clipboard), Type (Note/Article/File), Space (Standard/Private),
 *   Subsection, Folder, Category, Tags, Set Target, Clear Target, Reset, and Done.
 */
public final class WidgetQuickActivity extends Activity {
    private static final String LOCK_PREFS = "unique_select_locks";
    private static final int REQ_CRED = 4401;

    private LinearLayout cardRoot;
    private boolean unlocked = false;
    private volatile boolean bioBusy = false;
    private String focusTarget = "full_canvas";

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

        if (initIntent != null && initIntent.getStringExtra("native_action") != null) {
            focusTarget = initIntent.getStringExtra("native_action");
        }
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        int pad = dp(10);
        scroll.setPadding(pad, pad, pad, pad);

        cardRoot = new LinearLayout(this);
        cardRoot.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#F50B1728"));
        bg.setCornerRadius(dp(18));
        bg.setStroke(dp(1), Color.parseColor("#6638BDF8"));
        cardRoot.setBackground(bg);
        cardRoot.setPadding(dp(12), dp(12), dp(12), dp(12));

        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        scroll.addView(cardRoot, cardLp);
        setContentView(scroll);

        if (getWindow() != null) {
            getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        }

        if (isLockRequired()) {
            renderLockScreen();
            SharedPreferences lp = getSharedPreferences(LOCK_PREFS, Context.MODE_PRIVATE);
            if (lp.getBoolean("use_biometric", false)) {
                launchBiometricGate();
            }
        } else {
            unlocked = true;
            renderExpandedWidget();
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
        if (intent != null && intent.getStringExtra("native_action") != null) {
            focusTarget = intent.getStringExtra("native_action");
        }
        if (unlocked) renderExpandedWidget();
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

        cardRoot.addView(headerBar("Widget Locked"));
        LinearLayout blk = makeBlockCard("AUTHENTICATION", "REQUIRED");
        TextView hint = new TextView(this);
        hint.setText("Authenticate to write, organize, or save inside this Home Widget.");
        hint.setTextColor(Color.parseColor("#CBD5E1"));
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        hint.setPadding(0, 0, 0, dp(8));
        blk.addView(hint);

        if (hasPin || hasPass) {
            final EditText secretInput = makeInput(isPassMode ? "Enter App Lock Password..." : "Enter App Lock PIN...", false);
            secretInput.setInputType(isPassMode
                    ? (InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD)
                    : (InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD));
            blk.addView(secretInput);

            LinearLayout row = rowLayout(0);
            row.setPadding(0, dp(8), 0, 0);
            Button verifyBtn = makeActionButton("Unlock", true);
            verifyBtn.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    String attempt = secretInput.getText().toString();
                    boolean ok = NotesBridge.verifySecretStatic(WidgetQuickActivity.this, "app", isPassMode ? "password" : "pin", attempt)
                            || NotesBridge.verifySecretStatic(WidgetQuickActivity.this, "app", isPassMode ? "pin" : "password", attempt);
                    if (ok) { unlocked = true; renderExpandedWidget(); }
                    else Toast.makeText(WidgetQuickActivity.this, "Incorrect credential.", Toast.LENGTH_SHORT).show();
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
            blk.addView(row);
        } else if (useBio) {
            Button bioBtn = makeActionButton("Unlock with Biometric", true);
            bioBtn.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { launchBiometricGate(); }
            });
            blk.addView(bioBtn);
        } else {
            unlocked = true;
            renderExpandedWidget();
            return;
        }
        cardRoot.addView(blk);
    }

    @SuppressWarnings("deprecation")
    private void launchBiometricGate() {
        if (bioBusy) return;
        if (Build.VERSION.SDK_INT >= 28) {
            try {
                BiometricPrompt.Builder b = new BiometricPrompt.Builder(this)
                        .setTitle("Unlock Notes Widget")
                        .setSubtitle("Verify credential to compose in widget");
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
                            @Override public void run() { renderExpandedWidget(); }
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
                    Intent in = km.createConfirmDeviceCredentialIntent("Unlock Notes Widget", "Verify device credential");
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
            renderExpandedWidget();
        }
    }

    private void renderExpandedWidget() {
        cardRoot.removeAllViews();
        final JSONObject d = NoteNotificationHelper.getDraftState(this);
        final SharedPreferences prefs = getSharedPreferences(NoteNotificationHelper.PREFS, Context.MODE_PRIVATE);

        final String[] kindHolder = new String[]{d.optString("kind", "note")};
        final boolean[] privHolder = new boolean[]{d.optBoolean("isPrivate", false)};

        cardRoot.addView(headerBar("Notes · Expanded Widget Workspace"));

        // ---- Block 1: Type (Note / Article / File) + Space (Standard / Private) ----
        LinearLayout typeBlk = makeBlockCard("ITEM TYPE & SPACE", kindHolder[0].toUpperCase());
        LinearLayout typeRow = rowLayout(dp(6));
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
        typeBlk.addView(typeRow);

        LinearLayout spRow = rowLayout(0);
        final TextView bStd = makeChoicePill("Standard Space", !privHolder[0]);
        final TextView bPriv = makeChoicePill("Private Space", privHolder[0]);
        bStd.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { privHolder[0] = false; styleChoicePill(bStd, true); styleChoicePill(bPriv, false); }
        });
        bPriv.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { privHolder[0] = true; styleChoicePill(bStd, false); styleChoicePill(bPriv, true); }
        });
        spRow.addView(bStd, weightLp(1, 0));
        spRow.addView(bPriv, weightLp(1, dp(8)));
        typeBlk.addView(spRow);
        cardRoot.addView(typeBlk);

        // ---- Block 2: Title & Spacious Writing / Pasting Canvas ----
        LinearLayout writeBlk = makeBlockCard("TITLE & CONTENT", "IN-WIDGET EDITOR");
        final EditText titleInp = makeInput("Title (or file name)...", false);
        titleInp.setText(d.optString("title", ""));

        final EditText bodyInp = makeInput("Write or paste full content directly inside widget...", true);
        bodyInp.setMinLines(8);
        bodyInp.setMaxLines(24);
        bodyInp.setText(d.optString("body", ""));

        LinearLayout titleRow = rowLayout(dp(6));
        titleRow.addView(titleInp, weightLp(1, 0));
        Button pasteTitleBtn = makeSmallBtn("Paste");
        pasteTitleBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String c = readClipboardText();
                if (!c.isEmpty()) titleInp.setText(c);
                else Toast.makeText(WidgetQuickActivity.this, "Clipboard is empty.", Toast.LENGTH_SHORT).show();
            }
        });
        titleRow.addView(pasteTitleBtn, wrapLp(dp(6)));
        writeBlk.addView(titleRow);

        writeBlk.addView(bodyInp);

        LinearLayout bodyTools = rowLayout(0);
        bodyTools.setPadding(0, dp(6), 0, 0);
        Button pasteBodyBtn = makeActionButton("Paste Clipboard to Content", false);
        pasteBodyBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String c = readClipboardText();
                if (c.isEmpty()) { Toast.makeText(WidgetQuickActivity.this, "Clipboard is empty.", Toast.LENGTH_SHORT).show(); return; }
                String prev = bodyInp.getText().toString().trim();
                String next = prev.isEmpty() ? c : (prev + "\n\n" + c);
                bodyInp.setText(next);
                bodyInp.setSelection(next.length());
            }
        });
        bodyTools.addView(pasteBodyBtn, weightLp(1, 0));
        writeBlk.addView(bodyTools);
        cardRoot.addView(writeBlk);

        // ---- Block 3: Subsection, Folder, Category & Tags (Pick Existing OR Type New) ----
        JSONObject snap = NotesWidgetStorage.getSnapshot(this);
        final List<String> subList = new ArrayList<>(); subList.add("Existing Subsection (Root)...");
        JSONArray sArr = snap.optJSONArray("subsections");
        if (sArr != null) for (int i = 0; i < sArr.length(); i++) {
            JSONObject o = sArr.optJSONObject(i);
            if (o != null) subList.add(o.optString("name", "Subsection"));
        }

        final List<String> folList = new ArrayList<>(); folList.add("Existing Folder (Root)...");
        JSONArray fArr = snap.optJSONArray("folders");
        if (fArr != null) for (int i = 0; i < fArr.length(); i++) {
            JSONObject o = fArr.optJSONObject(i);
            if (o != null) folList.add(o.optString("title", "Folder"));
        }

        final List<String> catList = new ArrayList<>(); catList.add("Existing Category...");
        JSONArray cArr = snap.optJSONArray("categories");
        if (cArr != null) for (int i = 0; i < cArr.length(); i++) {
            JSONObject o = cArr.optJSONObject(i);
            if (o != null) {
                String cn = o.optString("name", o.optString("title", ""));
                if (!cn.isEmpty()) catList.add(cn);
            }
        }

        final List<String> tagList = new ArrayList<>(); tagList.add("Existing Tags...");
        JSONArray tArr = snap.optJSONArray("tags");
        if (tArr != null) for (int i = 0; i < tArr.length(); i++) {
            JSONObject o = tArr.optJSONObject(i);
            if (o != null) {
                String tn = o.optString("name", o.optString("title", ""));
                if (!tn.isEmpty()) tagList.add(tn);
            }
        }

        final EditText subInp = makeInput("Subsection (type or pick existing)...", false); subInp.setText(d.optString("sub", ""));
        final EditText folInp = makeInput("Folder (type or pick existing)...", false); folInp.setText(d.optString("folder", ""));
        final EditText catInp = makeInput("Category (type or pick existing)...", false); catInp.setText(d.optString("cat", ""));
        final EditText tagInp = makeInput("Tags (comma separated)...", false); tagInp.setText(d.optString("tags", ""));

        final Spinner sSp = makeSpinner(subList);
        final Spinner fSp = makeSpinner(folList);
        final Spinner cSp = makeSpinner(catList);
        final Spinner tSp = makeSpinner(tagList);

        sSp.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) { if (pos > 0) subInp.setText(subList.get(pos)); }
            @Override public void onNothingSelected(AdapterView<?> p) { }
        });
        fSp.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) { if (pos > 0) folInp.setText(folList.get(pos)); }
            @Override public void onNothingSelected(AdapterView<?> p) { }
        });
        cSp.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) { if (pos > 0) catInp.setText(catList.get(pos)); }
            @Override public void onNothingSelected(AdapterView<?> p) { }
        });
        tSp.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                if (pos > 0) {
                    String pk = tagList.get(pos), cur = tagInp.getText().toString().trim();
                    if (cur.isEmpty()) tagInp.setText(pk);
                    else if (!cur.toLowerCase().contains(pk.toLowerCase())) tagInp.setText(cur + ", " + pk);
                }
            }
            @Override public void onNothingSelected(AdapterView<?> p) { }
        });

        LinearLayout orgBlk = makeBlockCard("SUBSECTION, FOLDER, CATEGORY & TAGS", "MOVE OR CREATE");
        orgBlk.addView(sSp); subInp.setLayoutParams(topMarginLp(dp(4))); orgBlk.addView(subInp);
        LinearLayout fWrap = new LinearLayout(this); fWrap.setOrientation(LinearLayout.VERTICAL); fWrap.setPadding(0, dp(7), 0, 0);
        fWrap.addView(fSp); folInp.setLayoutParams(topMarginLp(dp(4))); fWrap.addView(folInp); orgBlk.addView(fWrap);
        LinearLayout cWrap = new LinearLayout(this); cWrap.setOrientation(LinearLayout.VERTICAL); cWrap.setPadding(0, dp(7), 0, 0);
        cWrap.addView(cSp); catInp.setLayoutParams(topMarginLp(dp(4))); cWrap.addView(catInp); orgBlk.addView(cWrap);
        LinearLayout tWrap = new LinearLayout(this); tWrap.setOrientation(LinearLayout.VERTICAL); tWrap.setPadding(0, dp(7), 0, 0);
        tWrap.addView(tSp); tagInp.setLayoutParams(topMarginLp(dp(4))); tWrap.addView(tagInp); orgBlk.addView(tWrap);
        cardRoot.addView(orgBlk);

        // ---- Block 4: Targets, Reset & Done ----
        String tgtStr = NoteNotificationHelper.formatTargetSummary(prefs);
        final LinearLayout finBlk = makeBlockCard("TARGETS, RESET & DONE", tgtStr.isEmpty() ? "DEFAULT" : "SET");
        final TextView tgtTv = new TextView(this);
        tgtTv.setText(tgtStr.isEmpty() ? "Active Target: Default Notes Root" : ("Active Target: " + tgtStr));
        tgtTv.setTextColor(Color.parseColor("#CBD5E1"));
        tgtTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        tgtTv.setPadding(0, 0, 0, dp(8));
        finBlk.addView(tgtTv);

        final Runnable syncFieldsToDraft = new Runnable() {
            @Override public void run() {
                NoteNotificationHelper.updateFullWidgetDraft(WidgetQuickActivity.this,
                        titleInp.getText().toString(), bodyInp.getText().toString(),
                        kindHolder[0], privHolder[0],
                        subInp.getText().toString(), folInp.getText().toString(),
                        catInp.getText().toString(), tagInp.getText().toString());
            }
        };

        LinearLayout tgtBtns = rowLayout(dp(8));
        Button setTgtBtn = makeActionButton("Set Target", false);
        setTgtBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                syncFieldsToDraft.run();
                String msg = NoteNotificationHelper.submitSetTarget(WidgetQuickActivity.this, "yes", false);
                String nowT = NoteNotificationHelper.formatTargetSummary(prefs);
                tgtTv.setText(nowT.isEmpty() ? "Active Target: Default Notes Root" : ("Active Target: " + nowT));
                Toast.makeText(WidgetQuickActivity.this, msg, Toast.LENGTH_SHORT).show();
            }
        });
        tgtBtns.addView(setTgtBtn, weightLp(1, 0));

        Button clrTgtBtn = makeDangerActionButton("Clear Target");
        clrTgtBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                NoteNotificationHelper.clearNotifTargets(WidgetQuickActivity.this);
                tgtTv.setText("Active Target: Default Notes Root");
                Toast.makeText(WidgetQuickActivity.this, "Target cleared.", Toast.LENGTH_SHORT).show();
            }
        });
        tgtBtns.addView(clrTgtBtn, weightLp(1, dp(8)));
        finBlk.addView(tgtBtns);

        LinearLayout commitRow = rowLayout(0);
        Button resetBtn = makeDangerActionButton("Reset");
        resetBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                NoteNotificationHelper.resetAllCaptureInputs(WidgetQuickActivity.this);
                Toast.makeText(WidgetQuickActivity.this, "Reset without saving.", Toast.LENGTH_SHORT).show();
                renderExpandedWidget();
            }
        });
        commitRow.addView(resetBtn, weightLp(1, 0));

        Button doneBtn = makeActionButton("Done", true);
        doneBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                syncFieldsToDraft.run();
                String saved = NoteNotificationHelper.commitAndResetToStart(WidgetQuickActivity.this);
                Toast.makeText(WidgetQuickActivity.this, saved == null ? "Nothing entered to save." : saved, Toast.LENGTH_SHORT).show();
                finish();
            }
        });
        commitRow.addView(doneBtn, weightLp(1.4f, dp(8)));
        finBlk.addView(commitRow);
        cardRoot.addView(finBlk);

        // Auto-focus requested field cleanly when tapped from a specific step tile
        if ("focus_title".equals(focusTarget)) titleInp.requestFocus();
        else if ("focus_body".equals(focusTarget)) bodyInp.requestFocus();
        else if ("focus_sub".equals(focusTarget)) subInp.requestFocus();
        else if ("focus_folder".equals(focusTarget)) folInp.requestFocus();
        else if ("focus_cat".equals(focusTarget)) catInp.requestFocus();
        else if ("focus_tags".equals(focusTarget)) tagInp.requestFocus();
    }

    private LinearLayout headerBar(String title) {
        LinearLayout bar = rowLayout(dp(8));
        bar.setGravity(Gravity.CENTER_VERTICAL);
        TextView tv = new TextView(this);
        tv.setText(title);
        tv.setTextColor(Color.parseColor("#38BDF8"));
        tv.setTypeface(null, Typeface.BOLD);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        bar.addView(tv, weightLp(1, 0));

        Button closeBtn = makeSmallBtn("Collapse");
        closeBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        bar.addView(closeBtn);
        return bar;
    }

    private LinearLayout makeBlockCard(String leftHead, String rightBadge) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable d = new GradientDrawable();
        d.setColor(Color.parseColor("#A80E1F38"));
        d.setCornerRadius(dp(12));
        d.setStroke(dp(1), Color.parseColor("#4D7DD3FC"));
        card.setBackground(d);
        card.setPadding(dp(10), dp(8), dp(10), dp(10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        card.setLayoutParams(lp);

        LinearLayout headRow = rowLayout(dp(6));
        headRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView lt = new TextView(this);
        lt.setText(leftHead);
        lt.setTextColor(Color.parseColor("#7DD3FC"));
        lt.setTypeface(null, Typeface.BOLD);
        lt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        headRow.addView(lt, weightLp(1, 0));
        if (rightBadge != null && !rightBadge.isEmpty()) {
            TextView rt = new TextView(this);
            rt.setText(rightBadge);
            rt.setTextColor(Color.parseColor("#BAE6FD"));
            rt.setTypeface(null, Typeface.BOLD);
            rt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
            headRow.addView(rt);
        }
        card.addView(headRow);
        return card;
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

    private Button makeSmallBtn(String txt) {
        Button b = new Button(this);
        b.setText(txt);
        b.setAllCaps(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        b.setTextColor(Color.parseColor("#E0F2FE"));
        b.setMinimumHeight(0); b.setMinHeight(0);
        b.setMinimumWidth(0); b.setMinWidth(0);
        GradientDrawable d = new GradientDrawable();
        d.setColor(Color.parseColor("#2A38BDF8"));
        d.setCornerRadius(dp(8));
        d.setStroke(dp(1), Color.parseColor("#667DD3FC"));
        b.setBackground(d);
        b.setPadding(dp(10), dp(6), dp(10), dp(6));
        return b;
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

    private Button makeDangerActionButton(String label) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTypeface(null, Typeface.BOLD);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        b.setTextColor(Color.parseColor("#FECACA"));
        GradientDrawable d = new GradientDrawable();
        d.setColor(Color.parseColor("#38BE283E"));
        d.setCornerRadius(dp(11));
        d.setStroke(dp(1), Color.parseColor("#88F87171"));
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

    private LinearLayout.LayoutParams wrapLp(int leftMarginPx) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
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
