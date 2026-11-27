package com.skmusic.player;

import android.Manifest;
import android.app.Activity;
import android.content.ContentUris;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.Toast;
import org.json.JSONArray;
import org.json.JSONObject;

public class MainActivity extends Activity {
    private static final int AUDIO_PERMISSION = 41;
    private WebView webView;
    private boolean pendingScan = false;

    private String permissionName() {
        if (Build.VERSION.SDK_INT >= 33) return Manifest.permission.READ_MEDIA_AUDIO;
        return Manifest.permission.READ_EXTERNAL_STORAGE;
    }
    private boolean hasAudioPermission() {
        return Build.VERSION.SDK_INT < 23 || checkSelfPermission(permissionName()) == PackageManager.PERMISSION_GRANTED;
    }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(android.graphics.Color.rgb(35, 38, 78));
        getWindow().setNavigationBarColor(android.graphics.Color.rgb(245, 245, 245));
        webView = new WebView(this);
        setContentView(webView);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        webView.setWebChromeClient(new WebChromeClient());
        webView.addJavascriptInterface(new MusicBridge(), "SKMusic");
        webView.loadUrl("file:///android_asset/index.html");
    }
    private void requestAudioPermission() {
        pendingScan = true;
        if (Build.VERSION.SDK_INT >= 23 && !hasAudioPermission()) requestPermissions(new String[]{permissionName()}, AUDIO_PERMISSION);
        else scanAndSend();
    }
    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == AUDIO_PERMISSION) {
            if (hasAudioPermission()) scanAndSend();
            else {
                pendingScan = false;
                Toast.makeText(this, "Ana buƙatar izinin waƙoƙi domin nuna kiɗan wayarka.", Toast.LENGTH_LONG).show();
                webView.evaluateJavascript("window.onMusicPermissionDenied && window.onMusicPermissionDenied()", null);
            }
        }
    }
    private JSONArray getDeviceSongs() {
        JSONArray list = new JSONArray();
        if (!hasAudioPermission()) return list;
        Uri collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI;
        String[] projection = { MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.DURATION, MediaStore.Audio.Media.DISPLAY_NAME };
        String selection = MediaStore.Audio.Media.IS_MUSIC + " != 0";
        String sort = MediaStore.Audio.Media.TITLE + " COLLATE NOCASE ASC";
        try (Cursor cursor = getContentResolver().query(collection, projection, selection, null, sort)) {
            if (cursor != null) while (cursor.moveToNext()) {
                long id = cursor.getLong(cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID));
                String title = cursor.getString(cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE));
                String artist = cursor.getString(cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST));
                long duration = cursor.getLong(cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION));
                String filename = cursor.getString(cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME));
                Uri item = ContentUris.withAppendedId(collection, id);
                JSONObject song = new JSONObject();
                song.put("name", title == null || title.trim().isEmpty() ? filename : title);
                song.put("artist", artist == null ? "Unknown" : artist);
                song.put("duration", duration);
                song.put("url", item.toString());
                list.put(song);
            }
        } catch (Exception error) {
            android.util.Log.e("SKMusic", "Could not scan device audio", error);
            runOnUiThread(() -> Toast.makeText(this, "An kasa karanta waƙoƙin waya. Ka duba izinin Music and audio.", Toast.LENGTH_LONG).show());
        }
        return list;
    }
    private void scanAndSend() {
        pendingScan = false;
        JSONArray songs = getDeviceSongs();
        String json = songs.toString();
        webView.evaluateJavascript("window.onDeviceSongs && window.onDeviceSongs(" + JSONObject.quote(json) + ")", null);
    }
    private class MusicBridge {
        @JavascriptInterface public void requestPermissionAndScan() { runOnUiThread(() -> requestAudioPermission()); }
        @JavascriptInterface public void scanAgain() { runOnUiThread(() -> { if (hasAudioPermission()) scanAndSend(); else requestAudioPermission(); }); }
        @JavascriptInterface public boolean hasPermission() { return hasAudioPermission(); }
    }
}
