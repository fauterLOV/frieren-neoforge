#version 150
in vec2 stroke;
in float radius;
in vec3 viewPosition;
flat in int layer;
flat in float age;
flat in float seed;
in float energy;
out vec4 fragColor;

const vec3 PEARL=vec3(246,251,255)/255.0;
const vec3 GOLD=vec3(215,181,108)/255.0;
const vec3 INK=vec3(54,57,76)/255.0;
const vec3 VIOLET=vec3(0.51,0.18,0.93);
const vec3 LILAC=vec3(0.89,0.69,1.0);
const float TAU=6.2831853;
float hash(vec2 p){return fract(sin(dot(p,vec2(127.1,311.7)))*43758.5453);}
float noise(vec2 p){
    vec2 i=floor(p),f=fract(p); f=f*f*(3.0-2.0*f);
    return mix(mix(hash(i),hash(i+vec2(1,0)),f.x),
               mix(hash(i+vec2(0,1)),hash(i+vec2(1,1)),f.x),f.y);
}
float fillShape(float d){
    float aa=max(0.001,0.65*fwidth(d));
    return 1.0-smoothstep(-aa,aa,d);
}
// Pigment is premultiplied; emission is exclusive to the separate additive material.
void pigment(vec3 color,float coverage){
    float alpha=clamp(coverage*energy,0.0,1.0);
    if(alpha<0.003)discard;
    fragColor=vec4(color*alpha,alpha);
}
void light(vec3 color){
    if(max(color.r,max(color.g,color.b))*energy<0.002)discard;
    fragColor=vec4(color,energy);
}
void nucleus(vec2 p){
    float r=length(p),a=atan(p.y,p.x+0.00001)+age*0.14;
    float crack=abs(p.x+0.37*p.y-0.065*sin(p.y*15.0));
    float split=fillShape(crack-0.025-0.010*age),shell=fillShape(r-0.50);
    float boundary=abs(r-0.71-0.052*cos(a*4.0));
    float rim=fillShape(boundary-0.028)*smoothstep(-0.72,-0.50,sin(4.0*a));
    vec3 c=mix(INK,VIOLET,fillShape(r-0.43));
    c=mix(c,LILAC,fillShape(abs(r-0.36)-0.033)); c=mix(c,PEARL,split);
    c=mix(c,mix(LILAC,GOLD,0.30),rim); pigment(c,max(shell,rim));
}
void volume(){
    vec3 normal=normalize(cross(dFdx(viewPosition),dFdy(viewPosition)));
    float facing=abs(dot(normal,normalize(-viewPosition)));
    float angle=(stroke.y-2.0)*TAU;
    float flow=noise(vec2(stroke.x*91.0-age*0.67,angle*2.1+seed*13.0));
    float seam=pow(max(0.0,sin(stroke.x*73.0-angle*2.0-age*1.6+flow)),18.0);
    if(layer==7){
        float edge=1.0-smoothstep(0.28,0.76,facing);
        float grit=step(0.70,hash(floor(vec2(stroke.x,stroke.y)/max(fwidth(stroke)*1.55,vec2(0.001)))+seed));
        vec3 contour=mix(INK,VIOLET,0.72+0.20*flow);
        contour=mix(contour,LILAC,grit*edge*0.24);
        pigment(contour,edge*0.72);
        return;
    }
    vec3 c=mix(VIOLET,LILAC,0.35+0.25*facing);
    c=mix(c,PEARL,0.58*smoothstep(0.86,0.99,facing)); c=mix(c,PEARL,seam*0.10);
    if(layer==4)c=mix(LILAC,PEARL,0.42);
    pigment(c,1.0);
}
void sheath(float x,float y){
    float v=abs(y),flow=noise(vec2(x*53.0-age*0.58,y*7.0+seed*11.0));
    float d=v/(0.46+0.025*(flow-0.5));
    float outer=fillShape(d-1.08),core=fillShape(d-0.48);
    // GreatZoltraak's material separates a volume from a granular boundary.
    // Derivative-sized grains stay on that boundary rather than moving the spine.
    vec2 cellSize=max(fwidth(vec2(x,y))*1.55,vec2(0.001,0.012));
    vec2 cell=floor(vec2(x-age*0.012,y)/cellSize);
    float grain=hash(cell+seed*29.0);
    float boundary=smoothstep(0.75,0.98,d)*(1.0-smoothstep(1.03,1.24,d));
    float dust=boundary*smoothstep(0.47,0.82,grain+flow*0.21);
    float rim=exp(-pow((d-0.88)*19.0,2.0));
    vec3 c=mix(INK,VIOLET,fillShape(d-0.96));
    c=mix(c,LILAC,rim*0.55); c=mix(c,PEARL,dust*0.66);
    if(layer==2){
        c=mix(VIOLET,PEARL,fillShape(d-0.56));
        pigment(c,outer*(1.0-smoothstep(0.42,1.0,x)));
    }else{
        float subpixel=smoothstep(0.35,1.25,fwidth(y)/0.46);
        c=mix(c,PEARL,subpixel*0.45);
        pigment(c,max(outer*(1.0-core),dust*0.72));
    }
}
void strike(vec2 p){
    float r=length(p),a=atan(p.y,p.x+0.00001)+seed*TAU;
    float spike=pow(abs(cos(3.0*a)),30.0);
    float d=r-0.075-spike*(0.56+0.16*sin(a));
    float rim=fillShape(abs(r-0.40)-0.012)*smoothstep(0.15,0.36,sin(3.0*a+0.2));
    vec3 c=mix(INK,VIOLET,fillShape(d+0.015));
    c=mix(c,LILAC,fillShape(d+0.030)*0.55);
    c=mix(c,PEARL,fillShape(r-0.058));
    pigment(mix(c,LILAC,rim*0.45),max(fillShape(d)*0.72,rim*0.68));
}
void main(){
    if(stroke.y>=1.9){volume();return;}
    vec2 p=vec2(stroke.x*2.0-1.0,stroke.y/max(radius,0.00001));
    if(layer==5){
        float v=abs(p.y),travel=0.65+0.35*noise(vec2(stroke.x*43.0-age*1.2,seed*13.0));
        float halo=exp(-v*v*7.5)*(0.68+0.20*travel),thin=exp(-v*v*48.0)*0.22;
        light(VIOLET*halo+LILAC*thin);
    }else if(layer==6){
        float r=length(p),a=atan(p.y,p.x+0.00001)+seed*TAU;
        float rays=pow(abs(cos(a*3.0)),15.0)*exp(-r*8.0)*0.22;
        light(VIOLET*(exp(-r*r*5.9)*0.62+rays)+PEARL*exp(-r*r*49.0)*0.14);
    }else if(layer==0)nucleus(p);
    else if(layer==3)strike(p);
    else sheath(stroke.x,p.y);
}
