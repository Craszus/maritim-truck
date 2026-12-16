package no.terminal.opplaering;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.AtomicFile;
import android.view.WindowInsets;
import android.webkit.*;
import android.widget.FrameLayout;
import java.io.*;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;

public class MainActivity extends Activity {
  private static final int EXPORT = 1, IMPORT = 2, MAX = 5_000_000;
  private static final String HOST = "appassets.androidplatform.net", HOME = "https://" + HOST + "/index.html";
  private WebView web;
  private AtomicFile store;
  private String pending;

  @Override protected void onCreate(Bundle state) {
    super.onCreate(state);
    store = new AtomicFile(new File(getFilesDir(), "innhold.json"));
    if (state != null) pending = state.getString("pending");
    FrameLayout root = new FrameLayout(this);
    root.setBackgroundColor(getColor(R.color.sea));
    web = new WebView(this);
    root.addView(web);
    if (Build.VERSION.SDK_INT >= 30) root.setOnApplyWindowInsetsListener((v, in) -> {
      Insets i = in.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
      v.setPadding(i.left, i.top, i.right, i.bottom);
      return WindowInsets.CONSUMED;
    });
    setContentView(root);
    web.getSettings().setJavaScriptEnabled(true);
    web.getSettings().setDomStorageEnabled(true);
    web.getSettings().setAllowFileAccess(false);
    web.addJavascriptInterface(new Bridge(), "AndroidApp");
    web.setWebViewClient(new WebViewClient() {
      @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
        if ("tel".equals(r.getUrl().getScheme())) start(new Intent(Intent.ACTION_DIAL, r.getUrl()), 0);
        else if (r.hasGesture() && "https".equals(r.getUrl().getScheme()) && !HOST.equals(r.getUrl().getHost())) start(new Intent(Intent.ACTION_VIEW, r.getUrl()), 0); // Googles vilkår o.l. åpnes i nettleseren
        return !(HOME.equals(r.getUrl().toString().split("#")[0])); // Appen viser aldri andre sider
      }
      // Appens egen side ligger i APK-en, men har en fast nettadresse slik at Google-nøkkelen kan begrenses til den
      @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
        if (!HOST.equals(r.getUrl().getHost())) return null;
        try { if ("/index.html".equals(r.getUrl().getPath())) return new WebResourceResponse("text/html", "utf-8", getAssets().open("index.html")); } catch (IOException e) { }
        return new WebResourceResponse("text/plain", "utf-8", 404, "Not Found", null, new ByteArrayInputStream(new byte[0]));
      }
    });
    web.loadUrl(HOME);
  }

  @Override protected void onSaveInstanceState(Bundle out) { super.onSaveInstanceState(out); out.putString("pending", pending); }

  private void start(Intent i, int code) {
    try { if (code == 0) startActivity(i); else startActivityForResult(i, code); }
    catch (android.content.ActivityNotFoundException e) { android.widget.Toast.makeText(this, "Fant ingen app som kan åpne dette.", 1).show(); }
  }

  private static String read(InputStream in) throws IOException {
    ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[8192]; int n;
    while ((n = in.read(b)) > 0) { o.write(b, 0, n); if (o.size() > MAX) throw new IOException("for stor"); }
    return new String(o.toByteArray(), StandardCharsets.UTF_8);
  }

  private void js(String s) { web.evaluateJavascript(s, null); }

  @Override protected void onActivityResult(int code, int result, Intent data) {
    if (result != RESULT_OK || data == null || data.getData() == null) return;
    Uri uri = data.getData();
    if (code == EXPORT) {
      boolean ok = false;
      if (pending != null) try (OutputStream o = getContentResolver().openOutputStream(uri, "wt")) {
        o.write(pending.getBytes(StandardCharsets.UTF_8)); ok = true;
      } catch (Exception e) { ok = false; }
      pending = null;
      js("window.exportDone&&exportDone(" + ok + ")");
    } else if (code == IMPORT) {
      String t = "";
      try (InputStream in = getContentResolver().openInputStream(uri)) { t = read(in); } catch (Exception e) { t = ""; }
      js("window.importData&&importData(" + JSONObject.quote(t) + ")");
    }
  }

  @Override public void onBackPressed() {
    web.evaluateJavascript("window.appBack?appBack():false", r -> { if (!"true".equals(r)) finish(); });
  }

  private class Bridge {
    @JavascriptInterface public String load() {
      if (!store.getBaseFile().exists()) return "";
      try (InputStream in = store.openRead()) { return read(in); } catch (IOException e) { return "feil"; }
    }
    @JavascriptInterface public boolean save(String s) {
      FileOutputStream o = null;
      try { o = store.startWrite(); o.write(s.getBytes(StandardCharsets.UTF_8)); store.finishWrite(o); return true; }
      catch (IOException e) { if (o != null) store.failWrite(o); return false; }
    }
    @JavascriptInterface public void exportData(String s) {
      runOnUiThread(() -> { pending = s; start(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json").putExtra(Intent.EXTRA_TITLE, "maritim-truck-innhold.json"), EXPORT); });
    }
    @JavascriptInterface public void importData() {
      runOnUiThread(() -> start(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), IMPORT));
    }
  }
}
