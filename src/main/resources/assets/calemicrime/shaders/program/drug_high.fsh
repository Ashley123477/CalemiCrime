#version 150
uniform sampler2D DiffuseSampler;
uniform vec2 InSize;
uniform float Strength, Clock, Motion, Mode, Danger;
uniform float Warp, Blur, Fringe, Saturation, Exposure, Vignette, Hue;
uniform float TintR, TintG, TintB, Ghost, Grain, Speed;
in vec2 texCoord;
out vec4 fragColor;
const float PI = 3.14159265;
vec3 scene(vec2 uv) { return texture(DiffuseSampler, clamp(uv, .5 / InSize, 1.0 - .5 / InSize)).rgb; }
vec3 rainbow(float h) { return .5 + .5 * cos(6.2831853 * (h + vec3(0.0, .3333, .6667))); }
vec3 hueRotate(vec3 c, float a) {
    vec3 axis = normalize(vec3(1.0));
    return c * cos(a) + cross(axis, c) * sin(a) + axis * dot(axis, c) * (1.0 - cos(a));
}
mat2 turn(float a) { return mat2(cos(a), -sin(a), sin(a), cos(a)); }
float noise(vec2 p) { return fract(sin(dot(p, vec2(12.9898,78.233))) * 43758.5453); }
void main() {
    vec3 original = scene(texCoord);
    if (Strength <= 0.0) { fragColor = vec4(original,1); return; }
    float t = Clock * Speed * Motion;
    vec2 c = texCoord - .5;
    float aspect = InSize.x / InSize.y;
    vec2 polar = vec2(c.x * aspect,c.y);
    float r = length(c), angle = atan(polar.y,polar.x);
    float edge = smoothstep(.10,.56,r);
    vec2 px = 1.0 / InSize, uv = texCoord;
    vec3 colour;
    // Each mode has its own spatial treatment, rather than a shared blurred filter.
    if (Mode < .5) { // Taniun: phosphorescent echoes and electronic scan bands.
        uv += Motion * vec2(sin(t * 1.8 + texCoord.y * 22.0) * .002,0);
    } else if (Mode < 1.5) { // Kush: slow, soft breathing with amber highlights.
        uv += c * sin(t * .6) * Warp * 1.8 * Motion;
        uv.x += sin(texCoord.y * 6.0 + t * .45) * Warp * .35 * Motion;
    } else if (Mode < 2.5) { // LSD: melting geometry, edge kaleidoscope, prismatic fractals.
        uv += Motion * Warp * vec2(sin(texCoord.y * 18.0 + t),cos(texCoord.x * 16.0 - t * .8));
        float sector = PI / 3.0;
        float folded = abs(mod(angle + t * .09,sector * 2.0) - sector);
        vec2 kaleido = vec2(cos(folded) / aspect,sin(folded)) * length(polar);
        uv = mix(uv,.5 + kaleido,edge * .35 * Motion);
        uv = .5 + turn(sin(t * .3) * .10 * edge * Motion) * (uv - .5);
    } else if (Mode < 3.5 || Mode > 9.5) { // Mushroom: growing/shrinking surfaces; distinct mood below.
        uv += c * sin(t * .65 + r * 11.0) * .035 * Motion;
    } else if (Mode < 4.5) { // Meth: restless tunnel focus and cold peripheral streaks.
        uv = .5 + c * (1.0 + edge * .028 * sin(t * 1.8) * Motion);
        uv.x += sin(t * 4.0 + texCoord.y * 3.0) * Warp * .65 * Motion;
    } else if (Mode < 5.5) { // Biker meth: dirty signal tears, restless movement.
        float band = floor(texCoord.y * 38.0);
        uv.x += (noise(vec2(band,floor(t * 6.0))) - .5) * .013 * Motion * edge;
    } else if (Mode < 6.5) { // Ketamine: elastic radial separation and dissociation.
        uv = .5 + c * (1.0 + sin(t * .8) * .035 * Motion);
    } else if (Mode < 7.5) { // Cocaine: clear central focus with racing peripheral streaks.
        uv = .5 + c * (1.0 + edge * .015 * sin(t * 2.0) * Motion);
    } else if (Mode < 8.5) { // Heroin: slow nodding waves, sleepy golden periphery.
        uv.y += (1.0 + sin(t * .5)) * .008 * edge * Motion;
    } else { // Black tar: violent fractured vision and growing collapse as expiry approaches.
        float severity = .65 + Danger * .65;
        uv += Motion * severity * (vec2(sin(t * 19.0),cos(t * 23.0)) * .006
            + Warp * vec2(sin(texCoord.y * 27.0 + t * 2.0),cos(texCoord.x * 21.0 - t)));
        uv = .5 + turn(sin(t * 1.7) * .10 * Motion) * (uv - .5);
    }
    vec2 split = Motion * Fringe * px * (c * 2.0 + vec2(sin(t) * .5,0));
    colour = scene(uv);
    colour.r = scene(uv + split).r; colour.b = scene(uv - split).b;
    if (Blur > .01) {
        vec2 b = px * Blur * (.5 + edge * 2.5);
        vec3 halo = (scene(uv + vec2(b.x,0)) + scene(uv - vec2(b.x,0))
            + scene(uv + vec2(0,b.y)) + scene(uv - vec2(0,b.y))) * .25;
        colour = mix(colour,halo,min(.75,Blur * .16) * (Mode > 8.5 ? 1.0 : .3 + edge * .7));
    }
    if (Ghost > .01) {
        vec2 echo = Mode < .5 ? vec2(.025,0) : Mode > 5.5 && Mode < 6.5 ? c * .12 : vec2(.013,.006);
        colour = mix(colour,scene(uv + echo * Motion),Ghost * Motion);
    }
    float luma = dot(colour,vec3(.2126,.7152,.0722));
    colour = mix(vec3(luma),colour,Saturation);
    colour = hueRotate(colour,Hue * Motion * sin(t * .42 + r * 5.0));
    colour *= vec3(TintR,TintG,TintB) * Exposure;
    if (Mode < .5) {
        vec3 glow = max(scene(uv - vec2(.025,0)) - .45,0.0);
        colour += glow * vec3(.1,.45,.5) * Motion;
        colour *= 1.0 - .08 * Motion * (.5 + .5 * sin(texCoord.y * InSize.y * .8 - t));
    } else if (Mode > 1.5 && Mode < 2.5) {
        float flow = sin(polar.x * 24.0 + sin(polar.y * 17.0 + t))
            + cos(polar.y * 23.0 - sin(polar.x * 12.0 - t * .7));
        float lace = pow(.5 + .5 * sin(flow * 4.0 + r * 40.0 - t),9.0);
        vec3 prism = rainbow(angle / 6.283 + r * 2.0 + flow * .12 + t * .06);
        colour = mix(colour,colour * .45 + prism * .75,(.16 + lace * .32) * Motion);
        colour += prism * lace * edge * .22 * Motion;
    } else if (Mode > 2.5 && Mode < 3.5) {
        // Rainbows are world geometry now; only gentle sparkling perception lives in the shader.
        vec2 cells = texCoord * vec2(42,24);
        float sparkle = pow(max(0.0,sin(floor(cells.x) * 4.3 + floor(cells.y) * 7.1 + t)),16.0)
            * pow(max(0.0,1.0 - length(fract(cells) - .5) * 6.0),3.0);
        colour += rainbow(texCoord.x + t * .02) * sparkle * .4 * Motion;
    } else if (Mode > 3.5 && Mode < 4.5) {
        vec3 soft = (scene(uv+vec2(px.x,0))+scene(uv-vec2(px.x,0))+scene(uv+vec2(0,px.y))+scene(uv-vec2(0,px.y))) * .25;
        colour += (scene(uv) - soft) * 1.15;
        vec2 trail=c * .045 * edge * Motion;
        vec3 streaks=(scene(uv+trail)+scene(uv+trail*2.0)+scene(uv+trail*3.0)) / 3.0;
        colour=mix(colour,streaks,.28*edge*Motion);
        colour = (colour - .5) * 1.26 + .5;
        colour += vec3(.02,.06,.10) * edge * (.65+.35*sin(t*.8)) * Motion;
    } else if (Mode > 4.5 && Mode < 5.5) {
        float tear = smoothstep(.93,.995,noise(vec2(floor(texCoord.y * 65.0),floor(t * 4.0))));
        colour = mix(colour,vec3(.12,.17,.16),tear * .35 * Motion);
    } else if (Mode > 5.5 && Mode < 6.5) {
        vec3 distant = scene(.5 + (uv - .5) * 1.15);
        colour = mix(colour,distant,.20 * edge * Motion);
        colour += vec3(.015,.04,.075) * edge;
    } else if (Mode > 6.5 && Mode < 7.5) {
        colour = (colour - .5) * 1.18 + .5;
        float streak = pow(.5 + .5 * sin(angle * 80.0 + t * 3.0),18.0);
        colour += vec3(.13,.12,.08) * streak * edge * Motion;
    } else if (Mode > 7.5 && Mode < 8.5) {
        float lids = smoothstep(.24,.50,abs(c.y)) * (.4 + .2 * sin(t * .4));
        colour *= 1.0 - lids * Motion;
    } else if (Mode > 8.5 && Mode < 9.5) {
        float pulse = .5 + .5 * sin(t * 1.6);
        float veins = pow(.5 + .5 * sin(angle * 13.0 + sin(r * 28.0 - t)),14.0) * edge;
        colour *= 1.0 - edge * (.25 + Danger * .3) * pulse * Motion;
        colour = mix(colour,vec3(.22,.015,.025),veins * (.35 + Danger * .3) * Motion);
        colour *= 1.0 - Danger * .35;
    } else if (Mode > 9.5) {
        // Crawling shadow fingers and pairs of red eyes at the edge of a bad trip.
        float tendrils = smoothstep(.45,.95,.5 + .5 * sin(angle * 9.0 + sin(r * 18.0 - t)));
        colour *= 1.0 - tendrils * edge * .75 * Motion;
        vec2 eye = vec2(abs(c.x) - .33,c.y - .04 - sin(t * .3) * .025);
        float eyes = exp(-dot(eye * vec2(95,170),eye * vec2(95,170)));
        colour += vec3(.55,.015,.005) * eyes * Motion;
    }
    colour *= 1.0 - Vignette * smoothstep(.15,.70,r);
    colour += (noise(gl_FragCoord.xy + floor(Clock * 12.0) * Motion) - .5) * Grain * Motion;
    fragColor = vec4(mix(original,clamp(colour,0.0,1.0),clamp(Strength,0.0,1.0)),1.0);
}
