package com.kuilunfuzhe.monvhua.renderer.body.special;

import com.kuilunfuzhe.monvhua.model.CombinedBodyModelData;
import com.kuilunfuzhe.monvhua.model.ModModelLayers;
import com.kuilunfuzhe.monvhua.model.TorsoBendFollower;
import com.kuilunfuzhe.monvhua.features.paint.ModelPaintData;
import com.kuilunfuzhe.monvhua.features.paint.PaintRenderLayers;
import com.kuilunfuzhe.monvhua.features.paint.SkinTexturePixels;
import com.kuilunfuzhe.monvhua.renderer.body.SkinOuterLayerVoxelRenderer;
import com.kuilunfuzhe.monvhua.features.bodypose.render.skeletal.BodyPoseSkeletalPreviewRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.mojang.serialization.MapCodec;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;

/**
 * 全身组合特殊模型渲染器，使用PlayerEntityModel一次性渲染完整的玩家身体模型。
 * 支持标准（default）和纤细（slim）两种身材，通过Data中的armModel字段切换。
 *
 * <h3>渲染流程</h3>
 * <ol>
 *   <li>保存6个outer层（hat/jacket/leftSleeve/rightSleeve/leftPants/rightPants）的可见性</li>
 *   <li>全部隐藏后先渲染身体本体</li>
 *   <li>恢复外层可见性</li>
 *   <li>逐个渲染voxel外层（先尝试体素渲染，失败回退标准渲染）</li>
 * </ol>
 */
public class CombinedBodySpecialModelRenderer extends BodyPartSpecialModelRenderer {
    private static final float PAINT_SURFACE_OFFSET = 0.002F;
    private static final float OUTER_LAYER_PAINT_OFFSET = 0.5F / 16.0F + PAINT_SURFACE_OFFSET;
    private final PlayerModel model;
    private final PlayerModel slimModel;

    public CombinedBodySpecialModelRenderer(EntityModelSet entityModels) {
        super(entityModels);
        this.model = new PlayerModel(entityModels.bakeLayer(ModModelLayers.COMBINED_BODY), false);
        this.slimModel = new PlayerModel(entityModels.bakeLayer(ModModelLayers.COMBINED_BODY_SLIM), true);
    }

    /** Shared scene entry: callers supply the scene root, without item/GUI transforms. */
    public void renderEvidence(PoseStack matrices, MultiBufferSource consumers, Data data) {
        renderModel(matrices, consumers, data.layer(), 15728880, OverlayTexture.NO_OVERLAY, data);
    }

    /** Client-only rigid preview. The caller owns this renderer instance; old pose/NBT paths are untouched. */
    public void renderPhysicsPreview(PoseStack matrices, MultiBufferSource consumers, Data data,
                                     Map<String, Matrix4f> transforms) {
        renderRigid(matrices,consumers,data,transforms,15728880,OverlayTexture.NO_OVERLAY);
    }

    private void renderRigid(PoseStack matrices, MultiBufferSource consumers, Data data,
                             Map<String,Matrix4f> transforms,int light,int overlay) {
        boolean slim="slim".equals(data.armModel());
        PlayerModel active=slim?slimModel:model;
        resetModel(active); applyPoseData(active,new CompoundTag());
        Map<String,ModelPart> parts=Map.of("head",active.head,"torso",active.body,"left_arm",active.leftArm,
                "right_arm",active.rightArm,"left_leg",active.leftLeg,"right_leg",active.rightLeg);
        OuterVisibility visibility=outerVisibility(active);
        for(String id:transforms.keySet()) {
            ModelPart part=parts.get(id);
            Matrix4f transform=transforms.get(id);
            if(part==null||transform==null)continue;
            matrices.pushPose();
            try {
                matrices.mulPose(transform);
                matrices.last().normal().mul(new org.joml.Matrix3f(transform).invert().transpose());
                visibility.hide();
                try { part.render(matrices,consumers.getBuffer(data.layer()),light,overlay); }
                finally { visibility.restore(); }
                renderOuterLayers(matrices,consumers,data.layer(),light,overlay,active,slim,data,id);
                CompoundTag marks=physicsMarks(data.customData(),id);
                renderModelPaint(matrices,consumers,active,slim,data.texture(),marks,light);
                renderWounds(matrices,consumers,active,slim,marks,light);
                renderStains(matrices,consumers,active,slim,data.customData(),light,id);
            } finally {matrices.popPose();}
        }
    }

    public java.util.List<EvidenceSurface> physicsPreviewSurfaces(Map<String,Matrix4f> transforms, Data data) {
        Data neutral=new Data(data.layer(),data.texture(),data.armModel(),new CompoundTag());
        return evidenceSurfaces(neutral,new Matrix4f()).stream().filter(s->transforms.containsKey(physicsPart(s.name()))).map(surface ->
                new EvidenceSurface(surface.name(),surface.box(),new Matrix4f(transforms.get(physicsPart(surface.name()))).mul(surface.transform()))).toList();
    }

    private static String physicsPart(String surface) {
        OuterSurfaceKey outer=OuterSurfaceKey.parse(surface);
        String base=outer==null?surface:outer.baseSurface();
        if(base.endsWith("_outer"))base=base.substring(0,base.length()-6);
        for(var s:com.kuilunfuzhe.monvhua.features.forensics.WoundGeometry.SURFACES) if(s.name().equals(base))return s.part();
        return "";
    }

    private static CompoundTag physicsMarks(CompoundTag source,String id) {
        CompoundTag result=new CompoundTag();
        if(source==null)return result;
        for(String key:java.util.List.of(ModelPaintData.MODEL_PAINT_KEY,"corpse_wounds")) {
            ListTag filtered=new ListTag();
            for(var entry:source.getListOrEmpty(key)) if(entry instanceof CompoundTag mark && physicsPart(mark.getStringOr("surface","")).equals(id))filtered.add(mark.copy());
            result.put(key,filtered);
        }
        return result;
    }

    public record EvidenceSurface(String name, net.minecraft.world.phys.AABB box, Matrix4f transform) {}

    /** Exact ordinary-model transforms, also used for preview bounds and wound picking. */
    public java.util.List<EvidenceSurface> evidenceSurfaces(Data data, Matrix4f root) {
        var rigid=com.kuilunfuzhe.monvhua.features.forensics.CorpsePoseRecord.read(data.customData());
        if(rigid.isPresent()) return physicsPreviewSurfaces(rigid.get().modelMatrices(),data).stream().map(s ->
                new EvidenceSurface(s.name(),s.box(),new Matrix4f(root).mul(s.transform()))).toList();
        boolean slim = "slim".equals(data.armModel());
        PlayerModel active = slim ? slimModel : model;
        resetModel(active); applyPoseData(active, data.customData());
        var result = new java.util.ArrayList<EvidenceSurface>();
        for (var surface : com.kuilunfuzhe.monvhua.features.forensics.WoundGeometry.SURFACES) {
            var target = surfaceTarget(active,slim,surface.name());
            PoseStack stack = new PoseStack(); stack.mulPose(root);
            applyPlacementTransform(stack,data.customData()); active.root().translateAndRotate(stack);
            for (ModelPart part : target.path()) part.translateAndRotate(stack);
            var b=target.cuboid();
            result.add(new EvidenceSurface(surface.name(),new net.minecraft.world.phys.AABB(b.x()/16,b.y()/16,b.z()/16,
                    (b.x()+b.width())/16,(b.y()+b.height())/16,(b.z()+b.depth())/16),new Matrix4f(stack.last().pose())));
        }
        return java.util.List.copyOf(result);
    }

    /**
     * 渲染全身组合模型：
     * 先保存并隐藏所有6个outer层（hat/jacket/双sleeve/双pants）以绘制身体本体，
     * 然后恢复可见性并逐个渲染各部位的外层（先尝试体素渲染，失败回退标准渲染）。
     */
    @Override
    protected void renderModel(PoseStack matrices, MultiBufferSource vertexConsumers,
                               RenderType renderLayer, int light, int overlay, Data data) {
        var rigid=com.kuilunfuzhe.monvhua.features.forensics.CorpsePoseRecord.read(data.customData());
        if(rigid.isPresent()) {renderRigid(matrices,vertexConsumers,data,rigid.get().modelMatrices(),light,overlay);return;}
        if (renderTrueSkeletalModel(matrices, vertexConsumers, renderLayer, light, data)) {
            return;
        }

        VertexConsumer vertexConsumer = vertexConsumers.getBuffer(renderLayer);
        boolean slim = "slim".equals(data.armModel());
        PlayerModel activeModel = slim ? slimModel : model;
        resetModel(activeModel);
        applyPoseData(activeModel, data.customData());

        matrices.pushPose();
        try {
        applyPlacementTransform(matrices, data.customData());

        OuterVisibility visibility = outerVisibility(activeModel);
        visibility.hide();
        try { activeModel.renderToBuffer(matrices, vertexConsumer, light, overlay); }
        finally { visibility.restore(); }
        renderOuterLayers(matrices, vertexConsumers, renderLayer, light, overlay, activeModel, slim, data, "");

        renderModelPaint(matrices, vertexConsumers, activeModel, slim, data.texture(), data.customData(), light);
        renderWounds(matrices, vertexConsumers, activeModel, slim, data.customData(), light);
        renderStains(matrices,vertexConsumers,activeModel,slim,data.customData(),light,"");

        } finally { matrices.popPose(); }
    }

    private OuterVisibility outerVisibility(PlayerModel activeModel) {
        ModelPart waist = getChild(activeModel.body, CombinedBodyModelData.WAIST);
        ModelPart waistJacket = getChild(waist, CombinedBodyModelData.WAIST_JACKET);
        ModelPart leftForearm = getChild(activeModel.leftArm, CombinedBodyModelData.LEFT_FOREARM);
        ModelPart leftForearmSleeve = getChild(leftForearm, CombinedBodyModelData.LEFT_FOREARM_SLEEVE);
        ModelPart rightForearm = getChild(activeModel.rightArm, CombinedBodyModelData.RIGHT_FOREARM);
        ModelPart rightForearmSleeve = getChild(rightForearm, CombinedBodyModelData.RIGHT_FOREARM_SLEEVE);
        ModelPart leftLowerLeg = getChild(activeModel.leftLeg, CombinedBodyModelData.LEFT_LOWER_LEG);
        ModelPart leftLowerPants = getChild(leftLowerLeg, CombinedBodyModelData.LEFT_LOWER_PANTS);
        ModelPart rightLowerLeg = getChild(activeModel.rightLeg, CombinedBodyModelData.RIGHT_LOWER_LEG);
        ModelPart rightLowerPants = getChild(rightLowerLeg, CombinedBodyModelData.RIGHT_LOWER_PANTS);

        return new OuterVisibility(activeModel.hat, activeModel.jacket,
                activeModel.leftSleeve, activeModel.rightSleeve, activeModel.leftPants, activeModel.rightPants,
                waistJacket, leftForearmSleeve, rightForearmSleeve, leftLowerPants, rightLowerPants);
    }

    /** Shared voxel path; rigid callers select only the part already transformed by their matrix. */
    private void renderOuterLayers(PoseStack matrices, MultiBufferSource vertexConsumers,
                                   RenderType renderLayer, int light, int overlay, PlayerModel activeModel,
                                   boolean slim, Data data, String only) {
        ModelPart waist = getChild(activeModel.body, CombinedBodyModelData.WAIST);
        ModelPart waistJacket = getChild(waist, CombinedBodyModelData.WAIST_JACKET);
        ModelPart leftForearm = getChild(activeModel.leftArm, CombinedBodyModelData.LEFT_FOREARM);
        ModelPart leftForearmSleeve = getChild(leftForearm, CombinedBodyModelData.LEFT_FOREARM_SLEEVE);
        ModelPart rightForearm = getChild(activeModel.rightArm, CombinedBodyModelData.RIGHT_FOREARM);
        ModelPart rightForearmSleeve = getChild(rightForearm, CombinedBodyModelData.RIGHT_FOREARM_SLEEVE);
        ModelPart leftLowerLeg = getChild(activeModel.leftLeg, CombinedBodyModelData.LEFT_LOWER_LEG);
        ModelPart leftLowerPants = getChild(leftLowerLeg, CombinedBodyModelData.LEFT_LOWER_PANTS);
        ModelPart rightLowerLeg = getChild(activeModel.rightLeg, CombinedBodyModelData.RIGHT_LOWER_LEG);
        ModelPart rightLowerPants = getChild(rightLowerLeg, CombinedBodyModelData.RIGHT_LOWER_PANTS);

        matrices.pushPose();
        try {
        activeModel.root().translateAndRotate(matrices);
        if (only.isEmpty() || only.equals("head"))
            renderVoxelLayer(matrices, vertexConsumers, renderLayer, light, overlay, activeModel.hat,
                (m, v) -> SkinOuterLayerVoxelRenderer.renderHeadHat(m, v, data.texture(), light, overlay),
                activeModel.head);
        if (only.isEmpty() || only.equals("torso"))
            renderVoxelLayer(matrices, vertexConsumers, renderLayer, light, overlay, activeModel.jacket,
                (m, v) -> SkinOuterLayerVoxelRenderer.renderPlayerUpperJacket(m, v, data.texture(), light, overlay),
                activeModel.body);
        if (only.isEmpty() || only.equals("torso"))
            renderVoxelLayer(matrices, vertexConsumers, renderLayer, light, overlay, waistJacket,
                (m, v) -> SkinOuterLayerVoxelRenderer.renderPlayerLowerJacket(m, v, data.texture(), light, overlay),
                activeModel.body, waist);
        if (only.isEmpty() || only.equals("left_arm"))
            renderVoxelLayer(matrices, vertexConsumers, renderLayer, light, overlay, activeModel.leftSleeve,
                (m, v) -> SkinOuterLayerVoxelRenderer.renderPlayerUpperLeftSleeve(m, v, data.texture(), light, overlay, slim),
                activeModel.leftArm);
        if (only.isEmpty() || only.equals("left_arm"))
            renderVoxelLayer(matrices, vertexConsumers, renderLayer, light, overlay, leftForearmSleeve,
                (m, v) -> SkinOuterLayerVoxelRenderer.renderPlayerLowerLeftSleeve(m, v, data.texture(), light, overlay, slim),
                activeModel.leftArm, leftForearm);
        if (only.isEmpty() || only.equals("right_arm"))
            renderVoxelLayer(matrices, vertexConsumers, renderLayer, light, overlay, activeModel.rightSleeve,
                (m, v) -> SkinOuterLayerVoxelRenderer.renderPlayerUpperRightSleeve(m, v, data.texture(), light, overlay, slim),
                activeModel.rightArm);
        if (only.isEmpty() || only.equals("right_arm"))
            renderVoxelLayer(matrices, vertexConsumers, renderLayer, light, overlay, rightForearmSleeve,
                (m, v) -> SkinOuterLayerVoxelRenderer.renderPlayerLowerRightSleeve(m, v, data.texture(), light, overlay, slim),
                activeModel.rightArm, rightForearm);
        if (only.isEmpty() || only.equals("left_leg"))
            renderVoxelLayer(matrices, vertexConsumers, renderLayer, light, overlay, activeModel.leftPants,
                (m, v) -> SkinOuterLayerVoxelRenderer.renderPlayerUpperLeftPants(m, v, data.texture(), light, overlay),
                activeModel.leftLeg);
        if (only.isEmpty() || only.equals("left_leg"))
            renderVoxelLayer(matrices, vertexConsumers, renderLayer, light, overlay, leftLowerPants,
                (m, v) -> SkinOuterLayerVoxelRenderer.renderPlayerLowerLeftPants(m, v, data.texture(), light, overlay),
                activeModel.leftLeg, leftLowerLeg);
        if (only.isEmpty() || only.equals("right_leg"))
            renderVoxelLayer(matrices, vertexConsumers, renderLayer, light, overlay, activeModel.rightPants,
                (m, v) -> SkinOuterLayerVoxelRenderer.renderPlayerUpperRightPants(m, v, data.texture(), light, overlay),
                activeModel.rightLeg);
        if (only.isEmpty() || only.equals("right_leg"))
            renderVoxelLayer(matrices, vertexConsumers, renderLayer, light, overlay, rightLowerPants,
                (m, v) -> SkinOuterLayerVoxelRenderer.renderPlayerLowerRightPants(m, v, data.texture(), light, overlay),
                activeModel.rightLeg, rightLowerLeg);
        } finally { matrices.popPose(); }
    }

    private boolean renderTrueSkeletalModel(PoseStack matrices, MultiBufferSource vertexConsumers,
                                            RenderType renderLayer, int light, Data data) {
        CompoundTag customData = data.customData();
        if (customData == null || !"true_skeletal".equals(customData.getStringOr("body_pose_mode", ""))) {
            return false;
        }

        Map<String, float[]> rotations = new HashMap<>();
        Map<String, float[]> offsets = new HashMap<>();
        Map<String, Float> scales = new HashMap<>();
        Set<String> hiddenMeshes = new HashSet<>();
        ListTag bones = customData.getListOrEmpty("true_skeletal_bones");
        for (int i = 0; i < bones.size(); i++) {
            CompoundTag bone = bones.getCompound(i).orElse(null);
            if (bone == null) {
                continue;
            }
            String name = bone.getStringOr("name", "");
            if (name.isEmpty()) {
                continue;
            }
            float pitch = bone.getFloatOr("pitch", 0.0F);
            float yaw = bone.getFloatOr("yaw", 0.0F);
            float roll = bone.getFloatOr("roll", 0.0F);
            float offsetX = bone.getFloatOr("offset_x", 0.0F);
            float offsetY = bone.getFloatOr("offset_y", 0.0F);
            float offsetZ = bone.getFloatOr("offset_z", 0.0F);
            float scale = Math.max(0.1F, bone.getFloatOr("scale", 1.0F));
            boolean visible = bone.getBooleanOr("visible", true);
            if (!visible) {
                hiddenMeshes.addAll(BodyPoseSkeletalPreviewRenderer.getHiddenMeshNamesForPoseTarget(name));
            }
            if (pitch != 0.0F || yaw != 0.0F || roll != 0.0F) {
                rotations.put(name, new float[] { pitch, yaw, roll });
            }
            if (offsetX != 0.0F || offsetY != 0.0F || offsetZ != 0.0F) {
                offsets.put(name, new float[] { offsetX, offsetY, offsetZ });
            }
            if (scale != 1.0F) {
                scales.put(name, scale);
            }
        }

        matrices.pushPose();
        matrices.scale(1.0F, -1.0F, 1.0F);
        applyTrueSkeletalPlacementTransform(matrices, customData);
        boolean rendered = BodyPoseSkeletalPreviewRenderer.render(matrices, vertexConsumers, data.texture(), light,
                rotations, offsets, scales, Set.of(), "slim".equals(data.armModel()), renderLayer, hiddenMeshes, customData);
        matrices.popPose();
        return rendered;
    }

    /**
     * 渲染单个部位的外层：应用父部件变换→应用外层变换→尝试体素渲染，
     * 若体素渲染失败（返回false），则回退到标准的outer层渲染。
     */
    private void renderVoxelLayer(PoseStack matrices, MultiBufferSource vertexConsumers, RenderType renderLayer,
                                  int light, int overlay, ModelPart outer, VoxelRenderCall voxelRenderCall,
                                  ModelPart... ancestors) {
        if (outer == null || !outer.visible) {
            return;
        }

        for (ModelPart ancestor : ancestors) if (ancestor == null) return;
        matrices.pushPose();
        try {
            for (ModelPart ancestor : ancestors) ancestor.translateAndRotate(matrices);
            boolean renderedVoxelLayer;
            matrices.pushPose();
            try {
                outer.translateAndRotate(matrices);
                renderedVoxelLayer = voxelRenderCall.render(matrices, vertexConsumers.getBuffer(renderLayer));
            } finally { matrices.popPose(); }
            if (!renderedVoxelLayer) outer.render(matrices, vertexConsumers.getBuffer(renderLayer), light, overlay);
        } finally { matrices.popPose(); }
    }

    private static ModelPart getChild(ModelPart part, String childName) {
        return part != null && part.hasChild(childName) ? part.getChild(childName) : null;
    }

    private record OuterVisibility(ModelPart[] parts, boolean[] visible) {
        private OuterVisibility(ModelPart... parts) {
            this(parts, new boolean[parts.length]);
            for (int i = 0; i < parts.length; i++) {
                this.visible[i] = parts[i] != null && parts[i].visible;
            }
        }

        private void hide() {
            for (ModelPart part : this.parts) {
                if (part != null) {
                    part.visible = false;
                }
            }
        }

        private void restore() {
            for (int i = 0; i < this.parts.length; i++) {
                if (this.parts[i] != null) {
                    this.parts[i].visible = this.visible[i];
                }
            }
        }
    }

    /** 体素渲染回调接口：执行体素渲染并返回是否成功 */
    private interface VoxelRenderCall {
        boolean render(PoseStack matrices, VertexConsumer vertexConsumer);
    }

    private void renderStains(PoseStack matrices,MultiBufferSource consumers,PlayerModel model,
                              boolean slim,CompoundTag data,int light,String onlyPart) {
        if(data==null)return;
        String id=data.getCompoundOrEmpty(com.kuilunfuzhe.monvhua.features.forensics.Forensics.BINDING).getStringOr("id","");
        boolean recorded=data.contains("recorded_stains");
        if(id.isEmpty()&&!recorded)return;
        var vertices=consumers.getBuffer(PaintRenderLayers.paintOverlay());
        for(String surface:java.util.List.of("body_upper","body_lower","left_arm_lower","right_arm_lower")) {
            String part=physicsPart(surface);if(!onlyPart.isEmpty()&&!part.equals(onlyPart))continue;
            int amount=recorded?Math.clamp(data.getCompoundOrEmpty("recorded_stains").getIntOr(part.equals("torso")?"torso":"hands",0),0,16)
                :com.kuilunfuzhe.monvhua.features.forensics.blood.BodyStainClient.level("c/"+id,part.equals("torso"));
            if(amount<=0)continue;var target=surfaceTarget(model,slim,surface);if(target==null)continue;
            matrices.pushPose();model.root().translateAndRotate(matrices);for(var element:target.path())if(element!=null)element.translateAndRotate(matrices);
            for(int y=1;y<7;y++)for(int x=1;x<7;x++)if(Math.floorMod(x*31+y*17,11)<=Math.min(9,amount+2))
                appendPaintPixel(vertices,matrices.last(),target.cuboid(),Direction.NORTH,OUTER_LAYER_PAINT_OFFSET+.002f,x,y,8,8,
                    (Math.min(235,80+amount*12)<<24)|0x6e0810,light);
            matrices.popPose();
        }
    }

    /** Independent wound layer: painting/eraser never edits this data. */
    private void renderWounds(PoseStack matrices, MultiBufferSource consumers, PlayerModel model,
                              boolean slim, CompoundTag data, int light) {
        if (data == null) return;
        VertexConsumer vertices = consumers.getBuffer(PaintRenderLayers.paintOverlay());
        for (var element : data.getListOrEmpty("corpse_wounds")) {
            if (!(element instanceof CompoundTag wound)) continue;
            SurfaceTarget target = surfaceTarget(model, slim, wound.getStringOr("surface", ""));
            if (target == null) continue;
            Direction face;
            try { face = Direction.valueOf(wound.getStringOr("face", "")); } catch (IllegalArgumentException e) { continue; }
            double u = wound.getDoubleOr("u", .5), v = wound.getDoubleOr("v", .5);
            if (!Double.isFinite(u) || !Double.isFinite(v) || u < 0 || u > 1 || v < 0 || v > 1) continue;
            Cuboid box = target.cuboid();
            double faceWidth = face.getAxis() == Direction.Axis.X ? box.depth() : box.width();
            double faceHeight = face.getAxis() == Direction.Axis.Y ? box.depth() : box.height();
            matrices.pushPose(); model.root().translateAndRotate(matrices);
            for (ModelPart part : target.path()) if (part != null) part.translateAndRotate(matrices);
            for (String kind : wound.getStringOr("kinds", "").split("\\+")) {
                int seed = java.util.Objects.hash(wound.getStringOr("surface", ""), face.name(), u, v, kind);
                var sample = com.kuilunfuzhe.monvhua.features.forensics.WoundSampleCache.SHARED.sample(
                        kind,seed,wound.getStringOr("severity","moderate"),faceWidth,faceHeight,u,v);
                for(var pixel:sample.pixels())appendPaintPixel(vertices,matrices.last(),target.cuboid(),face,
                        OUTER_LAYER_PAINT_OFFSET+.001f,pixel.x(),pixel.y(),sample.gridWidth(),sample.gridHeight(),pixel.color(),light);
            }
            matrices.popPose();
        }
    }

    private void renderModelPaint(PoseStack matrices, MultiBufferSource vertexConsumers, PlayerModel model,
                                  boolean slim, net.minecraft.resources.ResourceLocation texture, CompoundTag customData, int light) {
        if (customData == null || !customData.contains(ModelPaintData.MODEL_PAINT_KEY)) {
            return;
        }
        VertexConsumer vertices = vertexConsumers.getBuffer(PaintRenderLayers.paintOverlay());
        SkinTexturePixels skinPixels = SkinTexturePixels.get(texture);
        for (ModelPaintData.ModelFace face : ModelPaintData.readFaces(customData, slim)) {
            OuterPaintTarget outerTarget = outerPaintTarget(model, slim, face.surface());
            if (outerTarget != null && skinPixels != null) {
                matrices.pushPose();
                model.root().translateAndRotate(matrices);
                for (ModelPart part : outerTarget.path()) {
                    if (part == null) {
                        matrices.popPose();
                        return;
                    }
                    part.translateAndRotate(matrices);
                }
                renderOuterEdgePaint(vertices, matrices.last(), outerTarget, skinPixels,
                        face.face(), face.width(), face.height(), face.pixels(), light);
                matrices.popPose();
                continue;
            }
            SurfaceTarget target = surfaceTarget(model, slim, face.surface());
            if (target == null) {
                continue;
            }
            matrices.pushPose();
            model.root().translateAndRotate(matrices);
            for (ModelPart part : target.path()) {
                if (part == null) {
                    matrices.popPose();
                    return;
                }
                part.translateAndRotate(matrices);
            }
            renderPaintFace(vertices, matrices.last(), target.cuboid(), target.paintOffset(),
                    face.face(), face.width(), face.height(), face.pixels(), light);
            matrices.popPose();
        }
    }

    private OuterPaintTarget outerPaintTarget(PlayerModel model, boolean slim, String surface) {
        OuterSurfaceKey key = OuterSurfaceKey.parse(surface);
        if (key == null) {
            return null;
        }
        ModelPart waist = getChild(model.body, CombinedBodyModelData.WAIST);
        ModelPart waistJacket = getChild(waist, CombinedBodyModelData.WAIST_JACKET);
        ModelPart leftForearm = getChild(model.leftArm, CombinedBodyModelData.LEFT_FOREARM);
        ModelPart leftForearmSleeve = getChild(leftForearm, CombinedBodyModelData.LEFT_FOREARM_SLEEVE);
        ModelPart rightForearm = getChild(model.rightArm, CombinedBodyModelData.RIGHT_FOREARM);
        ModelPart rightForearmSleeve = getChild(rightForearm, CombinedBodyModelData.RIGHT_FOREARM_SLEEVE);
        ModelPart leftLowerLeg = getChild(model.leftLeg, CombinedBodyModelData.LEFT_LOWER_LEG);
        ModelPart leftLowerPants = getChild(leftLowerLeg, CombinedBodyModelData.LEFT_LOWER_PANTS);
        ModelPart rightLowerLeg = getChild(model.rightLeg, CombinedBodyModelData.RIGHT_LOWER_LEG);
        ModelPart rightLowerPants = getChild(rightLowerLeg, CombinedBodyModelData.RIGHT_LOWER_PANTS);
        int armWidth = slim ? 3 : 4;
        int leftArmX = -1;
        int rightArmX = slim ? -2 : -3;
        return switch (key.baseSurface()) {
            case "head" -> new OuterPaintTarget(new ModelPart[]{model.head, model.hat}, key.sourceFace(),
                    new PixelBox(-4, -8, -4, 8, 8, 8), 32, 0, 0, true, true);
            case "body_upper" -> new OuterPaintTarget(new ModelPart[]{model.body, model.jacket}, key.sourceFace(),
                    new PixelBox(-4, 0, -2, 8, 6, 4), 16, 32, 0, true, false);
            case "body_lower" -> new OuterPaintTarget(new ModelPart[]{model.body, waist, waistJacket}, key.sourceFace(),
                    new PixelBox(-4, 0, -2, 8, 6, 4), 16, 32, 6, false, true);
            case "left_arm_upper" -> new OuterPaintTarget(new ModelPart[]{model.leftArm, model.leftSleeve}, key.sourceFace(),
                    new PixelBox(leftArmX, -2, -2, armWidth, 6, 4), 48, 48, 0, true, false);
            case "left_arm_lower" -> new OuterPaintTarget(new ModelPart[]{model.leftArm, leftForearm, leftForearmSleeve}, key.sourceFace(),
                    new PixelBox(leftArmX, 0, -2, armWidth, 6, 4), 48, 48, 6, false, true);
            case "right_arm_upper" -> new OuterPaintTarget(new ModelPart[]{model.rightArm, model.rightSleeve}, key.sourceFace(),
                    new PixelBox(rightArmX, -2, -2, armWidth, 6, 4), 40, 32, 0, true, false);
            case "right_arm_lower" -> new OuterPaintTarget(new ModelPart[]{model.rightArm, rightForearm, rightForearmSleeve}, key.sourceFace(),
                    new PixelBox(rightArmX, 0, -2, armWidth, 6, 4), 40, 32, 6, false, true);
            case "left_leg_upper" -> new OuterPaintTarget(new ModelPart[]{model.leftLeg, model.leftPants}, key.sourceFace(),
                    new PixelBox(-2, 0, -2, 4, 6, 4), 0, 48, 0, true, false);
            case "left_leg_lower" -> new OuterPaintTarget(new ModelPart[]{model.leftLeg, leftLowerLeg, leftLowerPants}, key.sourceFace(),
                    new PixelBox(-2, 0, -2, 4, 6, 4), 0, 48, 6, false, true);
            case "right_leg_upper" -> new OuterPaintTarget(new ModelPart[]{model.rightLeg, model.rightPants}, key.sourceFace(),
                    new PixelBox(-2, 0, -2, 4, 6, 4), 0, 32, 0, true, false);
            case "right_leg_lower" -> new OuterPaintTarget(new ModelPart[]{model.rightLeg, rightLowerLeg, rightLowerPants}, key.sourceFace(),
                    new PixelBox(-2, 0, -2, 4, 6, 4), 0, 32, 6, false, true);
            default -> null;
        };
    }

    private SurfaceTarget surfaceTarget(PlayerModel model, boolean slim, String surface) {
        ModelPart waist = getChild(model.body, CombinedBodyModelData.WAIST);
        ModelPart waistJacket = getChild(waist, CombinedBodyModelData.WAIST_JACKET);
        ModelPart leftForearm = getChild(model.leftArm, CombinedBodyModelData.LEFT_FOREARM);
        ModelPart leftForearmSleeve = getChild(leftForearm, CombinedBodyModelData.LEFT_FOREARM_SLEEVE);
        ModelPart rightForearm = getChild(model.rightArm, CombinedBodyModelData.RIGHT_FOREARM);
        ModelPart rightForearmSleeve = getChild(rightForearm, CombinedBodyModelData.RIGHT_FOREARM_SLEEVE);
        ModelPart leftLowerLeg = getChild(model.leftLeg, CombinedBodyModelData.LEFT_LOWER_LEG);
        ModelPart leftLowerPants = getChild(leftLowerLeg, CombinedBodyModelData.LEFT_LOWER_PANTS);
        ModelPart rightLowerLeg = getChild(model.rightLeg, CombinedBodyModelData.RIGHT_LOWER_LEG);
        ModelPart rightLowerPants = getChild(rightLowerLeg, CombinedBodyModelData.RIGHT_LOWER_PANTS);
        float armWidth = slim ? 3.0F : 4.0F;
        float leftArmX = slim ? -1.0F : -1.0F;
        float rightArmX = slim ? -2.0F : -3.0F;
        return switch (surface) {
            case "head_outer" -> new SurfaceTarget(new ModelPart[]{model.head, model.hat}, new Cuboid(-4.0F, -8.0F, -4.0F, 8.0F, 8.0F, 8.0F), OUTER_LAYER_PAINT_OFFSET);
            case "body_upper_outer" -> new SurfaceTarget(new ModelPart[]{model.body, model.jacket}, new Cuboid(-4.0F, 0.0F, -2.0F, 8.0F, 6.0F, 4.0F), OUTER_LAYER_PAINT_OFFSET);
            case "body_lower_outer" -> new SurfaceTarget(new ModelPart[]{model.body, waist, waistJacket}, new Cuboid(-4.0F, 0.0F, -2.0F, 8.0F, 6.0F, 4.0F), OUTER_LAYER_PAINT_OFFSET);
            case "left_arm_upper_outer" -> new SurfaceTarget(new ModelPart[]{model.leftArm, model.leftSleeve}, new Cuboid(leftArmX, -2.0F, -2.0F, armWidth, 6.0F, 4.0F), OUTER_LAYER_PAINT_OFFSET);
            case "left_arm_lower_outer" -> new SurfaceTarget(new ModelPart[]{model.leftArm, leftForearm, leftForearmSleeve}, new Cuboid(leftArmX, 0.0F, -2.0F, armWidth, 6.0F, 4.0F), OUTER_LAYER_PAINT_OFFSET);
            case "right_arm_upper_outer" -> new SurfaceTarget(new ModelPart[]{model.rightArm, model.rightSleeve}, new Cuboid(rightArmX, -2.0F, -2.0F, armWidth, 6.0F, 4.0F), OUTER_LAYER_PAINT_OFFSET);
            case "right_arm_lower_outer" -> new SurfaceTarget(new ModelPart[]{model.rightArm, rightForearm, rightForearmSleeve}, new Cuboid(rightArmX, 0.0F, -2.0F, armWidth, 6.0F, 4.0F), OUTER_LAYER_PAINT_OFFSET);
            case "left_leg_upper_outer" -> new SurfaceTarget(new ModelPart[]{model.leftLeg, model.leftPants}, new Cuboid(-2.0F, 0.0F, -2.0F, 4.0F, 6.0F, 4.0F), OUTER_LAYER_PAINT_OFFSET);
            case "left_leg_lower_outer" -> new SurfaceTarget(new ModelPart[]{model.leftLeg, leftLowerLeg, leftLowerPants}, new Cuboid(-2.0F, 0.0F, -2.0F, 4.0F, 6.0F, 4.0F), OUTER_LAYER_PAINT_OFFSET);
            case "right_leg_upper_outer" -> new SurfaceTarget(new ModelPart[]{model.rightLeg, model.rightPants}, new Cuboid(-2.0F, 0.0F, -2.0F, 4.0F, 6.0F, 4.0F), OUTER_LAYER_PAINT_OFFSET);
            case "right_leg_lower_outer" -> new SurfaceTarget(new ModelPart[]{model.rightLeg, rightLowerLeg, rightLowerPants}, new Cuboid(-2.0F, 0.0F, -2.0F, 4.0F, 6.0F, 4.0F), OUTER_LAYER_PAINT_OFFSET);
            case "head" -> new SurfaceTarget(new ModelPart[]{model.head}, new Cuboid(-4.0F, -8.0F, -4.0F, 8.0F, 8.0F, 8.0F));
            case "body_upper" -> new SurfaceTarget(new ModelPart[]{model.body}, new Cuboid(-4.0F, 0.0F, -2.0F, 8.0F, 6.0F, 4.0F));
            case "body_lower" -> new SurfaceTarget(new ModelPart[]{model.body, waist}, new Cuboid(-4.0F, 0.0F, -2.0F, 8.0F, 6.0F, 4.0F));
            case "left_arm_upper" -> new SurfaceTarget(new ModelPart[]{model.leftArm}, new Cuboid(leftArmX, -2.0F, -2.0F, armWidth, 6.0F, 4.0F));
            case "left_arm_lower" -> new SurfaceTarget(new ModelPart[]{model.leftArm, leftForearm}, new Cuboid(leftArmX, 0.0F, -2.0F, armWidth, 6.0F, 4.0F));
            case "right_arm_upper" -> new SurfaceTarget(new ModelPart[]{model.rightArm}, new Cuboid(rightArmX, -2.0F, -2.0F, armWidth, 6.0F, 4.0F));
            case "right_arm_lower" -> new SurfaceTarget(new ModelPart[]{model.rightArm, rightForearm}, new Cuboid(rightArmX, 0.0F, -2.0F, armWidth, 6.0F, 4.0F));
            case "left_leg_upper" -> new SurfaceTarget(new ModelPart[]{model.leftLeg}, new Cuboid(-2.0F, 0.0F, -2.0F, 4.0F, 6.0F, 4.0F));
            case "left_leg_lower" -> new SurfaceTarget(new ModelPart[]{model.leftLeg, leftLowerLeg}, new Cuboid(-2.0F, 0.0F, -2.0F, 4.0F, 6.0F, 4.0F));
            case "right_leg_upper" -> new SurfaceTarget(new ModelPart[]{model.rightLeg}, new Cuboid(-2.0F, 0.0F, -2.0F, 4.0F, 6.0F, 4.0F));
            case "right_leg_lower" -> new SurfaceTarget(new ModelPart[]{model.rightLeg, rightLowerLeg}, new Cuboid(-2.0F, 0.0F, -2.0F, 4.0F, 6.0F, 4.0F));
            default -> null;
        };
    }

    private static void renderOuterEdgePaint(VertexConsumer vertices, PoseStack.Pose matrix, OuterPaintTarget target,
                                             SkinTexturePixels skinPixels, Direction paintFace,
                                             int width, int height, int[] pixels, int light) {
        OuterPaintFace sourceFace = outerPaintFace(target, target.sourceFace());
        if (sourceFace == null) {
            return;
        }
        int renderWidth = Math.min(width, sourceFace.width());
        int renderHeight = Math.min(height, sourceFace.height());
        for (int y = 0; y < renderHeight; y++) {
            for (int x = 0; x < renderWidth; x++) {
                int color = pixels[y * width + x];
                if (color == 0 || !skinPixels.isOpaque(sourceFace.textureX() + x, sourceFace.textureY() + y)) {
                    continue;
                }
                renderOuterPixelPaint(vertices, matrix, sourceFace, skinPixels, paintFace, x, y, color, light);
            }
        }
    }

    private static void renderOuterPixelPaint(VertexConsumer vertices, PoseStack.Pose matrix, OuterPaintFace sourceFace,
                                              SkinTexturePixels skinPixels, Direction paintFace,
                                              int x, int y, int color, int light) {
        PaintPoint p00 = sourceFace.origin()
                .add(sourceFace.uStep().multiply(x))
                .add(sourceFace.vStep().multiply(y));
        PaintPoint p10 = p00.add(sourceFace.uStep());
        PaintPoint p11 = p10.add(sourceFace.vStep());
        PaintPoint p01 = p00.add(sourceFace.vStep());
        PaintPoint offset = sourceFace.normal().multiply(0.5F + 0.002F * 16.0F);
        PaintPoint o00 = p00.add(offset);
        PaintPoint o10 = p10.add(offset);
        PaintPoint o11 = p11.add(offset);
        PaintPoint o01 = p01.add(offset);

        if (paintFace == sourceFace.face()) {
            emitPaintPointQuad(vertices, matrix, o00, o10, o11, o01, sourceFace.normal().direction(), color, light);
            return;
        }

        emitOuterEdgeIfVisible(vertices, matrix, sourceFace, skinPixels, paintFace, x, y,
                Edge.UP, o00, o10, p10, p00, sourceFace.vStep().negate(), color, light);
        emitOuterEdgeIfVisible(vertices, matrix, sourceFace, skinPixels, paintFace, x, y,
                Edge.RIGHT, o10, o11, p11, p10, sourceFace.uStep(), color, light);
        emitOuterEdgeIfVisible(vertices, matrix, sourceFace, skinPixels, paintFace, x, y,
                Edge.DOWN, o11, o01, p01, p11, sourceFace.vStep(), color, light);
        emitOuterEdgeIfVisible(vertices, matrix, sourceFace, skinPixels, paintFace, x, y,
                Edge.LEFT, o01, o00, p00, p01, sourceFace.uStep().negate(), color, light);
    }

    private static void emitOuterEdgeIfVisible(VertexConsumer vertices, PoseStack.Pose matrix, OuterPaintFace sourceFace,
                                               SkinTexturePixels skinPixels, Direction paintFace,
                                               int x, int y, Edge edge,
                                               PaintPoint p0, PaintPoint p1, PaintPoint p2, PaintPoint p3,
                                               PaintPoint normal, int color, int light) {
        if (directionFromVector(normal) != paintFace || !isOuterEdge(sourceFace, skinPixels, x, y, edge)) {
            return;
        }
        PaintPoint sideNormal = normal.direction();
        PaintPoint paintOffset = sideNormal.multiply(PAINT_SURFACE_OFFSET * 16.0F);
        emitPaintPointQuad(vertices, matrix,
                p0.add(paintOffset), p1.add(paintOffset), p2.add(paintOffset), p3.add(paintOffset),
                sideNormal, color, light);
    }

    private static boolean isOuterEdge(OuterPaintFace sourceFace, SkinTexturePixels skinPixels, int x, int y, Edge edge) {
        return switch (edge) {
            case UP -> !isOuterFacePixelOpaque(sourceFace, skinPixels, x, y - 1);
            case RIGHT -> !isOuterFacePixelOpaque(sourceFace, skinPixels, x + 1, y);
            case DOWN -> !isOuterFacePixelOpaque(sourceFace, skinPixels, x, y + 1);
            case LEFT -> !isOuterFacePixelOpaque(sourceFace, skinPixels, x - 1, y);
        };
    }

    private static boolean isOuterFacePixelOpaque(OuterPaintFace sourceFace, SkinTexturePixels skinPixels, int x, int y) {
        if (x < 0 || y < 0 || x >= sourceFace.width() || y >= sourceFace.height()) {
            return false;
        }
        return skinPixels.isOpaque(sourceFace.textureX() + x, sourceFace.textureY() + y);
    }

    private static OuterPaintFace outerPaintFace(OuterPaintTarget target, Direction sourceFace) {
        for (OuterPaintFace face : outerPaintFaces(target)) {
            if (face.face() == sourceFace) {
                return face;
            }
        }
        return null;
    }

    private static OuterPaintFace[] outerPaintFaces(OuterPaintTarget target) {
        PixelBox box = target.box();
        int textureX = target.textureX();
        int sideTextureY = target.textureY() + box.depth() + target.textureYSegment();
        OuterPaintFace[] faces = new OuterPaintFace[6];
        int index = 0;
        if (target.renderStartCap()) {
            faces[index++] = new OuterPaintFace(Direction.UP, textureX + box.depth(), target.textureY(),
                    box.width(), box.depth(),
                    new PaintPoint(box.x(), box.y(), box.z() + box.depth()),
                    new PaintPoint(1.0F, 0.0F, 0.0F),
                    new PaintPoint(0.0F, 0.0F, -1.0F),
                    new PaintPoint(0.0F, -1.0F, 0.0F));
        }
        if (target.renderEndCap()) {
            faces[index++] = new OuterPaintFace(Direction.DOWN, textureX + box.depth() + box.width(), target.textureY(),
                    box.width(), box.depth(),
                    new PaintPoint(box.x(), box.y() + box.height(), box.z() + box.depth()),
                    new PaintPoint(1.0F, 0.0F, 0.0F),
                    new PaintPoint(0.0F, 0.0F, -1.0F),
                    new PaintPoint(0.0F, 1.0F, 0.0F));
        }
        faces[index++] = new OuterPaintFace(Direction.WEST, textureX, sideTextureY,
                box.depth(), box.height(),
                new PaintPoint(box.x(), box.y(), box.z() + box.depth()),
                new PaintPoint(0.0F, 0.0F, -1.0F),
                new PaintPoint(0.0F, 1.0F, 0.0F),
                new PaintPoint(-1.0F, 0.0F, 0.0F));
        faces[index++] = new OuterPaintFace(Direction.NORTH, textureX + box.depth(), sideTextureY,
                box.width(), box.height(),
                new PaintPoint(box.x(), box.y(), box.z()),
                new PaintPoint(1.0F, 0.0F, 0.0F),
                new PaintPoint(0.0F, 1.0F, 0.0F),
                new PaintPoint(0.0F, 0.0F, -1.0F));
        faces[index++] = new OuterPaintFace(Direction.EAST, textureX + box.depth() + box.width(), sideTextureY,
                box.depth(), box.height(),
                new PaintPoint(box.x() + box.width(), box.y(), box.z()),
                new PaintPoint(0.0F, 0.0F, 1.0F),
                new PaintPoint(0.0F, 1.0F, 0.0F),
                new PaintPoint(1.0F, 0.0F, 0.0F));
        faces[index++] = new OuterPaintFace(Direction.SOUTH, textureX + box.depth() + box.width() + box.depth(), sideTextureY,
                box.width(), box.height(),
                new PaintPoint(box.x() + box.width(), box.y(), box.z() + box.depth()),
                new PaintPoint(-1.0F, 0.0F, 0.0F),
                new PaintPoint(0.0F, 1.0F, 0.0F),
                new PaintPoint(0.0F, 0.0F, 1.0F));
        if (index == faces.length) {
            return faces;
        }
        OuterPaintFace[] compact = new OuterPaintFace[index];
        System.arraycopy(faces, 0, compact, 0, index);
        return compact;
    }

    private static Direction directionFromVector(PaintPoint vector) {
        float ax = Math.abs(vector.x());
        float ay = Math.abs(vector.y());
        float az = Math.abs(vector.z());
        if (ax >= ay && ax >= az) {
            return vector.x() < 0.0F ? Direction.WEST : Direction.EAST;
        }
        if (ay >= az) {
            return vector.y() < 0.0F ? Direction.UP : Direction.DOWN;
        }
        return vector.z() < 0.0F ? Direction.NORTH : Direction.SOUTH;
    }

    private static void emitPaintPointQuad(VertexConsumer vertices, PoseStack.Pose matrix,
                                           PaintPoint p0, PaintPoint p1, PaintPoint p2, PaintPoint p3,
                                           PaintPoint normal, int color, int light) {
        vertex(vertices, matrix, p0.x() / 16.0F, p0.y() / 16.0F, p0.z() / 16.0F, color, normal.x(), normal.y(), normal.z(), light);
        vertex(vertices, matrix, p1.x() / 16.0F, p1.y() / 16.0F, p1.z() / 16.0F, color, normal.x(), normal.y(), normal.z(), light);
        vertex(vertices, matrix, p2.x() / 16.0F, p2.y() / 16.0F, p2.z() / 16.0F, color, normal.x(), normal.y(), normal.z(), light);
        vertex(vertices, matrix, p3.x() / 16.0F, p3.y() / 16.0F, p3.z() / 16.0F, color, normal.x(), normal.y(), normal.z(), light);
    }

    private static void renderPaintFace(VertexConsumer vertices, PoseStack.Pose matrix, Cuboid cuboid, float offset,
                                        Direction face, int width, int height, int[] pixels, int light) {
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int color = pixels[y * width + x];
                if (color == 0) {
                    continue;
                }
                appendPaintPixel(vertices, matrix, cuboid, face, offset, x, y, width, height, color, light);
            }
        }
    }

    private static void appendPaintPixel(VertexConsumer vertices, PoseStack.Pose matrix, Cuboid cuboid, Direction face,
                                         float offset, int x, int y, int width, int height, int color, int light) {
        float u0 = x / (float) width;
        float u1 = (x + 1) / (float) width;
        float v0 = y / (float) height;
        float v1 = (y + 1) / (float) height;
        float minX = cuboid.x() / 16.0F;
        float minY = cuboid.y() / 16.0F;
        float minZ = cuboid.z() / 16.0F;
        float maxX = (cuboid.x() + cuboid.width()) / 16.0F;
        float maxY = (cuboid.y() + cuboid.height()) / 16.0F;
        float maxZ = (cuboid.z() + cuboid.depth()) / 16.0F;
        float px0;
        float px1;
        float py0;
        float py1;
        float pz0;
        float pz1;
        switch (face) {
            case UP -> {
                px0 = lerp(minX, maxX, u0); px1 = lerp(minX, maxX, u1);
                pz0 = lerp(minZ, maxZ, v0); pz1 = lerp(minZ, maxZ, v1);
                py0 = py1 = minY - offset;
                vertex(vertices, matrix, px0, py0, pz0, color, 0, -1, 0, light);
                vertex(vertices, matrix, px1, py0, pz0, color, 0, -1, 0, light);
                vertex(vertices, matrix, px1, py0, pz1, color, 0, -1, 0, light);
                vertex(vertices, matrix, px0, py0, pz1, color, 0, -1, 0, light);
            }
            case DOWN -> {
                px0 = lerp(minX, maxX, u0); px1 = lerp(minX, maxX, u1);
                pz0 = lerp(minZ, maxZ, v0); pz1 = lerp(minZ, maxZ, v1);
                py0 = py1 = maxY + offset;
                vertex(vertices, matrix, px0, py0, pz1, color, 0, 1, 0, light);
                vertex(vertices, matrix, px1, py0, pz1, color, 0, 1, 0, light);
                vertex(vertices, matrix, px1, py0, pz0, color, 0, 1, 0, light);
                vertex(vertices, matrix, px0, py0, pz0, color, 0, 1, 0, light);
            }
            case NORTH -> {
                px0 = lerp(minX, maxX, u0); px1 = lerp(minX, maxX, u1);
                py0 = lerp(minY, maxY, v0); py1 = lerp(minY, maxY, v1);
                pz0 = pz1 = minZ - offset;
                vertex(vertices, matrix, px0, py0, pz0, color, 0, 0, -1, light);
                vertex(vertices, matrix, px1, py0, pz0, color, 0, 0, -1, light);
                vertex(vertices, matrix, px1, py1, pz0, color, 0, 0, -1, light);
                vertex(vertices, matrix, px0, py1, pz0, color, 0, 0, -1, light);
            }
            case SOUTH -> {
                px0 = lerp(minX, maxX, u0); px1 = lerp(minX, maxX, u1);
                py0 = lerp(minY, maxY, v0); py1 = lerp(minY, maxY, v1);
                pz0 = pz1 = maxZ + offset;
                vertex(vertices, matrix, px1, py0, pz0, color, 0, 0, 1, light);
                vertex(vertices, matrix, px0, py0, pz0, color, 0, 0, 1, light);
                vertex(vertices, matrix, px0, py1, pz0, color, 0, 0, 1, light);
                vertex(vertices, matrix, px1, py1, pz0, color, 0, 0, 1, light);
            }
            case WEST -> {
                pz0 = lerp(minZ, maxZ, u0); pz1 = lerp(minZ, maxZ, u1);
                py0 = lerp(minY, maxY, v0); py1 = lerp(minY, maxY, v1);
                px0 = px1 = minX - offset;
                vertex(vertices, matrix, px0, py0, pz1, color, -1, 0, 0, light);
                vertex(vertices, matrix, px0, py0, pz0, color, -1, 0, 0, light);
                vertex(vertices, matrix, px0, py1, pz0, color, -1, 0, 0, light);
                vertex(vertices, matrix, px0, py1, pz1, color, -1, 0, 0, light);
            }
            case EAST -> {
                pz0 = lerp(minZ, maxZ, u0); pz1 = lerp(minZ, maxZ, u1);
                py0 = lerp(minY, maxY, v0); py1 = lerp(minY, maxY, v1);
                px0 = px1 = maxX + offset;
                vertex(vertices, matrix, px0, py0, pz0, color, 1, 0, 0, light);
                vertex(vertices, matrix, px0, py0, pz1, color, 1, 0, 0, light);
                vertex(vertices, matrix, px0, py1, pz1, color, 1, 0, 0, light);
                vertex(vertices, matrix, px0, py1, pz0, color, 1, 0, 0, light);
            }
        }
    }

    private static float lerp(float min, float max, float value) {
        return min + (max - min) * value;
    }

    private static void vertex(VertexConsumer vertices, PoseStack.Pose matrix, float x, float y, float z, int color,
                               float normalX, float normalY, float normalZ, int light) {
        int alpha = (color >>> 24) & 0xFF;
        vertices.addVertex(matrix.pose(), x, y, z)
                .setColor((color >>> 16) & 0xFF, (color >>> 8) & 0xFF, color & 0xFF, alpha)
                .setUv(0.0F, 0.0F)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light == 0 ? LightTexture.FULL_BRIGHT : light)
                .setNormal(matrix, normalX, normalY, normalZ);
    }

    private record SurfaceTarget(ModelPart[] path, Cuboid cuboid, float paintOffset) {
        private SurfaceTarget(ModelPart[] path, Cuboid cuboid) {
            this(path, cuboid, PAINT_SURFACE_OFFSET);
        }
    }

    private record Cuboid(float x, float y, float z, float width, float height, float depth) {
    }

    private record OuterPaintTarget(ModelPart[] path, Direction sourceFace, PixelBox box,
                                    int textureX, int textureY, int textureYSegment,
                                    boolean renderStartCap, boolean renderEndCap) {
    }

    private record OuterSurfaceKey(String baseSurface, Direction sourceFace) {
        private static OuterSurfaceKey parse(String surface) {
            if (surface == null) {
                return null;
            }
            int marker = surface.indexOf("_outer_");
            if (marker < 0) {
                return null;
            }
            Direction sourceFace = parseDirection(surface.substring(marker + "_outer_".length()));
            if (sourceFace == null) {
                return null;
            }
            return new OuterSurfaceKey(surface.substring(0, marker), sourceFace);
        }

        private static Direction parseDirection(String name) {
            return switch (name) {
                case "down" -> Direction.DOWN;
                case "up" -> Direction.UP;
                case "north" -> Direction.NORTH;
                case "south" -> Direction.SOUTH;
                case "west" -> Direction.WEST;
                case "east" -> Direction.EAST;
                default -> null;
            };
        }
    }

    private record PixelBox(int x, int y, int z, int width, int height, int depth) {
    }

    private record OuterPaintFace(Direction face, int textureX, int textureY, int width, int height,
                                  PaintPoint origin, PaintPoint uStep, PaintPoint vStep, PaintPoint normal) {
    }

    private record PaintPoint(float x, float y, float z) {
        private PaintPoint add(PaintPoint other) {
            return new PaintPoint(x + other.x, y + other.y, z + other.z);
        }

        private PaintPoint multiply(float scalar) {
            return new PaintPoint(x * scalar, y * scalar, z * scalar);
        }

        private PaintPoint negate() {
            return new PaintPoint(-x, -y, -z);
        }

        private PaintPoint direction() {
            float length = (float) Math.sqrt(x * x + y * y + z * z);
            if (length <= 0.000001F) {
                return new PaintPoint(0.0F, 1.0F, 0.0F);
            }
            return new PaintPoint(x / length, y / length, z / length);
        }
    }

    private enum Edge {
        UP,
        RIGHT,
        DOWN,
        LEFT
    }

    public static void resetModel(PlayerModel model) {
        for (ModelPart part : model.root().getAllParts()) {
            part.resetPose();
            part.visible = true;
            part.skipDraw = false;
        }
    }

    public static void applyPoseData(PlayerModel model, CompoundTag data) {
        if (data == null) {
            return;
        }
        applyTorsoPose(model, data);
        applyPartPose(model.head, data, "head");
        applyPartPose(model.leftArm, data, "left_arm");
        applyPartPose(model.rightArm, data, "right_arm");
        applyPartPose(model.leftLeg, data, "left_leg");
        applyPartPose(model.rightLeg, data, "right_leg");
    }

    private static void applyTorsoPose(PlayerModel model, CompoundTag data) {
        ModelPart blendPart = getBlendPart(model.body, "torso");
        if (blendPart != null) {
            blendPart.visible = false;
        }
        TorsoBendFollower.applyPose(model,
                data.getFloatOr("pose_torso_pitch", 0.0F),
                data.getFloatOr("pose_torso_yaw", 0.0F),
                data.getFloatOr("pose_torso_roll", 0.0F),
                Math.max(0.1F, data.getFloatOr("pose_torso_scale", 1.0F)));
        if (hasBendPose(data, "torso")) {
            if (blendPart != null) {
                blendPart.visible = true;
            }
            TorsoBendFollower.apply(model,
                    data.getFloatOr("bend_torso_pitch", 0.0F),
                    data.getFloatOr("bend_torso_yaw", 0.0F),
                    data.getFloatOr("bend_torso_roll", 0.0F));
        }
    }

    private static void applyPartPose(ModelPart part, CompoundTag data, String partName) {
        applyPose(part, data, partName);
        ModelPart blendPart = getBlendPart(part, partName);
        if (blendPart != null) {
            blendPart.visible = false;
        }
        ModelPart bendPart = getBendPart(part, partName);
        if (bendPart != null) {
            applyBendPose(bendPart, data, partName);
            if (blendPart != null && hasBendPose(data, partName)) {
                blendPart.visible = true;
                applyHalfBendPose(blendPart, data, partName);
            }
        }
    }

    private static ModelPart getBendPart(ModelPart part, String partName) {
        String childName = switch (partName) {
            case "torso" -> CombinedBodyModelData.WAIST;
            case "left_arm" -> CombinedBodyModelData.LEFT_FOREARM;
            case "right_arm" -> CombinedBodyModelData.RIGHT_FOREARM;
            case "left_leg" -> CombinedBodyModelData.LEFT_LOWER_LEG;
            case "right_leg" -> CombinedBodyModelData.RIGHT_LOWER_LEG;
            default -> null;
        };
        return childName != null && part.hasChild(childName) ? part.getChild(childName) : null;
    }

    private static ModelPart getBlendPart(ModelPart part, String partName) {
        String childName = switch (partName) {
            case "torso" -> CombinedBodyModelData.WAIST_BLEND;
            case "left_arm" -> CombinedBodyModelData.LEFT_ELBOW_BLEND;
            case "right_arm" -> CombinedBodyModelData.RIGHT_ELBOW_BLEND;
            case "left_leg" -> CombinedBodyModelData.LEFT_KNEE_BLEND;
            case "right_leg" -> CombinedBodyModelData.RIGHT_KNEE_BLEND;
            default -> null;
        };
        return childName != null && part.hasChild(childName) ? part.getChild(childName) : null;
    }

    private static void applyPose(ModelPart part, CompoundTag data, String partName) {
        float degreesToRadians = (float) (Math.PI / 180.0);
        part.xRot += data.getFloatOr("pose_" + partName + "_pitch", 0.0F) * degreesToRadians;
        part.yRot += data.getFloatOr("pose_" + partName + "_yaw", 0.0F) * degreesToRadians;
        part.zRot += data.getFloatOr("pose_" + partName + "_roll", 0.0F) * degreesToRadians;
        float scale = Math.max(0.1F, data.getFloatOr("pose_" + partName + "_scale", 1.0F));
        part.xScale *= scale;
        part.yScale *= scale;
        part.zScale *= scale;
    }

    private static void applyBendPose(ModelPart part, CompoundTag data, String partName) {
        float degreesToRadians = (float) (Math.PI / 180.0);
        part.xRot += data.getFloatOr("bend_" + partName + "_pitch", 0.0F) * degreesToRadians;
        part.yRot += data.getFloatOr("bend_" + partName + "_yaw", 0.0F) * degreesToRadians;
        part.zRot += data.getFloatOr("bend_" + partName + "_roll", 0.0F) * degreesToRadians;
    }

    private static void applyHalfBendPose(ModelPart part, CompoundTag data, String partName) {
        float degreesToRadians = (float) (Math.PI / 180.0);
        part.xRot += data.getFloatOr("bend_" + partName + "_pitch", 0.0F) * 0.5F * degreesToRadians;
        part.yRot += data.getFloatOr("bend_" + partName + "_yaw", 0.0F) * 0.5F * degreesToRadians;
        part.zRot += data.getFloatOr("bend_" + partName + "_roll", 0.0F) * 0.5F * degreesToRadians;
    }

    private static boolean hasBendPose(CompoundTag data, String partName) {
        return data.getFloatOr("bend_" + partName + "_pitch", 0.0F) != 0.0F
                || data.getFloatOr("bend_" + partName + "_yaw", 0.0F) != 0.0F
                || data.getFloatOr("bend_" + partName + "_roll", 0.0F) != 0.0F;
    }


    private static void applyPlacementTransform(PoseStack matrices, CompoundTag data) {
        if (data == null) {
            return;
        }
        matrices.translate(
                data.getFloatOr("pose_model_offset_x", 0.0F),
                data.getFloatOr("pose_model_offset_y", 0.0F),
                data.getFloatOr("pose_model_offset_z", 0.0F));
        matrices.mulPose(Axis.XP.rotationDegrees(data.getFloatOr("pose_model_pitch", 0.0F)));
        matrices.mulPose(Axis.YP.rotationDegrees(-data.getFloatOr("pose_model_yaw", 0.0F)));
        matrices.mulPose(Axis.ZP.rotationDegrees(data.getFloatOr("pose_model_roll", 0.0F)));
        float scale = Math.max(0.1F, data.getFloatOr("pose_model_scale", 1.0F)) * data.getFloatOr("corpse_scale", 1.0F);
        matrices.scale(scale, scale, scale);
    }

    private static void applyTrueSkeletalPlacementTransform(PoseStack matrices, CompoundTag data) {
        if (data == null) {
            return;
        }
        matrices.translate(
                data.getFloatOr("pose_model_offset_x", 0.0F),
                data.getFloatOr("pose_model_offset_y", 0.0F),
                data.getFloatOr("pose_model_offset_z", 0.0F));
        matrices.mulPose(Axis.XP.rotationDegrees(-data.getFloatOr("pose_model_pitch", 0.0F)));
        matrices.mulPose(Axis.YP.rotationDegrees(data.getFloatOr("pose_model_yaw", 0.0F)));
        matrices.mulPose(Axis.ZP.rotationDegrees(-data.getFloatOr("pose_model_roll", 0.0F)));
        float scale = Math.max(0.1F, data.getFloatOr("pose_model_scale", 1.0F)) * data.getFloatOr("corpse_scale", 1.0F);
        matrices.scale(scale, scale, scale);
    }

    @Override
    public void getExtents(Set<Vector3f> vertices) {
        PoseStack matrixStack = new PoseStack();
        matrixStack.translate(0.5F, 1.0F, 0.5F);
        matrixStack.scale(-1.0F, -1.0F, 1.0F);
        this.model.root().getExtentsForGui(matrixStack, vertices);
    }

    public static class Unbaked extends BodyPartSpecialModelRenderer.Unbaked {
        public static final MapCodec<com.kuilunfuzhe.monvhua.renderer.body.special.CombinedBodySpecialModelRenderer.Unbaked> CODEC = MapCodec.unit(com.kuilunfuzhe.monvhua.renderer.body.special.CombinedBodySpecialModelRenderer.Unbaked::new);

        @Override
        public MapCodec<com.kuilunfuzhe.monvhua.renderer.body.special.CombinedBodySpecialModelRenderer.Unbaked> type() {
            return CODEC;
        }

        @Override
        public BodyPartSpecialModelRenderer bake(EntityModelSet entityModels) {
            return new CombinedBodySpecialModelRenderer(entityModels);
        }
    }
}
