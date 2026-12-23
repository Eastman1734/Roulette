#version 300 es
precision highp float;
uniform float ang,hr,bz;uniform vec2 tilt,bp;uniform sampler2D sa,sn;out vec4 o;
uniform int ss;
float sq(float x){return x*x;}
float hs(vec3 p){return fract(sin(dot(p,vec3(127.1,311.7,74.7)))*43758.5453);}
vec2 rot(vec2 p){float c=cos(ang),s=sin(ang);return vec2(c*p.x+s*p.y,-s*p.x+c*p.y);}
float seg(vec2 p,vec2 b){float t=clamp(dot(p,b)/dot(b,b),0.,1.);return length(p-b*t);}
float arms(vec2 q){vec2 a=abs(q);if(a.y>a.x)a=a.yx;return min(seg(a,vec2(.23,0))-.015,length(a-vec2(.24,0))-.033);}
vec2 D(vec2 p){float r=length(p);float m=r<.8?r*.9125:.73+(r-.8)*1.35;return p*(m/max(r,1e-4));}
vec3 env(vec3 R){R=normalize(R+vec3(tilt*.8,0));
vec3 c=mix(vec3(.03,.018,.012),vec3(.3,.23,.17),smoothstep(-.7,.9,R.y));
c+=vec3(2.8,2.3,1.7)*pow(max(dot(R,normalize(vec3(-.45,.55,.7))),0.),30.);
c+=vec3(.7,.85,1.2)*pow(max(dot(R,normalize(vec3(.65,-.25,.72))),0.),60.);
return c+vec3(.5,.36,.22)*exp(-90.*sq(R.z-.45));}
vec3 shade(vec2 f){
vec2 p0=f/hr-1.,p=D(p0);float r=length(p);
vec2 w=r<.73?rot(p):p,uv=w*.5+.5;float lod=max(0.,log2(1024.*(r<.73?.9125:1.35)/(2.*hr*float(ss)))-(ss>1?.3:1.1));
vec4 A=textureLod(sa,uv,lod);vec3 alb=A.rgb*A.rgb;float m=A.a;
vec2 nn=textureLod(sn,uv,lod).xy*2.-1.;
if(r<.73){float c=cos(ang),s=sin(ang);nn=vec2(c*nn.x-s*nn.y,s*nn.x+c*nn.y);}
vec3 n=vec3(nn,sqrt(max(0.,1.-dot(nn,nn))));
vec3 R=vec3(2.*n.z*n.xy,2.*n.z*n.z-1.);
vec3 L=normalize(vec3(vec2(-.5,.6)+tilt,.7));
vec3 en=env(R);
float dif=max(dot(n,L),0.),sp=pow(max(dot(normalize(R),L),0.),45.);
vec3 col=alb*(.35+.95*dif)+en*.06+sp*vec3(.5,.45,.38);
vec2 sh=p-vec2(-.45,.5)-tilt;col+=vec3(.075,.055,.038)*exp(-7.*dot(sh,sh));
vec3 brass=en*vec3(1.,.69,.29)*1.35+vec3(.2,.12,.03)*dif+sp*vec3(1.,.8,.45);
col=mix(col,en*vec3(1.,.69,.29)*1.35+vec3(.2,.12,.03)*dif+sp*vec3(1.,.8,.45),m);
col*=1.-.45*exp(-sq((r-.94)/.015));col*=1.-.6*exp(-sq((r-.752)/.007));
vec2 s=p+L.xy*.045;
col*=1.-.55*(1.-smoothstep(-.012,.018,min(arms(rot(s)),length(s)-.09)))*(1.-m)*step(r,.41);
col*=1.-.65*(1.-smoothstep(.012,.055,length(p0-bp-vec2(.015,-.018)*(1.+bz*14.))));
vec2 d=(p0-bp)/(.032*(1.+bz*2.5));float l=length(d);
if(l<1.15){vec3 bn=normalize(vec3(d,sqrt(max(0.,1.-l*l))));vec3 bR=vec3(2.*bn.z*bn.xy,2.*bn.z*bn.z-1.);
vec3 bc=vec3(.78,.7,.52)*(.18+.8*max(dot(bn,L),0.))+env(bR)*.22+pow(max(dot(bR,L),0.),35.)*1.2;
col=mix(col,bc,1.-smoothstep(.9,1.1,l));}
col*=1.-smoothstep(1.-1./hr,1.,r);col=col/(1.+col*.25);
return pow(col,vec3(1./2.2));}
// ss x ss samples per pixel: keeps thin brass crisp without crawling.
void main(){vec3 c=vec3(0);
for(int i=0;i<ss;i++)for(int j=0;j<ss;j++)c+=shade(gl_FragCoord.xy+(vec2(i,j)+.5)/float(ss)-.5);
o=vec4(c/float(ss*ss)+(hs(vec3(gl_FragCoord.xy,0))-.5)/255.,1);}
