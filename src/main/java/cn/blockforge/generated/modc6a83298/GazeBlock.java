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

/*
 * hiromagic —— 本模组的创作者及拥有者仅属于：寒墨霜笙。
 * 保留所有权利（All Rights Reserved），未经许可不得分发、修改或商用。
 */
package cn.blockforge.generated.modc6a83298;

import com.mojang.serialization.MapCodec;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * "目光"系方块（两个颜色版本共用本类）：一格内最多叠 3 只眼球（蜡烛/海泡菜式），
 * 全部使用用户提供的原图贴图。
 * · {@code crimson=true} → "猩红凝视"（渲染时整体染成猩红）；
 * · {@code crimson=false} → "目光"（严格按贴图原色渲染）。
 * 除颜色外，两者逻辑与素材完全一致。
 *
 * 规则（对齐光源方块）：
 * · 无实体碰撞体积，任何生物能直接穿过；
 * · 轮廓线是完整的 1×1 方块，且只有手持对应物品时可见（{@link CollisionContext#isHoldingItem}），
 *   不拿着连准星都对不上；服务端另有 PlayerBlockBreakEvents 兜底，
 *   手持判定不过就拒绝破坏（创造也一样）；
 * · 破坏时掉落数量 = 本格叠了几只眼；
 * · 方块本体不画模型（INVISIBLE），眼球全部由方块实体渲染器现画：
 *   放下那一刻每只眼在本格 1×1 范围内随机位置、随机大小、随机贴图组
 *   （种子存在 {@link GazeBlockEntity}，堆叠时旧眼不动、新眼再随机一份），
 *   整组眼球朝放置者方向偏一点随机角度**定死**（{@link #setPlacedBy} 写入），
 *   之后眼球不再转向——只有瞳孔在眼眶里乱转（无目标时）
 *   或指向 4 格内带 View/Execution 标签单位的头部（有目标时），
 *   优先级与"最先进入"规则见 {@link GazeBlockEntity}。
 */
public class GazeBlock extends BaseEntityBlock {
    public static final MapCodec<GazeBlock> CODEC = simpleCodec(GazeBlock::new);
    private final boolean crimson;

    /** 本格眼球数：1~3。 */
    public static final IntegerProperty EYES = IntegerProperty.create("eyes", 1, 3);
    public static final int MAX_EYES = 3;

    /** 轮廓箱：完整 1×1 方块，只在手持视线物品时给（光源方块同款障眼法）。 */
    private static final VoxelShape OUTLINE = Shapes.block();

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    public GazeBlock(Properties settings) {
        this(settings, false);
    }

    public GazeBlock(Properties settings, boolean crimson) {
        super(settings);
        this.crimson = crimson;
        registerDefaultState(getStateDefinition().any()
            .setValue(EYES, 1)
            .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(EYES, BlockStateProperties.HORIZONTAL_FACING);
    }

    /**
     * 放置：对着已有的视线再放一只眼 → 眼数 +1（整组朝向保持第一次放置时的不变）；
     * 新放一格时先在本格随机位置生成眼球（种子推导），再把整组眼球转向放置者，
     * 并叠一份随机扰动让"放下时的面向"更多变——之后眼球就固定了，只有瞳孔跟随目标。
     */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        BlockState current = ctx.getLevel().getBlockState(ctx.getClickedPos());
        if (current.is(this)) {
            int count = current.getValue(EYES);
            if (count < MAX_EYES) {
                return current.setValue(EYES, count + 1);
            }
        }
        return defaultBlockState()
            .setValue(EYES, 1)
            .setValue(BlockStateProperties.HORIZONTAL_FACING, ctx.getHorizontalDirection());
    }

    /** 方块落位：第一只眼的那一格记下"放下那一刻"的固定朝向（堆叠加眼不重定向）。 */
    @Override
    public void setPlacedBy(Level world, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        if (world.isClientSide || placer == null || state.getValue(EYES) != 1) {
            return;
        }
        if (!(world.getBlockEntity(pos) instanceof GazeBlockEntity be)) {
            return;
        }
        Vec3 toPlacer = placer.getEyePosition().subtract(Vec3.atCenterOf(pos));
        double len = toPlacer.length();
        if (len < 1.0e-3) {
            return;   // 放置者正好卡在方块中心，方向无意义，保持默认朝向
        }
        double vx = toPlacer.x / len;
        double vy = toPlacer.y / len;
        double vz = toPlacer.z / len;
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        // 基准 = 正对放置者；再叠加随机偏航 ±45°、俯仰 ±20°、翻滚 ±15°，
        // 眼球放下的姿态因此各不相同，但都大致朝着当时站在旁边的人
        float yaw = (float) (Math.atan2(vx, vz) + rnd.nextDouble(-0.785, 0.785));
        float pitch = (float) Mth.clamp(
            -Math.asin(Mth.clamp(vy, -1.0, 1.0)) + rnd.nextDouble(-0.349, 0.349),
            -1.4, 1.4);
        float roll = (float) rnd.nextDouble(-0.262, 0.262);
        be.setGazeOrientation(yaw, pitch, roll);
    }

    /** 允许把眼珠"叠"进已有的视线格（蜡烛式）。 */
    @Override
    protected boolean canBeReplaced(BlockState state, BlockPlaceContext ctx) {
        return state.is(this) && state.getValue(EYES) < MAX_EYES;
    }

    public boolean isCrimson() {
        return crimson;
    }

    /** 这个方块对应的物品；两个颜色版本各自只能用自己的物品破坏。 */
    public net.minecraft.world.item.Item getGazeItem() {
        return crimson ? GeneratedMod.GAZE_ITEM : GeneratedMod.PLAIN_GAZE_ITEM;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        // 只有手持对应颜色的物品才显形（光源方块同理）：不拿着，准星都瞄不到它
        if (context.isHoldingItem(getGazeItem())) {
            return OUTLINE;
        }
        return Shapes.empty();
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        return Shapes.empty();
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state) {
        return true;
    }

    @Override
    protected float getShadeBrightness(BlockState state, BlockGetter world, BlockPos pos) {
        return 1.0f;
    }

    /** 掉落数量 = 本格眼数（不走战利品表）。 */
    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder builder) {
        return List.of(new ItemStack(getGazeItem(), state.getValue(EYES)));
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new GazeBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level world, BlockState state, BlockEntityType<T> type) {
        return world.isClientSide
            ? null
            : createTickerHelper(type, GeneratedMod.GAZE_BLOCK_ENTITY, GazeBlockEntity::serverTick);
    }
}
