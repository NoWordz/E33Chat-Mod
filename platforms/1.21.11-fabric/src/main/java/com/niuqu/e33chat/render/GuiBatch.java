package com.niuqu.e33chat.render;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.niuqu.e33chat.mixin.DrawContextAccessor;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.ScreenRect;
import net.minecraft.client.gui.render.state.SimpleGuiElementRenderState;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.texture.TextureSetup;
import org.joml.Matrix3x2f;

import java.util.function.BiConsumer;

public record GuiBatch(RenderPipeline pipeline, TextureSetup textureSetup, ScreenRect scissorArea,
                       ScreenRect bounds, Matrix3x2f pose,
                       BiConsumer<VertexConsumer, Matrix3x2f> vertices) implements SimpleGuiElementRenderState {
    @Override
    public void setupVertices(VertexConsumer output) {
        vertices.accept(output, pose);
    }

    public static void submit(DrawContext context, RenderPipeline pipeline, TextureSetup texture,
                              ScreenRect area, BiConsumer<VertexConsumer, Matrix3x2f> vertices) {
        var access = (DrawContextAccessor) context;
        var pose = new Matrix3x2f(context.getMatrices());
        var clip = access.e33chat$scissors().peekLast();
        var bounds = area.transformEachVertex(pose);
        if (clip != null) bounds = bounds.intersection(clip);
        if (bounds != null) {
            access.e33chat$state().addSimpleElement(new GuiBatch(pipeline, texture, clip, bounds, pose, vertices));
        }
    }
}
