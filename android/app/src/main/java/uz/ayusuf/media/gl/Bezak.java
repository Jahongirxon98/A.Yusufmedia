package uz.ayusuf.media.gl;

import android.graphics.*;
import java.util.*;

/** Shablon yozuvlari, ramkalar va zarrachalar: istalgan Canvas ustiga chiziladi, ko‘rish va eksport uchun bir xil. */
public final class Bezak {
  public static final class Style { public String id, font, box = ""; public boolean outline, glow, up, stack, shadow; }
  public static final class Txt { public String s = "", style = "bold", anim = "pop"; public float x = .5f, y = .5f, size = .12f, rot; public int color = -1; public double t0, t1, beat = .5; }
  public static final Map<String, Style> STYLE = new HashMap<>(); public static final Map<String, Typeface> FONT = new HashMap<>();
  /** Yangiliklar lentasidagi yozuv (til bo‘yicha). */
  Canvas c; final Paint q = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG); final Path h = new Path(); float W, H, U;
  static double fr(double x) { return x - Math.floor(x); }
  public static double rnd(double n) { return fr(Math.sin(n * 127.1 + 11.7) * 43758.5453); }
  static double cl(double v, double a, double b) { return Math.min(b, Math.max(a, v)); }
  static float f(double v) { return (float) v; }
  public Bezak on(Canvas k, float w, float hh) { c = k; W = w; H = hh; U = Math.min(w, hh); return this; }
  /** t — bezak boshidan o‘tgan soniya, dur — uning uzunligi. */
  public void over(String id, double t, double dur, double beat) { if (id == null || c == null) return; int s = c.save(); over(id, t, dur, beat, 0); c.restoreToCount(s); }

  void fill(int col) { q.setStyle(Paint.Style.FILL); q.setColor(col); }
  void line(int col, double w) { q.setStyle(Paint.Style.STROKE); q.setColor(col); q.setStrokeWidth(f(w)); }
  void a(double v) { q.setAlpha((int) (cl(v, 0, 1) * 255)); }
  void rect(double x, double y, double w, double h) { c.drawRect(f(x), f(y), f(x + w), f(y + h), q); }
  void circ(double x, double y, double r) { c.drawCircle(f(x), f(y), f(r), q); }
  void word(String s, double x, double y) { Paint.FontMetrics m = q.getFontMetrics(); c.drawText(s, f(x), f(y - (m.ascent + m.descent) / 2), q); }
  void font(String k, double px, Paint.Align al) { q.setTypeface(FONT.get(k)); q.setTextSize(f(px)); q.setTextAlign(al); }

  public static final class Box { Style s; String[] l; float px; public float w, h; }
  public Box box(Txt t, float W, float H) {
    Box b = new Box(); b.s = STYLE.get(t.style); if (b.s == null) b.s = STYLE.get("bold"); float U = Math.min(W, H); b.l = (b.s.up ? t.s.toUpperCase(Locale.ROOT) : t.s).split("\n", -1); b.px = t.size * U; q.reset(); q.setAntiAlias(true); font(b.s.font, b.px, Paint.Align.CENTER);
    b.w = 1; for (String s : b.l) b.w = Math.max(b.w, q.measureText(s)); float mx = W * .92f; if (b.w > mx) { b.px *= mx / b.w; b.w = mx; } b.h = b.l.length * b.px * 1.16f; return b;
  }
  public void text(Txt T, double t) {
    double beat = T.beat, e = t - T.t0, left = T.t1 - t; Box b = box(T, W, H); Style st = b.s; float px = b.px; double al = 1, dy = 0, dx = 0, sc = 1, i = cl(e / .45, 0, 1), oe = 1 - Math.pow(1 - i, 3); int cut = 1 << 28, words = 1 << 28;
    switch (T.anim) {
      case "pop": sc = i < 1 ? 1 + Math.sin(i * Math.PI) * .18 * (1 - i) - (1 - oe) : 1; al = cl(e / .1, 0, 1); break; case "rise": dy = (1 - oe) * px * .9; al = oe; break; case "fade": al = cl(e / .8, 0, 1); break; case "slide": dx = -(1 - oe) * W * .8; break;
      case "type": cut = (int) (e * 18); break; case "words": words = (int) (e / Math.max(.12, beat)) + 1; break; case "glitch": double s = Math.floor(t * 18); if (e < .5 || rnd(s) > .86) dx = (rnd(s + 3) - .5) * px * .5; break;
    }
    if (!T.anim.equals("none")) al *= cl(left / .25, 0, 1); if (al <= 0) return;
    int save = c.save(); c.translate(f(T.x * W + dx), f(T.y * H + dy)); c.rotate((float) Math.toDegrees(T.rot)); c.scale(f(Math.max(.01, sc)), f(Math.max(.01, sc))); q.setStrokeJoin(Paint.Join.ROUND); int seen = 0;
    for (int li = 0; li < b.l.length; li++) {
      String L = b.l[li], s = L; double y = (li - (b.l.length - 1) / 2.0) * px * 1.16; boolean part = cut < 1 << 28 || words < 1 << 28;
      if (cut < 1 << 28) { s = L.substring(0, (int) cl(cut - seen, 0, L.length())); seen += L.length(); } else if (words < 1 << 28) { String[] ws = L.split(" "); StringBuilder z = new StringBuilder(); for (int k = 0; k < ws.length && k < words - seen; k++) z.append(k > 0 ? " " : "").append(ws[k]); seen += ws.length; s = z.toString(); }
      if (s.isEmpty()) continue; q.reset(); q.setAntiAlias(true); q.setStrokeJoin(Paint.Join.ROUND); font(st.font, px, part ? Paint.Align.LEFT : Paint.Align.CENTER); float lw = q.measureText(L); double ox = part ? -lw / 2 : 0;
      if (!st.box.isEmpty()) { boolean col = st.box.equals("c"); double p = px * .32, bw = cut < 1 << 28 ? q.measureText(s) : lw; fill(col ? T.color : 0xD10A0608); q.setAlpha((int) (q.getAlpha() * al)); c.drawRoundRect(f((part ? ox : -lw / 2) - p), f(y - px * .68), f((part ? ox : -lw / 2) + bw + p), f(y + px * .64), col ? px * .22f : 0, col ? px * .22f : 0, q); fill(col ? lum(T.color) > .55 ? 0xFF16080C : -1 : T.color); a(al); word(s, ox, y + px * .03); continue; }
      if (st.glow) { line(T.color, px * .05); a(al); q.setShadowLayer(px * .4f, 0, 0, T.color); word(s, ox, y); q.setShadowLayer(px * .18f, 0, 0, T.color); word(s, ox, y); q.clearShadowLayer(); fill(-1); a(al); word(s, ox, y); continue; }
      if (st.outline) { line(0x59000000, px * .07); word(s, ox + px * .03, y + px * .03); line(T.color, px * .045); a(al); word(s, ox, y); continue; }
      if (st.stack) { for (int k = 3; k > 0; k--) { line(T.color, px * .03); a(al * (1 - k * .22)); word(s, ox, y + k * px * .62 * cl(e * 3 - k * .3, 0, 1)); } fill(T.color); a(al); word(s, ox, y); continue; }
      if (T.anim.equals("glitch")) { double g = px * .03; fill(0xFFFF0044); a(al * .8); word(s, ox - g, y); fill(0xFF00F0FF); a(al * .8); word(s, ox + g, y); }
      fill(T.color); a(al); q.setShadowLayer(px * (st.shadow ? .12f : .08f), 0, px * .04f, 0x73000000); word(s, ox, y); q.clearShadowLayer();
    }
    c.restoreToCount(save);
  }
  static double lum(int c) { return ((c >> 16 & 255) * .3 + (c >> 8 & 255) * .59 + (c & 255) * .11) / 255; }
  void heart(double s) { h.reset(); h.moveTo(0, f(s * .3)); h.cubicTo(0, f(-s * .1), f(-s * .55), f(-s * .1), f(-s * .5), f(s * .28)); h.cubicTo(f(-s * .46), f(s * .6), f(-s * .1), f(s * .75), 0, f(s)); h.cubicTo(f(s * .1), f(s * .75), f(s * .46), f(s * .6), f(s * .5), f(s * .28)); h.cubicTo(f(s * .55), f(-s * .1), 0, f(-s * .1), 0, f(s * .3)); c.drawPath(h, q); }
  static final int[] HC = {0xFFFF5C7C, 0xFFFFD0DA, 0xFFFF2E56}, PC = {0xFFFFE3EA, 0xFFFFC2D1, 0xFFFFF6F2}, CC = {0xFFFF4D5E, 0xFFFFD43B, 0xFF28D0BD, -1, 0xFFFF9F43, 0xFF6C8CFF}, LC = {0xFFD9641E, 0xFFF0A02C, 0xFFA83A16, 0xFFC98A1A}, SC = {0xFFFFD43B, 0xFFFF4D5E, 0xFF2FD6C3, -1, 0xFFFF8AD4}, TC = {0xFFE3202F, 0xFFFF4D5E, 0xFFFFB02E};

  private void over(String o, double t, double dur, double beat, int z0) {
    q.reset(); q.setAntiAlias(true); double b, s, y, k, w, r;
    switch (o) {
      case "box": k = cl(t / .6 + .35, 0, 1); k = k * k * (3 - 2 * k) * H * (H > W ? .09 : .11); fill(0xFF000000); rect(0, 0, W, k); rect(0, H - k, W, k); break;
      case "border": line(-1, U * .07); c.drawRect(0, 0, W, H, q); break;
      case "bar": fill(0x59FFFFFF); rect(0, 0, W, U * .012); fill(0xFFFF4D5E); rect(0, 0, W * t / dur, U * .012); break;
      case "rec": { double e = U * .06, L = U * .09; line(0xEBFFFFFF, U * .006); for (int i = 0; i < 4; i++) { int A = i & 1, B = i >> 1; double X = A == 1 ? W - e : e, Y = B == 1 ? H - e : e, sx = A == 1 ? -1 : 1, sy = B == 1 ? -1 : 1; h.reset(); h.moveTo(f(X + sx * L), f(Y)); h.lineTo(f(X), f(Y)); h.lineTo(f(X), f(Y + sy * L)); c.drawPath(h, q); }
        if (fr(t) < .6) { fill(0xFFFF3040); circ(e * 1.9, e * 1.95, U * .016); } fill(-1); font("pixel", U * .034, Paint.Align.LEFT); word("REC", e * 2.5, e * 2); word("PLAY", e * 1.6, H - e * 1.9); q.setTextAlign(Paint.Align.RIGHT); word(String.format(Locale.ROOT, "00:%02d:%02d", (int) t / 60, (int) t % 60), W - e * 1.6, e * 2); break; }
      case "film": { w = W * .075; int n = (int) Math.round(H / (w * 1.15)); s = H / n; double off = ((int) (t * 12) % 2) * s * .06; fill(0xFF0D0907); rect(0, 0, w, H); rect(W - w, 0, w, H); fill(0xE0FFF4E1); for (int i = -1; i <= n; i++) for (int j = 0; j < 2; j++) { double X = j == 0 ? w * .27 : W - w * .73; c.drawRoundRect(f(X), f(i * s + s * .25 + off), f(X + w * .46), f(i * s + s * .75 + off), f(w * .1), f(w * .1), q); } break; }
      case "naqsh": { s = U * .075; int n = (int) Math.round(H / s), m = (int) Math.round(W / s); double e = H / n; r = W / m; fill(0xFF7A0F26); rect(0, 0, s, H); rect(W - s, 0, s, H); rect(0, 0, W, s); rect(0, H - s, W, s); for (int i = 0; i < n; i++) { tile(s / 2, (i + .5) * e, s); tile(W - s / 2, (i + .5) * e, s); } for (int i = 1; i < m - 1; i++) { tile((i + .5) * r, s / 2, s); tile((i + .5) * r, H - s / 2, s); } line(0xFFFFD98A, s * .06); rect(s * 1.05, s * 1.05, W - s * 2.1, H - s * 2.1); break; }
      case "hearts": for (int i = 0; i < 20; i++) { double v = .09 + rnd(i) * .1, e = fr(t * v + rnd(i + 9)); s = U * (.025 + rnd(i + 3) * .05); int z = c.save(); fill(HC[i % 3]); a(Math.sin(e * Math.PI) * .85); c.translate(f((rnd(i + 5) + Math.sin(t * 1.3 + i) * .03) * W), f(H * (1.08 - e * 1.15))); c.rotate(f(Math.sin(t + i) * 17)); heart(s); c.restoreToCount(z); } break;
      case "petals": for (int i = 0; i < 22; i++) { double e = fr(t * (.07 + rnd(i) * .06) + rnd(i + 9)); s = U * (.014 + rnd(i + 3) * .02); int z = c.save(); fill(PC[i % 3]); a(.85); c.translate(f((fr(rnd(i + 5) + e * .25) + Math.sin(t * 1.1 + i) * .04) * W), f(H * (e * 1.15 - .07))); c.rotate(f(Math.toDegrees(t * (.5 + rnd(i)) + i))); c.scale(1, f(.45 + .5 * Math.abs(Math.sin(t * 1.7 + i)))); c.drawOval(f(-s * 1.5), f(-s), f(s * 1.5), f(s), q); c.restoreToCount(z); } break;
      case "snow": fill(-1); for (int i = 0; i < 90; i++) { double d = .35 + rnd(i + 3) * .9, e = fr(t * .11 * d + rnd(i + 9)); a(.4 + .5 * rnd(i + 1)); circ(fr(rnd(i + 5) + Math.sin(t * .7 + i) * .025 + e * .08) * W, (e * 1.06 - .03) * H, U * .0055 * d * 1.5); } break;
      case "confetti": for (int i = 0; i < 70; i++) { double e = fr(t * (.16 + rnd(i) * .14) + rnd(i + 9)); s = U * (.012 + rnd(i + 3) * .014); int z = c.save(); c.translate(f((rnd(i + 5) + Math.sin(t * 2 + i) * .02) * W), f((e * 1.1 - .05) * H)); c.rotate(f(Math.toDegrees(t * (1 + rnd(i) * 3) + i))); c.scale(1, f(Math.cos(t * 5 + i * 2))); fill(CC[i % 6]); rect(-s, -s * .5, s * 2, s); c.restoreToCount(z); } break;
      case "sparkle": fill(0xFFFFF8D8); for (int i = 0; i < 24; i++) { k = t * .8 + rnd(i) * 5; double n = Math.floor(k), e = fr(k); s = U * (.015 + rnd(i + 3) * .04) * Math.sin(e * Math.PI); double X = rnd(i * 7 + n) * W, Y = rnd(i * 13 + n + 4) * H; h.reset(); for (int j = 0; j < 8; j++) { double R = j % 2 == 1 ? s * .16 : s, an = j * Math.PI / 4; if (j == 0) h.moveTo(f(X + R), f(Y)); else h.lineTo(f(X + Math.cos(an) * R), f(Y + Math.sin(an) * R)); } h.close(); c.drawPath(h, q); } break;
      case "bokeh": for (int i = 0; i < 13; i++) { r = U * (.05 + rnd(i + 3) * .13); double X = (rnd(i + 5) + Math.sin(t * .2 + i) * .06) * W, Y = (rnd(i + 8) + Math.cos(t * .17 + i * 2) * .05) * H, e = Math.sin(t * .8 + i), al = .1 + .14 * e * e; int col = i % 2 == 1 ? 0xFFD696 : 0xFFF0E1, A = (int) (al * 255) << 24; fill(-1); q.setShader(new RadialGradient(f(X), f(Y), f(r), new int[]{(int) (al * 150) << 24 | col, A | col, col}, new float[]{.2f, .85f, 1}, Shader.TileMode.CLAMP)); circ(X, Y, r); q.setShader(null); } break;
      case "rain": q.setStrokeCap(Paint.Cap.ROUND); for (int i = 0; i < 80; i++) { double e = fr(t * (1.1 + rnd(i) * .7) + rnd(i + 9)), L = U * (.03 + rnd(i + 3) * .05), X = (rnd(i + 5) * 1.15 - e * .1) * W, Y = (e * 1.15 - .08) * H; line(0x80D7E8FF, U * (.0015 + rnd(i + 3) * .002)); c.drawLine(f(X), f(Y), f(X - L * .16), f(Y + L), q); } break;
      case "stars": fill(-1); for (int i = 0; i < 70; i++) { a(.25 + .75 * Math.abs(Math.sin(t * (.6 + rnd(i)) + i))); circ(rnd(i + 5) * W, rnd(i + 8) * H * .75, U * (.0015 + rnd(i + 2) * .0035)); } { k = t * .45; double n = Math.floor(k), e = fr(k); if (e < .3) { double X = (.2 + rnd(n) * .6 + e * 1.2) * W, Y = (.05 + rnd(n + 3) * .25 + e * .5) * H; line(-1, U * .004); a(1 - e / .3); c.drawLine(f(X), f(Y), f(X - W * .16), f(Y - H * .04), q); } } break;
      case "bubbles": for (int i = 0; i < 26; i++) { double e = fr(t * (.07 + rnd(i) * .08) + rnd(i + 9)), X = (rnd(i + 5) + Math.sin(t * 1.4 + i) * .02) * W, Y = (1.06 - e * 1.14) * H; s = U * (.012 + rnd(i + 3) * .04); fill(0x1FFFFFFF); circ(X, Y, s); line(0xBFFFFFFF, U * .003); circ(X, Y, s); fill(0xCCFFFFFF); circ(X - s * .35, Y - s * .35, s * .16); } break;
      case "leaves": for (int i = 0; i < 24; i++) { double e = fr(t * (.08 + rnd(i) * .07) + rnd(i + 9)); s = U * (.018 + rnd(i + 3) * .022); int z = c.save(); c.translate(f((fr(rnd(i + 5) + e * .35) + Math.sin(t * 1.5 + i) * .04) * W), f((e * 1.14 - .07) * H)); c.rotate(f(Math.toDegrees(t * (.7 + rnd(i)) + i))); c.scale(1, f(.35 + .65 * Math.abs(Math.sin(t * 1.9 + i)))); fill(LC[i % 4]); h.reset(); h.moveTo(f(-s * 1.5), 0); h.quadTo(0, f(-s * 1.3), f(s * 1.5), 0); h.quadTo(0, f(s * 1.3), f(-s * 1.5), 0); c.drawPath(h, q); c.restoreToCount(z); } break;
      case "salyut": for (int j = 0; j < 4; j++) { double v = t * .75 + j * .27, n = Math.floor(v), e = fr(v), X = (.15 + rnd(n * 4 + j) * .7) * W, Y = (.1 + rnd(n * 4 + j + 31) * .35) * H, R = U * .3 * (1 - Math.pow(1 - e, 3)); fill(SC[(int) (n + j) % 5]); a(1 - e * 1.1); for (int i = 0; i < 34; i++) { double an = i / 34.0 * 6.283, rr = R * (.55 + .45 * rnd(i + j * 9)); circ(X + Math.cos(an) * rr, Y + Math.sin(an) * rr + e * e * U * .1, U * .0055 * (1 - e * .6)); } } break;
      case "eq": { int n = 24; w = W * .8 / n; double B = Math.floor(t / beat); k = Math.exp(-fr(t / beat) * 3); fill(0xE6FFFFFF); for (int i = 0; i < n; i++) { double z = U * (.012 + .13 * (.25 + .75 * rnd(i + B * 7)) * (.35 + .65 * k) * Math.sin((i + .5) / n * Math.PI)), X = W * .1 + i * w + w * .18; c.drawRoundRect(f(X), f(H * .93 - z), f(X + w * .64), f(H * .93), f(w * .3), f(w * .3), q); } break; }
      case "burchak": { double e = U * .05, L = U * .2; for (int i = 0; i < 4; i++) { int A = i & 1, B = i >> 1; double X = A == 1 ? W - e : e, Y = B == 1 ? H - e : e, sx = A == 1 ? -1 : 1, sy = B == 1 ? -1 : 1; line(0xFFF2CF7A, U * .006); for (double z : new double[]{0, U * .018}) { h.reset(); h.moveTo(f(X + sx * (L - z)), f(Y + sy * z)); h.lineTo(f(X + sx * z), f(Y + sy * z)); h.lineTo(f(X + sx * z), f(Y + sy * (L - z))); c.drawPath(h, q); } fill(0xFFF2CF7A); int z = c.save(); c.translate(f(X + sx * U * .045), f(Y + sy * U * .045)); c.rotate(45); rect(-U * .011, -U * .011, U * .022, U * .022); c.restoreToCount(z); } break; }
      case "sana": fill(0xFFFF9A3C); font("pixel", U * .03, Paint.Align.RIGHT); q.setShadowLayer(U * .012f, 0, 0, 0xFFFF5A00); word("'98 07 21", W - U * .06, H - U * .08); q.clearShadowLayer(); break;
      case "lenta": { y = H * .9; k = U * .095; fill(0xFFC8102E); rect(0, y, W, k); int z = c.save(); c.clipRect(f(U * .2), f(y), W, f(y + k)); fill(-1); font("sans", U * .042, Paint.Align.LEFT); String x = uz.ayusuf.media.core.LangKt.tr("BUGUNGI ENG MUHIM LAHZALAR", "ГЛАВНЫЕ МОМЕНТЫ ДНЯ") + "   \u2022   "; w = q.measureText(x); for (double X = U * .2 - (t * U * .22) % w; X < W; X += w) word(x, X, y + k * .53); c.restoreToCount(z); fill(-1); rect(0, y, U * .2, k); fill(0xFFC8102E); font("sans", U * .045, Paint.Align.CENTER); word("LIVE", U * .1, y + k * .53); break; }
      case "hud": { r = U * .11; double X = W / 2, Y = H * .46; line(0xF278FFBE, U * .005); circ(X, Y, r); for (int i = 0; i < 4; i++) { double an = i * 1.5708 + t * .5; c.drawLine(f(X + Math.cos(an) * r * .75), f(Y + Math.sin(an) * r * .75), f(X + Math.cos(an) * r * 1.3), f(Y + Math.sin(an) * r * 1.3), q); } fill(0x80000000); rect(U * .06, H - U * .13, U * .42, U * .04); fill(0xFF78FFBE); rect(U * .065, H - U * .125, U * .41 * (.75 + .2 * Math.sin(t * 1.7)), U * .03); font("pixel", U * .026, Paint.Align.LEFT); word("HP", U * .06, H - U * .16); q.setTextAlign(Paint.Align.RIGHT); word(String.format(Locale.ROOT, "SCORE %05d", (int) (t * 137)), W - U * .06, U * .09); break; }
      case "chiziq": { double n = Math.floor(t * 12), R = Math.hypot(W, H) / 2; fill(0xD9FFFFFF); for (int i = 0; i < 46; i++) { double an = (i + rnd(i + n)) / 46 * 6.283, d = .006 + .016 * rnd(i * 3 + n), z = R * (.62 + .25 * rnd(i * 7 + n)); h.reset(); h.moveTo(f(W / 2 + Math.cos(an) * z), f(H / 2 + Math.sin(an) * z)); h.lineTo(f(W / 2 + Math.cos(an - d) * R * 1.1), f(H / 2 + Math.sin(an - d) * R * 1.1)); h.lineTo(f(W / 2 + Math.cos(an + d) * R * 1.1), f(H / 2 + Math.sin(an + d) * R * 1.1)); c.drawPath(h, q); } break; }
      case "tilla": for (int i = 0; i < 60; i++) { double e = fr(t * (.05 + rnd(i) * .06) + rnd(i + 9)); fill(i % 3 > 0 ? 0xFFF6CF6B : 0xFFFFF1C0); a(.25 + .75 * Math.abs(Math.sin(t * 2.2 + i * 1.7))); circ((rnd(i + 5) + Math.sin(t * .8 + i) * .03) * W, (1.03 - e * 1.08) * H, U * (.002 + rnd(i + 3) * .0055)); } break;
      case "lola": { int n = 11; for (int i = 0; i < n; i++) { double X0 = (i + .5) / n * W, X = X0 + Math.sin(t * 1.2 + i) * U * .006; s = U * (.05 + rnd(i) * .025); double Y = H - U * .02 - s * (1.5 + rnd(i + 4)); line(0xFF2F8F3E, U * .008); h.reset(); h.moveTo(f(X0), H); h.quadTo(f(X), f(H - (H - Y) * .4), f(X), f(Y)); c.drawPath(h, q); fill(TC[i % 3]); h.reset(); h.moveTo(f(X - s * .55), f(Y - s * .7)); h.quadTo(f(X - s * .75), f(Y + s * .35), f(X), f(Y + s * .4)); h.quadTo(f(X + s * .75), f(Y + s * .35), f(X + s * .55), f(Y - s * .7)); h.lineTo(f(X + s * .25), f(Y - s * .3)); h.lineTo(f(X), f(Y - s * .85)); h.lineTo(f(X - s * .25), f(Y - s * .3)); c.drawPath(h, q); } break; }
    }
  }
  void tile(double X, double Y, double s) { int[] col = {0xFFFFD98A, 0xFF0F8F86}; double[] z = {.42, .26}; for (int i = 0; i < 2; i++) { fill(col[i]); h.reset(); h.moveTo(f(X), f(Y - s * z[i])); h.lineTo(f(X + s * z[i]), f(Y)); h.lineTo(f(X), f(Y + s * z[i])); h.lineTo(f(X - s * z[i]), f(Y)); c.drawPath(h, q); } fill(0xFFFFF3D6); circ(X, Y, s * .08); }
}
