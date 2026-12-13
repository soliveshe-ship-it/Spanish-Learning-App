package com.spanishlearning.local;

import android.app.Activity;
import android.os.Bundle;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebResourceRequest;
import android.view.View;
import android.view.WindowInsets;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;

public class MainActivity extends Activity {
    private WebView web;
    private TextToSpeech tts;
    private volatile boolean ready;
    private String currentId = "", currentOut = "audioStatus";
    private String pendingBackup;
    private static final int EXPORT = 101, IMPORT = 102;
    private static final String URL = "file:///android_asset/index.html";

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        web = new WebView(this);
        web.setBackgroundColor(0xfff2f6f5);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.getSettings().setAllowFileAccess(false);
        web.getSettings().setAllowContentAccess(false);
        web.getSettings().setAllowFileAccessFromFileURLs(false);
        web.getSettings().setAllowUniversalAccessFromFileURLs(false);
        web.getSettings().setBlockNetworkLoads(true);
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest req) { return !URL.equals(req.getUrl().toString()); }
            @Override public boolean shouldOverrideUrlLoading(WebView v, String url) { return !URL.equals(url); }
        });
        web.setWebChromeClient(new WebChromeClient());
        web.addJavascriptInterface(new Bridge(), "AndroidApp");
        setContentView(web);
        web.setOnApplyWindowInsetsListener((v, insets) -> {
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets i = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.ime());
                v.setPadding(i.left, i.top, i.right, i.bottom);
            }
            return insets;
        });
        web.requestApplyInsets();
        pendingBackup = state == null ? null : state.getString("backup");
        tts = new TextToSpeech(this, result -> runOnUiThread(() -> {
            ready = result == TextToSpeech.SUCCESS;
            if (ready && tts != null) {
                tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                    @Override public void onStart(String id) { speechUpdate(id,"正在朗读"); }
                    @Override public void onDone(String id) { speechUpdate(id,"朗读结束"); }
                    @Override public void onError(String id) { speechUpdate(id,"朗读失败，请检查系统西语语音包。"); }
                });
            }
        }));
        web.loadUrl(URL);
    }
    private void js(String script) { runOnUiThread(() -> { if(web != null) web.evaluateJavascript(script, null); }); }
    private void status(String out, String msg) { js("window.nativeSpeechStatus(" + JSONObject.quote(out) + "," + JSONObject.quote(msg) + ")"); }
    private void backupStatus(String msg, boolean bad) { js("window.nativeBackupStatus("+JSONObject.quote(msg)+","+bad+")"); }
    private void speechUpdate(String id, String msg) { runOnUiThread(() -> { if(id.equals(currentId)) status(currentOut,msg); }); }
    private Voice selectVoice(String name) {
        Set<Voice> vs = tts.getVoices();
        if (vs == null) return null;
        Voice best = null; int bestScore = -1;
        for (Voice v : vs) {
            Locale l = v.getLocale();
            if (!"es".equals(l.getLanguage())) continue;
            if (name.equals(v.getName())) return v;
            int score = switch (l.getCountry()) { case "NI" -> 80; case "MX" -> 70; case "US", "CO", "GT", "CR", "419" -> 60; case "ES" -> 10; default -> 40; };
            if (!v.isNetworkConnectionRequired()) score += 100;
            if (score > bestScore) { best = v; bestScore = score; }
        }
        return best;
    }
    private class Bridge {
        @JavascriptInterface public void speak(String text, float rate, String name, String out) {
            runOnUiThread(() -> {
                currentId = "";
                if (!ready || tts == null) { status(out,"安卓语音引擎尚未就绪，请检查系统文字转语音设置。"); return; }
                Voice v = selectVoice(name);
                int res = v == null ? tts.setLanguage(new Locale("es","MX")) : tts.setVoice(v);
                if (res < 0) { status(out,"未安装可用的西语语音，请在系统设置中安装。"); return; }
                tts.setSpeechRate(Math.max(.5f, Math.min(1.5f, rate)));
                currentId = Long.toString(System.nanoTime()); currentOut = out;
                if (tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, currentId) == TextToSpeech.ERROR) status(out,"语音引擎无法开始播放。");
            });
        }
        @JavascriptInterface public void stop() { runOnUiThread(() -> { currentId = ""; if(tts!=null) tts.stop(); }); }
        @JavascriptInterface public String voices() {
            JSONArray arr = new JSONArray();
            if(ready && tts!=null) try {
                Set<Voice> vs=tts.getVoices();
                if(vs!=null) for(Voice v:vs) if("es".equals(v.getLocale().getLanguage())) {
                    JSONObject o=new JSONObject(); o.put("name",v.getName()); o.put("lang",v.getLocale().toLanguageTag()); arr.put(o);
                }
            } catch(Exception ignored) {}
            return arr.toString();
        }
        @JavascriptInterface public void exportBackup(String json) { runOnUiThread(() -> {
            pendingBackup=json; Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT); i.addCategory(Intent.CATEGORY_OPENABLE); i.setType("application/json"); i.putExtra(Intent.EXTRA_TITLE,"spanish_learning_backup.json");
            try { startActivityForResult(i,EXPORT); } catch(Exception e){ backupStatus("无法打开备份文件选择器",true); }
        }); }
        @JavascriptInterface public void importBackup() { runOnUiThread(() -> {
            Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT); i.addCategory(Intent.CATEGORY_OPENABLE); i.setType("*/*");
            try { startActivityForResult(i,IMPORT); } catch(Exception e){ backupStatus("无法打开词库文件选择器",true); }
        }); }
        @JavascriptInterface public void copy(String text) { runOnUiThread(() -> { ClipboardManager c=(ClipboardManager)getSystemService(Context.CLIPBOARD_SERVICE); if(c!=null)c.setPrimaryClip(ClipData.newPlainText("西语词库同步",text)); }); }
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if(result!=RESULT_OK || data==null || data.getData()==null) { if(request==EXPORT)pendingBackup=null; return; }
        Uri uri=data.getData();
        if(request==EXPORT) {
            try(OutputStream o=getContentResolver().openOutputStream(uri,"wt")) { if(o==null||pendingBackup==null)throw new Exception(); o.write(pendingBackup.getBytes(StandardCharsets.UTF_8)); backupStatus("词库备份已保存",false); }
            catch(Exception e){backupStatus("备份保存失败",true);} finally{pendingBackup=null;}
        } else if(request==IMPORT) {
            try(InputStream in=getContentResolver().openInputStream(uri); ByteArrayOutputStream out=new ByteArrayOutputStream()) {
                if(in==null)throw new Exception(); byte[] buf=new byte[8192]; int n; while((n=in.read(buf))!=-1){if(out.size()+n>5_000_000)throw new Exception("文件过大");out.write(buf,0,n);} js("window.nativeImport("+JSONObject.quote(out.toString("UTF-8"))+")");
            }catch(Exception e){backupStatus("导入失败：无法读取词库文件",true);}
        }
    }
    @Override protected void onSaveInstanceState(Bundle state){super.onSaveInstanceState(state);state.putString("backup",pendingBackup);}
    @Override protected void onStop(){if(tts!=null)tts.stop();super.onStop();}
    @Override protected void onDestroy(){ready=false;if(tts!=null){tts.stop();tts.shutdown();}if(web!=null){web.removeJavascriptInterface("AndroidApp");web.destroy();web=null;}super.onDestroy();}
}
