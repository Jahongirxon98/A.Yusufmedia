package uz.ayusuf.media.gl;

import android.graphics.Bitmap;
import android.graphics.SurfaceTexture;
import android.media.*;
import android.opengl.*;
import android.os.*;
import android.util.Log;
import android.view.Surface;
import java.nio.ByteBuffer;
import java.util.*;
import java.util.concurrent.*;

/** One hardware video decoder writing into a texture. Moves forward frame by frame, or jumps. */
public final class Dec {
  /** Manba fayl: o‘lchami ekranda ko‘rinadigan holatda (burilishdan keyin). */
  public static final class Src { public final String path; public final int w, h; public final boolean photo; public Src(String p, int w, int h, boolean f) { path = p; this.w = w; this.h = h; photo = f; } }
  public interface Pic { Bitmap get(String path); }
  static HandlerThread ht; static { ht = new HandlerThread("frames"); ht.start(); }
  final Gl gl; final Src m; boolean soft; public Gl.Tex tex; public String key; long use; public volatile boolean busy; public volatile Exception err;
  MediaExtractor ex; MediaCodec mc; SurfaceTexture st; Surface sf; int oes; final float[] mat = new float[16]; final Semaphore avail = new Semaphore(0); final MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
  boolean inEnd, outEnd; public int held = -1; public long heldPts, shown = -1;

  /** GL thread. */
  Dec(Gl g, Src m, int cap, boolean soft) {
    gl = g; this.m = m; this.soft = soft; int[] i = new int[1]; GLES30.glGenTextures(1, i, 0); oes = i[0]; GLES30.glActiveTexture(GLES30.GL_TEXTURE0); GLES30.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oes);
    for (int[] q : new int[][]{{GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR}, {GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR}, {GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE}, {GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE}}) GLES30.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, q[0], q[1]);
    GLES30.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, 0);
    st = new SurfaceTexture(oes); st.setOnFrameAvailableListener(s -> avail.release(), new Handler(ht.getLooper())); sf = new Surface(st);
    double k = Math.min(1, cap / (double) Math.min(m.w, m.h)); tex = g.target(Math.max(2, (int) (m.w * k)), Math.max(2, (int) (m.h * k)));
  }
  static int track(MediaExtractor x, String kind) { for (int i = 0; i < x.getTrackCount(); i++) { String s = x.getTrackFormat(i).getString(MediaFormat.KEY_MIME); if (s != null && s.startsWith(kind)) return i; } return -1; }
  public synchronized void open() throws Exception {
    if (mc != null) return; ex = new MediaExtractor(); ex.setDataSource(m.path); int t = track(ex, "video/"); ex.selectTrack(t); MediaFormat f = ex.getTrackFormat(t); String mime = f.getString(MediaFormat.KEY_MIME);
    if (Build.VERSION.SDK_INT >= 31 && f.containsKey(MediaFormat.KEY_COLOR_TRANSFER) && f.getInteger(MediaFormat.KEY_COLOR_TRANSFER) >= 6) f.setInteger(MediaFormat.KEY_COLOR_TRANSFER_REQUEST, MediaFormat.COLOR_TRANSFER_SDR_VIDEO);
    if ("video/dolby-vision".equals(mime)) { f.setString(MediaFormat.KEY_MIME, mime = "video/hevc"); }
    String name = null; if (soft) for (MediaCodecInfo i : new MediaCodecList(MediaCodecList.REGULAR_CODECS).getCodecInfos()) if (!i.isEncoder() && (i.getName().startsWith("c2.android") || i.getName().startsWith("OMX.google")) && Arrays.asList(i.getSupportedTypes()).contains(mime)) { name = i.getName(); break; }
    MediaCodec c = name != null ? MediaCodec.createByCodecName(name) : MediaCodec.createDecoderByType(mime);
    try { c.configure(f, sf, null, 0); c.start(); } catch (Exception e) { c.release(); throw e; } mc = c;
  }
  public synchronized void seek(long us) throws Exception {
    // A flush before the first output would also throw away the codec's setup data, and it would then stay silent for ever.
    if (fed > 0) { if (alive) mc.flush(); else { close(false); open(); } }
    ex.seekTo(Math.max(0, us), MediaExtractor.SEEK_TO_PREVIOUS_SYNC); fed = got = 0; held = -1; inEnd = outEnd = false; shown = -1;
  }
  boolean alive;
  void close(boolean all) { if (mc != null) { try { mc.stop(); } catch (Exception ignored) {} mc.release(); mc = null; } if (ex != null) { ex.release(); ex = null; } held = -1; shown = -1; inEnd = outEnd = alive = false; fed = got = 0; }
  /** Starts the codec again from scratch; some phones' decoders stop answering after a jump. */
  public synchronized void reset(boolean software) throws Exception { Log.w("RamzFilm", "decoder reset soft=" + software + " held=" + held + " in=" + inEnd + " out=" + outEnd + " shown=" + shown + " fed=" + fed + " got=" + got); close(false); soft = software; open(); }
  public String state() { return "soft=" + soft + " nomi=" + (mc == null ? "-" : mc.getName()) + " held=" + held + " in=" + inEnd + " out=" + outEnd + " shown=" + shown + " fed=" + fed + " got=" + got + " gap=" + gap; }
  int fed, got; long lastPts, gap = Long.MAX_VALUE;
  void feed() {
    while (!inEnd) { int i = mc.dequeueInputBuffer(0); if (i < 0) return; ByteBuffer b = mc.getInputBuffer(i); int n = ex.readSampleData(b, 0); if (n < 0) { mc.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inEnd = true; } else { mc.queueInputBuffer(i, 0, n, ex.getSampleTime(), 0); ex.advance(); fed++; } }
  }
  /** Reads one decoded frame into {@link #held}; false if none came in time. */
  boolean pull(long waitUs) {
    feed(); int i = mc.dequeueOutputBuffer(info, waitUs); if (i >= 0 || i == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) alive = true; if (i < 0) return false;
    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) { outEnd = true; if (info.size == 0) { mc.releaseOutputBuffer(i, false); return false; } } held = i; heldPts = info.presentationTimeUs; if (got > 0 && heldPts > lastPts) gap = Math.min(gap, heldPts - lastPts); lastPts = heldPts; got++; return true;
  }
  /** Any thread: jump and decode up to the wanted frame without showing it. */
  public synchronized void prime(long us) throws Exception { long end = SystemClock.uptimeMillis() + 4000; seek(us); while (!outEnd && SystemClock.uptimeMillis() < end) { if (held < 0 && !pull(10000)) continue; if (held >= 0) { if (heldPts >= us - 20000 || outEnd) return; mc.releaseOutputBuffer(held, false); held = -1; } } }
  /** GL thread: makes the newest frame not later than the time current. True when the frame is known to be right. */
  public synchronized boolean to(long us, long waitMs) {
    long end = SystemClock.uptimeMillis() + waitMs, got1 = 0; int c = -1; long cp = 0; boolean right = false;
    while (true) {
      if (held >= 0) { if (heldPts <= us + 2000 || shown < 0 && c < 0) { if (c >= 0) mc.releaseOutputBuffer(c, false); c = held; cp = heldPts; held = -1; got1 = SystemClock.uptimeMillis(); } else { right = true; break; } }
      // Keyingi kadr hali bu vaqtga yetmasligi kadrlar orasidan ma'lum: uni kutib o'tirilmaydi
      if (c >= 0 && gap < Long.MAX_VALUE && us - cp < gap - 1500) { right = true; break; }
      if (c < 0 && shown >= 0 && held < 0 && gap < Long.MAX_VALUE && us >= shown - 2000 && us - shown < gap - 1500) { right = true; break; }
      if (c >= 0 && waitMs > 600 && us - cp < 250000 && SystemClock.uptimeMillis() - got1 > 600) { right = true; break; }
      if (outEnd) { right = true; break; } long left = end - SystemClock.uptimeMillis(); if (pull(Math.max(0, Math.min(left, 10)) * 1000)) { if (waitMs > 100) end = SystemClock.uptimeMillis() + waitMs; } else if (left <= 0 && !outEnd) break; // while frames keep coming it is slow, not stuck
    }
    if (c >= 0) { avail.drainPermits(); mc.releaseOutputBuffer(c, true); try { avail.tryAcquire(waitMs > 100 ? 1500 : 60, TimeUnit.MILLISECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } st.updateTexImage(); st.getTransformMatrix(mat); gl.copy(oes, mat, tex); shown = cp; }
    return right;
  }
  /** GL thread. */
  public void close() { synchronized (this) { if (mc != null) { try { mc.stop(); } catch (Exception ignored) {} mc.release(); mc = null; } if (ex != null) { ex.release(); ex = null; } } sf.release(); st.release(); GLES30.glDeleteTextures(1, new int[]{oes}, 0); gl.del(tex); }

  /** A few decoders shared by all clips. */
  public static final class Pool {
    final Gl gl; final int cap, max; final Pic pic; public boolean soft; public final List<Dec> all = new ArrayList<>(); final Map<String, Gl.Tex> photos = new HashMap<>();
    public Pool(Gl g, int cap, int max, Pic pic) { this.pic = pic; gl = g; this.cap = cap; this.max = max; }
    public Dec find(String key) { for (Dec d : all) if (key.equals(d.key)) { d.use = System.nanoTime(); return d; } return null; }
    /** Takes over an idle decoder for this clip, opening or replacing one if needed. */
    public Dec take(String id, Src m, Set<String> need) {
      Dec best = null, old = null; for (Dec d : all) { if (d.busy || d.key != null && need.contains(d.key)) continue; if (d.m.path.equals(m.path) && (best == null || d.use < best.use)) best = d; if (old == null || d.use < old.use) old = d; }
      if (best == null || all.size() < max && best.key != null && all.size() < 2) { if (all.size() < max) all.add(best = new Dec(gl, m, cap, soft)); else if (best == null) { if (old == null) return null; all.remove(old); old.close(); all.add(best = new Dec(gl, m, cap, soft)); } }
      best.key = id; best.use = System.nanoTime(); return best;
    }
    public Gl.Tex photo(Src m, boolean mip) { Gl.Tex t = photos.get(m.path); if (t == null) { Bitmap b = pic.get(m.path); if (b == null) return null; if (photos.size() > 11) { for (Gl.Tex q : photos.values()) gl.del(q); photos.clear(); } t = gl.tex(); gl.up(t, b); photos.put(m.path, t); } if (t.mip != mip) gl.mip(t, mip); return t; }
    public void clear() { for (Dec d : all) { for (int i = 0; d.busy && i < 300; i++) SystemClock.sleep(10); d.close(); } all.clear(); for (Gl.Tex t : photos.values()) gl.del(t); photos.clear(); }
  }
}
