package com.niuqu.e33chat.render;

import org.slf4j.LoggerFactory;
import static org.lwjgl.opengl.GL30.*;

/** Keep only the two thin backdrop strips. The message layer fades into the actual wallpaper. */
public final class ScrollEdgeFade {
    private ScrollEdgeFade() {}
    private static int program, vao, texture, origin, capacity, rows;
    private static boolean failed;
    private static final String FRAGMENT = """
        #version 150
        uniform sampler2D backdrop;
        uniform ivec4 strip;
        out vec4 result;
        void main() {
            ivec2 pos = ivec2(gl_FragCoord.xy) - strip.xy;
            int depth = strip.w > 0 ? strip.w - 1 - pos.y : pos.y;
            float visibility = smoothstep(0.0, float(abs(strip.w)), float(depth));
            result = vec4(texelFetch(backdrop, pos + ivec2(0, strip.z), 0).rgb, 1.0 - visibility);
        }
        """;

    public static void reset() {
        if (texture != 0) glDeleteTextures(texture);
        if (vao != 0) glDeleteVertexArrays(vao);
        if (program != 0) glDeleteProgram(program);
        texture = vao = program = capacity = rows = 0;
        failed = false;
    }

    private static void ensure(int width, int height) {
        if (program == 0) {
            program = glCreateProgram();
            KawaseBackdrop.attach(program, GL_VERTEX_SHADER, KawaseBackdrop.VERTEX);
            KawaseBackdrop.attach(program, GL_FRAGMENT_SHADER, FRAGMENT);
            glLinkProgram(program);
            if (glGetProgrami(program, GL_LINK_STATUS) == 0) throw new IllegalStateException(glGetProgramInfoLog(program));
            origin = glGetUniformLocation(program, "strip");
            vao = glGenVertexArrays();
            texture = glGenTextures();
        }
        glBindTexture(GL_TEXTURE_2D, texture);
        if (capacity >= width && rows >= height) return;
        capacity = Math.max(capacity, width);
        rows = Math.max(rows, height);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, capacity, rows, 0, GL_RGBA, GL_UNSIGNED_BYTE, 0L);
    }

    public record Strips(int x, int width, int top, int bottom, int upper, int lower) {
        public void restore() {
            int unit = glGetInteger(GL_ACTIVE_TEXTURE);
            glActiveTexture(GL_TEXTURE0);
            int bound = glGetInteger(GL_TEXTURE_BINDING_2D);
            int shader = glGetInteger(GL_CURRENT_PROGRAM), array = glGetInteger(GL_VERTEX_ARRAY_BINDING);
            int src = glGetInteger(GL_BLEND_SRC_RGB), dst = glGetInteger(GL_BLEND_DST_RGB);
            int srcA = glGetInteger(GL_BLEND_SRC_ALPHA), dstA = glGetInteger(GL_BLEND_DST_ALPHA);
            boolean depth = glIsEnabled(GL_DEPTH_TEST), blend = glIsEnabled(GL_BLEND);
            int[] viewport = new int[4];
            glGetIntegerv(GL_VIEWPORT, viewport);
            try {
                glDisable(GL_DEPTH_TEST);
                glEnable(GL_BLEND);
                glBlendFuncSeparate(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA, GL_ZERO, GL_ONE);
                glUseProgram(program);
                glBindVertexArray(vao);
                glBindTexture(GL_TEXTURE_2D, texture);
                if (upper > 0) paint(top - upper, 0, upper);
                if (lower > 0) paint(bottom, upper, -lower);
            } finally {
                glViewport(viewport[0], viewport[1], viewport[2], viewport[3]);
                glUseProgram(shader);
                glBindVertexArray(array);
                glBlendFuncSeparate(src, dst, srcA, dstA);
                if (!blend) glDisable(GL_BLEND);
                if (depth) glEnable(GL_DEPTH_TEST);
                glBindTexture(GL_TEXTURE_2D, bound);
                glActiveTexture(unit);
            }
        }

        private void paint(int y, int offset, int height) {
            glViewport(x, y, width, Math.abs(height));
            glUniform4i(origin, x, y, offset, height);
            glDrawArrays(GL_TRIANGLES, 0, 3);
        }
    }

    public static Strips capture(int scroll, int max, double scale) {
        if (failed || max <= 0) return null;
        int[] clip = new int[4];
        glGetIntegerv(GL_SCISSOR_BOX, clip);
        int[] viewport = new int[4];
        glGetIntegerv(GL_VIEWPORT, viewport);
        int x = Math.max(0, clip[0]), bottom = Math.max(0, clip[1]);
        int w = Math.min(viewport[2], clip[0] + clip[2]) - x;
        int top = Math.min(viewport[3], clip[1] + clip[3]);
        int upper = UiFeedback.edgeDepth(scroll, top - bottom, scale);
        int lower = UiFeedback.edgeDepth(max - scroll, top - bottom, scale);
        if (w <= 0 || upper + lower == 0) return null;
        int oldRead = glGetInteger(GL_READ_FRAMEBUFFER_BINDING);
        int bound = glGetInteger(GL_TEXTURE_BINDING_2D);
        try {
            ensure(viewport[2], upper + lower);
            glBindFramebuffer(GL_READ_FRAMEBUFFER, glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING));
            if (upper > 0) glCopyTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, x, top - upper, w, upper);
            if (lower > 0) glCopyTexSubImage2D(GL_TEXTURE_2D, 0, 0, upper, x, bottom, w, lower);
            return new Strips(x, w, top, bottom, upper, lower);
        } catch (RuntimeException ex) {
            reset();
            failed = true;
            LoggerFactory.getLogger("e33chat").warn("Using hard message clipping until resource reload", ex);
            return null;
        } finally {
            glBindFramebuffer(GL_READ_FRAMEBUFFER, oldRead);
            glBindTexture(GL_TEXTURE_2D, bound);
        }
    }
}
