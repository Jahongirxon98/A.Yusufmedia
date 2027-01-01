#!/usr/bin/env python3
"""NamunaTest yozgan kadr tavsiflarini ilovadagi shaderlar bilan chizib, harakatli webp qiladi.
Ishlatish: namuna_chiz.py <tavsiflar papkasi> <v.rgb (854x480, 25 fps)> <natija papkasi>"""
import sys, os, json, numpy as np, moderngl
from PIL import Image
from concurrent.futures import ThreadPoolExecutor
src, rgb, out = sys.argv[1:4]; only = sys.argv[4:] ; W, H = 270, 480; w, h = 854, 480
S = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../shared/kesma/')
VS = '#version 300 es\nin vec2 p;out vec2 v;void main(){v=vec2(p.x*.5+.5,.5-p.y*.5);gl_Position=vec4(p,0.,1.);}'
g = moderngl.create_standalone_context(backend='egl'); f1, f2 = open(S + 'f1.glsl').read(), open(S + 'f2.glsl').read()
pr = [g.program(vertex_shader=VS, fragment_shader=s) for s in (f1, f1.replace('precision highp int;', 'precision highp int;\n#define TRANS 1'), f2)]
vb = g.buffer(np.array([-1, -1, 3, -1, -1, 3], 'f4').tobytes()); va = [g.vertex_array(p, [(vb, '2f', 'p')]) for p in pr]
v = np.memmap(rgb, np.uint8, 'r').reshape(-1, h, w, 3); tx = [g.texture((w, h), 3) for _ in 'ab']; ot = g.texture((W, H), 4)
for t in tx + [ot]: t.repeat_x = t.repeat_y = False; t.filter = (moderngl.LINEAR, moderngl.LINEAR)
st = g.texture((W, H), 4); st.repeat_x = st.repeat_y = False; sf = g.framebuffer([st]); of = g.framebuffer([g.texture((W, H), 4)])
FX = "wave glitch pix rad rgb flash black invert poster edge scan leak dust glow fish sketch thermal tilt blur bars sharp cb cc cs expo contr sat temp tint fade vig grain toneAmt".split()
def put(p, **k):
    for n, x in k.items():
        if n in p: p[n].value = tuple(x) if isinstance(x, (list, tuple)) else x
def draw(j, d):
    a = j['a']; b = j.get('b', a)
    for i, q in enumerate((a, b)): tx[i].write(v[min(len(v) - 1, int(q['t'] * 25 / 1e6 + .01))].tobytes())
    i = 1 if j['tr'] else 0; p = pr[i]; sf.use(); tx[0].use(0); tx[1].use(1)
    put(p, tA=0, tB=1, res=(W, H), sA=a['s'], sB=b['s'], xA=a['x'], xB=b['x'], fA=a['f'], fB=b['f'], mA=a['m'], mB=b['m'], oA=a['o'], oB=b['o'], bgc=j['bgc'], tr=j['tr'], pr=j['pr']); va[i].render(moderngl.TRIANGLES)
    of.use(); st.use(0); ot.use(1); ov = j.get('ov')
    if ov:
        m = np.asarray(Image.open(f'{d}/{ov}').convert('RGBA')).astype(np.uint16).copy(); m[..., :3] = m[..., :3] * m[..., 3:] // 255; ot.write(m.astype(np.uint8).tobytes())
    c = j['cm']; cm = [c[0], c[3], c[6], c[1], c[4], c[7], c[2], c[5], c[8]]
    put(pr[2], tS=0, tO=1, res=(W, H), time=j['time'], hasO=1. if ov else 0., lay=j['lay'], winMode=j['win'], win=j['r'], winBg=j['bg'], winTilt=j['tilt'], toneS=j['toneS'], toneH=j['toneH'], cm=cm, **{k: j['fx'].get(k, 0.) for k in FX}); va[2].render(moderngl.TRIANGLES)
    return Image.frombytes('RGBA', (W, H), of.read(components=4)).convert('RGB').transpose(Image.FLIP_TOP_BOTTOM)
os.makedirs(out, exist_ok=True); ex = ThreadPoolExecutor(2); jobs = []
def save(i, l): l[0].save(f'{out}/{i}.webp', save_all=True, append_images=l[1:], duration=100, loop=0, quality=32, method=5); return i
for i in sorted(os.listdir(src)):
    if only and i not in only: continue
    d = f'{src}/{i}'; l = [draw(json.loads(x), d) for x in open(f'{d}/kadrlar.jsonl')]; jobs.append(ex.submit(save, i, l))
    while sum(not q.done() for q in jobs) > 6: jobs[0].result(); jobs.pop(0)
for q in jobs: q.result()
print('tayyor', len(os.listdir(out)), sum(os.path.getsize(f'{out}/{x}') for x in os.listdir(out)) // 1024, 'KB')
