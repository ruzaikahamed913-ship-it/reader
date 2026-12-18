package com.ruzaik.reader;

import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.webkit.JavascriptInterface;
import com.getcapacitor.BridgeActivity;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import org.json.JSONObject;

public class MainActivity extends BridgeActivity {
  private volatile String pendingJson = null;

  private class NativeOpen {
    @JavascriptInterface
    public String pending() {
      String s = pendingJson;
      pendingJson = null;
      return s == null ? "" : s;
    }
  }

  @Override
  public void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    getBridge().getWebView().addJavascriptInterface(new NativeOpen(), "NativeOpen");
    handle(getIntent());
  }

  @Override
  protected void onNewIntent(Intent intent) {
    super.onNewIntent(intent);
    handle(intent);
  }

  private String displayName(Uri uri) {
    String name = null;
    try (Cursor c = getContentResolver().query(uri, null, null, null, null)) {
      if (c != null && c.moveToFirst()) {
        int i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
        if (i >= 0) name = c.getString(i);
      }
    } catch (Exception e) { }
    if (name == null || name.isEmpty()) {
      String p = uri.getLastPathSegment();
      name = (p == null || p.isEmpty()) ? "file" : p;
    }
    name = name.replaceAll("[^A-Za-z0-9._-]", "_");
    if (!name.contains(".")) {
      String t = getContentResolver().getType(uri);
      if ("application/pdf".equals(t)) name += ".pdf";
      else if (t != null && t.contains("wordprocessingml")) name += ".docx";
      else if ("text/plain".equals(t)) name += ".txt";
    }
    return name;
  }

  private void handle(Intent intent) {
    if (intent == null || !Intent.ACTION_VIEW.equals(intent.getAction()) || intent.getData() == null) return;
    try {
      Uri uri = intent.getData();
      String name = displayName(uri);
      File dir = new File(getCacheDir(), "opened");
      dir.mkdirs();
      File[] old = dir.listFiles();
      if (old != null) for (File f : old) f.delete();
      File out = new File(dir, name);
      try (InputStream in = getContentResolver().openInputStream(uri);
           OutputStream os = new FileOutputStream(out)) {
        byte[] buf = new byte[65536];
        int n;
        while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
      }
      pendingJson = new JSONObject().put("path", out.getAbsolutePath()).put("name", name).toString();
      runOnUiThread(() -> {
        if (getBridge() != null && getBridge().getWebView() != null)
          getBridge().getWebView().evaluateJavascript("window.__checkNative&&window.__checkNative()", null);
      });
    } catch (Exception e) { }
  }
}
