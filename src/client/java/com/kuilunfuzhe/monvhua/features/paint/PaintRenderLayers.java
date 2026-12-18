package com.kuilunfuzhe.monvhua.features.paint;

import com.kuilunfuzhe.monvhua.MonvhuaMod;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.fabricmc.loader.api.FabricLoader;
import net.irisshaders.iris.api.v0.IrisApi;
import net.irisshaders.iris.api.v0.IrisProgram;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

public final class PaintRenderLayers {
    private static final ResourceLocation WHITE_TEXTURE = ResourceLocation.withDefaultNamespace("textures/block/white_concrete.png");
    private static final RenderType PAINT_OVERLAY = RenderType.entityTranslucent(WHITE_TEXTURE);

    private PaintRenderLayers() {
    }

    public static RenderType paintOverlay() {
        return PAINT_OVERLAY;
    }

    static RenderType blockPaint() {
        return BlockPaintLayer.MESH;
    }

    static RenderType blockPaint(ResourceLocation texture) {
        return RenderType.create(
                "monvhua_block_paint",
                RenderType.TRANSIENT_BUFFER_SIZE,
                false,
                true,
                BlockPaintLayer.PIPELINE,
                RenderType.CompositeState.builder()
                        .setTextureState(RenderStateShard.MultiTextureStateShard.builder().add(texture, false).build())
                        .createCompositeState(false)
        );
    }

    private static final class BlockPaintLayer {
        private static final RenderPipeline PIPELINE = RenderPipelines.register(
                RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
                        .withLocation(ResourceLocation.fromNamespaceAndPath(MonvhuaMod.MOD_ID, "pipeline/block_paint"))
                        .withVertexShader(ResourceLocation.withDefaultNamespace("core/entity"))
                        .withFragmentShader(ResourceLocation.withDefaultNamespace("core/entity"))
                        .withSampler("Sampler0")
                        .withShaderDefine("NO_CARDINAL_LIGHTING")
                        .withShaderDefine("EMISSIVE")
                        .withShaderDefine("NO_OVERLAY")
                        // Discard empty texels without losing the lowest nonzero 8-bit alpha.
                        .withShaderDefine("ALPHA_CUTOUT", 0.5F / 255.0F)
                        .withBlend(BlendFunction.TRANSLUCENT)
                        .withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
                        .withCull(false)
                        .withVertexFormat(DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS)
                        .build()
        );
        static {
            // Register once even when shaders start disabled. Iris handles live pack changes.
            if (FabricLoader.getInstance().isModLoaded("iris")) {
                IrisPaint.register(PIPELINE);
            }
        }

        private static final RenderType MESH = blockPaint(
                ResourceLocation.fromNamespaceAndPath(MonvhuaMod.MOD_ID, "textures/paint/white.png"));
    }

    // Keep optional API references out of the class loaded on a vanilla renderer.
    private static final class IrisPaint {
        private static void register(RenderPipeline pipeline) {
            IrisApi.getInstance().assignPipeline(pipeline, IrisProgram.ENTITIES_TRANSLUCENT);
        }
    }
}
