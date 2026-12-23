#version 300 es
precision highp float;
const float ang=0.;float sq(float x){return x*x;}uniform sampler2D tx;layout(location=0)out vec4 oa;layout(location=1)out vec4 on;
const float PI=3.14159265,ST=PI*2./37.;uniform float px;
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
void main(){
vec2 p=gl_FragCoord.xy/512.-1.,q=p;float r=length(p),e=.004;
vec2 p0=p*((r<.73?r/.9125:.8+(r-.73)/1.35)/max(r,1e-4));
vec3 tex=pow(texture(tx,q/.73*.5+.5).rgb,vec3(2.2));
vec3 n=normalize(vec3((H(p0-vec2(e,0))-H(p0+vec2(e,0)))/(2.*e),(H(p0-vec2(0,e))-H(p0+vec2(0,e)))/(2.*e),1.));
vec2 w=r<.73?q:p;float a=atan(w.y,w.x);
float g=r<.41?ns(vec3(cos(a)*40.,sin(a)*40.,r*7.)):ns(vec3(cos(a)*5.,sin(a)*5.,r*55.+ns(vec3(w*9.,0))*3.));
vec3 alb=mix(vec3(.055,.008,.003),vec3(.27,.062,.016),g*g+.15*ns(vec3(w*70.,1)));
if(r<.408)alb*=mod(floor(a/(PI/4.)),2.)<.5?1.3:.65;
alb=mix(alb,tex,band(r,.42,.73));alb*=1.-.4*band(r,.42,.555);
float tm=1.-smoothstep(-px,px,min(arms(q),r-.09));
float bm=max(band(r,.73,.745),max(band(r,.548,.562),band(r,.408,.422)));
bm=max(bm,band(r,.422,.548)*(1.-smoothstep(.003,.007,fret(q))));
bm=max(bm,smoothstep(0.,.18,dia(p))*step(.745,r)*step(r,.86));
oa=vec4(sqrt(alb),max(bm,tm));on=vec4(n.xy*.5+.5,0,1);}
