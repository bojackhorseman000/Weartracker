package com.personal.weartracker;

import android.app.Activity;
import android.os.Bundle;
import android.content.Intent;
import android.content.res.Configuration;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.webkit.WebChromeClient;
import android.webkit.WebViewClient;
import android.webkit.WebResourceRequest;
import android.widget.Toast;
import org.json.JSONObject;
import com.google.android.gms.wearable.*;
import com.personal.weartracker.sync.SyncWire;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

public class MainActivity extends Activity {
    private WebView web;
    private String pendingExport;
    private boolean syncVisible=false;
    private final MessageClient.OnMessageReceivedListener syncListener=this::onSyncRequest;
    private static final int EXPORT = 100, IMPORT = 101;
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null) pendingExport = state.getString("pendingExport");
        web = new WebView(this);
        applyNativeTheme(getPreferences(MODE_PRIVATE).getBoolean("lightTheme", false));
        setContentView(web);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.getSettings().setAllowFileAccess(true);
        web.getSettings().setAllowFileAccessFromFileURLs(false);
        web.getSettings().setAllowUniversalAccessFromFileURLs(false);
        web.getSettings().setAllowContentAccess(false);
        web.setWebChromeClient(new WebChromeClient());
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) { return !request.getUrl().toString().startsWith("file:///android_asset/index.html"); }
        });
        web.addJavascriptInterface(new Bridge(), "AndroidBridge");
        boolean watch = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_TYPE_MASK) == Configuration.UI_MODE_TYPE_WATCH;
        web.loadUrl("file:///android_asset/index.html" + (watch ? "?watch=1" : ""));
    }
    @Override protected void onResume(){super.onResume();PhoneSyncService.catchUp(getApplicationContext());}
    @Override protected void onPause(){super.onPause();}
    private void onSyncRequest(MessageEvent e){
        if(!syncVisible||!SyncWire.REQUEST.equals(e.getPath()))return;
        String node=e.getSourceNodeId();
        try{
            JSONObject req=SyncWire.decode(e.getData());
            String token=req.getString("token");
            web.evaluateJavascript("typeof window.wearSync==='function' ? window.wearSync("+"JSON.parse("+JSONObject.quote(req.toString())+")) : null",value->{
                try{
                    JSONObject response=value==null||"null".equals(value)?new JSONObject().put("token",token).put("ok",false).put("error","Telefon uygulamasını aç."):new JSONObject(value);
                    sendSync(node,response);
                }catch(Exception ex){try{sendSync(node,new JSONObject().put("token",token).put("ok",false).put("error","Telefon eşitleme yanıtı oluşturamadı."));}catch(Exception ignored){}}
            });
        }catch(Exception ex){message("Saat eşitleme isteği okunamadı.");}
    }
    private void sendSync(String node,JSONObject response)throws Exception{
        byte[] bytes;
        try{bytes=SyncWire.encode(response);}catch(Exception e){bytes=SyncWire.encode(new JSONObject().put("token",response.optString("token")).put("ok",false).put("error","Arşiv aktarım sınırını aşıyor."));}
        Wearable.getMessageClient(this).sendMessage(node,SyncWire.RESPONSE,bytes).addOnFailureListener(e->message("Saat bağlantısı koptu. Tekrar eşitle."));
    }
    @Override protected void onSaveInstanceState(Bundle out) { super.onSaveInstanceState(out); if (pendingExport != null && pendingExport.length() < 100000) out.putString("pendingExport", pendingExport); }
    private void applyNativeTheme(boolean light) {
        int bg = light ? android.graphics.Color.WHITE : android.graphics.Color.BLACK;
        web.setBackgroundColor(bg);
        getWindow().setStatusBarColor(bg);
        getWindow().setNavigationBarColor(bg);
        int flags = getWindow().getDecorView().getSystemUiVisibility();
        int mask = android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        getWindow().getDecorView().setSystemUiVisibility(light ? flags | mask : flags & ~mask);
        getPreferences(MODE_PRIVATE).edit().putBoolean("lightTheme", light).apply();
    }
    final class Bridge {
        @JavascriptInterface public String readTracking(){return PhoneStore.read(MainActivity.this);}
        @JavascriptInterface public String saveEntry(String state,String base){
            try{return PhoneStore.saveEntry(MainActivity.this,state,base);}
            catch(Exception ex){android.util.Log.e("WearTracker","Entry save",ex);return "";}
        }
        @JavascriptInterface public String saveTracking(String state,String base){try{return PhoneStore.saveUi(MainActivity.this,state,base);}catch(Exception ex){android.util.Log.e("WearTracker","Native save",ex);return "";}}
        @JavascriptInterface public void requestTrackingSync(){PhoneStore.signal(MainActivity.this);PhoneSyncService.catchUp(getApplicationContext());}
        @JavascriptInterface public void focusAwake(boolean enabled) { runOnUiThread(() -> {
            if(enabled) getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            else getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }); }
        @JavascriptInterface public void focusChime() { runOnUiThread(() -> {
            try {
                android.media.ToneGenerator tone = new android.media.ToneGenerator(android.media.AudioManager.STREAM_MUSIC, 75);
                tone.startTone(android.media.ToneGenerator.TONE_PROP_ACK, 350);
                new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(tone::release, 600);
            } catch(Exception ignored) {}
        }); }
        @JavascriptInterface public void setTheme(boolean light) { runOnUiThread(() -> applyNativeTheme(light)); }
        @JavascriptInterface public void exportFile(String name, String mime, String text) { runOnUiThread(() -> {
            pendingExport = text;
            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(mime).putExtra(Intent.EXTRA_TITLE, name);
            try { startActivityForResult(intent, EXPORT); } catch(Exception e) { pendingExport = null; message("Dosya seçici bulunamadı."); }
        }); }
        @JavascriptInterface public void importFile() { runOnUiThread(() -> {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
            try { startActivityForResult(intent, IMPORT); } catch(Exception e) { message("Dosya seçici bulunamadı."); }
        }); }
    }
    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (result != RESULT_OK || data == null || data.getData() == null) { if(request == EXPORT) pendingExport = null; return; }
        try {
            if (request == EXPORT) {
                if (pendingExport == null) { message("Yedek verisi bulunamadı; yeniden dene."); return; }
                try (OutputStream out = getContentResolver().openOutputStream(data.getData(), "wt")) { if(out == null) throw new java.io.IOException(); out.write(pendingExport.getBytes(StandardCharsets.UTF_8)); }
                pendingExport = null; message("Dosya kaydedildi.");
            } else if (request == IMPORT) {
                ByteArrayOutputStream buffer = new ByteArrayOutputStream();
                try (InputStream in = getContentResolver().openInputStream(data.getData())) { if(in == null) throw new java.io.IOException(); byte[] bytes = new byte[8192]; int n; while((n=in.read(bytes))!=-1){buffer.write(bytes,0,n); if(buffer.size()>20_000_000) throw new java.io.IOException("Dosya çok büyük");} }
                String json = new String(buffer.toByteArray(), StandardCharsets.UTF_8);
                web.evaluateJavascript("window.loadBackup(" + JSONObject.quote(json) + ")", null);
            }
        } catch(Exception e) { pendingExport = null; message("Dosya işlemi başarısız."); }
    }
    private void message(String text) { Toast.makeText(this,text,Toast.LENGTH_SHORT).show(); }
    @Override public void onBackPressed() {
        web.evaluateJavascript("(()=>{const top=document.querySelector('#deleteDialog[open]')||document.querySelector('dialog[open]');if(!top)return false;top.close();return true})()",
                value -> { if (!"true".equals(value)) super.onBackPressed(); });
    }
}
