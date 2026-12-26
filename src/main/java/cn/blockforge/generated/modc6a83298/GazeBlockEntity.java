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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * "视线"方块实体：服务端每 4 tick 扫一次半径 4 格，
 * 找出带命令标签 View / Execution 的单位并选定盯梢目标：
 *
 * · Execution 优先于 View（不管谁先进入范围）；
 * · 同一优先级内盯"最先进入范围"的那个——用 seenOrder 记住进入顺序，
 *   离开范围/摘标签/死亡就出列，重新进入算新进入；
 * · 目标以网络实体 id 同步给客户端（实体移动时客户端自己按 id 取头部坐标，
 *   零持续发包），渲染器据此转动瞳孔；没有目标时瞳孔在眼眶里随机乱转。
 */
public class GazeBlockEntity extends BlockEntity {
    public static final String TAG_VIEW = "View";
    public static final String TAG_EXECUTION = "Execution";
    /** 盯梢半径（格）。 */
    public static final double RADIUS = 4.0;
    private static final int SCAN_INTERVAL = 4;

    /** 当前锁定目标的网络实体 id，-1 = 没有目标。服务端权威，经更新包同步到客户端。 */
    private int targetEntityId = -1;
    /**
     * 本格眼球布局的随机种子：决定每只眼在 1×1 方块内的位置/大小/贴图组
     * （推导规则见 client.GazeLayout）。放置时生成一次，随存档保存并同步客户端；
     * 堆叠加眼只是多推导一只，旧眼的位置大小不变。
     */
    private long layoutSeed = java.util.concurrent.ThreadLocalRandom.current().nextLong();
    /**
     * 整组眼球的朝向（弧度，绕 Y 偏航 / 绕 X 俯仰 / 绕 Z 翻滚）：
     * 放置那一刻对准放置者、再叠上随机扰动，之后**固定不变**——
     * 眼球不会像告示牌那样一直追着玩家转，只有瞳孔会跟随目标。
     * 服务端放置时写入，随存档保存并同步客户端。
     */
    private float gazeYaw;
    private float gazePitch;
    private float gazeRoll;
    /** 服务端：按"最先进入范围"顺序记住的候选实体 id。 */
    private final List<Integer> seenOrder = new ArrayList<>();
    private int tickCounter;

    /** 仅客户端渲染用：每只眼瞳孔当前偏移（向目标平滑插值，避免瞬移）。 */
    public final float[] pupilX = new float[GazeBlock.MAX_EYES];
    public final float[] pupilY = new float[GazeBlock.MAX_EYES];

    public GazeBlockEntity(BlockPos pos, BlockState state) {
        super(GeneratedMod.GAZE_BLOCK_ENTITY, pos, state);
    }

    public int getTargetEntityId() {
        return targetEntityId;
    }

    public long getLayoutSeed() {
        return layoutSeed;
    }

    public float getGazeYaw() {
        return gazeYaw;
    }

    public float getGazePitch() {
        return gazePitch;
    }

    public float getGazeRoll() {
        return gazeRoll;
    }

    /**
     * 服务端放置时写入整组眼球的固定朝向，并推给客户端
     * （眼球放下后就不再转向，所以只需同步这一次）。
     */
    public void setGazeOrientation(float yaw, float pitch, float roll) {
        this.gazeYaw = yaw;
        this.gazePitch = pitch;
        this.gazeRoll = roll;
        setChanged();
        if (level instanceof ServerLevel serverWorld) {
            serverWorld.getChunkSource().blockChanged(worldPosition);
        }
    }

    /** 方块 getTicker 挂进来的服务端 tick。 */
    public static void serverTick(Level world, BlockPos pos, BlockState state, GazeBlockEntity be) {
        if (++be.tickCounter % SCAN_INTERVAL != 0) return;

        AABB box = AABB.ofSize(Vec3.atCenterOf(pos), RADIUS * 2.0, RADIUS * 2.0, RADIUS * 2.0);
        Map<Integer, Entity> present = new HashMap<>();
        for (Entity entity : world.getEntities((Entity) null, box, e -> true)) {
            if (entity.isRemoved() || !entity.isAlive()) continue;
            boolean execution = entity.getTags().contains(TAG_EXECUTION);
            boolean view = entity.getTags().contains(TAG_VIEW);
            if (!execution && !view) continue;
            present.put(entity.getId(), entity);
            if (!be.seenOrder.contains(entity.getId())) {
                be.seenOrder.add(entity.getId());
            }
        }
        be.seenOrder.removeIf(id -> !present.containsKey(id));

        // Execution 优先，其次 View；同级按进入顺序（seenOrder 即进入顺序表）
        int target = firstWithTag(be.seenOrder, present, TAG_EXECUTION);
        if (target == -1) target = firstWithTag(be.seenOrder, present, TAG_VIEW);

        if (target != be.targetEntityId) {
            be.targetEntityId = target;
            be.setChanged();
            ((ServerLevel) world).getChunkSource().blockChanged(pos);
        }
    }

    private static int firstWithTag(List<Integer> order, Map<Integer, Entity> present, String tag) {
        for (int id : order) {
            Entity entity = present.get(id);
            if (entity != null && entity.getTags().contains(tag)) return id;
        }
        return -1;
    }

    // ------- 目标 id 的存档与客户端同步（走原版方块实体更新包通道） -------

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithFullMetadata(registries);
    }

    @Override
    protected void saveAdditional(ValueOutput view) {
        super.saveAdditional(view);
        // targetEntityId 是运行期实体网络 id，不写进存档：重启/区块重载后 id 可能复用，
        // 客户端应拿到 -1，再由 serverTick 在 4 tick 内重新选中并同步。
        view.putLong("GazeSeed", layoutSeed);
        view.putFloat("GazeYaw", gazeYaw);
        view.putFloat("GazePitch", gazePitch);
        view.putFloat("GazeRoll", gazeRoll);
    }

    @Override
    protected void loadAdditional(ValueInput view) {
        super.loadAdditional(view);
        targetEntityId = -1;
        layoutSeed = view.getLongOr("GazeSeed", layoutSeed);
        gazeYaw = view.getFloatOr("GazeYaw", gazeYaw);
        gazePitch = view.getFloatOr("GazePitch", gazePitch);
        gazeRoll = view.getFloatOr("GazeRoll", gazeRoll);
    }
}
