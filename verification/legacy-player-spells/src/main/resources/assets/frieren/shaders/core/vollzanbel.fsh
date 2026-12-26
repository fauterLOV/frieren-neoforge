#version 150
in vec2 stroke;
in float radius;
flat in int layer;
flat in float age;
flat in float seed;
in float energy;
in vec3 viewPosition;
out vec4 fragColor;

const vec3 PEARL = vec3(246, 251, 255) / 255.0;
const vec3 GOLD = vec3(215, 181, 108) / 255.0;
const vec3 INK = vec3(54, 57, 76) / 255.0;
const float TAU = 6.2831853;

float fillShape(float d) {
    float aa = max(0.001, 0.55 * fwidth(d));
    return 1.0 - smoothstep(-aa, aa, d);
}

void paint(vec3 pigment, float coverage, vec3 light) {
    fragColor = vec4(pigment * coverage, coverage) * energy;
}

// Advected coherent detail follows the swept mesh rather than the screen.
// Like the addon's plume, the finest edge grains track pixel footprint.
float hash(vec2 p) { return fract(sin(dot(p, vec2(127.1,311.7))) * 43758.5453); }
float noise(vec2 p) {
    vec2 i=floor(p), f=fract(p); f=f*f*(3.0-2.0*f);
    return mix(mix(hash(i),hash(i+vec2(1,0)),f.x),
               mix(hash(i+vec2(0,1)),hash(i+vec2(1,1)),f.x),f.y);
}
float flowNoise(float x, float angle) {
    vec2 p=vec2(x*12.0-age*0.31+seed*19.0,angle*3.0);
    return noise(p)*0.65 + noise(p*2.03)*0.25 + noise(p*4.11)*0.10;
}

const vec3 WINE = vec3(0.22, 0.014, 0.045);
const vec3 RED = vec3(0.78, 0.035, 0.065);
const vec3 ROSE = vec3(1.0, 0.19, 0.12);
const vec3 HEAT = vec3(1.0, 0.54, 0.23);

void flameVolume(float x, float angle) {
    float a=angle*TAU;
    float flow=flowNoise(x, sin(a)*0.5+0.5);
    float folded=sin(a*3.0+x*26.0-age*0.66+flow*5.0);
    float seam=pow(max(0.0,sin(a*2.0+x*18.0-age*0.83+flow*4.0)),7.0);
    vec3 normal=normalize(cross(dFdx(viewPosition),dFdy(viewPosition)));
    float facing=abs(dot(normal,normalize(-viewPosition)));
    float silhouette=1.0-smoothstep(0.18,0.52,facing);
    vec3 face=mix(WINE,RED,smoothstep(0.18,0.80,flow));
    face=mix(face,ROSE,smoothstep(0.12,0.85,folded)*0.65);
    face=mix(face,HEAT,seam*0.85);
    face=mix(face,PEARL,pow(seam,4.0)*0.25);
    face=mix(face,INK,silhouette*0.82);
    vec2 cell=max(fwidth(stroke)*1.35,vec2(0.001));
    float grain=step(0.68,hash(floor(stroke/cell)+floor(age*0.35)));
    float torn=smoothstep(0.04,0.25,flow+0.16*grain);
    float ends=smoothstep(0.0,0.045,x)*(1.0-smoothstep(0.86,1.0,x));
    paint(face,ends*torn*(0.88+0.12*seam),vec3(0));
}

void ashVolume(float x,float angle) {
    float flow=flowNoise(x,sin(angle*TAU)*0.5+0.5);
    vec3 c=mix(INK,WINE,flow*0.7);
    float edge=pow(max(0.0,sin(angle*TAU*2.0+x*14.0-age*0.4)),12.0);
    c=mix(c,RED,edge*0.48*(1.0-x));
    paint(c,smoothstep(0.0,0.13,x)*(1.0-smoothstep(0.55,1.0,x))*0.66,vec3(0));
}

// Ignition: a hot seed and three sweeping hooks inside a split gold rim.
void ignition(vec2 p) {
    float r = length(p);
    float a = atan(p.y, p.x + 0.00001) - 0.23 * age;
    float spin = sin(3.0 * a - 4.0 * r);
    float hook = fillShape(r - 0.54 - 0.19 * spin);
    float eye = fillShape(r - 0.29 - 0.035 * spin);
    float segment = smoothstep(-0.66, -0.48, cos(a * 3.0));
    float rim = fillShape(abs(r - 0.81) - 0.036) * segment;
    float trim = fillShape(abs(r - 0.81) - 0.017) * segment;
    vec3 face = mix(INK, RED, fillShape(r - 0.47 - 0.19 * spin));
    face = mix(face, HEAT, fillShape(r - 0.35 - 0.14 * spin));
    face = mix(face, HEAT, eye*0.80);
    face = mix(face, mix(INK, GOLD, trim), rim);
    paint(face, max(hook, rim), RED * exp(-4.5 * r*r) * 0.52);
}

// A ribbon has a scalloped outer edge, a dark fold and a hot split centre.
// Its animation travels towards the tip; no random samples per frame.
void torrent(float x, float y) {
    float s = seed * TAU;
    float flow = 16.0*x - age*0.88 + s;
    float swell = sin(flow + 1.45*sin(flow*0.57 + s));
    float fold = 0.14 * sin(flow * 0.68 + s) + 0.055 * sin(flow*1.73);
    float tip = 1.0 - smoothstep(0.65, 1.0, x);
    float w = (0.54 + 0.122*swell + 0.076*sin(2.3*flow)) * tip;
    // Split off small, wind-swept tongues as the front unfurls.
    float lash = smoothstep(0.38, 0.85, x);
    float d = abs(y - fold + lash*0.09*sin(3.3*flow + y*4.6));
    float body = fillShape(d - w);
    float flame = fillShape(d - w*0.87);
    float vein = abs(y - fold*1.42 + 0.095*sin(2.0*flow + y*4.0));
    float core = fillShape(vein - w*(0.26 + 0.13*sin(flow - 1.0)));
    float slit = fillShape(abs(y + 0.24*w - fold) - 0.10*w) * smoothstep(0.1, 0.7, swell);
    vec3 face = mix(INK, mix(WINE, RED, 0.56 + 0.44*sin(1.5*flow + 4.0*y)), flame);
    face = mix(face, ROSE, fillShape(d - w*(0.52 + 0.16*swell)));
    face = mix(face, HEAT, core*0.72);
    face = mix(face, INK, slit);
    float mask = smoothstep(0.0, 0.055, x) * (1.0 - smoothstep(0.96, 1.0, x));
    float halo = exp(-y*y*4.6) * (1.0 - body) * 0.33 * tip;
    float ember = abs(y - fold*0.54 - 0.57*sin(flow*0.39 + s));
    float barb = fillShape(ember - 0.095 * max(0.0, sin(flow*0.78 + s))) * lash;
    barb *= smoothstep(0.03, 0.38, sin(flow*0.78 + s)) * (1.0 - body);
    face = mix(face, mix(RED, HEAT, fillShape(ember-0.034)), barb);
    // Broken plume has clear negative space instead of a translucent rectangular slab.
    float tear=smoothstep(0.18,0.48,noise(vec2(x*31.0-age*0.38,y*4.0+seed*7.0)));
    paint(face, max(body, barb)*mask*tear, vec3(0));
}

// A crown of separate pointed lobes at the resolved hit, not a repeated fire tile.
void blossom(vec2 p) {
    float a = atan(p.y, p.x + 0.00001) + seed*TAU;
    float r = length(p);
    float petal = pow(0.5 + 0.5*cos(6.0*a + 4.3*r - age*0.28), 4.0);
    float d = r - (0.38 + 0.11*sin(3.0*a) + 0.42*petal);
    vec3 c = mix(INK, RED, fillShape(d + 0.044));
    c = mix(c, ROSE, fillShape(d + 0.13));
    c = mix(c, HEAT, fillShape(r - 0.09 - 0.10*petal));
    paint(c, fillShape(d), RED * exp(-5.5*r*r) * 0.45);
}

void main() {
    if (layer == 5 || layer == 6) {
        bool volume=stroke.y>=1.9;
        float y=volume ? 0.0 : stroke.y/max(radius,0.00001);
        float halo;
        if(layer==6) {
            vec2 q=vec2(stroke.x*2.0-1.0,y);
            halo=exp(-dot(q,q)*5.6);
        } else {
            halo=exp(-y*y*5.2)*smoothstep(0.0,0.06,stroke.x)
                 *(1.0-smoothstep(0.70,1.0,stroke.x));
            if(volume) halo*=0.32+0.30*flowNoise(stroke.x,stroke.y-2.0);
        }
        vec3 light=mix(RED,HEAT,halo*0.45)*halo;
        fragColor=vec4(light,energy);
        return;
    }
    if (stroke.y>=1.9) {
        if(layer==4) ashVolume(stroke.x,stroke.y-2.0);
        else flameVolume(stroke.x,stroke.y-2.0);
        if(fragColor.a<0.003) discard;
        return;
    }
    vec2 p = vec2(stroke.x*2.0 - 1.0, stroke.y / max(radius, 0.00001));
    if (layer == 0) {
        ignition(p);
    } else if (layer == 1 || layer == 7) {
        torrent(stroke.x, p.y);
    } else if (layer == 2) {
        float d = abs(p.y) + abs(p.x);
        paint(mix(PEARL, GOLD, smoothstep(0.25, 0.92, d)), fillShape(d-0.89), RED*max(0.0, 1.0-d)*0.45);
    } else if (layer == 3) {
        blossom(p);
    } else {
        float d = length(p) + 0.10*sin(p.x*7.0 + age*0.7 + seed*TAU) - 0.65;
        vec3 c = mix(INK, WINE, fillShape(d+0.10));
        c = mix(c, RED, fillShape(abs(d+0.14)-0.049));
        paint(c, fillShape(d), vec3(0.0));
    }
}
