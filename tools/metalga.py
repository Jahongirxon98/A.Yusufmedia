#!/usr/bin/env python3
"""shared/kesma dagi GLSL shaderlarni iOS uchun Metal tiliga o'tkazadi: ios/Resurslar/kesma/kesma.metal.txt.
Metalda global uniform yo'q, shuning uchun har shader bitta struct ichiga olinadi."""
import re, os
R = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..'); out = ['#include <metal_stdlib>', 'using namespace metal;', 'constexpr sampler sm(coord::normalized, address::clamp_to_edge, filter::linear, mip_filter::linear);',
  'inline float gm(float a,float b){return a-b*floor(a/b);}inline float2 gm(float2 a,float b){return a-b*floor(a/b);}', 'struct VO{float4 pos [[position]];float2 v;};',
  'vertex VO kv(uint i [[vertex_id]]){float2 p=float2(i==1?3.0:-1.0,i==2?3.0:-1.0);VO o;o.pos=float4(p,0,1);o.v=float2(p.x*.5+.5,.5-p.y*.5);return o;}']
T = {'float': 'float', 'int': 'int', 'vec2': 'float2', 'vec3': 'float3', 'vec4': 'float4', 'mat3': 'float3x3'}
def conv(src, name, trans):
    s = re.sub(r'//[^\n]*', '', src); s = re.sub(r'^#version.*\n|^precision.*\n', '', s, flags=re.M)
    s = re.sub(r'#ifndef TRANS\n(.*?)#else\n(.*?)#endif', (lambda m: m.group(2)) if trans else (lambda m: m.group(1)), s, flags=re.S)
    s = s.replace('in vec2 v;out vec4 o;', '')
    un, tx = [], []
    def grab(m):
        t, l = m.group(1), [x.strip() for x in m.group(2).split(',')]
        (tx if t == 'sampler2D' else un).extend(l if t == 'sampler2D' else [(T[t], x) for x in l]); return ''
    s = re.sub(r'uniform (\w+) ([^;]+);', grab, s)
    for a, b in (('mat2', 'float2x2'), ('vec2', 'float2'), ('vec3', 'float3'), ('vec4', 'float4')): s = re.sub(rf'\b{a}\b', b, s)
    s = re.sub(r'\bmod\(', 'gm(', s); s = re.sub(r'\batan\(', 'atan2(', s)
    s = re.sub(r'\btexture\((\w+),', r'\1.sample(sm,', s); s = re.sub(r'textureLod\((\w+),u,l\)', r'\1.sample(sm,u,level(l))', s)
    s = s.replace('1.-m.y', 'm.y')  # Metalda teksturaning birinchi qatori yuqorida
    s = re.sub(r'void main\(\)\{', 'float4 run(){float4 o=float4(0);', s); i = s.rindex('}'); s = s[:i] + 'return o;}'
    st = f'struct U{name}{{' + ''.join(f'{t} {n};' for t, n in un) + '};'
    k = f'struct K{name}{{float2 v;' + ''.join(f'{t} {n};' for t, n in un) + ''.join(f'texture2d<float> {n};' for n in tx) + '\n' + s + '\n};'
    args = ','.join(f'texture2d<float> {n} [[texture({i})]]' for i, n in enumerate(tx))
    f = f'fragment float4 f{name}(VO in [[stage_in]],constant U{name}& u [[buffer(0)]],{args}){{K{name} k;k.v=in.v;' + ''.join(f'k.{n}=u.{n};' for _, n in un) + ''.join(f'k.{n}={n};' for n in tx) + 'return k.run();}'
    return '\n'.join((st, k, f)), un
f1, f2 = (open(f'{R}/shared/kesma/{n}.glsl').read() for n in ('f1', 'f2'))
f2 = re.sub(r'  if\(hasO>\.5\).*\n', '', f2).replace('uniform sampler2D tS,tO;', 'uniform sampler2D tS;').replace('uniform float time,hasO;', 'uniform float time;')
lay = []
for s, n, t in ((f1, 'A', False), (f1, 'T', True), (f2, 'L', False)):
    c, u = conv(s, n, t); out.append(c); lay.append((n, u))
os.makedirs(f'{R}/ios/Resurslar/kesma', exist_ok=True); open(f'{R}/ios/Resurslar/kesma/kesma.metal.txt', 'w').write('\n'.join(out) + '\n')
# Swift tomonda xuddi shu tartibdagi joylashuv: nom va tur
open(f'{R}/ios/Resurslar/kesma/maydon.txt', 'w').write('\n'.join(n + ' ' + ' '.join(f'{x}:{t}' for t, x in u) for n, u in lay) + '\n')
print('\n'.join(n + ' ' + ' '.join(f'{x}:{t}' for t, x in u) for n, u in lay))
