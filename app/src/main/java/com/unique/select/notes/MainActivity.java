package com.unique.select.notes;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Android host for the offline HTML/CSS/JavaScript Notes application. */
public final class MainActivity extends Activity {
    private static final String ASSET_HOST = "appassets.androidplatform.net";
    private static final int REQUEST_ATTACHMENT = 4301;
    private static final int REQUEST_BACKUP = 4302;
    private WebView webView;
    private NotesBridge bridge;
    private final ExecutorService fileExecutor = Executors.newSingleThreadExecutor();
    private String pickerKind = "image";
    private char[] backupPassword;
    private boolean pageReady;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(Color.rgb(12,15,20));
        getWindow().setNavigationBarColor(Color.rgb(12,15,20));
        getWindow().getDecorView().setSystemUiVisibility(0);
        webView = new WebView(this);
        webView.setBackgroundColor(Color.rgb(12,15,20));
        webView.setVerticalScrollBarEnabled(false); webView.setHorizontalScrollBarEnabled(false);
        webView.setOverScrollMode(View.OVER_SCROLL_NEVER);
        WebSettings settings=webView.getSettings();
        settings.setJavaScriptEnabled(true); settings.setDomStorageEnabled(true); settings.setDatabaseEnabled(true);
        settings.setAllowFileAccess(false); settings.setAllowContentAccess(false);
        settings.setJavaScriptCanOpenWindowsAutomatically(false); settings.setSupportMultipleWindows(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setDefaultTextEncodingName("UTF-8"); settings.setUseWideViewPort(true); settings.setLoadWithOverviewMode(true);
        settings.setSupportZoom(false); settings.setBuiltInZoomControls(false); settings.setDisplayZoomControls(false);
        bridge=new NotesBridge(this); webView.addJavascriptInterface(bridge,"NativeNotes");
        webView.setWebChromeClient(new WebChromeClient());
        webView.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                return intercept(request.getUrl());
            }
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri=request.getUrl();
                if("https".equals(uri.getScheme())&&ASSET_HOST.equals(uri.getHost()))return false;
                if("http".equals(uri.getScheme())||"https".equals(uri.getScheme())) {
                    try { startActivity(new Intent(Intent.ACTION_VIEW,uri)); } catch(Exception ignored) { }
                }
                return true;
            }
            @Override public void onPageFinished(WebView view,String url) {
                pageReady=true; dispatchNativeIntent();
            }
        });
        setContentView(webView);
        webView.loadUrl("https://"+ASSET_HOST+"/assets/notes/index.html");
    }

    void chooseAttachment(String kind) {
        pickerKind=kind==null?"image":kind;
        Intent picker=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE);
        picker.setType(("image".equals(pickerKind)||"cover".equals(pickerKind))?"image/*":"*/*");
        picker.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivityForResult(picker,REQUEST_ATTACHMENT);
    }
    void chooseBackup(String password) {
        pickerKind="backup";
        if(backupPassword!=null)java.util.Arrays.fill(backupPassword,'\0');
        backupPassword=password==null||password.isEmpty()?null:password.toCharArray();
        Intent picker=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
        picker.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivityForResult(picker,REQUEST_BACKUP);
    }

    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data) {
        super.onActivityResult(requestCode,resultCode,data);
        if(requestCode!=REQUEST_ATTACHMENT&&requestCode!=REQUEST_BACKUP)return;
        if(resultCode!=RESULT_OK||data==null||data.getData()==null) { clearBackupPassword(); return; }
        final Uri uri=data.getData(); final boolean backup=requestCode==REQUEST_BACKUP;
        final String kind=pickerKind;
        final char[] password=backupPassword; backupPassword=null;
        fileExecutor.execute(()->{
            String result=null; Exception failure=null;
            try {
                if(backup) result=bridge.readBackup(uri,password);
                else result=bridge.savePickedAttachment(kind,uri).toString();
            } catch(Exception error) { failure=error; }
            finally { if(password!=null)java.util.Arrays.fill(password,'\0'); }
            final String output=result; final Exception error=failure;
            runOnUiThread(()->{
                if(backup) {
                    if(error!=null)webView.evaluateJavascript("window.onNativeError&&window.onNativeError("+JSONObject.quote(message(error))+")",null);
                    else {
                        String token=bridge.stageBackupPayload(output);
                        webView.evaluateJavascript("window.beginBackupImport&&window.beginBackupImport("+JSONObject.quote(token)+","+output.length()+")",null);
                    }
                } else if(error!=null) webView.evaluateJavascript("window.onNativeError&&window.onNativeError("+JSONObject.quote(message(error))+")",null);
                else webView.evaluateJavascript("window.onNativeAttachment&&window.onNativeAttachment("+JSONObject.quote(output)+")",null);
            });
        });
    }

    private void clearBackupPassword() {
        if(backupPassword!=null){java.util.Arrays.fill(backupPassword,'\0');backupPassword=null;}
    }
    private void dispatchNativeIntent() {
        if(!pageReady)return;
        String action=getIntent()==null?null:getIntent().getStringExtra("native_action");
        if("backup".equals(action))webView.evaluateJavascript("window.shareBackup&&window.shareBackup()",null);
        else if("restore".equals(action))chooseBackup(null);
        else if(getIntent()!=null&&Intent.ACTION_SEND.equals(getIntent().getAction())) {
            CharSequence shared=getIntent().getCharSequenceExtra(Intent.EXTRA_TEXT);
            if(shared!=null&&shared.length()>0)webView.evaluateJavascript("window.receiveSharedText&&window.receiveSharedText("+JSONObject.quote(shared.toString())+")",null);
            setIntent(new Intent(this,MainActivity.class));
        }
        if(getIntent()!=null)getIntent().removeExtra("native_action");
    }
    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);setIntent(intent);dispatchNativeIntent();
    }
    @Override public void onBackPressed() {
        if(webView==null){super.onBackPressed();return;}
        webView.evaluateJavascript("window.handleBackFromAndroid?window.handleBackFromAndroid():false",value->{if(!"true".equals(value))MainActivity.this.finish();});
    }

    private WebResourceResponse intercept(Uri uri) {
        if(!"https".equals(uri.getScheme())||!ASSET_HOST.equals(uri.getHost()))return null;
        if("/local-attachment".equals(uri.getPath())) {
            try {
                String path=uri.getQueryParameter("path");
                byte[] bytes=bridge.attachmentBytes(path);
                String mime=uri.getQueryParameter("mime");
                return new WebResourceResponse(mime==null||mime.isEmpty()?"application/octet-stream":mime,null,new ByteArrayInputStream(bytes));
            } catch(Exception error) { return notFound(); }
        }
        String prefix="/assets/notes/";
        String path=uri.getPath();
        if(path==null||!path.startsWith(prefix))return null;
        String relative=path.substring(prefix.length());
        if(relative.isEmpty()||relative.contains("..")||relative.startsWith("/"))return notFound();
        try {
            InputStream input=getAssets().open("web/notes/"+relative);
            return new WebResourceResponse(mimeType(relative),"UTF-8",input);
        } catch(Exception error) { return notFound(); }
    }
    private static String mimeType(String path) {
        String extension=path.substring(path.lastIndexOf('.')+1).toLowerCase();
        if("html".equals(extension))return "text/html";if("css".equals(extension))return "text/css";
        if("js".equals(extension))return "application/javascript";if("json".equals(extension))return "application/json";
        if("svg".equals(extension))return "image/svg+xml";if("png".equals(extension))return "image/png";
        if("jpg".equals(extension)||"jpeg".equals(extension))return "image/jpeg";if("webp".equals(extension))return "image/webp";
        return "application/octet-stream";
    }
    private static WebResourceResponse notFound() { return new WebResourceResponse("text/plain","UTF-8",new ByteArrayInputStream(new byte[0])); }
    private static String message(Exception error) { return error.getMessage()==null?"Something went wrong.":error.getMessage(); }

    @Override protected void onDestroy() {
        clearBackupPassword();
        if(webView!=null){webView.removeJavascriptInterface("NativeNotes");webView.loadUrl("about:blank");webView.destroy();webView=null;}
        fileExecutor.shutdownNow();super.onDestroy();
    }
}
