#version 150
uniform vec4 u_Rect;
uniform float u_Radius;
uniform float u_Edge;
uniform vec4 u_Shell;
uniform float u_Circular;
uniform vec4 ColorModulator;
in vec2 guiPos;
in vec4 vertexColor;
out vec4 fragColor;
// SVG

// AtomChat CornerGeometry: reflect the two cubic halves about the diagonal.
float box(vec2 p) {
    vec2 inset = u_Rect.zw - abs(p);
    float halfSide = min(u_Rect.z, u_Rect.w);
    float reach = min(1.25*u_Radius, halfSide);
    if (max(inset.x,inset.y) >= reach || u_Radius <= 0.0) return -min(inset.x,inset.y);
    if (abs(u_Circular) > 0.5) {
        float radius = u_Radius;
        float mode = abs(u_Circular);
        if (mode >= 2.0 && p.x * u_Circular > 0.0) {
            // BubbleLayout.mode: the opposite side always keeps both round corners.
            if (mode >= 4.0) radius *= fract(mode);
            else if ((mode == 2.0) == (p.y < 0.0)) radius = 0.0;
        }
        vec2 q = radius-inset;
        return length(max(q,0.0)) + min(max(q.x,q.y),0.0) - radius;
    }
    // x(t) = Bezier(1,.727,.448,.224), y(t) = .224*t^3.
    // x is monotone. Newton's derivative is bounded away from zero throughout [0,1].
    float x = max(inset.x,inset.y)/reach;
    float t = clamp((1.0-x)/.776,0.0,1.0);
    for (int i=0; i<2; ++i) {
        float f = 1.0 + t*(-.819 + t*(-.018 + .061*t)) - x;
        t = clamp(t - f/(-.819 + t*(-.036 + .183*t)),0.0,1.0);
    }
    float slope = .672*t*t/(.819 + t*(.036 - .183*t));
    float y = .224*t*t*t + max(0.0,.224-x);
    return (reach*y-min(inset.x,inset.y))*inversesqrt(1.0+slope*slope);
}

void main() {
    vec2 p = guiPos - u_Rect.xy;
    vec4 c = vertexColor * ColorModulator;
    if (u_Radius == -1024.0) {
        // Bent return marker on a half-unit grid, independent of the desktop font.
        vec2 q = 9.0 * (1.0 + p / u_Rect.zw);
        vec2 cell = floor(q - vec2(5.0, 3.0));
        bool stem = cell.x == 0.0 && cell.y >= 0.0 && cell.y <= 8.0;
        bool bar = cell.y == 9.0 && cell.x >= 1.0 && cell.x <= 4.0;
        bool tip = abs(cell.y - 9.0) <= 2.0 && cell.x == 4.0 - abs(cell.y - 9.0);
        float px = fwidth(q.x);
        if (px > 1.0) {
            vec2 a = q - vec2(5.5, 12.5);
            float shaft = length(a - vec2(0, clamp(a.y, -9.0, 0.0)));
            float base = length(a - vec2(clamp(a.x, 0.0, 4.0), 0));
            vec2 b = vec2(4.0-a.x, abs(a.y));
            float head = length(b - vec2(clamp((b.x+b.y)*0.5, 0.0, 2.0)));
            c.a *= 1.0 - smoothstep(0.0, px, min(min(shaft,base),head));
        } else if (!(stem || bar || tip)) discard;
    } else if (u_Radius < 0.0) {
        ivec2 span = icons[int(-u_Radius)-1];
        vec2 uv = 12.0 + 12.0 * p / u_Rect.zw;
        float d = 1000.0;
        for (int i=span.x; i<span.y; ++i) {
            vec2 v = paths[i].zw - paths[i].xy;
            vec2 a = uv - paths[i].xy;
            vec2 delta = a - v * clamp(dot(a,v)/max(dot(v,v),0.00001),0.0,1.0);
            d = min(d, dot(delta,delta));
        }
        float aa = max(0.01,0.55*fwidth(uv.x));
        c.a *= 1.0-smoothstep(0.76-aa,0.76+aa,sqrt(d));
    } else {
        float d = box(p);
        float px = max(fwidth(p.y),0.001);
        float coverage = u_Radius == 0.0 ? 1.0 : 1.0-smoothstep(-0.5*px,0.5*px,d);
        // A single physical pixel inside the control. Messages are flat.
        if (u_Edge > 0.5) {
            vec2 shift = vec2(0.0, px);
            float top = smoothstep(-0.5*px,0.5*px,box(p-shift));
            float bottom = smoothstep(-0.5*px,0.5*px,box(p+shift));
            c.rgb = mix(c.rgb,vec3(1),0.035*top)*(1.0-0.09*bottom);
        }
        // Composite both sides of the same boundary before blending with the world.
        float inside = coverage * c.a;
        float outside = (1.0 - coverage) * u_Shell.a;
        c.a = inside + outside;
        if (outside > 0.0) c.rgb = (inside * c.rgb + outside * u_Shell.rgb) / c.a;
    }
    if (c.a < 0.002) discard;
    fragColor = c;
}