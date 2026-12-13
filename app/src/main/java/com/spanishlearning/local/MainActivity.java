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
    private net.openid.appauth.AuthorizationService auth;
    private boolean loginBusy=false;
    private static final int LOGIN=103;
    private static final String CALLBACK="com.spanishlearning.local://com.spanishlearning.local/callback";
    private static final String VERSIONS="https://github.com/soliveshe-ship-it/Spanish-Learning-App/actions";
    private String versionUrl=VERSIONS;
    private String accountId="guest";
    private JSONObject readConfig() throws Exception {try(InputStream in=getAssets().open("auth-config.json")){return new JSONObject(readText(in));}}
    private static String readText(InputStream in) throws Exception {try(ByteArrayOutputStream b=new ByteArrayOutputStream()){byte[] buf=new byte[4096];int n;while((n=in.read(buf))!=-1){if(b.size()+n>1000000)throw new Exception("response too large");b.write(buf,0,n);}return b.toString("UTF-8");}}
    private JSONObject getJson(String url,String token) throws Exception {if(!url.startsWith("https://"))throw new Exception("HTTPS required");java.net.HttpURLConnection c=(java.net.HttpURLConnection)new java.net.URL(url).openConnection();try{c.setConnectTimeout(10000);c.setReadTimeout(10000);c.setInstanceFollowRedirects(false);c.setRequestProperty("Accept","application/json");c.setRequestProperty("User-Agent","LanguageLearning-Android");if(token!=null)c.setRequestProperty("Authorization","Bearer "+token);if(c.getResponseCode()!=200)throw new Exception("HTTP "+c.getResponseCode());try(InputStream in=c.getInputStream()){return new JSONObject(readText(in));}}finally{c.disconnect();}}
    private void accountStatus(String id,String msg){js("window.nativeAccount("+(id==null?"null":JSONObject.quote(id))+","+JSONObject.quote(msg)+")");}
    private void upgradeStatus(String msg){js("window.nativeUpgradeStatus("+JSONObject.quote(msg)+")");}
    private void openExternal(String url){runOnUiThread(()->{try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));}catch(Exception e){upgradeStatus("无法打开浏览器，请检查设备设置。");}});}
    private void startLogin(String method){
        if(loginBusy)return;
        if(!"guest".equals(accountId)){accountStatus(null,"请先退出当前账号。");return;}
        try{
            JSONObject c=readConfig();String issuer=c.optString("issuer"),client=c.optString("client_id");
            if(issuer.isEmpty()||client.isEmpty()){accountStatus(null,"认证服务尚未配置；请联系管理员，仍可离线学习。");return;}
            if(!issuer.startsWith("https://"))throw new Exception("HTTPS required");
            if("wechat".equals(method)&&!c.optBoolean("wechat_web_enabled",false)){accountStatus(null,"微信直接登录尚未开通，需要微信开放平台移动应用授权。");return;}
            loginBusy=true;accountStatus(null,"正在打开安全认证页面…");
            if(auth==null)auth=new net.openid.appauth.AuthorizationService(this);
            net.openid.appauth.AuthorizationServiceConfiguration.fetchFromIssuer(Uri.parse(issuer),(cfg,err)->runOnUiThread(()->{
                if(cfg==null||err!=null){loginBusy=false;accountStatus(null,"无法连接认证服务，请检查网络与配置。");return;}
                try{java.util.Map<String,String> extra=new java.util.HashMap<>();
                    if("email".equals(method)||"phone".equals(method)){extra.put("first_screen","identifier:sign_up");extra.put("identifier",method);}
                    if("google".equals(method))extra.put("direct_sign_in","social:google");
                    if("wechat".equals(method))extra.put("direct_sign_in","social:"+c.optString("wechat_connector","wechat"));
                    net.openid.appauth.AuthorizationRequest req=new net.openid.appauth.AuthorizationRequest.Builder(cfg,client,net.openid.appauth.ResponseTypeValues.CODE,Uri.parse(CALLBACK)).setScope("openid profile email phone").setPrompt("login").setAdditionalParameters(extra).build();
                    startActivityForResult(auth.getAuthorizationRequestIntent(req),LOGIN);
                }catch(Exception e){loginBusy=false;accountStatus(null,"无法启动安全登录。");}
            }));
        }catch(Exception e){loginBusy=false;accountStatus(null,"认证配置无效或服务不可用。");}
    }
    private void finishLogin(Intent data){
        if(data==null){loginBusy=false;accountStatus(null,"登录已取消。");return;}
        net.openid.appauth.AuthorizationResponse response=net.openid.appauth.AuthorizationResponse.fromIntent(data);
        if(response==null||auth==null){loginBusy=false;accountStatus(null,"认证未完成，请重试。");return;}
        auth.performTokenRequest(response.createTokenExchangeRequest(),(token,error)->{
            if(token==null||error!=null||token.accessToken==null){runOnUiThread(()->{loginBusy=false;accountStatus(null,"登录失败，请重试。");});return;}
            new Thread(()->{try{
                JSONObject c=readConfig();String issuer=c.getString("issuer");JSONObject discovery=getJson(issuer.replaceAll("/+$","")+"/.well-known/openid-configuration",null);
                JSONObject user=getJson(discovery.getString("userinfo_endpoint"),token.accessToken);String sub=user.getString("sub");if(sub.isEmpty())throw new Exception();
                String hash=android.util.Base64.encodeToString(java.security.MessageDigest.getInstance("SHA-256").digest((issuer+"|"+sub).getBytes(StandardCharsets.UTF_8)),android.util.Base64.URL_SAFE|android.util.Base64.NO_WRAP|android.util.Base64.NO_PADDING);
                runOnUiThread(()->{loginBusy=false;accountId=hash;accountStatus(hash,"已认证登录 · 本机账号课程（云同步未启用）");});
            }catch(Exception e){runOnUiThread(()->{loginBusy=false;accountStatus(null,"账号信息验证失败，请重试。");});}}).start();
        });
    }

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
                    @Override public void onError(String id) { speechUpdate(id,"朗读失败，请检查系统目标语言语音包。"); }
                });
            }
        }));
        web.loadUrl(URL);
    }
    private void js(String script) { runOnUiThread(() -> { if(web != null) web.evaluateJavascript(script, null); }); }
    private void status(String out, String msg) { js("window.nativeSpeechStatus(" + JSONObject.quote(out) + "," + JSONObject.quote(msg) + ")"); }
    private void backupStatus(String msg, boolean bad) { js("window.nativeBackupStatus("+JSONObject.quote(msg)+","+bad+")"); }
    private void speechUpdate(String id, String msg) { runOnUiThread(() -> { if(id.equals(currentId)) status(currentOut,msg); }); }
    private Voice selectVoice(String name, String lang) {
        Set<Voice> vs = tts.getVoices();
        if (vs == null) return null;
        Voice best = null; int bestScore = -1;
        for (Voice v : vs) {
            Locale l = v.getLocale();
            if (!lang.equals(l.getLanguage())) continue;
            if (name.equals(v.getName())) return v;
            int score = switch (l.getCountry()) { case "NI" -> 80; case "MX" -> 70; case "US", "CO", "GT", "CR", "419" -> 60; case "ES" -> 10; default -> 40; };
            if (!v.isNetworkConnectionRequired()) score += 100;
            if (score > bestScore) { best = v; bestScore = score; }
        }
        return best;
    }
    private class Bridge {
        @JavascriptInterface public void speak(String text, float rate, String name, String out, String language) {
            runOnUiThread(() -> {
                currentId = "";
                if (!ready || tts == null) { status(out,"安卓语音引擎尚未就绪，请检查系统文字转语音设置。"); return; }
                String lang = ("en".equals(language)||"zh".equals(language))?language:"es";
                Voice v = selectVoice(name,lang);
                Locale fallback = "en".equals(lang)?Locale.US:"zh".equals(lang)?Locale.SIMPLIFIED_CHINESE:new Locale("es","MX");
                int res = v == null ? tts.setLanguage(fallback) : tts.setVoice(v);
                if (res < 0) { status(out,"未安装可用的目标语言语音，请在系统设置中安装。"); return; }
                tts.setSpeechRate(Math.max(.5f, Math.min(1.5f, rate)));
                currentId = Long.toString(System.nanoTime()); currentOut = out;
                if (tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, currentId) == TextToSpeech.ERROR) status(out,"语音引擎无法开始播放。");
            });
        }
        @JavascriptInterface public void stop() { runOnUiThread(() -> { currentId = ""; if(tts!=null) tts.stop(); }); }
        @JavascriptInterface public String voices(String language) {
            JSONArray arr = new JSONArray();
            if(ready && tts!=null) try {
                Set<Voice> vs=tts.getVoices();
                if(vs!=null) for(Voice v:vs) if(language.equals(v.getLocale().getLanguage())) {
                    JSONObject o=new JSONObject(); o.put("name",v.getName()); o.put("lang",v.getLocale().toLanguageTag()); arr.put(o);
                }
            } catch(Exception ignored) {}
            return arr.toString();
        }
        @JavascriptInterface public void login(String method){runOnUiThread(()->startLogin(method));}
        @JavascriptInterface public void logout(){runOnUiThread(()->{if(loginBusy)return;accountId="guest";accountStatus("guest","已退出本机账号 · 访客模式");});}
        @JavascriptInterface public void openVersions(){openExternal(versionUrl);}
        @JavascriptInterface public void checkUpgrade(){new Thread(()->{try{
            JSONObject r=getJson("https://api.github.com/repos/soliveshe-ship-it/Spanish-Learning-App/releases/latest",null);String tag=r.optString("tag_name");String url=r.optString("html_url");if(url.startsWith("https://github.com/soliveshe-ship-it/Spanish-Learning-App/releases/"))versionUrl=url;
            String[] v=tag.replaceFirst("^[vV]","").split("\\.");boolean newer=Integer.parseInt(v[0])>1||(Integer.parseInt(v[0])==1&&v.length>1&&Integer.parseInt(v[1])>5);
            upgradeStatus(newer?"发现新版本 "+tag+"，点击查看版本下载安装。":"当前版本 V1.5；最新发布 "+tag+"。");
        }catch(Exception e){versionUrl=VERSIONS;upgradeStatus("未能确认正式发布版本，请点击查看版本与安装包（GitHub Actions）。");}}).start();}
        @JavascriptInterface public void exportBackup(String json) { runOnUiThread(() -> {
            pendingBackup=json; Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT); i.addCategory(Intent.CATEGORY_OPENABLE); i.setType("application/json"); i.putExtra(Intent.EXTRA_TITLE,"language_learning_backup.json");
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
        if(request==LOGIN){finishLogin(data);return;}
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
    @Override protected void onDestroy(){ready=false;if(auth!=null)auth.dispose();if(tts!=null){tts.stop();tts.shutdown();}if(web!=null){web.removeJavascriptInterface("AndroidApp");web.destroy();web=null;}super.onDestroy();}
}
