/*
 * hiromagic - a Minecraft Fabric witch-magic mod.
 * Copyright (C) 2026 HanMoShuangSheng (寒墨霜笙)
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package cn.blockforge.generated.modc6a83298.client;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/**
 * 本模组自己的渲染管线 / 渲染层。
 *
 * 1.21.8 把"深度测试 / 写深度 / 混合"全部收进了 RenderPipeline，
 * 想做「穿墙可见的半透明面」这类效果，
 * 必须自己注册管线（register 是私有的，工程里用 access widener 打开）。
 *
 * 注意：管线必须在第一次着色器编译（进世界）之前注册，所以全部放在
 * 静态字段里，由 GeneratedModClient 在初始化客户端时提前触发类加载。
 */
public final class HiromagicRenderLayers {
    private static final int BUFFER_SIZE = 1536;

    /**
     * 能力一的紫框：完全不测深度、也不写深度、半透明混合。
     * 永远画在最上层，墙挡不住它，但它也不会挡住任何东西。
     */
    public static final RenderPipeline MARKER_PIPELINE = RenderPipelines.register(
        RenderPipeline.builder()
            .withLocation(ResourceLocation.fromNamespaceAndPath("hiromagic", "pipeline/marker"))
            .withVertexShader("core/position_color")
            .withFragmentShader("core/position_color")
            .withUniform("DynamicTransforms", UniformType.UNIFORM_BUFFER)
            .withUniform("Projection", UniformType.UNIFORM_BUFFER)
            .withBlend(BlendFunction.TRANSLUCENT)
            .withCull(false)
            .withDepthWrite(false)
            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
            .withVertexFormat(DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS)
            .build());

    /**
     * 茈（原怪力能力五"兹"，现属管理员魔法一）的能量球本体：和原版"实体半透明发光"一模一样的着色器，
     * 唯一区别是打开深度写入——球就能真正挡住后面的水和生物了。
     *
     * NO_CARDINAL_LIGHTING：连"随太阳朝向变化的方向光"也不吃（原版实体顶点色会被它按法线压暗），
     * 最终颜色 = 贴图原色 × 顶点染色，分毫不差——眼球"目光"必须严格保持贴图原色。
     */
    public static final RenderPipeline ORB_PIPELINE = RenderPipelines.register(
        RenderPipeline.builder()
            .withLocation(ResourceLocation.fromNamespaceAndPath("hiromagic", "pipeline/orb"))
            .withVertexShader("core/entity")
            .withFragmentShader("core/entity")
            .withShaderDefine("EMISSIVE")
            .withShaderDefine("NO_CARDINAL_LIGHTING")
            .withShaderDefine("ALPHA_CUTOUT", 0.1f)
            .withSampler("Sampler0")
            .withSampler("Sampler1")
            .withUniform("DynamicTransforms", UniformType.UNIFORM_BUFFER)
            .withUniform("Projection", UniformType.UNIFORM_BUFFER)
            .withUniform("Fog", UniformType.UNIFORM_BUFFER)
            .withUniform("Lighting", UniformType.UNIFORM_BUFFER)
            .withBlend(BlendFunction.TRANSLUCENT)
            .withCull(false)
            .withDepthWrite(true)
            .withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
            .withVertexFormat(DefaultVertexFormat.NEW_ENTITY,
                VertexFormat.Mode.QUADS)
            .build());

    /**
     * 茈的屏幕空间引力透镜后处理管线。
     *
     * 在世界渲染完成之后，把主帧缓冲里的当前场景复制到临时纹理，再用该管线读取
     * 场景纹理、扭曲黑洞周围的真实背景，并绘制紫色黑洞本体与透镜环。管线无深度
     * 测试、使用透明混合，由渲染器按每颗黑洞分别绘制一个全屏三角形。
     *
     * 必须在首次着色器编译前注册，因此放在本类静态字段中，由 GeneratedModClient
     * 在客户端初始化时提前触发类加载。
     */
    public static final RenderPipeline CHI_LENS_POST_PIPELINE = RenderPipelines.register(
        RenderPipeline.builder()
            .withLocation(ResourceLocation.fromNamespaceAndPath("hiromagic", "pipeline/chi_lens_post"))
            .withVertexShader(ResourceLocation.fromNamespaceAndPath("hiromagic", "core/chi_lens_post"))
            .withFragmentShader(ResourceLocation.fromNamespaceAndPath("hiromagic", "core/chi_lens_post"))
            .withSampler("SceneSampler")
            .withBlend(BlendFunction.TRANSLUCENT)
            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
            .withDepthWrite(false)
            .withCull(false)
            .withVertexFormat(DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.TRIANGLES)
            .build());

    /**
     * 血色天的天穹管线。必须在客户端初始化、着色器编译之前注册；
     * 之前 BloodSkyDome 在首帧临时 build 且从未 register，RenderPass.setPipeline
     * 拿不到编译好的管线，异常又被 SkyRenderingMixin 吞掉，导致血色天实际不显示。
     */
    public static final RenderPipeline BLOOD_SKY_PIPELINE = RenderPipelines.register(
        RenderPipeline.builder()
            .withLocation(ResourceLocation.fromNamespaceAndPath("hiromagic", "pipeline/blood_sky"))
            .withVertexShader("core/position_color")
            .withFragmentShader("core/position_color")
            .withUniform("DynamicTransforms", UniformType.UNIFORM_BUFFER)
            .withUniform("Projection", UniformType.UNIFORM_BUFFER)
            .withBlend(BlendFunction.TRANSLUCENT)
            .withDepthWrite(false)
            .withCull(false)
            .withVertexFormat(DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.TRIANGLES)
            .build());

    /** 能力一：头顶紫框。 */
    public static final RenderType MARKER_QUAD = RenderType.create(
        "hiromagic_marker_quad",
        BUFFER_SIZE,
        MARKER_PIPELINE,
        RenderType.CompositeState.builder()
            .setTextureState(RenderStateShard.NO_TEXTURE)
            .setLightmapState(RenderStateShard.NO_LIGHTMAP)
            .setOverlayState(RenderStateShard.NO_OVERLAY)
            .setLayeringState(RenderStateShard.NO_LAYERING)
            .setOutputState(RenderStateShard.MAIN_TARGET)
            .createCompositeState(false)
    );

    /**
     * 茈的能量球本体层（深度写入版），按贴图缓存。
     *
     * 通用"自发光贴图面片"层（EMISSIVE：不采样光照贴图；管线无雾常量）：
     * 最终颜色 = 贴图原色 × 顶点色，不受环境光/光照贴图/维度色调影响。
     * 眼球渲染（"猩红凝视"/"目光"）也走这一层，保证"目光"永远是你贴图的本色。
     */
    public static RenderType orb(ResourceLocation texture) {
        return emissiveCutout(texture);
    }

    /** 同上，语义化别名：任何"颜色必须分毫不差"的贴图面片都用它。 */
    public static RenderType emissiveCutout(ResourceLocation texture) {
        return EMISSIVE_LAYERS.computeIfAbsent(texture, id -> RenderType.create(
            "hiromagic_orb",
            1536,
            ORB_PIPELINE,
            RenderType.CompositeState.builder()
                .setTextureState(new RenderStateShard.TextureStateShard(id, false))
                // 照抄原版 entity_translucent_emissive：只有 texture + overlay 阶段，不带 lightmap
                .setOverlayState(RenderStateShard.OVERLAY)
                .setLayeringState(RenderStateShard.VIEW_OFFSET_Z_LAYERING)
                .setOutputState(RenderStateShard.MAIN_TARGET)
                .createCompositeState(false)
        ));
    }

    /**
     * 眼球贴图层。
     *
     * 眼眶和瞳孔都是带透明边缘的原画贴图，使用原版实体半透明层，并让光影按普通实体材质处理
     * 正确的 alpha 混合。这里不使用 emissive，也不强制满亮，避免光影下出现
     * 明显的高亮光晕；同时保留原版实体材质路径，避免部分光影把眼睛判成透明。
     */
    public static RenderType emissiveCutoutMipped(ResourceLocation texture) {
        return EMISSIVE_MIP_LAYERS.computeIfAbsent(texture,
            RenderType::entityTranslucent);
    }

    private static final java.util.Map<ResourceLocation, RenderType> EMISSIVE_LAYERS =
        new java.util.HashMap<>();

    private static final java.util.Map<ResourceLocation, RenderType> EMISSIVE_MIP_LAYERS =
        new java.util.HashMap<>();

    private HiromagicRenderLayers() {
    }
}
