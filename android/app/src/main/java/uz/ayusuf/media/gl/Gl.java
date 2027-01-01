package uz.ayusuf.media.gl;

import static android.opengl.GLES30.*;
import android.graphics.Bitmap;
import android.opengl.*;
import android.view.Surface;
import java.nio.*;
import java.util.*;

/** EGL context plus the renderer. Every method runs on the thread that made the object. */
public final class Gl {
  public static final class Tex { public int id, w, h, fb; public boolean mip; }
  static final class Prog { int id; Map<String, int[]> u = new HashMap<>(); }
  public EGLDisplay dpy; EGLContext ctx; EGLConfig cfg; EGLSurface pb; public EGLSurface cur; public int W, H;
  Prog pA, pT, pL, pX; Tex scene, ovT, blank; FloatBuffer quad;
  static String f1, f2;

  /** Shaderlar matni ilova ochilganda beriladi. */
  public static void source(String a, String b) { f1 = a; f2 = b; }
  public Gl() throws Exception {
    dpy = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY); int[] v = new int[2]; if (!EGL14.eglInitialize(dpy, v, 0, v, 1)) throw new RuntimeException("EGL");
    EGLConfig[] cs = new EGLConfig[1]; int[] n = new int[1];
    for (int rec = 1; rec >= 0 && n[0] == 0; rec--) EGL14.eglChooseConfig(dpy, new int[]{EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8, EGL14.EGL_RENDERABLE_TYPE, 0x40, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT | EGL14.EGL_PBUFFER_BIT, rec == 1 ? 0x3142 : EGL14.EGL_NONE, rec == 1 ? 1 : EGL14.EGL_NONE, EGL14.EGL_NONE}, 0, cs, 0, 1, n, 0);
    cfg = cs[0]; ctx = EGL14.eglCreateContext(dpy, cfg, EGL14.EGL_NO_CONTEXT, new int[]{EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE}, 0); if (ctx == null || ctx == EGL14.EGL_NO_CONTEXT) throw new RuntimeException("OpenGL ES 3");
    pb = EGL14.eglCreatePbufferSurface(dpy, cfg, new int[]{EGL14.EGL_WIDTH, 2, EGL14.EGL_HEIGHT, 2, EGL14.EGL_NONE}, 0); use(pb, 2, 2);
    quad = ByteBuffer.allocateDirect(24).order(ByteOrder.nativeOrder()).asFloatBuffer(); quad.put(new float[]{-1, -1, 3, -1, -1, 3}).position(0);
    pA = prog(f1, VS); pT = prog(f1.replace("precision highp int;", "precision highp int;\n#define TRANS 1"), VS); pL = prog(f2, VS);
    pX = prog("#version 300 es\n#extension GL_OES_EGL_image_external_essl3 : require\nprecision highp float;in vec2 v;out vec4 o;uniform samplerExternalOES t;uniform mat4 m;void main(){o=vec4(texture(t,(m*vec4(v.x,1.-v.y,0.,1.)).xy).rgb,1.);}", "#version 300 es\nin vec2 p;out vec2 v;void main(){v=p*.5+.5;gl_Position=vec4(p,0.,1.);}");
    ovT = tex(); blank = tex(); glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA, 1, 1, 0, GL_RGBA, GL_UNSIGNED_BYTE, ByteBuffer.wrap(new byte[]{20, 5, 9, -1})); blank.w = blank.h = 1;
  }
  static final String VS = "#version 300 es\nin vec2 p;out vec2 v;void main(){v=vec2(p.x*.5+.5,.5-p.y*.5);gl_Position=vec4(p,0.,1.);}";

  public EGLSurface window(Surface s) { EGLSurface e = EGL14.eglCreateWindowSurface(dpy, cfg, s, new int[]{EGL14.EGL_NONE}, 0); if (e == null || e == EGL14.EGL_NO_SURFACE) throw new RuntimeException("surface " + EGL14.eglGetError()); return e; }
  public void use(EGLSurface s, int w, int h) { cur = s; W = w; H = h; if (!EGL14.eglMakeCurrent(dpy, s, s, ctx)) throw new RuntimeException("makeCurrent " + EGL14.eglGetError()); }
  public boolean swap() { return EGL14.eglSwapBuffers(dpy, cur); }
  public void drop(EGLSurface s) { if (cur == s) use(pb, 2, 2); EGL14.eglDestroySurface(dpy, s); }
  public void release() { EGL14.eglMakeCurrent(dpy, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT); EGL14.eglDestroySurface(dpy, pb); EGL14.eglDestroyContext(dpy, ctx); }

  static int sh(int t, String s) { int x = glCreateShader(t); glShaderSource(x, s); glCompileShader(x); int[] ok = new int[1]; glGetShaderiv(x, GL_COMPILE_STATUS, ok, 0); if (ok[0] == 0) throw new RuntimeException("shader " + glGetShaderInfoLog(x)); return x; }
  static Prog prog(String f, String vs) {
    Prog p = new Prog(); p.id = glCreateProgram(); glAttachShader(p.id, sh(GL_VERTEX_SHADER, vs)); glAttachShader(p.id, sh(GL_FRAGMENT_SHADER, f)); glBindAttribLocation(p.id, 0, "p"); glLinkProgram(p.id); int[] n = new int[1]; glGetProgramiv(p.id, GL_LINK_STATUS, n, 0); if (n[0] == 0) throw new RuntimeException("link " + glGetProgramInfoLog(p.id));
    glGetProgramiv(p.id, GL_ACTIVE_UNIFORMS, n, 0); for (int i = 0; i < n[0]; i++) { int[] sz = new int[1], ty = new int[1]; String s = glGetActiveUniform(p.id, i, sz, 0, ty, 0); p.u.put(s, new int[]{glGetUniformLocation(p.id, s), ty[0]}); } return p;
  }
  public Tex tex() { Tex t = new Tex(); int[] i = new int[1]; glGenTextures(1, i, 0); t.id = i[0]; glActiveTexture(GL_TEXTURE0); glBindTexture(GL_TEXTURE_2D, t.id); glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE); glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE); glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR); glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR); return t; }
  /** A texture that can be drawn into. */
  public Tex target(int w, int h) { Tex t = tex(); glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA, w, h, 0, GL_RGBA, GL_UNSIGNED_BYTE, null); t.w = w; t.h = h; int[] f = new int[1]; glGenFramebuffers(1, f, 0); t.fb = f[0]; glBindFramebuffer(GL_FRAMEBUFFER, t.fb); glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, t.id, 0); glBindFramebuffer(GL_FRAMEBUFFER, 0); return t; }
  public void del(Tex t) { if (t == null) return; glDeleteTextures(1, new int[]{t.id}, 0); if (t.fb != 0) glDeleteFramebuffers(1, new int[]{t.fb}, 0); }
  public void up(Tex t, Bitmap b) { glActiveTexture(GL_TEXTURE0); glBindTexture(GL_TEXTURE_2D, t.id); if (t.w == b.getWidth() && t.h == b.getHeight()) GLUtils.texSubImage2D(GL_TEXTURE_2D, 0, 0, 0, b); else GLUtils.texImage2D(GL_TEXTURE_2D, 0, b, 0); t.w = b.getWidth(); t.h = b.getHeight(); }
  public void mip(Tex t, boolean on) { glActiveTexture(GL_TEXTURE0); glBindTexture(GL_TEXTURE_2D, t.id); if (on) { glGenerateMipmap(GL_TEXTURE_2D); if (!t.mip) glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR_MIPMAP_LINEAR); } else if (t.mip) glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR); t.mip = on; }
  /** Copies a decoder frame into an ordinary texture, first row at the top. */
  void copy(int oes, float[] m, Tex t) {
    glBindFramebuffer(GL_FRAMEBUFFER, t.fb); glViewport(0, 0, t.w, t.h); glUseProgram(pX.id); glActiveTexture(GL_TEXTURE0); glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oes); glUniform1i(pX.u.get("t")[0], 0); glUniformMatrix4fv(pX.u.get("m")[0], 1, false, m, 0); tri(); glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, 0); glBindFramebuffer(GL_FRAMEBUFFER, 0);
  }
  void tri() { glBindBuffer(GL_ARRAY_BUFFER, 0); glEnableVertexAttribArray(0); glVertexAttribPointer(0, 2, GL_FLOAT, false, 0, quad); glDrawArrays(GL_TRIANGLES, 0, 3); }

  static void set(Prog p, String k, float... v) { int[] q = p.u.get(k); if (q == null) return; switch (q[1]) { case GL_FLOAT: glUniform1f(q[0], v[0]); break; case GL_INT: case GL_SAMPLER_2D: glUniform1i(q[0], (int) v[0]); break; case GL_FLOAT_VEC2: glUniform2fv(q[0], 1, v, 0); break; case GL_FLOAT_VEC3: glUniform3fv(q[0], 1, v, 0); break; case GL_FLOAT_VEC4: glUniform4fv(q[0], 1, v, 0); } }
  /** Bitta qatlam: tekstura, joylashuv (zoom, burish, dx, dy), fokus (x, y, oyna, sig‘dirish turi), o‘lcham va manba xaritasi. */
  public static final class L { public Tex tex; public final float[] x = {1, 0, 0, 0}, f = {.5f, .5f, 1, 0}, m = {1, 0, 0, 1}, o = new float[2], s = new float[2]; }
  /** Bitta kadrning to‘liq tavsifi. */
  public static final class Frame { public L a, b; public int tr, lay, win; public float pr, time, tilt; public float[] r = {.5f, .5f, 1, 1}, bg = new float[3], bgc = new float[3], toneS = new float[3], toneH = {1, 1, 1}; public final float[] cm = {1, 0, 0, 0, 1, 0, 0, 0, 1};
    public final Map<String, Float> fx = new HashMap<>(); public float v(String k) { Float q = fx.get(k); return q == null ? 0 : q; } public void put(String k, double v) { fx.put(k, (float) v); } public void add(String k, double v) { put(k, v(k) + v); } }
  static final String[] FX = {"wave", "glitch", "pix", "rad", "rgb", "flash", "black", "invert", "poster", "edge", "scan", "leak", "dust", "glow", "fish", "sketch", "thermal", "tilt", "blur", "bars", "sharp", "cb", "cc", "cs", "expo", "contr", "sat", "temp", "tint", "fade", "vig", "grain", "toneAmt"};
  void bind(Tex... t) { for (int i = 0; i < t.length; i++) { glActiveTexture(GL_TEXTURE0 + i); glBindTexture(GL_TEXTURE_2D, t[i].id); } }
  public void draw(Frame s, Bitmap ov, int fb, int W, int H) {
    Tex ta = s.a.tex == null || s.a.tex.w == 0 ? blank : s.a.tex, tb = s.b == null || s.b.tex == null || s.b.tex.w == 0 ? ta : s.b.tex; L b = s.b == null ? s.a : s.b;
    if (ov != null) up(ovT, ov); if (scene == null || scene.w != W || scene.h != H) { del(scene); scene = target(W, H); }
    glDisable(GL_BLEND); glBindFramebuffer(GL_FRAMEBUFFER, scene.fb); glViewport(0, 0, W, H); Prog p = s.tr > 0 ? pT : pA; glUseProgram(p.id); bind(ta, tb);
    set(p, "tA", 0); set(p, "tB", 1); set(p, "res", W, H); set(p, "sA", s.a.s); set(p, "sB", b.s); set(p, "xA", s.a.x); set(p, "xB", b.x); set(p, "fA", s.a.f); set(p, "fB", b.f); set(p, "mA", s.a.m); set(p, "mB", b.m); set(p, "oA", s.a.o); set(p, "oB", b.o); set(p, "bgc", s.bgc); set(p, "tr", s.tr); set(p, "pr", s.pr); tri();
    glBindFramebuffer(GL_FRAMEBUFFER, fb); glViewport(0, 0, W, H); p = pL; glUseProgram(p.id); bind(scene, ovT);
    set(p, "tS", 0); set(p, "tO", 1); set(p, "res", W, H); set(p, "time", s.time % 600); set(p, "hasO", ov != null ? 1 : 0); set(p, "lay", s.lay);
    set(p, "winMode", s.win); set(p, "win", s.r); set(p, "winBg", s.bg); set(p, "winTilt", s.tilt); int[] cm = p.u.get("cm"); if (cm != null) glUniformMatrix3fv(cm[0], 1, true, s.cm, 0);
    for (String k : FX) set(p, k, s.v(k)); set(p, "toneS", s.toneS); set(p, "toneH", s.toneH); tri();
  }
  public Bitmap grab(int w, int h) { ByteBuffer b = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder()); glReadPixels(0, 0, w, h, GL_RGBA, GL_UNSIGNED_BYTE, b); int[] a = new int[w * h]; b.asIntBuffer().get(a); int[] o = new int[w * h]; for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) { int c = a[(h - 1 - y) * w + x]; o[y * w + x] = 0xFF000000 | (c & 0xFF) << 16 | (c & 0xFF00) | (c >> 16 & 0xFF); } return Bitmap.createBitmap(o, w, h, Bitmap.Config.ARGB_8888); }
}
