#version 300 es
precision highp float;precision highp int;
in vec2 v;out vec4 o;uniform vec2 res;
float h1(float n){return fract(sin(n*127.1)*43758.5453);}
float h2(vec2 p){return fract(sin(dot(p,vec2(127.1,311.7)))*43758.5453);}
float ns(vec2 p){vec2 i=floor(p),f=fract(p);f=f*f*(3.-2.*f);return mix(mix(h2(i),h2(i+vec2(1,0)),f.x),mix(h2(i+vec2(0,1)),h2(i+vec2(1,1)),f.x),f.y);}
mat2 R(float a){float c=cos(a),s=sin(a);return mat2(c,-s,s,c);}
vec2 mr(vec2 s){return 1.-abs(1.-mod(s,2.));}

uniform sampler2D tS,tO;uniform int lay,winMode;uniform float time,hasO;
uniform vec4 win;uniform vec3 winBg;uniform float winTilt;
uniform float wave,glitch,pix,rad,rgb,flash,black,invert,poster,edge,scan,leak,dust,glow,fish,sketch,thermal,tilt;
uniform float blur,bars,sharp,cb,cc,cs;uniform mat3 cm;
uniform float expo,contr,sat,temp,tint,fade,vig,grain,toneAmt;uniform vec3 toneS,toneH;
vec3 T(vec2 u){vec2 m=mr(u);return texture(tS,vec2(m.x,1.-m.y)).rgb;}
vec3 look(vec2 u){
  if(rad>.002){vec3 c=vec3(0);for(int i=0;i<10;i++)c+=T(mix(u,vec2(.5),rad*float(i)/10.));return c/10.;}
  vec2 d=vec2(rgb,rgb*.3);return vec3(T(u+d).r,T(u).g,T(u-d).b);
}
float rbox(vec2 p,vec2 b,float r){vec2 d=abs(p)-b+r;return length(max(d,0.))+min(max(d.x,d.y),0.)-r;}
void main(){
  vec2 u=v;float asp=res.x/res.y,line=1.;vec3 c;
  if(lay==1){float b=floor(u.y*3.);float f=fract(u.y*3.);line=smoothstep(0.,.012,min(f,1.-f)+(b<.5&&f<.5||b>1.5&&f>.5?1.:0.));u.y=f/3.+.3333;u.x=(u.x-.5)*(b==1.?1.:.72)+.5+(b==1.?0.:(b-1.)*.05);if(b!=1.)u.y=(u.y-.5)*.72+.5;}
  else if(lay==2){u.x=.5-abs(u.x-.5);u.x+=.12;}
  else if(lay==3){vec2 g=floor(u*2.);u=fract(u*2.);line=smoothstep(0.,.008,min(min(u.x,1.-u.x)*asp,min(u.y,1.-u.y)));if(mod(g.x+g.y,2.)>.5)u.x=1.-u.x;}
  else if(lay==4){u=abs(u-.5)+.14;}
  else if(lay==5){float b=floor(u.x*3.);float f=fract(u.x*3.);line=smoothstep(0.,.012,min(f,1.-f)+(b<.5&&f<.5||b>1.5&&f>.5?1.:0.));u.x=f/3.+.333+(b-1.)*.12;u.y+=(b-1.)*.05*sin(time*1.4);}
  else if(lay==6){float h=.56;if(u.y>h){float d=(u.y-h)/(1.-h);u.y=h-(u.y-h)*1.1;u.x+=sin(d*40.-time*4.)*.006*(.3+d);line=.72-.25*d;}}
  else if(lay==7){float a=abs(u.x-.5);if(a>.3){u=.5+(u-.5)*.55;line=.42;}else line=smoothstep(0.,.006,abs(a-.3));}
  else if(lay==8){float b=step(.5,u.y);line=smoothstep(0.,.006,abs(u.y-.5));u.y=fract(u.y*2.)*.5+.25;if(b>.5)u.x=1.-u.x;}
  else if(lay==10){u.x=.5-abs(u.x-.5);}
  else if(lay==9){vec2 g=floor(u*3.);u=fract(u*3.);line=smoothstep(0.,.015,min(min(u.x,1.-u.x)*asp,min(u.y,1.-u.y)));if(mod(g.x+g.y,2.)<.5)u=.5+(u-.5)*.6;}
  float inW=1.,sh=0.;vec2 u0=u;
  if(winMode>0){vec2 q=(v-win.xy)*vec2(asp,1);q=R(winTilt)*q;vec2 b=win.zw*vec2(asp,1)*.5;float d=rbox(q,b,winMode==1?.004:winMode==3?.05:.02);inW=smoothstep(.0015,-.0015,d);sh=smoothstep(.06,0.,d);
    vec2 w=q/(b*2.);float k=max(win.z,win.w);u=.5+w*vec2(win.z,win.w)/k;}
  if(fish>.01){vec2 q=(u-.5)*vec2(asp,1);float l=dot(q,q);u=.5+(u-.5)*(1.-fish*.55+fish*l*1.5);}
  if(wave>.001)u+=vec2(sin(u.y*16.+time*6.),cos(u.x*12.+time*5.))*wave*.02;
  if(glitch>.01){float s=floor(time*14.),r=floor(u.y*22.+s*3.);if(h2(vec2(r,s))>1.-glitch*.45)u.x+=(h2(vec2(s,r))-.5)*.22*glitch;}
  if(pix>.5){vec2 g=vec2(pix,pix/asp);u=(floor(u*g)+.5)/g;}
  c=look(u);
  if(edge>.01){vec2 d=vec2(1.6)/res*max(1.,res.x/540.);vec3 gx=T(u+vec2(d.x,0))-T(u-vec2(d.x,0)),gy=T(u+vec2(0,d.y))-T(u-vec2(0,d.y));float g=length(gx)+length(gy);
    vec3 nc=mix(vec3(0.,.95,1.),vec3(1.,.1,.75),.5+.5*sin(u.y*5.+time*2.));c=mix(c,c*.28+nc*smoothstep(.12,.75,g)*1.5,edge);}
  if(poster>.01){float l=dot(c,vec3(.3,.59,.11));vec3 q=floor(c*5.+.5)/5.;vec2 hp=R(.6)*(v*vec2(asp,1))*75.;float dt=length(fract(hp)-.5);float ink=smoothstep(.0,.08,dt-(.5-sqrt(max(l,0.))*.8));q=mix(q*.5,q*1.25+.05,ink);c=mix(c,q,poster);}
  if(tilt>.01||glow>.01){float a=tilt*smoothstep(.12,.42,abs(u.y-.52));vec3 b=vec3(0);float q0=max(a*.022,glow*.03);for(int i=0;i<12;i++){float t=float(i)*2.4,q=sqrt(float(i)/12.)*q0;b+=T(u+vec2(cos(t),sin(t)*asp)*q);}b/=12.;c=mix(c,b,a);if(glow>.01)c=1.-(1.-c)*(1.-b*b*glow*.75);}
  if(sketch>.01){vec2 d=vec2(1.4)/res*max(1.,res.x/540.);float g=length(T(u+vec2(d.x,0))-T(u-vec2(d.x,0)))+length(T(u+vec2(0,d.y))-T(u-vec2(0,d.y)));float l=dot(c,vec3(.3,.59,.11));float ht=.5+.5*sin((v.x*asp+v.y)*420.);vec3 q=vec3(.97,.95,.91)*(1.-smoothstep(.08,.4,g))*(1.-.35*step(l,.3)*ht);c=mix(c,q,sketch);}
  if(thermal>.01){float l=clamp(dot(c,vec3(.3,.59,.11))*1.1,0.,1.);vec3 q=l<.33?mix(vec3(.05,0.,.3),vec3(.6,0.,.6),l*3.):l<.66?mix(vec3(.6,0.,.6),vec3(1.,.4,0.),(l-.33)*3.):mix(vec3(1.,.4,0.),vec3(1.,1.,.7),(l-.66)*3.);c=mix(c,q,thermal);}
  if(blur>.01){vec3 b=vec3(0);for(int i=0;i<24;i++){float a=float(i)*2.4,q=sqrt(float(i)/24.)*.03*blur;b+=T(u+vec2(cos(a),sin(a)*asp)*q);}c=b/24.;}
  if(sharp>.01){vec2 d=1.5/res;vec3 b=(T(u+vec2(d.x,0))+T(u-vec2(d.x,0))+T(u+vec2(0,d.y))+T(u-vec2(0,d.y)))*.25;c+=(c-b)*sharp*2.;}
  c=cm*c;c=mix(vec3(dot(c,vec3(.2126,.7152,.0722))),c,cs);c=(c-.5)*cc+.5+cb;
  c*=expo;c=(c-.5)*contr+.5;
  c+=vec3(temp,tint*.6,-temp)*.12;
  float l=dot(c,vec3(.2126,.7152,.0722));c=mix(vec3(l),c,sat);
  if(toneAmt>.001){vec3 t=mix(toneS,toneH,smoothstep(.0,1.,l));c=mix(c,mix(c,1.-(1.-c)*(1.-t*.6),.5)*.6+t*l*.7,toneAmt);}
  c=mix(c,c*(1.-fade*.22)+fade*.13,1.);
  if(leak>.01){vec2 q=vec2(u0.x*asp,u0.y);float a=ns(q*1.4+vec2(time*.45,time*.2))*ns(q*.8-vec2(time*.3,0.)+4.);float ed=pow(abs(v.x-.5)*2.,1.5);c+=vec3(1.,.42,.14)*smoothstep(.12,.62,a)*(.35+ed)*leak*1.3;}
  if(scan>.01){c*=1.-scan*.22*(.5+.5*sin(v.y*res.y*3.14159/max(2.,res.y/480.)));float b=fract(v.y*1.-time*.11);c+=scan*.07*smoothstep(.94,1.,b);c.r+=scan*.02;}
  if(dust>.01){float s=floor(time*12.);float x=h1(s)*1.;if(h1(s+9.)>.55)c+=dust*.35*smoothstep(.0016,0.,abs(v.x-x-.002*sin(v.y*30.)));
    vec2 q=v*vec2(asp,1)*9.;vec2 i=floor(q);float r=h2(i+s);if(r>.985)c-=dust*.7*smoothstep(.09,.05,length(fract(q)-.5+vec2(r*20.-19.8)));c*=1.-dust*.09*h1(s*3.);}
  if(vig>.001){vec2 q=(v-.5)*vec2(1.,1.);c*=1.-vig*smoothstep(.28,.85,length(q)*1.15);}
  if(grain>.001)c+=(h2(floor(v*res/max(1.,res.x/540.))+fract(time)*91.7)-.5)*grain*.3;
  if(invert>.01)c=mix(c,1.-c,invert);
  if(bars>.5&&abs(v.y-.5)>.39)c=vec3(0);
  c=clamp(c+flash,0.,1.)*(1.-black)*line;
  if(winMode>0){vec3 bg=winBg;if(winMode>=2){vec3 q=vec3(0);for(int i=0;i<12;i++){float a=float(i)*2.4,r=sqrt(float(i)/12.)*.1;q+=T(v+vec2(cos(a),sin(a))*r);}bg=mix(q/12.,winBg,winMode==3?.2:.45);}
    if(winMode==2){vec2 q=R(winTilt)*((v-win.xy)*vec2(asp,1)),b=win.zw*vec2(asp,1)*.5+vec2(.022,.043);float d=rbox(q-vec2(0,.026),b,.006);bg*=1.-.4*smoothstep(.05,0.,d);bg=mix(bg,winBg*(.97+.03*v.y),smoothstep(.0015,-.0015,d));}else bg*=1.-sh*(winMode==3?.55:.28);c=mix(bg,c,inW);}
  if(hasO>.5){vec4 q=texture(tO,v);c=c*(1.-q.a)+q.rgb;}
  o=vec4(c,1.);
}