package com.unique.select.notes;

import android.app.Activity;
import android.app.AlertDialog;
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
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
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
 * Floating translucent in-place Widget (+ • Note) rendered directly over the Home Screen.
 * Mirrors the app's block-separated frosted aesthetic with zero text truncation:
 * - Quick Create: + Note, + Article, + Folder, + File, + Organize (Folders/Subsections/Categories/Tags)
 * - Live Search across Notes, Articles, Folders, Files, Categories, Tags & Subsections
 * - Set & Clear Notification Bar Targets, Copy & Share, Standard / Private Space targeting
 * - Full Biometric / PIN / Password App Lock enforcement in place
 */
public final class WidgetQuickActivity extends Activity {
    private static final String LOCK_PREFS = "unique_select_locks";
    private static final int REQ_CRED = 4401;

    private LinearLayout cardRoot;
    private boolean unlocked = false;
    private volatile boolean bioBusy = false;

    private String activeMode = "new_note"; // new_note | new_article | new_folder | new_file | organize | edit_item | search
    private String editingItemId = "";
    private String editingItemKind = "note";
    private String searchScope = "all";
    private String searchQueryText = "";
    private boolean draftPrivate = false;
    private String prefillCategory = "";
    private String prefillTag = "";
    private String prefillSubId = "";
    private String prefillFolderId = "";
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
        int pad = dp(12);
        scroll.setPadding(pad, pad, pad, pad);

        cardRoot = new LinearLayout(this);
        cardRoot.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#F20B1728"));
        bg.setCornerRadius(dp(18));
        bg.setStroke(dp(1), Color.parseColor("#6638BDF8"));
        cardRoot.setBackground(bg);
        cardRoot.setPadding(dp(12), dp(12), dp(12), dp(12));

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
        else if ("organize".equals(nat)) { activeMode = "organize"; editingItemId = ""; }
        else if ("view_files".equals(nat)) { activeMode = "search"; searchScope = "files"; editingItemId = ""; }
        else { activeMode = "new_note"; editingItemId = ""; }
    }

    private boolean isLockRequired() {
        return getSharedPreferences(LOCK_PREFS, Context.MODE_PRIVATE).getBoolean("app_lock", false);
    }

    private void renderLockScreen() {
        cardRoot.removeAllViews();
        SharedPreferences lp = getSharedPreferences(LOCK_PREFS, Context.MODE_PRIVATE);
        boolean useBio = lp.getBoolean("use_biometric", false);
        String method = lp.getString("lock_method", "pin");
        boolean hasPin = lp.contains("sec_app_pin_hash");
        boolean hasPass = lp.contains("sec_app_password_hash");
        boolean isPassMode = "password".equals(method) || (!hasPin && hasPass);

        cardRoot.addView(headerBar("+ • Note · Locked", false));

        LinearLayout blk = makeBlockCard("AUTHENTICATION REQUIRED", useBio ? "BIOMETRIC / KEY" : "KEY LOCK");
        TextView hint = new TextView(this);
        hint.setText("Verify credential to use Widget + • Note directly on Home Screen.");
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
                Button bioBtn = makeActionButton("Use Biometric", false);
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
            renderWorkspace();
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
                        .setTitle("Unlock + • Note Widget")
                        .setSubtitle("Authenticate to access notes in place");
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
                    Intent in = km.createConfirmDeviceCredentialIntent("Unlock + • Note", "Verify device credential");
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
            renderWorkspace();
        }
    }

    private void renderWorkspace() {
        cardRoot.removeAllViews();
        String head = "search".equals(activeMode) ? "+ • Note · Search & Filter"
                : ("organize".equals(activeMode) ? "+ • Note · Create Organization"
                : ("edit_item".equals(activeMode) ? ("+ • Note · Edit " + friendlyKind(editingItemKind))
                : ("+ • Note · " + friendlyCreateMode(activeMode))));
        cardRoot.addView(headerBar(head, true));

        // 3x2 Slide-Panel & Home-Dock style Mode Selector (Full unabbreviated text, clear active highlight)
        LinearLayout modeBlk = makeBlockCard("QUICK WORKSPACE MODES", activeMode.replace("new_", "+ ").toUpperCase());
        LinearLayout row1 = rowLayout(dp(6));
        addModeTile(row1, "+ Note", "new_note", 0);
        addModeTile(row1, "+ Article", "new_article", dp(6));
        addModeTile(row1, "+ Folder", "new_folder", dp(6));
        modeBlk.addView(row1);

        LinearLayout row2 = rowLayout(0);
        addModeTile(row2, "+ File", "new_file", 0);
        addModeTile(row2, "+ Organize", "organize", dp(6));
        addModeTile(row2, "Search All", "search", dp(6));
        modeBlk.addView(row2);
        cardRoot.addView(modeBlk);

        statusBanner = new TextView(this);
        statusBanner.setTextColor(Color.parseColor("#86EFAC"));
        statusBanner.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        statusBanner.setVisibility(View.GONE);
        statusBanner.setPadding(dp(4), 0, dp(4), dp(8));
        cardRoot.addView(statusBanner);

        if ("search".equals(activeMode)) {
            renderSearchPane();
        } else if ("organize".equals(activeMode)) {
            renderOrganizePane();
        } else {
            renderEditorPane();
        }
    }

    private String friendlyKind(String k) {
        if ("article".equals(k)) return "Article";
        if ("folder".equals(k)) return "Folder";
        if ("sfile".equals(k) || "file".equals(k)) return "File";
        return "Note";
    }

    private String friendlyCreateMode(String m) {
        if ("new_article".equals(m)) return "+ Article";
        if ("new_folder".equals(m)) return "+ Folder";
        if ("new_file".equals(m)) return "+ File";
        return "+ Note";
    }

    private void addModeTile(LinearLayout row, String label, final String modeKey, int leftMarginPx) {
        boolean on = modeKey.equals(activeMode) || ("edit_item".equals(activeMode) && modeKey.equals("new_" + editingItemKind));
        TextView tv = makeTileButton(label, on);
        tv.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                activeMode = modeKey;
                editingItemId = "";
                renderWorkspace();
            }
        });
        row.addView(tv, weightLp(1, leftMarginPx));
    }

    private void renderOrganizePane() {
        LinearLayout orgBlk = makeBlockCard("CREATE FOLDERS, SUBSECTIONS, CATEGORIES & TAGS", draftPrivate ? "PRIVATE" : "STANDARD");
        TextView info = new TextView(this);
        info.setText("Create organizational items directly from the Home Screen. They update the widget dropdowns immediately and sync into your workspace.");
        info.setTextColor(Color.parseColor("#B8D4EE"));
        info.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        info.setPadding(0, 0, 0, dp(8));
        orgBlk.addView(info);

        addSpaceToggleRow(orgBlk, new Runnable() {
            @Override public void run() { renderWorkspace(); }
        });

        LinearLayout grid1 = rowLayout(dp(6));
        grid1.setPadding(0, dp(6), 0, 0);
        Button addFldBtn = makeActionButton("+ Create Folder", true);
        addFldBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                promptQuickCreate("Create New Folder", "Folder name...", "Description (optional)...", false, new QuickCreateCb() {
                    @Override public void onCreate(String nm, String extra) {
                        String id = createOrgOp("create_folder", nm, extra, "", draftPrivate);
                        prefillFolderId = id;
                        showBanner("Created Folder: " + nm);
                    }
                });
            }
        });
        grid1.addView(addFldBtn, weightLp(1, 0));

        Button addSubBtn = makeActionButton("+ Create Subsection", false);
        addSubBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                promptSubsectionCreate(new QuickCreateCb() {
                    @Override public void onCreate(String nm, String secKey) {
                        String id = createOrgOp("create_subsection", nm, "", secKey, draftPrivate);
                        prefillSubId = id;
                        showBanner("Created Subsection (" + secKey + "): " + nm);
                    }
                });
            }
        });
        grid1.addView(addSubBtn, weightLp(1, dp(8)));
        orgBlk.addView(grid1);

        LinearLayout grid2 = rowLayout(0);
        Button addCatBtn = makeActionButton("+ Create Category", false);
        addCatBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                promptQuickCreate("Create Category", "Category name...", null, false, new QuickCreateCb() {
                    @Override public void onCreate(String nm, String extra) {
                        createOrgOp("create_category", nm, "", "", draftPrivate);
                        prefillCategory = nm;
                        showBanner("Created Category: " + nm);
                    }
                });
            }
        });
        grid2.addView(addCatBtn, weightLp(1, 0));

        Button addTagBtn = makeActionButton("+ Create Tag", false);
        addTagBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                promptQuickCreate("Create Tag", "Tag name...", null, false, new QuickCreateCb() {
                    @Override public void onCreate(String nm, String extra) {
                        createOrgOp("create_tag", nm, "", "", draftPrivate);
                        prefillTag = nm;
                        showBanner("Created Tag: " + nm);
                    }
                });
            }
        });
        grid2.addView(addTagBtn, weightLp(1, dp(8)));
        orgBlk.addView(grid2);
        cardRoot.addView(orgBlk);

        // Notification Target status & clear block
        cardRoot.addView(buildNotifTargetsBlock(null, null, null, null, null, null, null, null));
    }

    private void renderEditorPane() {
        JSONObject existing = "edit_item".equals(activeMode)
                ? NotesWidgetStorage.findItemById(this, editingItemId) : null;
        final boolean isFolder = "new_folder".equals(activeMode)
                || (existing != null && "folder".equals(existing.optString("kind")));
        final boolean isFile = "new_file".equals(activeMode)
                || (existing != null && ("sfile".equals(existing.optString("kind")) || "file".equals(existing.optString("kind"))));

        if (existing != null) {
            draftPrivate = existing.optBoolean("isPrivate", false);
        }

        // ---- Block 1: Space & Content ----
        LinearLayout contentBlk = makeBlockCard("SPACE & CONTENT", draftPrivate ? "PRIVATE" : "STANDARD");
        addSpaceToggleRow(contentBlk, null);

        final EditText titleInput = makeInput(isFolder ? "Folder name..." : (isFile ? "File name (e.g. notes.txt)..." : "Title..."), false);
        titleInput.setSingleLine(false);
        titleInput.setMaxLines(3);
        titleInput.setLayoutParams(topMarginLp(dp(6)));

        final EditText descInput = makeInput("Short description (optional)...", false);
        descInput.setSingleLine(false);
        descInput.setMaxLines(2);
        descInput.setLayoutParams(topMarginLp(dp(6)));

        final EditText bodyInput = makeInput(isFolder ? "Folder description / notes..." : "Write content here...", true);
        bodyInput.setLayoutParams(topMarginLp(dp(6)));
        bodyInput.setMinLines(isFolder ? 2 : 3);
        bodyInput.setMaxLines(isFolder ? 4 : 7);

        contentBlk.addView(titleInput);
        contentBlk.addView(descInput);
        contentBlk.addView(bodyInput);
        cardRoot.addView(contentBlk);

        // ---- Block 2: Organization & Quick Create ----
        JSONObject snap = NotesWidgetStorage.getSnapshot(this);
        JSONObject notifCur = NoteNotificationHelper.getNotifTargets(this);

        final List<String> folIds = new ArrayList<>();
        final List<String> folLabels = new ArrayList<>();
        folIds.add(""); folLabels.add("Folder: Root (No Folder)");
        JSONArray fArr = snap.optJSONArray("folders");
        if (fArr != null) {
            for (int i = 0; i < fArr.length(); i++) {
                JSONObject fo = fArr.optJSONObject(i);
                if (fo == null) continue;
                folIds.add(fo.optString("id", ""));
                folLabels.add("#" + fo.optInt("num", i + 1) + " · " + fo.optString("title", "Folder"));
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
                subLabels.add("#" + so.optInt("order", i + 1) + " · " + so.optString("name", "Sub"));
            }
        }

        final List<String> catNames = new ArrayList<>();
        catNames.add("Existing Categories...");
        JSONArray cArr = snap.optJSONArray("categories");
        if (cArr != null) {
            for (int i = 0; i < cArr.length(); i++) {
                JSONObject co = cArr.optJSONObject(i);
                if (co != null) {
                    String cn = co.optString("name", co.optString("title", ""));
                    if (!cn.isEmpty()) catNames.add(cn);
                }
            }
        }

        final List<String> tagNames = new ArrayList<>();
        tagNames.add("Existing Tags...");
        JSONArray tArr = snap.optJSONArray("tags");
        if (tArr != null) {
            for (int i = 0; i < tArr.length(); i++) {
                JSONObject to = tArr.optJSONObject(i);
                if (to != null) {
                    String tn = to.optString("name", to.optString("title", ""));
                    if (!tn.isEmpty()) tagNames.add(tn);
                }
            }
        }

        final Spinner folSpinner = makeSpinner(folLabels);
        final Spinner subSpinner = makeSpinner(subLabels);
        final Spinner catPickSpinner = makeSpinner(catNames);
        final Spinner tagPickSpinner = makeSpinner(tagNames);

        String targetFol = !prefillFolderId.isEmpty() ? prefillFolderId
                : (existing != null ? existing.optString("folderId", "") : notifCur.optString("folderId", ""));
        if (!targetFol.isEmpty() && folIds.indexOf(targetFol) >= 0) folSpinner.setSelection(folIds.indexOf(targetFol));

        String targetSub = !prefillSubId.isEmpty() ? prefillSubId
                : (existing != null ? existing.optString("subSectionId", "") : notifCur.optString("subSectionId", ""));
        if (!targetSub.isEmpty() && subIds.indexOf(targetSub) >= 0) subSpinner.setSelection(subIds.indexOf(targetSub));

        final EditText catInput = makeInput("Category (type or pick above)...", false);
        final EditText tagInput = makeInput("Tags (comma separated)...", false);

        if (existing == null) {
            String dt = notifCur.optString("title", "");
            if (!dt.isEmpty() && titleInput.getText().length() == 0) titleInput.setText(dt);
            catInput.setText(!prefillCategory.isEmpty() ? prefillCategory : notifCur.optString("category", ""));
            tagInput.setText(!prefillTag.isEmpty() ? prefillTag : notifCur.optString("tag", ""));
        } else {
            titleInput.setText(existing.optString("title", ""));
            descInput.setText(existing.optString("description", existing.optString("sub", "")));
            bodyInput.setText(existing.optString("body", existing.optString("sub", "")));
            catInput.setText(existing.optString("category", ""));
            tagInput.setText(existing.optString("tags", ""));
        }

        catPickSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                if (pos > 0) catInput.setText(catNames.get(pos));
            }
            @Override public void onNothingSelected(AdapterView<?> parent) { }
        });
        tagPickSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                if (pos > 0) {
                    String picked = tagNames.get(pos);
                    String cur = tagInput.getText().toString().trim();
                    if (cur.isEmpty()) tagInput.setText(picked);
                    else if (!cur.toLowerCase().contains(picked.toLowerCase())) tagInput.setText(cur + ", " + picked);
                }
            }
            @Override public void onNothingSelected(AdapterView<?> parent) { }
        });

        LinearLayout orgBlk = makeBlockCard("ORGANIZATION · FOLDERS, SUBSECTIONS, CATEGORIES & TAGS", "ASSIGN OR CREATE");

        // Folder + quick create
        LinearLayout fRow = rowLayout(dp(6));
        fRow.addView(folSpinner, weightLp(1, 0));
        Button newFolBtn = makeInlineAddBtn("+ Folder");
        newFolBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                promptQuickCreate("New Folder", "Folder name...", "Description (optional)...", false, new QuickCreateCb() {
                    @Override public void onCreate(String nm, String extra) {
                        prefillFolderId = createOrgOp("create_folder", nm, extra, "", draftPrivate);
                        renderWorkspace();
                        showBanner("Folder \"" + nm + "\" created & selected!");
                    }
                });
            }
        });
        fRow.addView(newFolBtn, wrapLp(dp(6)));
        orgBlk.addView(fRow);

        // Subsection + quick create
        LinearLayout sRow = rowLayout(dp(6));
        sRow.addView(subSpinner, weightLp(1, 0));
        Button newSubBtn = makeInlineAddBtn("+ Subsection");
        newSubBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                promptSubsectionCreate(new QuickCreateCb() {
                    @Override public void onCreate(String nm, String secKey) {
                        prefillSubId = createOrgOp("create_subsection", nm, "", secKey, draftPrivate);
                        renderWorkspace();
                        showBanner("Subsection \"" + nm + "\" created & selected!");
                    }
                });
            }
        });
        sRow.addView(newSubBtn, wrapLp(dp(6)));
        orgBlk.addView(sRow);

        // Category picker + quick create + input
        LinearLayout cPickRow = rowLayout(dp(5));
        cPickRow.addView(catPickSpinner, weightLp(1, 0));
        Button newCatBtn = makeInlineAddBtn("+ Category");
        newCatBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                promptQuickCreate("New Category", "Category name...", null, false, new QuickCreateCb() {
                    @Override public void onCreate(String nm, String extra) {
                        createOrgOp("create_category", nm, "", "", draftPrivate);
                        prefillCategory = nm;
                        catInput.setText(nm);
                        renderWorkspace();
                        showBanner("Category \"" + nm + "\" created!");
                    }
                });
            }
        });
        cPickRow.addView(newCatBtn, wrapLp(dp(6)));
        orgBlk.addView(cPickRow);
        catInput.setLayoutParams(bottomMarginLp(dp(6)));
        orgBlk.addView(catInput);

        // Tag picker + quick create + input
        LinearLayout tPickRow = rowLayout(dp(5));
        tPickRow.addView(tagPickSpinner, weightLp(1, 0));
        Button newTagBtn = makeInlineAddBtn("+ Tag");
        newTagBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                promptQuickCreate("New Tag", "Tag name...", null, false, new QuickCreateCb() {
                    @Override public void onCreate(String nm, String extra) {
                        createOrgOp("create_tag", nm, "", "", draftPrivate);
                        String curT = tagInput.getText().toString().trim();
                        prefillTag = curT.isEmpty() ? nm : (curT + ", " + nm);
                        tagInput.setText(prefillTag);
                        renderWorkspace();
                        showBanner("Tag \"" + nm + "\" created!");
                    }
                });
            }
        });
        tPickRow.addView(newTagBtn, wrapLp(dp(6)));
        orgBlk.addView(tPickRow);
        orgBlk.addView(tagInput);
        cardRoot.addView(orgBlk);

        // ---- Block 3: Notification Bar Targets (Set & Clear) ----
        cardRoot.addView(buildNotifTargetsBlock(folIds, folLabels, folSpinner, subIds, subLabels, subSpinner, catInput, tagInput));

        // ---- Block 4: Save, Clear Form, Copy, Share ----
        LinearLayout actBlk = makeBlockCard("ACTIONS · SAVE & SHARE", existing != null ? "EDITING" : "NEW ITEM");
        LinearLayout rowA = rowLayout(dp(6));
        Button saveBtn = makeActionButton(existing != null ? "Save Changes" : "Save Item", true);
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
                    op.put("isPrivate", draftPrivate);
                    op.put("updatedAt", System.currentTimeMillis());

                    NotesWidgetStorage.enqueuePendingOp(WidgetQuickActivity.this, op);
                    if (existing == null) {
                        editingItemId = id;
                        editingItemKind = isFolder ? "folder" : (isFile ? "sfile" : ("new_article".equals(activeMode) ? "article" : "note"));
                        activeMode = "edit_item";
                    }
                    showBanner("Saved \"" + title + "\"! Synced for workspace.");
                    Toast.makeText(WidgetQuickActivity.this, "Saved!", Toast.LENGTH_SHORT).show();
                } catch (Exception e) {
                    Toast.makeText(WidgetQuickActivity.this, "Save failed.", Toast.LENGTH_SHORT).show();
                }
            }
        });
        rowA.addView(saveBtn, weightLp(1, 0));

        Button resetFormBtn = makeActionButton("Reset / New", false);
        resetFormBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                editingItemId = "";
                prefillCategory = "";
                prefillTag = "";
                prefillFolderId = "";
                prefillSubId = "";
                if ("edit_item".equals(activeMode)) activeMode = "new_note";
                renderWorkspace();
            }
        });
        rowA.addView(resetFormBtn, weightLp(1, dp(8)));
        actBlk.addView(rowA);

        LinearLayout rowB = rowLayout(0);
        Button copyCurBtn = makeActionButton("Copy Text", false);
        copyCurBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String txt = extractClipText(titleInput.getText().toString().trim(), bodyInput.getText().toString().trim());
                if (txt.isEmpty()) { Toast.makeText(WidgetQuickActivity.this, "Nothing to copy yet.", Toast.LENGTH_SHORT).show(); return; }
                ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("Notes", txt));
                Toast.makeText(WidgetQuickActivity.this, "Copied to clipboard.", Toast.LENGTH_SHORT).show();
            }
        });
        rowB.addView(copyCurBtn, weightLp(1, 0));

        Button shareCurBtn = makeActionButton("Share Note", false);
        shareCurBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String ttl = titleInput.getText().toString().trim();
                String txt = extractClipText(ttl, bodyInput.getText().toString().trim());
                if (txt.isEmpty()) { Toast.makeText(WidgetQuickActivity.this, "Nothing to share yet.", Toast.LENGTH_SHORT).show(); return; }
                Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(Intent.EXTRA_SUBJECT, ttl.isEmpty() ? "Notes" : ttl)
                        .putExtra(Intent.EXTRA_TEXT, txt);
                startActivity(Intent.createChooser(send, "Share"));
            }
        });
        rowB.addView(shareCurBtn, weightLp(1, dp(8)));
        actBlk.addView(rowB);
        cardRoot.addView(actBlk);
    }

    private LinearLayout buildNotifTargetsBlock(
            final List<String> folIds, final List<String> folLabels, final Spinner folSpinner,
            final List<String> subIds, final List<String> subLabels, final Spinner subSpinner,
            final EditText catInput, final EditText tagInput) {
        JSONObject nc = NoteNotificationHelper.getNotifTargets(this);
        List<String> parts = new ArrayList<>();
        if (!nc.optString("folderName", "").isEmpty()) parts.add("Folder: " + nc.optString("folderName"));
        if (!nc.optString("subSectionName", "").isEmpty()) parts.add("Sub: " + nc.optString("subSectionName"));
        if (!nc.optString("category", "").isEmpty()) parts.add("Cat: " + nc.optString("category"));
        if (!nc.optString("tag", "").isEmpty()) parts.add("Tag: " + nc.optString("tag"));
        String summaryStr = parts.isEmpty() ? "Active Target: Default Notes Root" : ("Active: " + android.text.TextUtils.join(" · ", parts));

        final LinearLayout nBlk = makeBlockCard("NOTIFICATION BAR TARGETS", parts.isEmpty() ? "DEFAULT" : "TARGETED");
        final TextView summaryTv = new TextView(this);
        summaryTv.setText(summaryStr);
        summaryTv.setTextColor(Color.parseColor("#CBD5E1"));
        summaryTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        summaryTv.setPadding(0, 0, 0, dp(7));
        nBlk.addView(summaryTv);

        LinearLayout btnRow = rowLayout(0);
        if (folSpinner != null && subSpinner != null && catInput != null && tagInput != null) {
            Button setNotifBtn = makeActionButton("Set Notif Targets", false);
            setNotifBtn.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    int fIdx = Math.max(0, folSpinner.getSelectedItemPosition());
                    int sIdx = Math.max(0, subSpinner.getSelectedItemPosition());
                    String fId = folIds.get(fIdx), fNm = fIdx == 0 ? "" : folLabels.get(fIdx);
                    String sId = subIds.get(sIdx), sNm = sIdx == 0 ? "" : subLabels.get(sIdx);
                    String cTxt = catInput.getText().toString().trim();
                    String tTxt = tagInput.getText().toString().trim();
                    NoteNotificationHelper.setNotifTargets(WidgetQuickActivity.this, fId, fNm, sId, sNm, cTxt, tTxt);
                    summaryTv.setText((fNm.isEmpty() && sNm.isEmpty() && cTxt.isEmpty() && tTxt.isEmpty())
                            ? "Active Target: Default Notes Root" : "Notification targets saved!");
                    showBanner("Notification Bar targets updated!");
                }
            });
            btnRow.addView(setNotifBtn, weightLp(1, 0));
        }

        Button clearNotifBtn = makeDangerActionButton("Clear Notif Targets");
        clearNotifBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                NoteNotificationHelper.clearNotifTargets(WidgetQuickActivity.this);
                if (folSpinner != null) folSpinner.setSelection(0);
                if (subSpinner != null) subSpinner.setSelection(0);
                if (catInput != null) catInput.setText("");
                if (tagInput != null) tagInput.setText("");
                prefillFolderId = ""; prefillSubId = ""; prefillCategory = ""; prefillTag = "";
                summaryTv.setText("Active Target: Default Notes Root");
                showBanner("Cleared all Notification Bar targets.");
            }
        });
        btnRow.addView(clearNotifBtn, weightLp(1, btnRow.getChildCount() > 0 ? dp(8) : 0));
        nBlk.addView(btnRow);
        return nBlk;
    }

    private String extractClipText(String ttl, String bdy) {
        String txt = ttl.isEmpty() ? bdy : (bdy.isEmpty() ? ttl : (ttl + "\n\n" + bdy));
        if (txt.isEmpty()) {
            JSONObject nc = NoteNotificationHelper.getNotifTargets(this);
            String lt = nc.optString("lastTitle", ""), lb = nc.optString("lastBody", "");
            txt = lt.isEmpty() ? lb : (lb.isEmpty() ? lt : (lt + "\n\n" + lb));
        }
        return txt;
    }

    private void renderSearchPane() {
        LinearLayout searchBlk = makeBlockCard("UNIVERSAL WIDGET SEARCH", searchScope.toUpperCase());

        final EditText qInput = makeInput("Search notes, articles, folders, files, categories, tags, or #...", false);
        qInput.setText(searchQueryText);
        qInput.setSelection(searchQueryText.length());

        LinearLayout searchRow = rowLayout(dp(8));
        searchRow.addView(qInput, weightLp(1, 0));
        Button clearBtn = makeInlineAddBtn("Clear");
        clearBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                searchQueryText = "";
                qInput.setText("");
            }
        });
        searchRow.addView(clearBtn, wrapLp(dp(6)));
        searchBlk.addView(searchRow);

        // 2-row crisp scope pills — ZERO truncated labels!
        LinearLayout scRow1 = rowLayout(dp(5));
        addScopeTile(scRow1, "All", "all", 0);
        addScopeTile(scRow1, "Notes", "notes", dp(5));
        addScopeTile(scRow1, "Articles", "articles", dp(5));
        addScopeTile(scRow1, "Folders", "folders", dp(5));
        searchBlk.addView(scRow1);

        LinearLayout scRow2 = rowLayout(dp(4));
        addScopeTile(scRow2, "Files", "files", 0);
        addScopeTile(scRow2, "Categories", "categories", dp(5));
        addScopeTile(scRow2, "Tags", "tags", dp(5));
        addScopeTile(scRow2, "Subsections", "subsections", dp(5));
        searchBlk.addView(scRow2);
        cardRoot.addView(searchBlk);

        final LinearLayout resultsBox = new LinearLayout(this);
        resultsBox.setOrientation(LinearLayout.VERTICAL);
        cardRoot.addView(resultsBox);

        final Runnable refreshList = new Runnable() {
            @Override public void run() {
                resultsBox.removeAllViews();
                JSONArray found = NotesWidgetStorage.searchItems(WidgetQuickActivity.this, searchQueryText, searchScope);
                if (found.length() == 0) {
                    LinearLayout emptyCard = makeBlockCard("RESULTS (0)", "EMPTY");
                    TextView empty = new TextView(WidgetQuickActivity.this);
                    empty.setText("No matching items in widget cache. Try creating one above or sync workspace.");
                    empty.setTextColor(Color.parseColor("#94A3B8"));
                    empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
                    emptyCard.addView(empty);
                    resultsBox.addView(emptyCard);
                    return;
                }
                int max = Math.min(found.length(), 25);
                for (int i = 0; i < max; i++) {
                    final JSONObject item = found.optJSONObject(i);
                    if (item == null) continue;
                    final String kind = item.optString("kind", "note");
                    LinearLayout row = new LinearLayout(WidgetQuickActivity.this);
                    row.setOrientation(LinearLayout.VERTICAL);
                    GradientDrawable rb = new GradientDrawable();
                    rb.setColor(Color.parseColor("#132238"));
                    rb.setCornerRadius(dp(12));
                    rb.setStroke(dp(1), Color.parseColor("#4438BDF8"));
                    row.setBackground(rb);
                    row.setPadding(dp(11), dp(9), dp(11), dp(9));

                    int numVal = item.optInt("num", item.optInt("order", i + 1));
                    String prefix = numVal > 0 ? ("#" + numVal + " · ") : "";
                    TextView top = new TextView(WidgetQuickActivity.this);
                    top.setText(prefix + item.optString("title", item.optString("name", "Untitled"))
                            + "  [" + friendlyKindLabel(kind) + "]");
                    top.setTextColor(Color.parseColor("#F8FAFC"));
                    top.setTypeface(null, Typeface.BOLD);
                    top.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
                    top.setMaxLines(3);
                    row.addView(top);

                    String catStr = item.optString("category", "");
                    String tagStr = item.optString("tags", "");
                    String sub = item.optString("sub", "");
                    String metaLine = "";
                    if (!catStr.isEmpty()) metaLine += "Category: " + catStr + "   ";
                    if (!tagStr.isEmpty()) metaLine += "Tags: " + tagStr;
                    if (!metaLine.isEmpty()) {
                        TextView metaTv = new TextView(WidgetQuickActivity.this);
                        metaTv.setText(metaLine.trim());
                        metaTv.setTextColor(Color.parseColor("#7DD3FC"));
                        metaTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
                        metaTv.setMaxLines(2);
                        row.addView(metaTv);
                    }
                    if (!sub.isEmpty()) {
                        TextView subTv = new TextView(WidgetQuickActivity.this);
                        subTv.setText(sub);
                        subTv.setTextColor(Color.parseColor("#94A3B8"));
                        subTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
                        subTv.setMaxLines(2);
                        row.addView(subTv);
                    }
                    row.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            if ("category".equals(kind)) {
                                prefillCategory = item.optString("name", item.optString("title", ""));
                                activeMode = "new_note";
                                renderWorkspace();
                                showBanner("Category \"" + prefillCategory + "\" selected for new item.");
                                return;
                            }
                            if ("tag".equals(kind)) {
                                prefillTag = item.optString("name", item.optString("title", ""));
                                activeMode = "new_note";
                                renderWorkspace();
                                showBanner("Tag \"" + prefillTag + "\" selected for new item.");
                                return;
                            }
                            if ("subsection".equals(kind)) {
                                prefillSubId = item.optString("id", "");
                                activeMode = "new_note";
                                renderWorkspace();
                                showBanner("Subsection \"" + item.optString("name", "") + "\" selected.");
                                return;
                            }
                            editingItemId = item.optString("id", "");
                            editingItemKind = kind;
                            activeMode = "edit_item";
                            renderWorkspace();
                        }
                    });
                    resultsBox.addView(row, bottomMarginLp(dp(7)));
                }
            }
        };

        qInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchQueryText = s == null ? "" : s.toString();
                refreshList.run();
            }
            @Override public void afterTextChanged(Editable s) { }
        });

        refreshList.run();
    }

    private String friendlyKindLabel(String kind) {
        if ("article".equals(kind)) return "ARTICLE";
        if ("folder".equals(kind)) return "FOLDER";
        if ("sfile".equals(kind) || "file".equals(kind)) return "FILE";
        if ("category".equals(kind)) return "CATEGORY";
        if ("tag".equals(kind)) return "TAG";
        if ("subsection".equals(kind)) return "SUBSECTION";
        return "NOTE";
    }

    private void addScopeTile(LinearLayout row, String label, final String scopeKey, int leftMarginPx) {
        boolean on = scopeKey.equals(searchScope);
        TextView tv = makeTileButton(label, on);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        tv.setPadding(dp(3), dp(6), dp(3), dp(6));
        tv.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                searchScope = scopeKey;
                renderWorkspace();
            }
        });
        row.addView(tv, weightLp(1, leftMarginPx));
    }

    private void addSpaceToggleRow(LinearLayout parent, final Runnable onSwitch) {
        LinearLayout row = rowLayout(0);
        final TextView stdBtn = makeTileButton("Standard Space", !draftPrivate);
        final TextView privBtn = makeTileButton("Private Space", draftPrivate);
        stdBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                draftPrivate = false;
                if (onSwitch != null) onSwitch.run(); else renderWorkspace();
            }
        });
        privBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                draftPrivate = true;
                if (onSwitch != null) onSwitch.run(); else renderWorkspace();
            }
        });
        row.addView(stdBtn, weightLp(1, 0));
        row.addView(privBtn, weightLp(1, dp(8)));
        parent.addView(row);
    }

    private interface QuickCreateCb { void onCreate(String name, String extra); }

    private void promptQuickCreate(String dlgTitle, String hint1, String hint2, boolean unusedFlag, final QuickCreateCb cb) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = dp(16);
        box.setPadding(p, dp(8), p, dp(4));
        final EditText inp1 = new EditText(this);
        inp1.setHint(hint1);
        inp1.setSingleLine(true);
        box.addView(inp1);
        final EditText inp2 = (hint2 != null) ? new EditText(this) : null;
        if (inp2 != null) {
            inp2.setHint(hint2);
            inp2.setSingleLine(true);
            box.addView(inp2);
        }
        new AlertDialog.Builder(this)
                .setTitle(dlgTitle)
                .setView(box)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Create", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        String n = inp1.getText().toString().trim();
                        if (n.isEmpty()) {
                            Toast.makeText(WidgetQuickActivity.this, "Enter a name first.", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        String ex = inp2 == null ? "" : inp2.getText().toString().trim();
                        cb.onCreate(n, ex);
                    }
                })
                .show();
    }

    private void promptSubsectionCreate(final QuickCreateCb cb) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = dp(16);
        box.setPadding(p, dp(8), p, dp(4));
        final EditText inp = new EditText(this);
        inp.setHint("Subsection name...");
        inp.setSingleLine(true);
        box.addView(inp);

        final String[] secKeys = new String[]{"notes", "articles", "pinned", "folders", "files", "categories", "tags"};
        final String[] secNames = new String[]{"Notes", "Articles", "Pinned", "Folders", "Files", "Categories", "Tags"};
        final Spinner secSp = new Spinner(this);
        ArrayAdapter<String> ad = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, secNames);
        ad.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        secSp.setAdapter(ad);
        if ("new_article".equals(activeMode)) secSp.setSelection(1);
        else if ("new_folder".equals(activeMode)) secSp.setSelection(3);
        else if ("new_file".equals(activeMode)) secSp.setSelection(4);
        box.addView(secSp);

        new AlertDialog.Builder(this)
                .setTitle("New Subsection")
                .setView(box)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Create", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        String n = inp.getText().toString().trim();
                        if (n.isEmpty()) {
                            Toast.makeText(WidgetQuickActivity.this, "Enter subsection name.", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        String sk = secKeys[Math.max(0, secSp.getSelectedItemPosition())];
                        cb.onCreate(n, sk);
                    }
                })
                .show();
    }

    private String createOrgOp(String opType, String name, String desc, String secKey, boolean priv) {
        String id = ("create_folder".equals(opType) ? "f_w_" : ("create_subsection".equals(opType) ? "sub_w_" : "tax_w_"))
                + System.currentTimeMillis();
        try {
            JSONObject op = new JSONObject()
                    .put("op", opType)
                    .put("id", id)
                    .put("title", name)
                    .put("description", desc == null ? "" : desc)
                    .put("sectionKey", secKey == null || secKey.isEmpty() ? "notes" : secKey)
                    .put("isPrivate", priv)
                    .put("updatedAt", System.currentTimeMillis());
            NotesWidgetStorage.enqueuePendingOp(this, op);
        } catch (Exception ignored) { }
        return id;
    }

    private void showBanner(String msg) {
        if (statusBanner != null) {
            statusBanner.setText(msg);
            statusBanner.setVisibility(View.VISIBLE);
        }
    }

    private LinearLayout headerBar(String title, boolean showOpenApp) {
        LinearLayout bar = rowLayout(dp(8));
        bar.setGravity(Gravity.CENTER_VERTICAL);
        TextView tv = new TextView(this);
        tv.setText(title);
        tv.setTextColor(Color.parseColor("#38BDF8"));
        tv.setTypeface(null, Typeface.BOLD);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        bar.addView(tv, weightLp(1, 0));

        if (showOpenApp) {
            Button appBtn = makeMiniHeaderBtn("Open App");
            appBtn.setOnClickListener(new View.OnClickListener() {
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
            bar.addView(appBtn);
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

    private LinearLayout makeBlockCard(String leftHead, String rightBadge) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable d = new GradientDrawable();
        d.setColor(Color.parseColor("#A60E1F38"));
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

    private TextView makeTileButton(String label, boolean active) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setGravity(Gravity.CENTER);
        tv.setMaxLines(2);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setTextColor(active ? Color.parseColor("#041527") : Color.parseColor("#E0F2FE"));
        GradientDrawable d = new GradientDrawable();
        d.setColor(active ? Color.parseColor("#38BDF8") : Color.parseColor("#1D3354"));
        d.setCornerRadius(dp(10));
        d.setStroke(dp(active ? 2 : 1), Color.parseColor(active ? "#FFFFFF" : "#557DD3FC"));
        tv.setBackground(d);
        tv.setPadding(dp(6), dp(9), dp(6), dp(9));
        return tv;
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
        d.setStroke(dp(1), Color.parseColor("#447DD3FC"));
        b.setBackground(d);
        b.setPadding(dp(10), dp(5), dp(10), dp(5));
        return b;
    }

    private Button makeInlineAddBtn(String label) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        b.setTypeface(null, Typeface.BOLD);
        b.setTextColor(Color.parseColor("#E0F2FE"));
        b.setMinimumHeight(0);
        b.setMinHeight(0);
        b.setMinimumWidth(0);
        b.setMinWidth(0);
        GradientDrawable d = new GradientDrawable();
        d.setColor(Color.parseColor("#2638BDF8"));
        d.setCornerRadius(dp(9));
        d.setStroke(dp(1), Color.parseColor("#667DD3FC"));
        b.setBackground(d);
        b.setPadding(dp(10), dp(8), dp(10), dp(8));
        return b;
    }

    private EditText makeInput(String hint, boolean multiline) {
        EditText et = new EditText(this);
        et.setHint(hint);
        et.setHintTextColor(Color.parseColor("#64748B"));
        et.setTextColor(Color.parseColor("#F8FAFC"));
        et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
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

    private LinearLayout.LayoutParams bottomMarginLp(int botPx) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = botPx;
        return lp;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
