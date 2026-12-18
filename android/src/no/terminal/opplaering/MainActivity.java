package no.terminal.opplaering;

import android.app.Activity;
import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.AtomicFile;
import android.view.WindowInsets;
import android.provider.MediaStore;
import android.webkit.*;
import android.widget.FrameLayout;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.zip.*;
import org.json.*;

public class MainActivity extends Activity {
  private static final int EXPORT = 1, IMPORT = 2, CAMERA = 3, PICK = 4, MAX = 5_000_000, MAX_PHOTO = 15_000_000;
  private static final String HOST = "appassets.androidplatform.net", HOME = "https://" + HOST + "/index.html";
  private WebView web;
  private FrameLayout bars;
  private AtomicFile store;
  private String pending;

  // ---------- Oppdatering: samme oppsett som i Ball Brain. Siste utgave på GitHub har «Bygg <nummer>» i beskrivelsen.
  private static final String LATEST = "https://api.github.com/repos/Craszus/maritim-truck/releases/latest", FILES = "https://github.com/Craszus/maritim-truck/releases/download/";
  private String apkUrl, apkSha; private volatile long checked; private volatile boolean loading; private boolean waiting;

  @SuppressWarnings("deprecation") private int build() { try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionCode; } catch (Exception e) { return 0; } }

  private java.net.HttpURLConnection get(String url) throws IOException {
    java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
    c.setConnectTimeout(8000); c.setReadTimeout(15000); c.setRequestProperty("User-Agent", "maritim-truck"); return c;
  }

  private void checkUpdate(boolean asked) {
    checked = System.currentTimeMillis();
    new Thread(() -> {
      int found = 0; boolean ok = false;
      try {
        java.net.HttpURLConnection c = get(LATEST); c.setRequestProperty("Accept", "application/vnd.github+json");
        if (c.getResponseCode() == 200) {
          JSONObject o; try (InputStream in = c.getInputStream()) { o = new JSONObject(read(in, 1_000_000, null)); }
          java.util.regex.Matcher m = java.util.regex.Pattern.compile("Bygg\\s+(\\d{1,8})").matcher(o.optString("body"));
          if (m.find()) {
            ok = true; int n = Integer.parseInt(m.group(1)); JSONArray l = o.getJSONArray("assets");
            for (int i = 0; n > build() && i < l.length(); i++) {
              JSONObject a = l.getJSONObject(i); String url = a.optString("browser_download_url"), d = a.optString("digest");
              if (a.optString("name").endsWith(".apk") && url.startsWith(FILES) && d.startsWith("sha256:")) { apkUrl = url; apkSha = d.substring(7); found = n; break; }
            }
          }
        }
        c.disconnect();
      } catch (Exception e) { ok = false; }
      if (found == 0 && !loading) Kamera.apk(this).delete();
      if (!ok) checked = System.currentTimeMillis() - 6 * 3600_000L + 60_000L; // uten nett: prøv igjen neste gang appen vises
      final int n = found; final boolean fine = ok;
      runOnUiThread(() -> js("window.updateFound&&updateFound(" + n + "," + fine + "," + asked + ")"));
    }).start();
  }

  private void update(String step, int percent) { runOnUiThread(() -> js("window.updateStep&&updateStep('" + step + "'," + percent + ")")); }

  private void download() {
    if (loading || apkUrl == null) return; loading = true;
    final String url = apkUrl, sha = apkSha;
    new Thread(() -> {
      File f = Kamera.apk(this);
      try {
        java.net.HttpURLConnection c = get(url);
        if (c.getResponseCode() != 200) throw new IOException("svar " + c.getResponseCode());
        java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
        long all = c.getContentLength(), got = 0; int last = -1;
        try (InputStream in = c.getInputStream(); OutputStream o = new FileOutputStream(f)) {
          byte[] b = new byte[32768]; int n;
          while ((n = in.read(b)) > 0) {
            o.write(b, 0, n); md.update(b, 0, n); got += n; if (got > 200_000_000) throw new IOException("for stor");
            int p = all > 0 ? (int) (got * 100 / all) : 0; if (p != last) update("henter", last = p);
          }
        }
        StringBuilder h = new StringBuilder(); for (byte x : md.digest()) h.append(String.format("%02x", x));
        if (!h.toString().equalsIgnoreCase(sha)) throw new IOException("feil sjekksum");
        loading = false; runOnUiThread(this::install);
      } catch (Exception e) { f.delete(); loading = false; update("feil", 0); }
    }).start();
  }

  private void install() {
    if (!Kamera.apk(this).exists()) { update("feil", 0); return; }
    if (!getPackageManager().canRequestPackageInstalls()) { waiting = true; update("tillatelse", 0); return; }
    waiting = false; update("klar", 100);
    start(new Intent(Intent.ACTION_VIEW).setDataAndType(Kamera.APK, "application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), 0);
  }

  @Override protected void onResume() {
    super.onResume();
    if (waiting && getPackageManager().canRequestPackageInstalls()) install();
    else if (checked > 0 && System.currentTimeMillis() - checked > 6 * 3600_000L) checkUpdate(false);
  }

  // ---------- Bilder: egne filer i appens mappe, vist i siden som /bilder/<id>.jpg
  private static boolean photoId(String s) { return s != null && s.matches("[a-z0-9]{6,40}"); }
  private File photo(String id) { File d = new File(getFilesDir(), "bilder"); d.mkdirs(); return new File(d, id + ".jpg"); }
  private SharedPreferences prefs() { return getSharedPreferences("foto", MODE_PRIVATE); }

  private Bitmap decode(Uri uri, File f) throws IOException {
    final int max = 1600;
    if (Build.VERSION.SDK_INT >= 28) return ImageDecoder.decodeBitmap(f != null ? ImageDecoder.createSource(f) : ImageDecoder.createSource(getContentResolver(), uri), (d, info, s) -> {
      float k = Math.min(1f, (float) max / Math.max(info.getSize().getWidth(), info.getSize().getHeight()));
      d.setTargetSize(Math.max(1, Math.round(info.getSize().getWidth() * k)), Math.max(1, Math.round(info.getSize().getHeight() * k)));
      d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
    });
    BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true;
    try (InputStream in = in(uri, f)) { BitmapFactory.decodeStream(in, null, o); }
    o.inSampleSize = 1; while (Math.max(o.outWidth, o.outHeight) / (o.inSampleSize * 2) >= max) o.inSampleSize *= 2;
    o.inJustDecodeBounds = false; Bitmap b;
    try (InputStream in = in(uri, f)) { b = BitmapFactory.decodeStream(in, null, o); }
    if (b == null) throw new IOException("ikke et bilde");
    int turn = 0;
    try (InputStream in = in(uri, f)) { int e = new android.media.ExifInterface(in).getAttributeInt("Orientation", 1); turn = e == 6 ? 90 : e == 3 ? 180 : e == 8 ? 270 : 0; }
    if (turn == 0) return b;
    Matrix m = new Matrix(); m.postRotate(turn); return Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true);
  }
  private InputStream in(Uri uri, File f) throws IOException { return f != null ? new FileInputStream(f) : getContentResolver().openInputStream(uri); }

  // Lagrer en krympet kopi uten posisjonsdata, og legger den i kø til siden henter den
  private void addPhotos(java.util.List<Uri> uris, File camera) {
    final String target = prefs().getString("til", "");
    new Thread(() -> {
      int failed = 0;
      for (int i = 0; i < (camera != null ? 1 : uris.size()); i++) {
        String id = "f" + Long.toString(System.currentTimeMillis(), 36) + Integer.toString(new java.security.SecureRandom().nextInt(46656) + 46656, 36);
        try {
          Bitmap b = decode(camera != null ? null : uris.get(i), camera);
          try (OutputStream o = new FileOutputStream(photo(id))) { if (!b.compress(Bitmap.CompressFormat.JPEG, 85, o)) throw new IOException("lagring"); }
          synchronized (MainActivity.class) {
            JSONArray q = new JSONArray(prefs().getString("klar", "[]")); q.put(new JSONObject().put("til", target).put("id", id));
            prefs().edit().putString("klar", q.toString()).commit();
          }
        } catch (Exception | OutOfMemoryError e) { photo(id).delete(); failed++; }
      }
      if (camera != null) camera.delete();
      final int bad = failed;
      runOnUiThread(() -> js("window.photoReady&&photoReady(" + bad + ")"));
    }).start();
  }

  private void writeZip(OutputStream out, String json) throws IOException {
    try (ZipOutputStream z = new ZipOutputStream(out)) {
      z.putNextEntry(new ZipEntry("innhold.json")); z.write(json.getBytes(StandardCharsets.UTF_8)); z.closeEntry();
      File[] l = new File(getFilesDir(), "bilder").listFiles();
      if (l != null) for (File f : l) {
        if (!json.contains("\"" + f.getName().replace(".jpg", "") + "\"")) continue;
        z.putNextEntry(new ZipEntry("bilder/" + f.getName()));
        try (InputStream in = new FileInputStream(f)) { byte[] b = new byte[16384]; int n; while ((n = in.read(b)) > 0) z.write(b, 0, n); }
        z.closeEntry();
      }
    }
  }

  // Leser både zip med bilder og den gamle typen med bare tekst
  private String readContent(Uri uri) throws IOException {
    try (PushbackInputStream in = new PushbackInputStream(getContentResolver().openInputStream(uri), 2)) {
      byte[] h = new byte[2]; int n = in.read(h); if (n > 0) in.unread(h, 0, n);
      if (n < 2 || h[0] != 'P' || h[1] != 'K') return read(in, MAX, null);
      String json = ""; ZipInputStream z = new ZipInputStream(in); ZipEntry e;
      while ((e = z.getNextEntry()) != null) {
        String name = e.getName();
        if (name.equals("innhold.json")) json = read(z, MAX, null);
        else if (name.startsWith("bilder/") && name.endsWith(".jpg")) {
          String id = name.substring(7, name.length() - 4);
          if (!photoId(id) || photo(id).exists()) continue;
          File f = photo(id);
          try (OutputStream o = new FileOutputStream(f)) { read(z, MAX_PHOTO, o); } catch (IOException x) { f.delete(); throw x; }
        }
      }
      return json;
    }
  }

  @Override protected void onCreate(Bundle state) {
    super.onCreate(state);
    store = new AtomicFile(new File(getFilesDir(), "innhold.json"));
    if (state != null) pending = state.getString("pending");
    FrameLayout root = new FrameLayout(this);
    root.setBackgroundColor(getColor(R.color.logo));
    bars = root;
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
    web.setWebChromeClient(new WebChromeClient() { // Posisjonen brukes bare til prikken på kartet, og lagres ikke
      @Override public void onGeolocationPermissionsShowPrompt(String origin, GeolocationPermissions.Callback cb) {
        if (!("https://" + HOST).equals(origin.replaceAll("/$", ""))) { cb.invoke(origin, false, false); return; }
        if (located()) { cb.invoke(origin, true, false); return; }
        geo = cb; geoOrigin = origin;
        requestPermissions(new String[]{android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION}, 5);
      }
    });
    web.setWebViewClient(new WebViewClient() {
      @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
        if ("tel".equals(r.getUrl().getScheme())) start(new Intent(Intent.ACTION_DIAL, r.getUrl()), 0);
        else if (r.hasGesture() && "https".equals(r.getUrl().getScheme()) && !HOST.equals(r.getUrl().getHost())) start(new Intent(Intent.ACTION_VIEW, r.getUrl()), 0); // lenker åpnes i nettleseren
        return !(HOME.equals(r.getUrl().toString().split("#")[0])); // Appen viser aldri andre sider
      }
      // Appens egen side ligger i APK-en, men har en fast nettadresse
      @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
        if (!HOST.equals(r.getUrl().getHost())) return null;
        try { if ("/index.html".equals(r.getUrl().getPath())) return new WebResourceResponse("text/html", "utf-8", getAssets().open("index.html"));
          String p = String.valueOf(r.getUrl().getPath());
          if (p.matches("/flyfoto/[0-9]+_[0-9]+_[0-9]+\\.webp")) return new WebResourceResponse("image/webp", null, getAssets().open("fly_" + p.substring(9)));
          if (p.startsWith("/bilder/") && p.endsWith(".jpg") && photoId(p.substring(8, p.length() - 4)) && photo(p.substring(8, p.length() - 4)).exists())
            return new WebResourceResponse("image/jpeg", null, new FileInputStream(photo(p.substring(8, p.length() - 4))));
        } catch (IOException e) { }
        return new WebResourceResponse("text/plain", "utf-8", 404, "Not Found", null, new ByteArrayInputStream(new byte[0]));
      }
    });
    web.loadUrl(HOME);
  }

  private GeolocationPermissions.Callback geo; private String geoOrigin;
  private boolean located() { return checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED; }
  @Override public void onRequestPermissionsResult(int code, String[] p, int[] g) {
    super.onRequestPermissionsResult(code, p, g);
    if (code == 5 && geo != null) { geo.invoke(geoOrigin, located(), false); geo = null; }
  }

  @Override protected void onSaveInstanceState(Bundle out) { super.onSaveInstanceState(out); out.putString("pending", pending); }

  private void start(Intent i, int code) {
    try { if (code == 0) startActivity(i); else startActivityForResult(i, code); }
    catch (android.content.ActivityNotFoundException e) { android.widget.Toast.makeText(this, "Fant ingen app som kan åpne dette.", 1).show(); }
  }

  private static String read(InputStream in, int max, OutputStream to) throws IOException {
    ByteArrayOutputStream m = to == null ? new ByteArrayOutputStream() : null; OutputStream o = to == null ? m : to; byte[] b = new byte[8192]; int n, size = 0;
    while ((n = in.read(b)) > 0) { o.write(b, 0, n); if ((size += n) > max) throw new IOException("for stor"); }
    return m == null ? "" : new String(m.toByteArray(), StandardCharsets.UTF_8);
  }

  private void js(String s) { web.evaluateJavascript(s, null); }

  @Override protected void onActivityResult(int code, int result, Intent data) {
    if (code == CAMERA) {
      File f = Kamera.file(this);
      if (result == RESULT_OK && f.length() > 0) addPhotos(null, f); else f.delete();
      return;
    }
    if (result != RESULT_OK || data == null) return;
    if (code == PICK) {
      java.util.List<Uri> l = new java.util.ArrayList<>(); ClipData c = data.getClipData();
      if (c != null) for (int i = 0; i < Math.min(20, c.getItemCount()); i++) l.add(c.getItemAt(i).getUri());
      else if (data.getData() != null) l.add(data.getData());
      addPhotos(l, null); return;
    }
    Uri uri = data.getData(); if (uri == null) return;
    if (code == EXPORT) {
      final String json = pending; pending = null;
      new Thread(() -> {
        boolean ok = false;
        if (json != null) try (OutputStream o = getContentResolver().openOutputStream(uri, "wt")) { writeZip(o, json); ok = true; } catch (Exception e) { ok = false; }
        final boolean done = ok; runOnUiThread(() -> js("window.exportDone&&exportDone(" + done + ")"));
      }).start();
    } else if (code == IMPORT) new Thread(() -> {
      String t = "";
      try { t = readContent(uri); } catch (Exception e) { t = ""; }
      final String text = t; runOnUiThread(() -> js("window.importData&&importData(" + JSONObject.quote(text) + ")"));
    }).start();
  }

  @Override public void onBackPressed() {
    web.evaluateJavascript("window.appBack?appBack():false", r -> { if (!"true".equals(r)) finish(); });
  }

  private class Bridge {
    @JavascriptInterface public String load() {
      if (!store.getBaseFile().exists()) return "";
      try (InputStream in = store.openRead()) { return read(in, MAX, null); } catch (IOException e) { return "feil"; }
    }
    @JavascriptInterface public boolean save(String s) {
      FileOutputStream o = null;
      try { o = store.startWrite(); o.write(s.getBytes(StandardCharsets.UTF_8)); store.finishWrite(o); return true; }
      catch (IOException e) { if (o != null) store.failWrite(o); return false; }
    }
    @JavascriptInterface public void exportData(String s) {
      runOnUiThread(() -> { pending = s; start(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/zip").putExtra(Intent.EXTRA_TITLE, "maritim-truck-innhold.zip"), EXPORT); });
    }
    @JavascriptInterface public void shareText(String s) {
      runOnUiThread(() -> {
        Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, "Notater fra Maritim Truck").putExtra(Intent.EXTRA_TEXT, s);
        try { startActivity(Intent.createChooser(i, "Send notater")); } catch (ActivityNotFoundException e) { }
      });
    }
    @JavascriptInterface public void setBar(int r, int g, int b) {
      runOnUiThread(() -> { int c = Color.rgb(r & 255, g & 255, b & 255); bars.setBackgroundColor(c); getWindow().setStatusBarColor(c); getWindow().setNavigationBarColor(c); });
    }
    @JavascriptInterface public int version() { return build(); }
    @JavascriptInterface public void checkUpdate(boolean asked) { runOnUiThread(() -> MainActivity.this.checkUpdate(asked)); }
    @JavascriptInterface public void startUpdate() { runOnUiThread(() -> download()); }
    @JavascriptInterface public void installUpdate() { runOnUiThread(() -> install()); }
    @JavascriptInterface public void allowUpdate() { runOnUiThread(() -> start(new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName())), 0)); }
    @JavascriptInterface public void takePhoto(String target, boolean camera) {
      runOnUiThread(() -> {
        prefs().edit().putString("til", target).commit();
        if (!camera) { start(new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true), PICK); return; }
        Kamera.file(MainActivity.this).delete();
        Intent i = new Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT, Kamera.URI).addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
        i.setClipData(ClipData.newRawUri("", Kamera.URI)); start(i, CAMERA);
      });
    }
    @JavascriptInterface public String takeReady() {
      synchronized (MainActivity.class) { String s = prefs().getString("klar", "[]"); prefs().edit().remove("klar").commit(); return s; }
    }
    @JavascriptInterface public void deletePhoto(String id) { if (photoId(id)) photo(id).delete(); }
    // Rydder bort bilder som ikke lenger hører til noe
    @JavascriptInterface public void keepPhotos(String used) {
      File[] l = new File(getFilesDir(), "bilder").listFiles();
      if (l != null) for (File f : l) if (!used.contains("\"" + f.getName().replace(".jpg", "") + "\"")) f.delete();
    }
    @JavascriptInterface public void importData() {
      runOnUiThread(() -> start(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), IMPORT));
    }
  }
}
