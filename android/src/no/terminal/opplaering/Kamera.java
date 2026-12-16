package no.terminal.opplaering;

import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;

// Gir kameraappen lov til å skrive ett bilde, og Androids installasjon lov til å lese én oppdatering. Ingen andre får tilgang.
public class Kamera extends ContentProvider {
  static final Uri URI = Uri.parse("content://no.terminal.opplaering.kamera/bilde.jpg");
  static final Uri APK = Uri.parse("content://no.terminal.opplaering.kamera/oppdatering.apk");
  static File apk(Context c) { return new File(c.getCacheDir(), "oppdatering.apk"); }
  static File file(Context c) { return new File(c.getCacheDir(), "kamera.jpg"); }
  @Override public boolean onCreate() { return true; }
  @Override public ParcelFileDescriptor openFile(Uri u, String mode) throws FileNotFoundException {
    if (APK.equals(u)) return ParcelFileDescriptor.open(apk(getContext()), ParcelFileDescriptor.MODE_READ_ONLY);
    if (!URI.equals(u)) throw new FileNotFoundException();
    return ParcelFileDescriptor.open(file(getContext()), ParcelFileDescriptor.parseMode(mode));
  }
  @Override public String getType(Uri u) { return APK.equals(u) ? "application/vnd.android.package-archive" : "image/jpeg"; }
  @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) {
    MatrixCursor c = new MatrixCursor(new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE});
    c.addRow(new Object[]{APK.equals(u) ? "Maritim-Truck.apk" : "bilde.jpg", (APK.equals(u) ? apk(getContext()) : file(getContext())).length()}); return c;
  }
  @Override public Uri insert(Uri u, ContentValues v) { return null; }
  @Override public int delete(Uri u, String s, String[] a) { return 0; }
  @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
}
