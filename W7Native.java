package com.works7.app;

import android.Manifest;
import android.app.Activity;
import android.app.ActivityManager;
import android.content.Context;
import android.app.DownloadManager;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.media.MediaScannerConnection;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.Image;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.DocumentsContract;
import android.provider.MediaStore;
import android.util.Base64;
import android.webkit.JavascriptInterface;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Native bridge used by works7.html (window.W7Native). Works on Android 5 and newer.
 * Videos  -> Movies/Works7     (shows in Gallery)
 * Photos  -> Pictures/Works7   (shows in Gallery)
 * Others  -> Download/Works7   (ZIP, project files)
 *
 * Android 10+ : MediaStore (no permission needed).
 * Android 5-9 : direct file write (storage permission) + media scan so Gallery shows it.
 * Data arrives in small base64 chunks so big videos never need to fit in one string.
 */
public class W7Native {
    private static class Job {
        Uri uri;            // Android 10+
        File file;          // Android 5-9
        OutputStream os;
        String dir;
        String mime;
    }

    private final Activity act;
    private final ContentResolver cr;
    private final boolean legacy = Build.VERSION.SDK_INT < 29;
    private final Map<String, Job> jobs = new ConcurrentHashMap<String, Job>();

    W7Native(Activity a) {
        act = a;
        cr = a.getContentResolver();
    }

    private static String clean(String n) {
        if (n == null || n.trim().isEmpty()) n = "works7_file";
        return n.replaceAll("[\\\\/:*?\"<>|]", "_");
    }

    private static File uniqueFile(File dir, String name) {
        File f = new File(dir, name);
        if (!f.exists()) return f;
        String base = name, ext = "";
        int dot = name.lastIndexOf('.');
        if (dot > 0) { base = name.substring(0, dot); ext = name.substring(dot); }
        for (int i = 1; i < 1000; i++) {
            f = new File(dir, base + "_" + i + ext);
            if (!f.exists()) return f;
        }
        return new File(dir, base + "_" + System.currentTimeMillis() + ext);
    }

    /** returns a job id, or a string starting with "ERR:" */
    @JavascriptInterface
    public String begin(String name, String mime) {
        try {
            if (mime == null || mime.isEmpty()) mime = "application/octet-stream";
            String sub;
            if (mime.startsWith("video/")) sub = Environment.DIRECTORY_MOVIES;
            else if (mime.startsWith("image/")) sub = Environment.DIRECTORY_PICTURES;
            else sub = Environment.DIRECTORY_DOWNLOADS;
            String dir = sub + "/Works7";
            Job j = new Job();
            j.dir = dir;
            j.mime = mime;

            if (legacy) {
                if (Build.VERSION.SDK_INT >= 23
                        && act.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                    act.runOnUiThread(new Runnable() {
                        @Override public void run() {
                            act.requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, 8);
                        }
                    });
                    return "ERR:Storage permission is needed. Tap Allow, then tap Save again.";
                }
                File base = new File(Environment.getExternalStoragePublicDirectory(sub), "Works7");
                if (!base.isDirectory() && !base.mkdirs()) return "ERR:could not create folder " + dir;
                j.file = uniqueFile(base, clean(name));
                j.os = new FileOutputStream(j.file);
            } else {
                Uri coll;
                if (mime.startsWith("video/")) coll = MediaStore.Video.Media.getContentUri("external_primary");
                else if (mime.startsWith("image/")) coll = MediaStore.Images.Media.getContentUri("external_primary");
                else coll = Uri.parse("content://media/external_primary/downloads");
                ContentValues v = new ContentValues();
                v.put("_display_name", clean(name));
                v.put("mime_type", mime);
                v.put("relative_path", dir);
                v.put("is_pending", 1);
                Uri u = cr.insert(coll, v);
                if (u == null) return "ERR:could not create file";
                j.uri = u;
                j.os = cr.openOutputStream(u);
                if (j.os == null) return "ERR:could not open file";
            }
            String id = UUID.randomUUID().toString();
            jobs.put(id, j);
            return id;
        } catch (Exception e) {
            return "ERR:" + e.getMessage();
        }
    }

    /** writes one base64 chunk; returns true on success */
    @JavascriptInterface
    public boolean chunk(String id, String b64) {
        Job j = jobs.get(id);
        if (j == null) return false;
        try {
            if (b64 != null && !b64.isEmpty()) j.os.write(Base64.decode(b64, Base64.DEFAULT));
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** finishes the file, returns JSON: {"ok":true,"dir":"Movies/Works7","name":"x.webm","uri":"..."} */
    @JavascriptInterface
    public String finish(String id) {
        Job j = jobs.remove(id);
        if (j == null) return "{\"ok\":false,\"err\":\"no job\"}";
        try {
            j.os.flush();
            j.os.close();
            String name = "";
            String uri = "";
            if (legacy) {
                name = j.file.getName();
                uri = Uri.fromFile(j.file).toString();
                // makes the file show up in Gallery / Photos / Files straight away
                MediaScannerConnection.scanFile(act, new String[]{j.file.getAbsolutePath()}, new String[]{j.mime}, null);
            } else {
                ContentValues v = new ContentValues();
                v.put("is_pending", 0);
                cr.update(j.uri, v, null, null);
                uri = j.uri.toString();
                Cursor c = cr.query(j.uri, new String[]{"_display_name"}, null, null, null);
                if (c != null) {
                    try { if (c.moveToFirst()) name = c.getString(0); } finally { c.close(); }
                }
            }
            return "{\"ok\":true,\"dir\":\"" + j.dir + "\",\"name\":\"" + name.replace("\"", "'") + "\",\"uri\":\"" + uri + "\"}";
        } catch (Exception e) {
            return "{\"ok\":false,\"err\":\"" + String.valueOf(e.getMessage()).replace("\"", "'") + "\"}";
        }
    }

    /** cancels and deletes a half written file */
    @JavascriptInterface
    public void abort(String id) {
        Job j = jobs.remove(id);
        if (j == null) return;
        try { j.os.close(); } catch (Exception ignored) {}
        try {
            if (j.file != null) j.file.delete();
            else if (j.uri != null) cr.delete(j.uri, null, null);
        } catch (Exception ignored) {}
    }

    /** opens the Files app at the folder, e.g. "Movies/Works7". returns false if nothing could be opened */
    @JavascriptInterface
    public boolean showFolder(String dir) {
        try {
            Uri u = DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:" + dir);
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(u, "vnd.android.document/directory");
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);
            act.startActivity(i);
            return true;
        } catch (Exception ignored) {}
        try {
            Intent i = new Intent(DownloadManager.ACTION_VIEW_DOWNLOADS);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            act.startActivity(i);
            return true;
        } catch (Exception ignored) {}
        return false;
    }

    /** opens the saved file itself in the Gallery / viewer (works for content:// URIs, Android 10+) */
    @JavascriptInterface
    public boolean openFile(String uri, String mime) {
        try {
            Uri u = Uri.parse(uri);
            if ("file".equals(u.getScheme())) {
                // Android 5-9: find the Gallery / media database entry for this file
                Uri files = MediaStore.Files.getContentUri("external");
                Cursor c = cr.query(files, new String[]{"_id"}, "_data=?", new String[]{u.getPath()}, null);
                boolean found = false;
                if (c != null) {
                    try {
                        if (c.moveToFirst()) { u = ContentUris.withAppendedId(files, c.getLong(0)); found = true; }
                    } finally { c.close(); }
                }
                if (!found) return false;
            }
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(u, mime);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);
            act.startActivity(i);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** phone facts for the app's automatic quality profile */
    @JavascriptInterface
    public String deviceInfo() {
        try {
            ActivityManager am = (ActivityManager) act.getSystemService(Context.ACTIVITY_SERVICE);
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(mi);
            boolean low = Build.VERSION.SDK_INT >= 19 && am.isLowRamDevice();
            return "{\"sdk\":" + Build.VERSION.SDK_INT + ",\"ram\":" + (mi.totalMem / 1048576L) + ",\"lowRam\":" + low
                    + ",\"memClass\":" + am.getMemoryClass() + ",\"cores\":" + Runtime.getRuntime().availableProcessors() + "}";
        } catch (Throwable x) {
            return "{}";
        }
    }

    /* ---------- OFFLINE FRAME-BY-FRAME MP4 ENCODER ----------
     * JS renders each frame at its own speed (slow is fine), sends it here, and every frame is
     * stamped at exactly frameIndex / fps. Render speed can no longer change the video timing. */
    private static class Enc {
        MediaCodec codec;
        MediaMuxer muxer;
        File tmp;
        int track = -1, w, h, fps;
        long count = 0;
        boolean started = false, finished = false;
        MediaCodec.BufferInfo bi = new MediaCodec.BufferInfo();
        long size = 0;
    }

    private final Map<String, Enc> encs = new ConcurrentHashMap<String, Enc>();

    private static void encCleanup(Enc e, boolean deleteFile) {
        try { if (e.codec != null) { try { e.codec.stop(); } catch (Exception ignored) {} e.codec.release(); } } catch (Exception ignored) {}
        try { if (e.muxer != null) { try { if (e.started) e.muxer.stop(); } catch (Exception ignored) {} e.muxer.release(); } } catch (Exception ignored) {}
        e.codec = null; e.muxer = null;
        if (deleteFile && e.tmp != null) e.tmp.delete();
    }

    /** returns an encoder id, or "ERR:..." (JS then tries a lower resolution) */
    @JavascriptInterface
    public String encBegin(int w, int h, int fps, int bitrate) {
        Enc e = new Enc();
        try {
            /* v8.5.1: many phone encoders pad rows to multiples of 16; unaligned sizes (e.g. 854x480) came out sheared with a green strip */
            w = Math.max(16, ((w + 8) >> 4) << 4); h = Math.max(16, ((h + 8) >> 4) << 4);
            e.w = w; e.h = h; e.fps = fps;
            e.tmp = File.createTempFile("w7enc", ".mp4", act.getCacheDir());
            MediaFormat f = MediaFormat.createVideoFormat("video/avc", w, h);
            f.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible);
            f.setInteger(MediaFormat.KEY_BIT_RATE, Math.min(100000000, Math.max(500000, bitrate)));
            f.setInteger(MediaFormat.KEY_FRAME_RATE, fps);
            f.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1);
            if (Build.VERSION.SDK_INT >= 24) {
                f.setInteger(MediaFormat.KEY_COLOR_STANDARD, MediaFormat.COLOR_STANDARD_BT709);
                f.setInteger(MediaFormat.KEY_COLOR_RANGE, MediaFormat.COLOR_RANGE_LIMITED);
            }
            try {
                e.codec = MediaCodec.createEncoderByType("video/avc");
                e.codec.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
            } catch (Throwable first) {
                // some chips reject the colour-standard / bitrate hints: retry with the plainest format
                try { if (e.codec != null) e.codec.release(); } catch (Throwable ignored) {}
                MediaFormat g = MediaFormat.createVideoFormat("video/avc", w, h);
                g.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible);
                g.setInteger(MediaFormat.KEY_BIT_RATE, Math.min(20000000, Math.max(500000, bitrate)));
                g.setInteger(MediaFormat.KEY_FRAME_RATE, fps);
                g.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1);
                e.codec = MediaCodec.createEncoderByType("video/avc");
                e.codec.configure(g, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
            }
            e.codec.start();
            e.muxer = new MediaMuxer(e.tmp.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            String id = UUID.randomUUID().toString();
            encs.put(id, e);
            return id;
        } catch (Throwable t) {
            encCleanup(e, true);
            return "ERR:" + t.getMessage();
        }
    }

    private void encDrain(Enc e, boolean eos) throws Exception {
        int idle = 0;
        while (true) {
            int o = e.codec.dequeueOutputBuffer(e.bi, eos ? 10000 : 0);
            if (o == MediaCodec.INFO_TRY_AGAIN_LATER) {
                if (!eos) return;
                if (++idle > 500) throw new Exception("encoder timeout");
            } else if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                e.track = e.muxer.addTrack(e.codec.getOutputFormat());
                e.muxer.start();
                e.started = true;
            } else if (o >= 0) {
                ByteBuffer ob = e.codec.getOutputBuffer(o);
                if ((e.bi.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) e.bi.size = 0;
                if (e.bi.size > 0 && e.started && ob != null) {
                    ob.position(e.bi.offset);
                    ob.limit(e.bi.offset + e.bi.size);
                    e.muxer.writeSampleData(e.track, ob, e.bi);
                }
                boolean end = (e.bi.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0;
                e.codec.releaseOutputBuffer(o, false);
                if (end) return;
            }
        }
    }

    private static void fillImage(Image img, int[] px, int w, int h) {
        Image.Plane[] p = img.getPlanes();
        ByteBuffer yb = p[0].getBuffer(), ub = p[1].getBuffer(), vb = p[2].getBuffer();
        int ys = p[0].getRowStride(), yp = p[0].getPixelStride();
        int us = p[1].getRowStride(), up = p[1].getPixelStride();
        int vs = p[2].getRowStride(), vp = p[2].getPixelStride();
        byte[] row = new byte[w];
        for (int j = 0; j < h; j++) {
            int o = j * w;
            for (int i = 0; i < w; i++) {
                int c = px[o + i];
                int r = (c >> 16) & 255, g = (c >> 8) & 255, b = c & 255;
                int y = ((47 * r + 157 * g + 16 * b + 128) >> 8) + 16;
                row[i] = (byte) y;
                if (yp != 1) yb.put(j * ys + i * yp, (byte) y);
            }
            if (yp == 1) { yb.position(j * ys); yb.put(row, 0, w); }
        }
        for (int j = 0; j < h / 2; j++) {
            for (int i = 0; i < w / 2; i++) {
                int o = (2 * j) * w + 2 * i;
                int c0 = px[o], c1 = px[o + 1], c2 = px[o + w], c3 = px[o + w + 1];
                int r = (((c0 >> 16) & 255) + ((c1 >> 16) & 255) + ((c2 >> 16) & 255) + ((c3 >> 16) & 255) + 2) >> 2;
                int g = (((c0 >> 8) & 255) + ((c1 >> 8) & 255) + ((c2 >> 8) & 255) + ((c3 >> 8) & 255) + 2) >> 2;
                int b = ((c0 & 255) + (c1 & 255) + (c2 & 255) + (c3 & 255) + 2) >> 2;
                int u = ((-26 * r - 87 * g + 112 * b + 128) >> 8) + 128;
                int v = ((112 * r - 102 * g - 10 * b + 128) >> 8) + 128;
                ub.put(j * us + i * up, (byte) u);
                vb.put(j * vs + i * vp, (byte) v);
            }
        }
    }

    private int encInput(Enc e) throws Exception {
        for (int t = 0; t < 1000; t++) {
            int idx = e.codec.dequeueInputBuffer(10000);
            if (idx >= 0) return idx;
            encDrain(e, false);
        }
        throw new Exception("encoder stalled");
    }

    /** one rendered frame (JPEG, base64). It is stamped at exactly index/fps. */
    @JavascriptInterface
    public boolean encFrame(String id, String b64) {
        Enc e = encs.get(id);
        if (e == null || e.finished) return false;
        synchronized (e) {
            try {
                byte[] jpg = Base64.decode(b64, Base64.DEFAULT);
                Bitmap bm = BitmapFactory.decodeByteArray(jpg, 0, jpg.length);
                if (bm == null) return false;
                if (bm.getWidth() != e.w || bm.getHeight() != e.h) {
                    Bitmap s = Bitmap.createScaledBitmap(bm, e.w, e.h, true);
                    bm.recycle(); bm = s;
                }
                int[] px = new int[e.w * e.h];
                bm.getPixels(px, 0, e.w, 0, 0, e.w, e.h);
                bm.recycle();
                int idx = encInput(e);
                Image img = e.codec.getInputImage(idx);
                if (img == null) return false;
                fillImage(img, px, e.w, e.h);
                long pts = e.count * 1000000L / e.fps;
                e.count++;
                e.codec.queueInputBuffer(idx, 0, e.w * e.h * 3 / 2, pts, 0);
                encDrain(e, false);
                return true;
            } catch (Throwable t) {
                return false;
            }
        }
    }

    /** closes the MP4. returns {"ok":true,"size":N} */
    @JavascriptInterface
    public String encFinish(String id) {
        Enc e = encs.get(id);
        if (e == null) return "{\"ok\":false,\"err\":\"no encoder\"}";
        synchronized (e) {
            try {
                if (e.count == 0) throw new Exception("no frames");
                int idx = encInput(e);
                e.codec.queueInputBuffer(idx, 0, 0, e.count * 1000000L / e.fps, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                encDrain(e, true);
                encCleanup(e, false);
                e.finished = true;
                e.size = e.tmp.length();
                return "{\"ok\":true,\"size\":" + e.size + "}";
            } catch (Throwable t) {
                encCleanup(e, true);
                encs.remove(id);
                return "{\"ok\":false,\"err\":\"" + String.valueOf(t.getMessage()).replace("\"", "'") + "\"}";
            }
        }
    }

    /** reads a slice of the finished MP4 as base64 so JS can build the preview/save Blob */
    @JavascriptInterface
    public String encRead(String id, int off, int len) {
        Enc e = encs.get(id);
        if (e == null || !e.finished) return "";
        try {
            RandomAccessFile f = new RandomAccessFile(e.tmp, "r");
            try {
                f.seek(off);
                byte[] buf = new byte[len];
                int n = f.read(buf);
                if (n <= 0) return "";
                return Base64.encodeToString(buf, 0, n, Base64.NO_WRAP);
            } finally { f.close(); }
        } catch (Exception ex) { return ""; }
    }

    /** frees the temp file (call after encRead, or to cancel) */
    @JavascriptInterface
    public void encDispose(String id) {
        Enc e = encs.remove(id);
        if (e == null) return;
        synchronized (e) { encCleanup(e, true); }
    }

    @JavascriptInterface
    public void toast(final String msg) {
        act.runOnUiThread(new Runnable() {
            @Override public void run() { Toast.makeText(act, msg, Toast.LENGTH_SHORT).show(); }
        });
    }
}
