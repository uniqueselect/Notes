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
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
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
 * Floating translucent in-place Widget Activity rendered directly over the Home Screen.
 * Verifies App Lock / Biometric / PIN / Password in place, lets users read, search, write,
 * edit, and explicitly Save Notes, Articles, Folders & Files without opening the full app.
 */
public final class WidgetQuickActivity extends Activity {
    private static final String LOCK_PREFS = "unique_select_locks";
    private static final int REQ_CRED = 4401;

    private LinearLayout cardRoot;
    private boolean unlocked = false;
    private volatile boolean bioBusy = false;

    private String activeMode = "new_note"; // new_note | new_article | new_folder | new_file | edit_item | search
    private String editingItemId = "";
    private String editingItemKind = "note";
    private TextView statusBanner;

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
            String stTitle = initIntent.getStringExtra("share_title");
            String stText = initIntent.getStringExtra("share_text");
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
            finish();
            return;
        }
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        resolveIntentMode(getIntent());

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        int pad = dp(14);
        scroll.setPadding(pad, pad, pad, pad);

        cardRoot = new LinearLayout(this);
        cardRoot.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#F00C1829"));
        bg.setCornerRadius(dp(18));
        bg.setStroke(dp(1), Color.parseColor("#6638BDF8"));
        cardRoot.setBackground(bg);
        cardRoot.setPadding(dp(14), dp(14), dp(14), dp(14));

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
            renderWorkspace();
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        resolveIntentMode(intent);
        if (unlocked) renderWorkspace();
    }

    private void resolveIntentMode(Intent intent) {
        if (intent == null) return;
        String oid = intent.getStringExtra("open_note_id");
        String ofid = intent.getStringExtra("open_folder_id");
        String nat = intent.getStringExtra("native_action");
        if (oid != null && !oid.isEmpty()) {
            JSONObject found = NotesWidgetStorage.findItemById(this, oid);
            if (found != null) {
                activeMode = "edit_item";
                editingItemId = oid;
                editingItemKind = found.optString("kind", "note");
                return;
            }
        }
        if (ofid != null && !ofid.isEmpty()) {
            JSONObject found = NotesWidgetStorage.findItemById(this, ofid);
            if (found != null) {
                activeMode = "edit_item";
                editingItemId = ofid;
                editingItemKind = "folder";
                return;
            }
        }
        if ("focus_search".equals(nat)) { activeMode = "search"; editingItemId = ""; }
        else if ("new_article".equals(nat)) { activeMode = "new_article"; editingItemId = ""; }
        else if ("new_folder".equals(nat)) { activeMode = "new_folder"; editingItemId = ""; }
        else if ("new_file".equals(nat)) { activeMode = "new_file"; editingItemId = ""; }
        else if ("view_files".equals(nat)) { activeMode = "search"; editingItemId = ""; }
        else { activeMode = "new_note"; editingItemId = ""; }
    }

    private boolean isLockRequired() {
        SharedPreferences lp = getSharedPreferences(LOCK_PREFS, Context.MODE_PRIVATE);
        return lp.getBoolean("app_lock", false);
    }

    private void renderLockScreen() {
        cardRoot.removeAllViews();
        SharedPreferences lp = getSharedPreferences(LOCK_PREFS, Context.MODE_PRIVATE);
        boolean useBio = lp.getBoolean("use_biometric", false);
        String method = lp.getString("lock_method", "pin");
        boolean hasPin = lp.contains("sec_app_pin_hash");
        boolean hasPass = lp.contains("sec_app_password_hash");
        boolean isPassMode = "password".equals(method) || (!hasPin && hasPass);

        cardRoot.addView(headerBar("WIDGET LOCKED", false));

        TextView hint = new TextView(this);
        hint.setText("Authenticate to use Notes Widget in place.");
        hint.setTextColor(Color.parseColor("#CBD5E1"));
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        hint.setPadding(0, dp(4), 0, dp(10));
        cardRoot.addView(hint);

        if (hasPin || hasPass) {
            final EditText secretInput = makeInput(isPassMode ? "Enter App Lock Password..." : "Enter App Lock PIN...", false);
            secretInput.setInputType(isPassMode
                    ? (InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD)
                    : (InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD));
            cardRoot.addView(secretInput);

            LinearLayout row = rowLayout(dp(10));
            Button verifyBtn = makeActionButton("Unlock Widget", true);
            verifyBtn.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    String attempt = secretInput.getText().toString();
                    boolean ok = NotesBridge.verifySecretStatic(WidgetQuickActivity.this, "app", isPassMode ? "password" : "pin", attempt)
                            || NotesBridge.verifySecretStatic(WidgetQuickActivity.this, "app", isPassMode ? "pin" : "password", attempt);
                    if (ok) {
                        unlocked = true;
                        renderWorkspace();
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
            renderWorkspace();
        }
    }

    @SuppressWarnings("deprecation")
    private void launchBiometricGate() {
        if (bioBusy) return;
        if (Build.VERSION.SDK_INT >= 28) {
            try {
                BiometricPrompt.Builder b = new BiometricPrompt.Builder(this)
                        .setTitle("Unlock Notes Widget")
                        .setSubtitle("Use biometric to view or save in place");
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
                            @Override public void run() { renderWorkspace(); }
                        });
                    }

                    @Override public void onAuthenticationError(int errorCode, CharSequence errString) {
                        bioBusy = false;
                    }
                });
                return;
            } catch (Exception ignored) {
                bioBusy = false;
            }
        }
        if (Build.VERSION.SDK_INT >= 21) {
            try {
                KeyguardManager km = (KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE);
                if (km != null && km.isKeyguardSecure()) {
                    Intent in = km.createConfirmDeviceCredentialIntent("Unlock Notes Widget", "Verify device credential");
                    if (in != null) {
                        startActivityForResult(in, REQ_CRED);
                    }
                }
            } catch (Exception ignored) { }
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_CRED && resultCode == RESULT_OK) {
            unlocked = true;
            renderWorkspace();
        }
    }

    private void renderWorkspace() {
        cardRoot.removeAllViews();
        String head = "search".equals(activeMode) ? "WIDGET SEARCH"
                : ("edit_item".equals(activeMode) ? ("WIDGET · " + editingItemKind.toUpperCase())
                : ("WIDGET · + " + activeMode.replace("new_", "").toUpperCase()));
        cardRoot.addView(headerBar(head, true));

        // Quick mode tabs across top inside widget card
        LinearLayout tabs = rowLayout(dp(8));
        addModePill(tabs, "+ Note", "new_note");
        addModePill(tabs, "+ Art", "new_article");
        addModePill(tabs, "+ Fol", "new_folder");
        addModePill(tabs, "+ File", "new_file");
        addModePill(tabs, "Search", "search");
        cardRoot.addView(tabs);

        statusBanner = new TextView(this);
        statusBanner.setTextColor(Color.parseColor("#86EFAC"));
        statusBanner.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        statusBanner.setVisibility(View.GONE);
        statusBanner.setPadding(0, 0, 0, dp(6));
        cardRoot.addView(statusBanner);

        if ("search".equals(activeMode)) {
            renderSearchPane();
        } else {
            renderEditorPane();
        }
    }

    private void addModePill(LinearLayout row, String label, final String modeKey) {
        boolean on = modeKey.equals(activeMode);
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setGravity(Gravity.CENTER);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setTextColor(on ? Color.parseColor("#041322") : Color.parseColor("#E0F2FE"));
        GradientDrawable d = new GradientDrawable();
        d.setColor(on ? Color.parseColor("#38BDF8") : Color.parseColor("#2238BDF8"));
        d.setCornerRadius(dp(9));
        d.setStroke(dp(1), Color.parseColor(on ? "#BAE6FD" : "#4438BDF8"));
        tv.setBackground(d);
        tv.setPadding(dp(4), dp(7), dp(4), dp(7));
        tv.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                activeMode = modeKey;
                editingItemId = "";
                renderWorkspace();
            }
        });
        row.addView(tv, weightLp(1, row.getChildCount() > 0 ? dp(4) : 0));
    }

    private void renderEditorPane() {
        JSONObject existing = "edit_item".equals(activeMode)
                ? NotesWidgetStorage.findItemById(this, editingItemId) : null;
        final boolean isFolder = "new_folder".equals(activeMode)
                || (existing != null && "folder".equals(existing.optString("kind")));
        final boolean isFile = "new_file".equals(activeMode)
                || (existing != null && ("sfile".equals(existing.optString("kind")) || "file".equals(existing.optString("kind"))));

        final EditText titleInput = makeInput(isFolder ? "Folder name..." : (isFile ? "File name (e.g. notes.txt)..." : "Title..."), false);
        final EditText descInput = makeInput("Short description (optional)...", false);
        final EditText bodyInput = makeInput(isFolder ? "Folder notes / summary..." : "Write content here...", true);

        JSONObject snap = NotesWidgetStorage.getSnapshot(this);
        JSONObject notifCur = NoteNotificationHelper.getNotifTargets(this);
        final List<String> folIds = new ArrayList<>();
        final List<String> folLabels = new ArrayList<>();
        folIds.add(""); folLabels.add("Folder: Root");
        JSONArray fArr = snap.optJSONArray("folders");
        if (fArr != null) {
            for (int i = 0; i < fArr.length(); i++) {
                JSONObject fo = fArr.optJSONObject(i);
                if (fo == null) continue;
                folIds.add(fo.optString("id", ""));
                folLabels.add("#" + fo.optInt("num", i + 1) + " " + fo.optString("title", "Folder"));
            }
        }
        final List<String> subIds = new ArrayList<>();
        final List<String> subLabels = new ArrayList<>();
        subIds.add(""); subLabels.add("Subsection: Root");
        JSONArray sArr = snap.optJSONArray("subsections");
        if (sArr != null) {
            for (int i = 0; i < sArr.length(); i++) {
                JSONObject so = sArr.optJSONObject(i);
                if (so == null) continue;
                subIds.add(so.optString("id", ""));
                subLabels.add("#" + so.optInt("order", i + 1) + " " + so.optString("name", "Sub"));
            }
        }

        final Spinner folSpinner = makeSpinner(folLabels);
        final Spinner subSpinner = makeSpinner(subLabels);
        String savedFol = notifCur.optString("folderId", "");
        if (!savedFol.isEmpty() && folIds.indexOf(savedFol) >= 0) folSpinner.setSelection(folIds.indexOf(savedFol));
        String savedSub = notifCur.optString("subSectionId", "");
        if (!savedSub.isEmpty() && subIds.indexOf(savedSub) >= 0) subSpinner.setSelection(subIds.indexOf(savedSub));

        final EditText catInput = makeInput("Category (optional)...", false);
        final EditText tagInput = makeInput("Tag (optional)...", false);
        if (existing == null) {
            String dt = notifCur.optString("title", "");
            if (!dt.isEmpty() && titleInput.getText().length() == 0) titleInput.setText(dt);
            catInput.setText(notifCur.optString("category", ""));
            tagInput.setText(notifCur.optString("tag", ""));
        } else {
            titleInput.setText(existing.optString("title", ""));
            descInput.setText(existing.optString("description", existing.optString("sub", "")));
            bodyInput.setText(existing.optString("body", existing.optString("sub", "")));
            catInput.setText(existing.optString("category", ""));
            tagInput.setText(existing.optString("tags", ""));
        }

        cardRoot.addView(titleInput);
        descInput.setLayoutParams(topMarginLp(dp(6)));
        cardRoot.addView(descInput);

        LinearLayout targetPickRow = rowLayout(dp(4));
        targetPickRow.setPadding(0, dp(6), 0, 0);
        targetPickRow.addView(folSpinner, weightLp(1, 0));
        targetPickRow.addView(subSpinner, weightLp(1, dp(6)));
        cardRoot.addView(targetPickRow);

        LinearLayout taxRow = rowLayout(dp(4));
        taxRow.addView(catInput, weightLp(1, 0));
        taxRow.addView(tagInput, weightLp(1, dp(6)));
        cardRoot.addView(taxRow);

        if (!isFolder) {
            bodyInput.setLayoutParams(topMarginLp(dp(6)));
            bodyInput.setMinLines(3);
            bodyInput.setMaxLines(7);
            cardRoot.addView(bodyInput);
        } else {
            bodyInput.setLayoutParams(topMarginLp(dp(6)));
            bodyInput.setMinLines(2);
            bodyInput.setMaxLines(4);
            cardRoot.addView(bodyInput);
        }

        LinearLayout btnRow = rowLayout(dp(8));
        btnRow.setPadding(0, dp(8), 0, 0);
        Button saveBtn = makeActionButton(existing != null ? "Save Changes" : "Save", true);
        saveBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String title = titleInput.getText().toString().trim();
                String desc = descInput.getText().toString().trim();
                String body = bodyInput.getText().toString();
                String selFolId = folIds.get(Math.max(0, folSpinner.getSelectedItemPosition()));
                String selSubId = subIds.get(Math.max(0, subSpinner.getSelectedItemPosition()));
                String selCat = catInput.getText().toString().trim();
                String selTag = tagInput.getText().toString().trim();
                if (title.isEmpty() && body.trim().isEmpty()) {
                    Toast.makeText(WidgetQuickActivity.this, "Enter a title or content first.", Toast.LENGTH_SHORT).show();
                    return;
                }
                if (title.isEmpty()) {
                    title = isFolder ? "New Folder" : (isFile ? "note.txt" : "Quick Note");
                }
                try {
                    JSONObject op = new JSONObject();
                    String id = (existing != null && !editingItemId.isEmpty())
                            ? editingItemId
                            : ((isFolder ? "f_w_" : (isFile ? "sf_w_" : "n_w_")) + System.currentTimeMillis());
                    String opKind;
                    if (existing != null) {
                        opKind = isFolder ? "update_folder" : "update_note";
                    } else if ("new_article".equals(activeMode)) {
                        opKind = "create_article";
                    } else if (isFolder) {
                        opKind = "create_folder";
                    } else if (isFile) {
                        opKind = "create_file";
                    } else {
                        opKind = "create_note";
                    }
                    op.put("op", opKind);
                    op.put("id", id);
                    op.put("title", title);
                    op.put("description", desc);
                    op.put("body", body);
                    op.put("folderId", selFolId);
                    op.put("subSectionId", selSubId);
                    op.put("category", selCat);
                    op.put("tags", selTag);
                    op.put("updatedAt", System.currentTimeMillis());

                    NotesWidgetStorage.enqueuePendingOp(WidgetQuickActivity.this, op);
                    if (existing == null) {
                        editingItemId = id;
                        editingItemKind = isFolder ? "folder" : (isFile ? "sfile" : ("new_article".equals(activeMode) ? "article" : "note"));
                        activeMode = "edit_item";
                    }
                    statusBanner.setText("Saved (" + title + ")! Syncs automatically with workspace.");
                    statusBanner.setVisibility(View.VISIBLE);
                    Toast.makeText(WidgetQuickActivity.this, "Saved!", Toast.LENGTH_SHORT).show();
                } catch (Exception e) {
                    Toast.makeText(WidgetQuickActivity.this, "Save failed.", Toast.LENGTH_SHORT).show();
                }
            }
        });
        btnRow.addView(saveBtn, weightLp(1, 0));

        Button setNotifBtn = makeActionButton("Notif Target", false);
        setNotifBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                int fIdx = Math.max(0, folSpinner.getSelectedItemPosition());
                int sIdx = Math.max(0, subSpinner.getSelectedItemPosition());
                String fId = folIds.get(fIdx), fNm = fIdx == 0 ? "" : folLabels.get(fIdx);
                String sId = subIds.get(sIdx), sNm = sIdx == 0 ? "" : subLabels.get(sIdx);
                NoteNotificationHelper.setNotifTargets(WidgetQuickActivity.this, fId, fNm, sId, sNm,
                        catInput.getText().toString().trim(), tagInput.getText().toString().trim());
                statusBanner.setText("Notification Bar targets updated!");
                statusBanner.setVisibility(View.VISIBLE);
            }
        });
        btnRow.addView(setNotifBtn, weightLp(1, dp(6)));

        Button fullAppBtn = makeActionButton("Open App", false);
        fullAppBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Intent open = new Intent(WidgetQuickActivity.this, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                if (!editingItemId.isEmpty()) {
                    if ("folder".equals(editingItemKind)) open.putExtra("open_folder_id", editingItemId);
                    else open.putExtra("open_note_id", editingItemId);
                }
                startActivity(open);
                finish();
            }
        });
        btnRow.addView(fullAppBtn, weightLp(1, dp(6)));
        cardRoot.addView(btnRow);

        LinearLayout utilRow = rowLayout(dp(4));
        Button copyCurBtn = makeActionButton("Copy", false);
        copyCurBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String ttl = titleInput.getText().toString().trim();
                String bdy = bodyInput.getText().toString().trim();
                String txt = ttl.isEmpty() ? bdy : (bdy.isEmpty() ? ttl : (ttl + "\n\n" + bdy));
                if (txt.isEmpty()) {
                    JSONObject nc = NoteNotificationHelper.getNotifTargets(WidgetQuickActivity.this);
                    String lt = nc.optString("lastTitle", ""), lb = nc.optString("lastBody", "");
                    txt = lt.isEmpty() ? lb : (lb.isEmpty() ? lt : (lt + "\n\n" + lb));
                }
                if (txt.isEmpty()) { Toast.makeText(WidgetQuickActivity.this, "Nothing to copy yet.", Toast.LENGTH_SHORT).show(); return; }
                ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("Notes", txt));
                Toast.makeText(WidgetQuickActivity.this, "Copied to clipboard.", Toast.LENGTH_SHORT).show();
            }
        });
        utilRow.addView(copyCurBtn, weightLp(1, 0));

        Button shareCurBtn = makeActionButton("Share", false);
        shareCurBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String ttl = titleInput.getText().toString().trim();
                String bdy = bodyInput.getText().toString().trim();
                String txt = ttl.isEmpty() ? bdy : (bdy.isEmpty() ? ttl : (ttl + "\n\n" + bdy));
                if (txt.isEmpty()) {
                    JSONObject nc = NoteNotificationHelper.getNotifTargets(WidgetQuickActivity.this);
                    String lt = nc.optString("lastTitle", ""), lb = nc.optString("lastBody", "");
                    ttl = lt;
                    txt = lt.isEmpty() ? lb : (lb.isEmpty() ? lt : (lt + "\n\n" + lb));
                }
                if (txt.isEmpty()) { Toast.makeText(WidgetQuickActivity.this, "Nothing to share yet.", Toast.LENGTH_SHORT).show(); return; }
                Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(Intent.EXTRA_SUBJECT, ttl.isEmpty() ? "Notes" : ttl)
                        .putExtra(Intent.EXTRA_TEXT, txt);
                startActivity(Intent.createChooser(send, "Share"));
            }
        });
        utilRow.addView(shareCurBtn, weightLp(1, dp(6)));
        cardRoot.addView(utilRow);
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
        sp.setPadding(dp(6), dp(4), dp(6), dp(4));
        return sp;
    }

    private void renderSearchPane() {
        final EditText qInput = makeInput("Search notes, articles, folders, files, or #...", false);
        final LinearLayout resultsBox = new LinearLayout(this);
        resultsBox.setOrientation(LinearLayout.VERTICAL);

        final Runnable refreshList = new Runnable() {
            @Override public void run() {
                resultsBox.removeAllViews();
                JSONArray found = NotesWidgetStorage.searchItems(WidgetQuickActivity.this, qInput.getText().toString());
                if (found.length() == 0) {
                    TextView empty = new TextView(WidgetQuickActivity.this);
                    empty.setText("No matching items in widget cache.");
                    empty.setTextColor(Color.parseColor("#94A3B8"));
                    empty.setPadding(dp(4), dp(10), dp(4), dp(6));
                    resultsBox.addView(empty);
                    return;
                }
                int max = Math.min(found.length(), 15);
                for (int i = 0; i < max; i++) {
                    final JSONObject item = found.optJSONObject(i);
                    if (item == null) continue;
                    LinearLayout row = new LinearLayout(WidgetQuickActivity.this);
                    row.setOrientation(LinearLayout.VERTICAL);
                    GradientDrawable rb = new GradientDrawable();
                    rb.setColor(Color.parseColor("#182538"));
                    rb.setCornerRadius(dp(10));
                    rb.setStroke(dp(1), Color.parseColor("#3338BDF8"));
                    row.setBackground(rb);
                    row.setPadding(dp(10), dp(8), dp(10), dp(8));

                    TextView top = new TextView(WidgetQuickActivity.this);
                    top.setText("#" + item.optInt("num", i + 1) + " · " + item.optString("title", "Untitled")
                            + "  [" + item.optString("kind", "note").toUpperCase() + "]");
                    top.setTextColor(Color.parseColor("#F8FAFC"));
                    top.setTypeface(null, Typeface.BOLD);
                    top.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
                    top.setMaxLines(1);
                    top.setEllipsize(TextUtils.TruncateAt.END);
                    row.addView(top);

                    String sub = item.optString("sub", "");
                    if (!sub.isEmpty()) {
                        TextView subTv = new TextView(WidgetQuickActivity.this);
                        subTv.setText(sub);
                        subTv.setTextColor(Color.parseColor("#94A3B8"));
                        subTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
                        subTv.setMaxLines(2);
                        subTv.setEllipsize(TextUtils.TruncateAt.END);
                        row.addView(subTv);
                    }
                    row.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            editingItemId = item.optString("id", "");
                            editingItemKind = item.optString("kind", "note");
                            activeMode = "edit_item";
                            renderWorkspace();
                        }
                    });
                    resultsBox.addView(row, topMarginLp(dp(6)));
                }
            }
        };

        LinearLayout searchRow = rowLayout(dp(8));
        searchRow.addView(qInput, weightLp(1, 0));
        Button go = makeActionButton("Find", true);
        go.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { refreshList.run(); }
        });
        searchRow.addView(go, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        cardRoot.addView(searchRow);
        cardRoot.addView(resultsBox);
        refreshList.run();
    }

    private LinearLayout headerBar(String title, boolean showBackToSearch) {
        LinearLayout bar = rowLayout(dp(8));
        bar.setGravity(Gravity.CENTER_VERTICAL);
        TextView tv = new TextView(this);
        tv.setText(title);
        tv.setTextColor(Color.parseColor("#38BDF8"));
        tv.setTypeface(null, Typeface.BOLD);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        bar.addView(tv, weightLp(1, 0));

        if (showBackToSearch && !"search".equals(activeMode)) {
            Button listBtn = makeMiniHeaderBtn("Browse");
            listBtn.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    activeMode = "search";
                    renderWorkspace();
                }
            });
            bar.addView(listBtn);
        }

        Button closeBtn = makeMiniHeaderBtn("Close");
        closeBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.leftMargin = dp(6);
        bar.addView(closeBtn, clp);
        return bar;
    }

    private Button makeMiniHeaderBtn(String txt) {
        Button b = new Button(this);
        b.setText(txt);
        b.setAllCaps(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        b.setTextColor(Color.parseColor("#E0F2FE"));
        b.setMinimumHeight(0);
        b.setMinHeight(0);
        b.setMinimumWidth(0);
        b.setMinWidth(0);
        GradientDrawable d = new GradientDrawable();
        d.setColor(Color.parseColor("#2A38BDF8"));
        d.setCornerRadius(dp(8));
        b.setBackground(d);
        b.setPadding(dp(10), dp(4), dp(10), dp(4));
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
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        b.setTextColor(primary ? Color.parseColor("#041322") : Color.parseColor("#E0F2FE"));
        GradientDrawable d = new GradientDrawable();
        d.setColor(primary ? Color.parseColor("#38BDF8") : Color.parseColor("#2638BDF8"));
        d.setCornerRadius(dp(11));
        d.setStroke(dp(1), Color.parseColor(primary ? "#BAE6FD" : "#4D38BDF8"));
        b.setBackground(d);
        b.setPadding(dp(12), dp(8), dp(12), dp(8));
        return b;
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
