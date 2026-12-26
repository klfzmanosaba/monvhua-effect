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

import cn.blockforge.generated.modc6a83298.entity.FlyingStackEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 破门而入 / 投掷 的弹射物渲染器。
 *
 * 外观是"那块东西本身"、拿在手里的正常大小：
 * · 实体方块物品（门、活板门、石头这类有碰撞体积的）画整块方块模型；
 * · 其余物品（剑、工具，以及种子、花草这种没有碰撞体积的方块物品）
 *   用 ItemDisplayContext.NONE 解析模型——
 *   刻意不用掉落物那套 GROUND 上下文（它自带 0.25 倍压扁变换，
 *   剑丢出去就像地上掉了根针），拿到的是"原始 1 格见方"的模型，
 *   再乘 0.85 的系数还原到手持大小，绕自身质心翻滚。
 *
 * 飞行姿态：
 * · 工具等普通物品——竖直平面内持续翻转（刀身竖着、绕飞行方向上的水平横轴
 *   向前翻筋斗着飞出去，像甩出去的飞刀），不再固定某个朝向"头朝前"平移；
 * · 门/方块等大件——绕一条按实体编号随机确定的轴缓慢自然翻滚。
 * 停住后翻滚定格，并按落地命中的方块面把物件"平贴"过去：
 * 门板拍在地上就是躺着的门板，靠在墙上就是立着的门板。
 */
public class StackProjectileRenderer extends EntityRenderer<FlyingStackEntity, StackProjectileRenderer.StackState> {

    /** 非方块物品的显示倍率：NONE 上下文原始尺寸是 1 格见方，0.85 ≈ 手持大小。 */
    private static final float ITEM_SCALE = 0.85f;
    /** 工具沿竖直平面翻滚的速度：约 14 tick 一圈，翻转清晰可见又不像螺旋桨。 */
    private static final float TOOL_SPIN_RATE = (float) (Math.PI * 2.0 / 14.0);
    /** 出手时刀身略向前倾，随后持续绕横轴翻转。 */
    private static final float TOOL_INITIAL_TILT = 0.28f;

    private final BlockRenderDispatcher blockRenderManager;
    private final ItemModelResolver itemModelManager;

    public StackProjectileRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.blockRenderManager = Minecraft.getInstance().getBlockRenderer();
        this.itemModelManager = context.getItemModelResolver();
    }

    /** 渲染状态：携带物品 + 翻滚种子 + 是否已钉住（含钉住时贴的面）。 */
    public static class StackState extends EntityRenderState {
        public ItemStack stack = ItemStack.EMPTY;
        /** 按"手持原样"解析的物品模型（不带任何展示变换）。 */
        public final ItemStackRenderState item = new ItemStackRenderState();
        public boolean landed;
        /** 是否按整块方块模型画（门/方块）：大件翻滚要更慢更稳。 */
        public boolean blockModel;
        /** 翻滚节奏由实体编号决定，同一实体在所有客户端表现一致。 */
        public int seed;
        /** 翻滚到第几格（含插值小数），钉住后由实体冻结。 */
        public float spin;
        /** 弹体行进方向（度数），工具用它把竖直翻滚面对准飞行方向。 */
        public float travelYaw;
        public int landSide;
    }

    @Override
    public StackState createRenderState() {
        return new StackState();
    }

    @Override
    public void extractRenderState(FlyingStackEntity entity, StackState state, float tickDelta) {
        super.extractRenderState(entity, state, tickDelta);
        state.stack = entity.getItem();
        // 只有"实体方块"（有碰撞体积，如石头、门板、原木）才按整块方块模型画。
        // 1.21.8 的作物种子物品本身就是方块物品（南瓜种子=南瓜苗方块、小麦种子=小麦方块…），
        // 花草枯叶堆同理：它们没有碰撞体积。以前这里只要"是方块模型"就整块画出来，
        // 丢出去的种子钉在地上时看上去就像"没耕地也种下去了"——那只是渲染假象，
        // 世界里并没有任何方块被放置（原版种植校验也从来没被绕过）。现在跟物理侧
        // isSolidBlockStack 同一把尺子：没碰撞体积的一律画成物品图标（飞行翻滚、落地平躺）。
        boolean drawsAsBlock = !state.stack.isEmpty() && state.stack.getItem() instanceof BlockItem blockItem
            && blockItem.getBlock().defaultBlockState().getRenderShape() == RenderShape.MODEL
            && FlyingStackEntity.isSolidBlockStack(state.stack);
        if (!state.stack.isEmpty() && !drawsAsBlock) {
            itemModelManager.updateForTopItem(state.item, state.stack,
                ItemDisplayContext.NONE, entity.level(), null, entity.getId());
        }
        state.landed = entity.isLanded();
        state.blockModel = drawsAsBlock;
        state.seed = entity.getId();
        // 用服务端/本地共同的 age 计数做翻滚角，插值帧也连续
        state.spin = entity.spinAge() + tickDelta;
        state.travelYaw = entity.getYRot();
        state.landSide = entity.getLandSide();
    }

    /** 黄金比散列：由实体编号得到 [0,1) 的稳定伪随机数。 */
    private static float frac(int seed, int salt) {
        double v = Math.sin(seed * 12.9898 + salt * 78.233) * 43758.5453;
        return (float) (v - Math.floor(v));
    }

    /**
     * 工具的竖直翻滚：先把翻滚平面转到与飞行方向垂直，再绕水平横轴持续翻转。
     * 物品模型自身的上下方向不受弹体 pitch/yaw 牵引，因此看到的是刀身竖着旋转前进，
     * 而不是枪头/刀头固定朝前平移。
     */
    private void applyToolSpin(StackState state, PoseStack matrices) {
        matrices.mulPose(new Quaternionf().rotateY(-state.travelYaw * Mth.DEG_TO_RAD));
        matrices.mulPose(new Quaternionf().rotateX(state.spin * TOOL_SPIN_RATE + TOOL_INITIAL_TILT));
    }

    /** 飞行中的自然翻滚：随机轴 + 缓慢转速，绕质心轻轻打转——是"抡出去的板子"，不是直升机。 */
    private void applyTumble(StackState state, PoseStack matrices) {
        float ax = frac(state.seed, 1) * 2.0f - 1.0f;
        float ay = frac(state.seed, 2) * 2.0f - 1.0f;
        float az = frac(state.seed, 3) * 2.0f - 1.0f;
        if (state.blockModel) {
            // 大件压住"绕竖轴打转"的分量：门板主要前后翻，不会像陀螺一样水平转圈
            ay *= 0.3f;
        }
        Vector3f axis = new Vector3f(ax, ay, az);
        if (axis.lengthSquared() < 0.001f) axis.set(0.3f, 1.0f, -0.2f);
        axis.normalize();
        // 门/方块 0.03~0.07、工具 0.06~0.11 弧度/tick：两三秒才翻一圈，
        // 看得出在自然翻转，但绝不疯转
        float rate = state.blockModel
            ? 0.03f + frac(state.seed, 4) * 0.04f
            : 0.06f + frac(state.seed, 4) * 0.05f;
        matrices.mulPose(new Quaternionf().rotationAxis(state.spin * rate, axis));
        // 沿行进方向带一点侧倾，弱化"纸片感"
        matrices.mulPose(new Quaternionf().rotationZ((float) Math.sin(state.spin * 0.13f) * 0.14f));
    }

    /** 停住后：绕"模型贴地法线 → 命中面法线"旋转，再把物件按面躺平。 */
    private void applyRest(StackState state, PoseStack matrices, boolean blockItem) {
        Direction side = Direction.from3DDataValue(Math.min(state.landSide, 5));
        // 方块模型默认底面是 -Y；原始物品面片的正面是 +Z
        Vector3f to = new Vector3f(side.step());
        Vector3f from = blockItem ? new Vector3f(0.0f, -1.0f, 0.0f) : new Vector3f(0.0f, 0.0f, 1.0f);
        matrices.mulPose(new Quaternionf().rotationTo(from, to));
        matrices.mulPose(new Quaternionf().rotationY(frac(state.seed, 5) * (float) Math.PI * 2.0f));
    }

    @Override
    public void render(StackState state, PoseStack matrices, MultiBufferSource providers, int light) {
        matrices.pushPose();
        ItemStack stack = state.stack;
        if (!stack.isEmpty() && stack.getItem() instanceof BlockItem blockItem
            && FlyingStackEntity.isSolidBlockStack(stack)) {
            BlockState blockState = blockItem.getBlock().defaultBlockState();
            if (blockState.getRenderShape() == RenderShape.MODEL) {
                if (state.landed) applyRest(state, matrices, true);
                else applyTumble(state, matrices);
                if (blockState.hasProperty(DoorBlock.HALF)) {
                    // 门是两格高的方块：只画默认态就只有"下半扇门"。
                    // 这里下半扇往下挪半格、上半扇往上挪半格，拼成一整扇门飞出去。
                    BlockState upper = blockState.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER);
                    var lowerBuffer = providers.getBuffer(ItemBlockRenderTypes.getMovingBlockRenderType(blockState));
                    var upperBuffer = providers.getBuffer(ItemBlockRenderTypes.getMovingBlockRenderType(upper));
                    var lowerModel = blockRenderManager.getBlockModel(blockState);
                    var upperModel = blockRenderManager.getBlockModel(upper);
                    matrices.pushPose();
                    matrices.translate(-0.5, -1.0, -0.5);
                    ModelBlockRenderer.renderModel(matrices.last(), lowerBuffer, lowerModel,
                        1.0f, 1.0f, 1.0f, light, OverlayTexture.NO_OVERLAY);
                    matrices.popPose();
                    matrices.pushPose();
                    matrices.translate(-0.5, 0.0, -0.5);
                    ModelBlockRenderer.renderModel(matrices.last(), upperBuffer, upperModel,
                        1.0f, 1.0f, 1.0f, light, OverlayTexture.NO_OVERLAY);
                    matrices.popPose();
                } else {
                    matrices.translate(-0.5, -0.5, -0.5);
                    ModelBlockRenderer.renderModel(matrices.last(),
                        providers.getBuffer(ItemBlockRenderTypes.getMovingBlockRenderType(blockState)),
                        blockRenderManager.getBlockModel(blockState),
                        1.0f, 1.0f, 1.0f, light, OverlayTexture.NO_OVERLAY);
                }
                matrices.popPose();
                super.render(state, matrices, providers, light);
                return;
            }
        }
        // 非方块物品：手持大小的原始模型，绕自身质心边飞边自然翻转
        if (!state.item.isEmpty()) {
            if (state.landed) applyRest(state, matrices, false);
            else applyToolSpin(state, matrices);
            matrices.scale(ITEM_SCALE, ITEM_SCALE, ITEM_SCALE);
            AABB box = state.item.getModelBoundingBox();
            matrices.translate(-(box.minX + box.maxX) / 2.0, -(box.minY + box.maxY) / 2.0, -(box.minZ + box.maxZ) / 2.0);
            state.item.render(matrices, providers, light, OverlayTexture.NO_OVERLAY);
        }
        matrices.popPose();
        super.render(state, matrices, providers, light);
    }
}
