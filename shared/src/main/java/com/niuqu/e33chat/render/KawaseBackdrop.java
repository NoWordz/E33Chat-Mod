package com.niuqu.e33chat.render;

import static org.lwjgl.opengl.GL30.*;
import org.slf4j.LoggerFactory;

/** Render-thread only. Two half-resolution targets, independent of the sliding dock width. */
public final class KawaseBackdrop {
    private KawaseBackdrop() {}
    private static final int[] textures = new int[2], targets = new int[2];
    private static int capacityW, capacityH, program, vao, step, limit;
    private static boolean failed;
    static final String VERTEX = """
        #version 150
        void main() {
            vec2 p = vec2((gl_VertexID << 1) & 2, gl_VertexID & 2);
            gl_Position = vec4(p * 2.0 - 1.0, 0.0, 1.0);
        }
        """;
    private static final String FRAGMENT = """
        #version 150
        uniform sampler2D image;
        uniform vec2 spacing, extent;
        out vec4 result;
        vec3 tap(vec2 pixel) {
            vec2 uv = clamp(pixel, vec2(0.5), extent - 0.5) / vec2(textureSize(image, 0));
            return texture(image, uv).rgb;
        }
        void main() {
            vec2 p = min(gl_FragCoord.xy, extent - 0.5);
            vec2 d = spacing * vec2(1.0, -1.0);
            vec3 sum = tap(p) + tap(p+d) + tap(p-d) + tap(p+spacing) + tap(p-spacing);
            result = vec4(sum * 0.2, 1.0);
        }
        """;

    static void attach(int program, int type, String source) {
        int shader = glCreateShader(type);
        try {
            glShaderSource(shader, source);
            glCompileShader(shader);
            if (glGetShaderi(shader, GL_COMPILE_STATUS) == 0) throw new IllegalStateException(glGetShaderInfoLog(shader));
            glAttachShader(program, shader);
        } finally { glDeleteShader(shader); }
    }

    private static void ensure(int w, int h) {
        if (program == 0) {
            program = glCreateProgram();
            attach(program, GL_VERTEX_SHADER, VERTEX);
            attach(program, GL_FRAGMENT_SHADER, FRAGMENT);
            glLinkProgram(program);
            if (glGetProgrami(program, GL_LINK_STATUS) == 0) throw new IllegalStateException(glGetProgramInfoLog(program));
            step = glGetUniformLocation(program, "spacing");
            limit = glGetUniformLocation(program, "extent");
            vao = glGenVertexArrays();
        }
        if (w == capacityW && h == capacityH) return;
        for (int i = 0; i < 2; i++) {
            if (targets[i] == 0) targets[i] = glGenFramebuffers();
            if (textures[i] == 0) textures[i] = glGenTextures();
            glBindTexture(GL_TEXTURE_2D, textures[i]);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
            glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, w, h, 0, GL_RGBA, GL_UNSIGNED_BYTE, 0L);
            glBindFramebuffer(GL_FRAMEBUFFER, targets[i]);
            glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, textures[i], 0);
            int status = glCheckFramebufferStatus(GL_FRAMEBUFFER);
            if (status != GL_FRAMEBUFFER_COMPLETE) throw new IllegalStateException("Kawase framebuffer: " + status);
        }
        capacityW = w;
        capacityH = h;
    }

    public static void reset() {
        for (int i = 0; i < 2; i++) {
            if (textures[i] != 0) glDeleteTextures(textures[i]);
            if (targets[i] != 0) glDeleteFramebuffers(targets[i]);
            textures[i] = targets[i] = 0;
        }
        if (program != 0) glDeleteProgram(program);
        if (vao != 0) glDeleteVertexArrays(vao);
        capacityW = capacityH = program = vao = 0;
        failed = false;
    }

    public static void draw(int frame, int fw, int fh, int w, int h, int strength) {
        if (failed || w <= 0 || h <= 0) return;
        int read = glGetInteger(GL_READ_FRAMEBUFFER_BINDING), draw = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
        int oldProgram = glGetInteger(GL_CURRENT_PROGRAM), oldArray = glGetInteger(GL_VERTEX_ARRAY_BINDING);
        int unit = glGetInteger(GL_ACTIVE_TEXTURE);
        int[] viewport = new int[4];
        glGetIntegerv(GL_VIEWPORT, viewport);
        boolean clip = glIsEnabled(GL_SCISSOR_TEST), blend = glIsEnabled(GL_BLEND), depth = glIsEnabled(GL_DEPTH_TEST);
        glActiveTexture(GL_TEXTURE0);
        int texture = glGetInteger(GL_TEXTURE_BINDING_2D);
        try {
            glDisable(GL_SCISSOR_TEST);
            glDisable(GL_BLEND);
            glDisable(GL_DEPTH_TEST);
            ensure((fw+1)/2, (fh+1)/2);
            int tw = (w+1)/2, th = (h+1)/2;
            glBindFramebuffer(GL_READ_FRAMEBUFFER, frame);
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER, targets[0]);
            glBlitFramebuffer(0, fh-h, w, fh, 0, 0, tw, th, GL_COLOR_BUFFER_BIT, GL_LINEAR);
            glViewport(0, 0, tw, th);
            glUseProgram(program);
            glBindVertexArray(vao);
            glUniform2f(limit, tw, th);
            for (int i = 0; i < 5; i++) {
                // Linear upsampling reads one texel past a partial panel. Repeat its edge
                // instead of sampling the previous frame when the dock slides closed.
                if (i == 4) glViewport(0, 0, Math.min(tw+1, capacityW), Math.min(th+1, capacityH));
                glBindFramebuffer(GL_DRAW_FRAMEBUFFER, targets[1-(i&1)]);
                glBindTexture(GL_TEXTURE_2D, textures[i&1]);
                float radius = (2f + 1.5f*i) * (strength / 100f);
                glUniform2f(step, radius*tw/w, radius*th/h);
                glDrawArrays(GL_TRIANGLES, 0, 3);
            }
            glBindFramebuffer(GL_READ_FRAMEBUFFER, targets[1]);
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER, frame);
            glBlitFramebuffer(0, 0, tw, th, 0, fh-h, w, fh, GL_COLOR_BUFFER_BIT, GL_LINEAR);
        } catch (RuntimeException ex) {
            reset();
            failed = true;
            LoggerFactory.getLogger("e33chat").warn("Kawase unavailable; using unblurred panels until resource reload", ex);
        } finally {
            glBindFramebuffer(GL_READ_FRAMEBUFFER, read);
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER, draw);
            glViewport(viewport[0], viewport[1], viewport[2], viewport[3]);
            glUseProgram(oldProgram);
            glBindVertexArray(oldArray);
            glBindTexture(GL_TEXTURE_2D, texture);
            glActiveTexture(unit);
            if (clip) glEnable(GL_SCISSOR_TEST);
            if (blend) glEnable(GL_BLEND);
            if (depth) glEnable(GL_DEPTH_TEST);
        }
    }
}
