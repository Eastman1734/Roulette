#version 300 es
precision highp float;
uniform float ang,hr;float sq(float x){return x*x;}uniform vec2 tilt,bp;uniform sampler2D tx;out vec4 o;
const float PI=3.14159265,ST=PI*2./37.,px=.0055;
float hs(vec3 p){return fract(sin(dot(p,vec3(127.1,311.7,74.7)))*43758.5453);}
float ns(vec3 p){vec3 i=floor(p),f=fract(p);f=f*f*(3.-2.*f);
return mix(mix(mix(hs(i),hs(i+vec3(1,0,0)),f.x),mix(hs(i+vec3(0,1,0)),hs(i+vec3(1,1,0)),f.x),f.y),
mix(mix(hs(i+vec3(0,0,1)),hs(i+vec3(1,0,1)),f.x),mix(hs(i+vec3(0,1,1)),hs(i+vec3(1,1,1)),f.x),f.y),f.z);}
vec2 rot(vec2 p){float c=cos(ang),s=sin(ang);return vec2(c*p.x+s*p.y,-s*p.x+c*p.y);}
float seg(vec2 p,vec2 b){float t=clamp(dot(p,b)/dot(b,b),0.,1.);return length(p-b*t);}
float arms(vec2 q){vec2 a=abs(q);if(a.y>a.x)a=a.yx;return min(seg(a,vec2(.23,0))-.015,length(a-vec2(.24,0))-.033);}
float rnd(float d,float w){float x=clamp(-d/w,0.,1.);return w*sqrt(x*(2.-x));}
float dia(vec2 p){float k=floor(atan(p.y,p.x)/(PI/4.));float c=(k+.5)*PI/4.;vec2 u=vec2(cos(c),sin(c));
vec2 l=vec2(dot(p,u)-.802,dot(p,vec2(-u.y,u.x)));vec2 s=mod(k,2.)<.5?vec2(.0576,.0216):vec2(.0216,.0576);return 1.-abs(l.x)/s.x-abs(l.y)/s.y;}
float fret(vec2 q){return abs(fract(atan(q.x,q.y)/ST)-.5)*ST*length(q);}
vec2 D(vec2 p){float r=length(p);float m=r<.8?r*.9125:.73+(r-.8)*1.35;return p*(m/max(r,1e-4));}
float H(vec2 p){p=D(p);float r=length(p);
if(r>.94)return .10+.045*sin(PI*min((r-.94)/.06,1.));
if(r>.86){float t=(r-.86)/.08;return .06+.04*t*t;}
if(r>.745)return (r-.745)*.52+max(dia(p),0.)*.035;
vec2 q=rot(p);
float h=r>.56?mix(.03,0.,(r-.56)/.17):r>.42?-.02:.02+.25*(.42-r);
h+=rnd(abs(r-.7375)-.0075,.0075)+rnd(abs(r-.555)-.007,.007)+rnd(abs(r-.415)-.007,.007);
if(r>.42&&r<.555)h+=rnd(fret(q)-.005,.005)*4.;
return h+max(rnd(arms(q),.02)*2.2,rnd(r-.09,.09));}
float band(float r,float a,float b){return smoothstep(a-px,a+px,r)-smoothstep(b-px,b+px,r);}
vec3 env(vec3 R){R=normalize(R+vec3(tilt*.8,0));
vec3 c=mix(vec3(.03,.018,.012),vec3(.3,.23,.17),smoothstep(-.7,.9,R.y));
c+=vec3(2.8,2.3,1.7)*pow(max(dot(R,normalize(vec3(-.45,.55,.7))),0.),30.);
c+=vec3(.7,.85,1.2)*pow(max(dot(R,normalize(vec3(.65,-.25,.72))),0.),60.);
return c+vec3(.5,.36,.22)*exp(-90.*sq(R.z-.45));}
void main(){
vec2 p0=gl_FragCoord.xy/hr-1.,p=D(p0);float r=length(p),e=.004;vec2 q=rot(p);
vec3 tex=pow(texture(tx,q/.73*.5+.5).rgb,vec3(2.2));
vec3 n=normalize(vec3((H(p0-vec2(e,0))-H(p0+vec2(e,0)))/(2.*e),(H(p0-vec2(0,e))-H(p0+vec2(0,e)))/(2.*e),1.));
vec3 R=vec3(2.*n.z*n.xy,2.*n.z*n.z-1.);
vec3 L=normalize(vec3(vec2(-.5,.6)+tilt,.7));
vec2 w=r<.73?q:p;float a=atan(w.y,w.x);
float g=r<.41?ns(vec3(cos(a)*40.,sin(a)*40.,r*7.)):ns(vec3(cos(a)*5.,sin(a)*5.,r*55.+ns(vec3(w*9.,0))*3.));
vec3 alb=mix(vec3(.055,.008,.003),vec3(.27,.062,.016),g*g+.15*ns(vec3(w*70.,1)));
if(r<.408)alb*=mod(floor(a/(PI/4.)),2.)<.5?1.3:.65;
alb=mix(alb,tex,band(r,.42,.73));alb*=1.-.4*band(r,.42,.555);
float dif=max(dot(n,L),0.),sp=pow(max(dot(normalize(R),L),0.),45.);
vec3 col=alb*(.35+.95*dif)+env(R)*.06+sp*vec3(.5,.45,.38);
vec2 sh=p-vec2(-.45,.5)-tilt;col+=vec3(.075,.055,.038)*exp(-7.*dot(sh,sh));
vec3 brass=env(R)*vec3(1.,.69,.29)*1.35+vec3(.2,.12,.03)*dif+sp*vec3(1.,.8,.45);
float tm=1.-smoothstep(-px,px,min(arms(q),r-.09));
float bm=max(band(r,.73,.745),max(band(r,.548,.562),band(r,.408,.422)));
bm=max(bm,band(r,.422,.548)*(1.-smoothstep(.003,.007,fret(q))));
bm=max(bm,smoothstep(0.,.18,dia(p))*step(.745,r)*step(r,.86));
col=mix(col,brass,max(bm,tm));
col*=1.-.45*exp(-sq((r-.94)/.015));col*=1.-.6*exp(-sq((r-.752)/.007));
vec2 s=p+L.xy*.045;
col*=1.-.55*(1.-smoothstep(-.012,.018,min(arms(rot(s)),length(s)-.09)))*(1.-tm)*step(r,.41);
col*=1.-.65*(1.-smoothstep(.012,.055,length(p0-bp-vec2(.015,-.018))));
vec2 d=(p0-bp)/.032;float l=length(d);
if(l<1.15){vec3 bn=normalize(vec3(d,sqrt(max(0.,1.-l*l))));vec3 bR=vec3(2.*bn.z*bn.xy,2.*bn.z*bn.z-1.);
vec3 bc=vec3(.78,.7,.52)*(.18+.8*max(dot(bn,L),0.))+env(bR)*.22+pow(max(dot(bR,L),0.),35.)*1.2;
col=mix(col,bc,1.-smoothstep(.9,1.1,l));}
col*=1.-smoothstep(1.-px,1.,r);col=col/(1.+col*.25);
o=vec4(pow(col,vec3(1./2.2))+(hs(vec3(gl_FragCoord.xy,0))-.5)/255.,1);}
