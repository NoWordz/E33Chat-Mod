#version 150
#moj_import <minecraft:projection.glsl>
#moj_import <minecraft:dynamictransforms.glsl>

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;
in vec3 Normal;

flat out vec4 u_Rect;
flat out float u_Radius;
flat out float u_Edge;
flat out vec4 u_Shell;
flat out float u_Circular;
out vec2 guiPos;
out vec4 vertexColor;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    u_Rect = vec4(0.0, 0.0, vec2(UV1) / 32.0);
    u_Radius = float(UV2.x) / 16.0;
    u_Edge = float(UV2.y & 1);
    u_Circular = float(UV2.y >> 1) / 16.0;
    ivec2 shell = ivec2(UV0);
    u_Shell = vec4(shell.y & 255, shell.x >> 8, shell.x & 255, shell.y >> 8) / 255.0;
    guiPos = Normal.xy * u_Rect.zw;
    vertexColor = Color;
}
