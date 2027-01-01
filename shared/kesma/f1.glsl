#version 300 es
precision highp float;precision highp int;
in vec2 v;out vec4 o;uniform vec2 res;
float h1(float n){return fract(sin(n*127.1)*43758.5453);}
float h2(vec2 p){return fract(sin(dot(p,vec2(127.1,311.7)))*43758.5453);}
float ns(vec2 p){vec2 i=floor(p),f=fract(p);f=f*f*(3.-2.*f);return mix(mix(h2(i),h2(i+vec2(1,0)),f.x),mix(h2(i+vec2(0,1)),h2(i+vec2(1,1)),f.x),f.y);}
mat2 R(float a){float c=cos(a),s=sin(a);return mat2(c,-s,s,c);}
vec2 mr(vec2 s){return 1.-abs(1.-mod(s,2.));}

uniform sampler2D tA,tB;uniform vec2 sA,sB;uniform vec4 xA,xB,fA,fB,mA,mB;uniform vec2 oA,oB;uniform vec3 bgc;uniform int tr;uniform float pr;
vec4 tx(bool b,vec2 u,float l){vec4 m=b?mB:mA;u=vec2(dot(m.xy,u),dot(m.zw,u))+(b?oB:oA);return b?textureLod(tB,u,l):textureLod(tA,u,l);}
vec3 S(bool b,vec2 uv){ // clip A or B at a screen position
  vec2 s=b?sB:sA;vec4 x=b?xB:xA,f=b?fB:fA;
  vec2 p=(uv-.5-x.zw)*res;p=R(x.y)*p;
  float k=max(res.x/s.x,res.y/s.y),z=max(x.x,1.);
  if(f.w>.5){
    float kk=min(res.x/s.x,res.y/s.y);vec2 q=p/(s*kk*x.x);
    if(abs(q.x)<=.5&&abs(q.y)<=.5)return tx(b,vec2(q.x*f.z,q.y)+.5,0.).rgb;
    if(f.w>1.5)return bgc;
    vec3 c=vec3(0);vec2 w=p/(s*k*1.25);float lod=max(0.,log2(min(s.x,s.y)/16.));
    for(int i=0;i<8;i++){float a=float(i)*2.4,r=sqrt(float(i)/8.)*.08;c+=tx(b,mr(w+.5+vec2(cos(a),sin(a))*r),lod).rgb;}
    return c/8.*.6;
  }
  vec2 room=max(vec2(0),.5-res/(2.*s*k*z)),c=.5+clamp(f.xy-.5,-room,room),q=p/(s*k*x.x);
  return tx(b,mr(c+vec2(q.x*f.z,q.y)),0.).rgb;
}
void main(){
  vec2 u=v;
#ifndef TRANS
  o=vec4(S(false,u),1.);
#else
  float p=pr,e=p*p*(3.-2.*p),e4=p<.5?8.*p*p*p*p:1.-8.*pow(1.-p,4.),asp=res.x/res.y,hump=1.-abs(2.*p-1.);vec3 c=vec3(0);bool late=p>=.5;
  if(tr>=4&&tr<=8){ // moves with motion blur
    float s=tr==6?1.:-1.;vec2 d=tr==4?vec2(1,0):vec2(0,1);
    for(int i=0;i<9;i++){float j=float(i)/8.-.5;vec2 w;bool b=late;
      if(tr<=5){float q=clamp(e4+j*hump*.16,0.,1.);w=u+d*q;b=dot(w,d)>1.;if(b)w-=d;}
      else if(tr<=7){float z=(late?1.+s*(1.-e4)*.7:1.-s*e4*.7)+j*hump*.22;w=.5+(u-.5)*z;}
      else{float a=(late?-(1.-e4):e4)*2.6+j*hump*.35;w=R(a)*((u-.5)*vec2(asp,1))*(1.-.25*hump);w=w/vec2(asp,1)+.5;}
      c+=S(b,w);}
    c/=9.;
  }else if(tr==2)c=S(late,u)+pow(hump,1.5)*.8;
  else if(tr==3)c=S(late,u)*pow(1.-hump,.8);
  else if(tr==11){float n=floor(u.x*6.),q=clamp(e4*1.6-n*.1,0.,1.),dr=mod(n,2.)<1.?1.:-1.;vec2 w=u+vec2(0,dr*q);bool b=w.y>1.||w.y<0.;c=S(b,b?w-vec2(0,dr):w);}
  else if(tr==16){vec2 w=u+vec2(e4,0);bool b=w.x>1.;c=S(b,b?w-vec2(1,0):w);}
  else if(tr==17||tr==18){bool h=tr==17;float k=h?u.x:u.y,q=e4*.52,g=abs(k-.5);bool b=g<q;vec2 w=u;if(!b){float sg=k<.5?1.:-1.;if(h)w.x+=sg*q;else w.y+=sg*q;}c=S(b,b?.5+(u-.5)*(1.15-.15*e):w)*(b?1.-.5*(1.-e):1.);}
  else if(tr==22){float k=max(.001,abs(cos(p*3.14159)));vec2 w=vec2((u.x-.5)/k+.5,(u.y-.5)*(1.+.25*hump*(u.x-.5)/k)+.5);c=(w.x<0.||w.x>1.)?vec3(.03,.01,.02):S(late,w)*(1.-.4*hump);}
  else if(tr==25){float y=1.-e4;bool b=u.y>y;c=b?S(true,vec2(u.x,u.y-y)):S(false,vec2(u.x,u.y+e4*.25))*(1.-.5*e4)*(1.-.4*smoothstep(.12,0.,y-u.y)*step(.001,p));}
  else if(tr==26){for(int i=0;i<12;i++){float a=float(i)*2.4,q=sqrt(float(i)/12.)*.07*hump;vec2 w=u+vec2(cos(a),sin(a)*asp)*q;c+=mix(S(false,w),S(true,w),e);}c/=12.;}
  else if(tr>=33&&tr<=35){vec2 d=tr==33?vec2(-1,0):tr==34?vec2(0,1):vec2(0,-1),w=u+d*e;bool b=dot(w-.5,d)>.5;c=S(b,b?w-d:w);}
  else if(tr==41){float k=max(.001,1.-e);vec2 w=vec2((u.x-.5)/k+.5,u.y);c=w.x<0.||w.x>1.?S(true,u):S(false,w);}
  else if(tr==42){float k=abs(p*2.-1.)*.5;c=abs(u.x-.5)<=k&&abs(u.y-.5)<=k?S(late,u):vec3(0);}
  else if(tr==20){vec2 d=(u-.5)*vec2(asp,1);float l=length(d);vec2 w=u+d/max(l,.001)*sin(l*34.-p*16.)*.035*hump;c=mix(S(false,w),S(true,w),e);}
  else if(tr==13){float n=mix(res.x/2.,14.,sqrt(hump));vec2 g=vec2(n,n/asp);c=S(late,(floor(u*g)+.5)/g);}
  else if(tr==12){vec2 g=floor(u*vec2(7,18));float r=h2(g+floor(p*8.));vec2 w=u+vec2((r-.5)*.25*hump*step(.45,r),0),s=vec2(.03*hump,0);bool b=h2(g*1.7)<p;c=vec3(S(b,w+s).r,S(b,w).g,S(b,w-s).b);}
  else{ // masks: m is how much of B shows
    float m=e;vec3 add=vec3(0);
    if(tr==9){float d=length((u-.5)*vec2(asp,1)),r=e*1.15*length(vec2(asp,1))*.5;m=smoothstep(r,r-.015,d);add=vec3(smoothstep(.02,0.,abs(d-r))*(1.-p)*.8);}
    if(tr==10){float d=(u.x+u.y*.6)/1.6;m=smoothstep(0.,1.,clamp((e*1.25-d)/.2,0.,1.));}
    if(tr==14){float n=ns(u*vec2(5.*asp,5.))*.6+ns(u*vec2(14.*asp,14.))*.3+(1.-u.y)*.25,q=e*1.35-n;m=smoothstep(0.,.03,q);add=vec3(1.,.45,.12)*smoothstep(.12,0.,abs(q-.015))*1.4*smoothstep(0.,.08,hump);}
    if(tr==15){vec2 q=(u-vec2(.5,.47))*vec2(asp,1)/(e*e*2.6+.0001);q.y=-q.y*1.1+.12;float a=dot(q,q)-.1;m=smoothstep(.0002,-.0002,a*a*a-q.x*q.x*q.y*q.y*q.y);}
    if(tr==19){vec2 d=(u-.5)*vec2(asp,1);float a=atan(d.x,-d.y)/6.28318;a=a<0.?a+1.:a;m=smoothstep(a,a+.012,e*1.02);}
    if(tr==21){vec2 d=(u-.5)*vec2(asp,1);float a=atan(d.x,-d.y),q=cos(floor(.5+a/1.25664)*1.25664-a)*length(d);float R1=e*e*1.5;float z=mix(q,length(d)*.55,.35);m=smoothstep(R1,R1-.012,z);add=vec3(1.,.9,.5)*smoothstep(.02,0.,abs(z-R1))*(1.-p);}
    if(tr==23){vec2 g=floor(u*vec2(6,10));float q=h2(g);m=smoothstep(q*.8,q*.8+.2,p);}
    if(tr==24){vec2 g=fract(u*vec2(6.*asp,6.))-.5;float q=(abs(g.x)+abs(g.y)),w=clamp(e*2.-u.y,0.,1.);m=smoothstep(w*1.05,w*1.05-.06,q);}
    if(tr==30)m=step(abs(u.x-.5),e*.5);
    if(tr==31)m=step(1.-e,u.y);
    if(tr==32){float n=floor(u.x*10.);m=step(1.-clamp(p*1.6-(9.-n)*.06,0.,1.),fract(u.x*10.));}
    if(tr==36)m=step(1.-e,u.x);
    if(tr==37)m=step(u.x,e);
    if(tr==38)m=smoothstep(1.-e*1.3,1.3-e*1.3,u.x);
    if(tr==39)m=smoothstep(1.-e*1.3,1.3-e*1.3,1.-u.x);
    if(tr==40){float d=length((u-.5)*vec2(asp,1)),r=(1.-e)*.5*length(vec2(asp,1));m=smoothstep(r,r+.01,d);}
    c=mix(S(false,u),S(true,u),m)+add;
  }
  o=vec4(clamp(c,0.,1.),1.);
#endif
}