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

import cn.blockforge.generated.modc6a83298.VisionGhostPayload;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.entity.state.PlayerRenderState;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.client.resources.model.EquipmentAssetManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * 幻视能力三"过往之影"的客户端显示器。
 *
 * 服务端只发送录像帧，不生成真实实体；这里为每一帧创建一个不加入世界的
 * OtherClientPlayerEntity，并在世界渲染钩子里同时手绘。这样整段轨迹会一次性
 * 显现出来，而不是从第一帧逐个播放到最后一帧。
 *
 * 所有虚影默认持续一分钟；收到空帧清场包（被沉默、失去标签或换维度）时立即
 * 销毁。
 *
 * 故障隔离（r105 重做，修"能力三一旦出错就永久哑火"）：
 * - 任何一步抛异常都只结束"这一次"的播放，不再把整个虚影功能永久关掉；
 *   下一次施法照样重试，日志里只完整打印第一次的堆栈（搜 hiromagic-client）。
 * - 单个虚影出错只丢掉那一个虚影，其余轨迹点照常显现。
 * - 这里绝不向全局客户端钩子抛异常：虚影坏了也不该让按键、HUD 和其他魔法跟着失灵。
 */
public final class VisionGhostClient {
    private static final Logger LOGGER = LoggerFactory.getLogger("hiromagic-client");

    /** 能力三的显示时长：与脚印显现和寻迹信息保持一致。 */
    private static final int SKILL_DURATION_TICKS = 1200;
    /** 最后四秒逐渐淡出，避免技能结束时突然消失。 */
    private static final int FADE_TICKS = 80;
    /** 超出这个距离的轨迹点不画，避免长轨迹影响帧率。 */
    private static final double MAX_RENDER_DISTANCE_SQUARED = 128.0 * 128.0;
    /** 半透明黑灰色；同一段轨迹的多个虚影叠加后仍能看清。 */
    private static final int BASE_MIX = 0x8FD8D8D8;
    /** 连续失败到这个数量就歇一秒（跳过若干渲染调用），避免每帧刷日志/刷 GL 状态。 */
    private static final int FAILURE_BACKOFF = 3;
    private static final VisionGhostPayload.Frame[] NO_FRAMES = new VisionGhostPayload.Frame[0];
    private static final RemotePlayer[] NO_GHOSTS = new RemotePlayer[0];
    private static final ByteBufferBuilder GHOST_ALLOCATOR = new ByteBufferBuilder(65536);

    private static GhostPlayerRenderer renderer;
    private static RemotePlayer[] ghosts = NO_GHOSTS;
    private static VisionGhostPayload.Frame[] frames = NO_FRAMES;
    private static final Map<AbstractClientPlayer, VisionGhostPayload.Frame> FRAME_BY_GHOST =
        new IdentityHashMap<>();
    private static final Map<AbstractClientPlayer, Float> PHASE_BY_GHOST =
        new IdentityHashMap<>();
    private static int remainingTicks;
    private static boolean playing;
    /** 连续异常次数（成功渲染/成功摆帧即清零）。 */
    private static int failures;
    /** 完整堆栈只在本次游戏打印第一次，之后只留一行摘要。 */
    private static boolean firstErrorLogged;
    /** 渲染连续失败后的冷却帧数（防止每帧重试刷爆日志）。 */
    private static int renderCooldown;

    private VisionGhostClient() {
    }

    // ---------------------------------------------------------------- 服务端包入口

    /** 收到完整轨迹包就一次性摆好所有虚影；空帧包代表立刻清场。 */
    public static void apply(VisionGhostPayload payload) {
        if (payload.frames().length == 0) {
            stop();
            return;
        }
        Minecraft client = Minecraft.getInstance();
        if (client.level == null) {
            stop();
            return;
        }
        try {
            if (renderer == null) renderer = new GhostPlayerRenderer(buildContext(client));

            // 皮肤档案与渲染上下文整段共用一次即可：以前每帧 new 一个 GameProfile
            // 并查一次皮肤，40 帧就是 40 次档案构造，白白多出一大片可能出错的入口。
            PlayerSkin textures = lookupSkin(client, payload);
            List<RemotePlayer> built = new ArrayList<>(payload.frames().length);
            List<VisionGhostPayload.Frame> kept = new ArrayList<>(payload.frames().length);
            for (VisionGhostPayload.Frame frame : payload.frames()) {
                if (!isSane(frame)) continue; // 脏数据（NaN/越界坐标）直接跳过，别让它拖垮整段
                try {
                    RemotePlayer ghost = newGhost(client, payload, textures);
                    applyFrame(ghost, frame);
                    built.add(ghost);
                    kept.add(frame);
                } catch (Throwable t) {
                    // 单个虚影摆不出来：丢这一个，其余照常显现
                    report("摆放单个虚影", t);
                }
            }
            if (built.isEmpty()) {
                // 整段都摆不出来：只结束本次播放，下次施法仍然重试（不再永久停用）
                stop();
                return;
            }
            stop();
            frames = kept.toArray(NO_FRAMES);
            FRAME_BY_GHOST.clear();
            PHASE_BY_GHOST.clear();
            for (int i = 0; i < built.size(); i++) {
                FRAME_BY_GHOST.put(built.get(i), frames[i]);
                PHASE_BY_GHOST.put(built.get(i), (i & 1) == 0 ? 0.0F : (float) Math.PI);
            }
            ghosts = built.toArray(NO_GHOSTS);
            remainingTicks = SKILL_DURATION_TICKS;
            playing = true;
            renderCooldown = 0;
        } catch (Throwable t) {
            report("接收虚影数据", t);
            stop();
        }
    }

    /** 世界失效（退档/切服）时调用：只清本地状态，不碰网络。 */
    public static void reset() {
        stop();
        failures = 0;
        renderCooldown = 0;
    }

    private static void stop() {
        playing = false;
        remainingTicks = 0;
        FRAME_BY_GHOST.clear();
        PHASE_BY_GHOST.clear();
        frames = NO_FRAMES;
        ghosts = NO_GHOSTS;
    }

    // ---------------------------------------------------------------- 假人构造

    private static PlayerSkin lookupSkin(Minecraft client, VisionGhostPayload payload) {
        try {
            return client.getSkinManager().getInsecureSkin(profileFor(payload));
        } catch (Throwable t) {
            // 皮肤读不到不影响回放：交给假人走默认皮肤
            report("读取皮肤档案", t);
            return null;
        }
    }

    private static GameProfile profileFor(VisionGhostPayload payload) {
        GameProfile profile = new GameProfile(payload.targetUuid(), payload.targetName());
        if (!payload.skinValue().isEmpty()) {
            profile.getProperties().put("textures", new Property("textures",
                payload.skinValue(), payload.skinSignature().isEmpty() ? null : payload.skinSignature()));
        }
        return profile;
    }

    private static RemotePlayer newGhost(Minecraft client, VisionGhostPayload payload,
                                                    PlayerSkin textures) {
        GameProfile profile = profileFor(payload);
        if (textures == null) {
            // 皮肤读取失败：假人用原版默认皮肤，其余回放照常
            return new RemotePlayer(client.level, profile);
        }
        // 假人不在玩家列表里，覆写成按录像包里的 textures 属性解析皮肤。
        return new RemotePlayer(client.level, profile) {
            @Override
            public PlayerSkin getSkin() {
                return textures;
            }
        };
    }

    /** 帧数据合法性兜底：坐标/朝向必须是有限数，否则会画到"宇宙外面"或直接炸渲染。 */
    private static boolean isSane(VisionGhostPayload.Frame frame) {
        return frame != null
            && Float.isFinite(frame.x()) && Float.isFinite(frame.y()) && Float.isFinite(frame.z())
            && Float.isFinite(frame.yaw()) && Float.isFinite(frame.pitch());
    }

    private static EntityRendererProvider.Context buildContext(Minecraft client) {
        return new EntityRendererProvider.Context(
            client.getEntityRenderDispatcher(),
            client.getItemModelResolver(),
            client.getMapRenderer(),
            client.getBlockRenderer(),
            client.getResourceManager(),
            client.getEntityModels(),
            new EquipmentAssetManager(),
            client.font);
    }

    // ---------------------------------------------------------------- 同时摆放全部帧

    /** 把一个虚影固定在录像帧的位置、朝向、姿势和手持物品上。 */
    private static void applyFrame(RemotePlayer ghost, VisionGhostPayload.Frame frame) {
        ghost.snapTo(frame.x(), frame.y(), frame.z(), frame.yaw(), frame.pitch());
        ghost.xOld = frame.x();
        ghost.yOld = frame.y();
        ghost.zOld = frame.z();
        ghost.setYBodyRot(frame.yaw());
        ghost.setYHeadRot(frame.yaw());
        boolean swimming = (frame.mask() & VisionGhostPayload.MASK_SWIMMING) != 0;
        boolean sneaking = (frame.mask() & VisionGhostPayload.MASK_SNEAK) != 0;
        ghost.setShiftKeyDown(sneaking);
        ghost.setPose(swimming ? Pose.SWIMMING
            : sneaking ? Pose.CROUCHING : Pose.STANDING);
        ghost.setSprinting((frame.mask() & VisionGhostPayload.MASK_SPRINT) != 0);
        if (frame.mainHand() != null) ghost.setItemSlot(EquipmentSlot.MAINHAND, frame.mainHand());
        if (frame.offHand() != null) ghost.setItemSlot(EquipmentSlot.OFFHAND, frame.offHand());
        if ((frame.mask() & VisionGhostPayload.MASK_SWING) != 0) {
            ghost.swinging = true;
            ghost.swingTime = 3;
            // 固定在挥剑中段：每个残影都是一张动作截帧，而不是整组一起循环。
            ghost.attackAnim = 0.58F;
            ghost.swingingArm = InteractionHand.MAIN_HAND;
        } else {
            ghost.swinging = false;
            ghost.attackAnim = 0.0F;
        }
    }

    /** 每客户端 tick 只负责保持整段轨迹存在；每具虚影的动作姿态保持在收到的那一帧。 */
    public static void tick(Minecraft client) {
        if (!playing) return;
        if (client.level == null || ghosts.length != frames.length) {
            stop();
            return;
        }
        if (--remainingTicks <= 0) {
            stop();
            return;
        }
    }

    // ---------------------------------------------------------------- 手绘渲染

    /** 世界画完后同时绘制所有轨迹点；被沉默后收到清场包会让 playing 立即变 false。 */
    public static void renderWorld(WorldRenderContext context) {
        if (!playing || renderer == null || ghosts.length == 0) return;
        if (renderCooldown > 0) {
            renderCooldown--;
            return;
        }
        Camera camera = context.camera();
        if (camera == null || !camera.isInitialized()) return;
        Vec3 cam = camera.getPosition();
        float fade = remainingTicks < FADE_TICKS
            ? Math.max(0.0F, remainingTicks / (float) FADE_TICKS) : 1.0F;
        renderer.mixColor = withAlpha(BASE_MIX, (int) (0x8F * fade));

        PoseStack matrices = new PoseStack();
        MultiBufferSource.BufferSource immediate = MultiBufferSource.immediate(GHOST_ALLOCATOR);
        int drawn = 0;
        try {
            for (int i = 0; i < ghosts.length && i < frames.length; i++) {
                VisionGhostPayload.Frame frame = frames[i];
                double dx = frame.x() - cam.x;
                double dy = frame.y() - cam.y;
                double dz = frame.z() - cam.z;
                if (dx * dx + dy * dy + dz * dz > MAX_RENDER_DISTANCE_SQUARED) continue;
                // 相机背后的轨迹点不必画。
                if (camera.getLookVector().dot((float) dx, (float) dy, (float) dz) <= 0.05f) continue;
                boolean pushed = false;
                try {
                    matrices.pushPose();
                    pushed = true;
                    matrices.translate(dx, dy, dz);
                    PlayerRenderState state = renderer.createRenderState(ghosts[i], 1.0F);
                    renderer.render(state, matrices, immediate, renderer.getPackedLightCoords(ghosts[i], 1.0F));
                    drawn++;
                } catch (Throwable t) {
                    // 单个虚影画崩了就跳过它，别把整段轨迹和整个客户端一起带走
                    report("绘制单个虚影", t);
                } finally {
                    if (pushed) matrices.popPose();
                }
            }
            immediate.endBatch();
            failures = 0;
        } catch (Throwable t) {
            report("提交虚影画面", t);
            stop();
        } finally {
            if (drawn == 0 && failures > 0) {
                // 这一帧什么都没画出来并且在报错：冷却 20 帧再试，避免每帧刷堆栈
                renderCooldown = FAILURE_BACKOFF * 7;
            }
            GHOST_ALLOCATOR.clear();
        }
    }

    private static int withAlpha(int color, int alpha) {
        return ((alpha & 0xFF) << 24) | (color & 0x00FFFFFF);
    }

    /**
     * 记录一次异常：完整堆栈本次游戏只打印第一次，其余只留一行；
     * 连续失败会触发短冷却，但绝不会把功能永久关掉。
     */
    private static void report(String stage, Throwable t) {
        failures++;
        if (!firstErrorLogged) {
            firstErrorLogged = true;
            LOGGER.error("hiromagic 过往之影异常（{}）：虚影会退回到下一次施法重试，"
                + "游戏与按键不受影响。后续同类异常只打印摘要。", stage, t);
        } else if (failures % 20 == 0) {
            LOGGER.warn("hiromagic 过往之影异常仍在发生（{}，累计 {} 次）：{}",
                stage, failures, t);
        }
    }

    /** 播放状态查询（HUD 用）。 */
    public static boolean isPlaying() {
        return playing;
    }

    // ---------------------------------------------------------------- 半透明玩家渲染器

    /** 借原版玩家渲染器复用皮肤、装备和姿势，只替换身体为半透明黑灰层。 */
    private static final class GhostPlayerRenderer extends PlayerRenderer {
        int mixColor = BASE_MIX;

        GhostPlayerRenderer(EntityRendererProvider.Context context) {
            super(context, false);
            this.shadowRadius = 0.0F;
        }

        @Override
        public void extractRenderState(AbstractClientPlayer entity, PlayerRenderState state, float tickDelta) {
            super.extractRenderState(entity, state, tickDelta);
            VisionGhostPayload.Frame frame = FRAME_BY_GHOST.get(entity);
            if (frame == null) return;

            boolean moving = (frame.mask() & VisionGhostPayload.MASK_MOVING) != 0;
            boolean swimming = (frame.mask() & VisionGhostPayload.MASK_SWIMMING) != 0;
            boolean swinging = (frame.mask() & VisionGhostPayload.MASK_SWING) != 0;
            boolean sneaking = (frame.mask() & VisionGhostPayload.MASK_SNEAK) != 0;
            float phase = PHASE_BY_GHOST.getOrDefault(entity, 0.0F);

            // 让原版 BipedEntityModel 在这一帧就摆出迈腿姿态，不依赖实体 tick。
            state.walkAnimationPos = moving ? phase + 0.8F : 0.0F;
            state.walkAnimationSpeed = moving
                ? (((frame.mask() & VisionGhostPayload.MASK_SPRINT) != 0) ? 1.0F : 0.72F)
                : 0.0F;
            state.swinging = swinging;
            state.attackTime = swinging ? 0.58F : 0.0F;
            state.isVisuallySwimming = swimming;
            state.pose = swimming ? Pose.SWIMMING
                : sneaking ? Pose.CROUCHING : Pose.STANDING;
            state.isCrouching = sneaking;
        }

        @Override
        protected int getModelTint(PlayerRenderState state) {
            return mixColor;
        }

        /** 虚影只是轨迹画面，不显示原玩家名称，也不受改名模组的名称标签影响。 */
        @Override
        protected boolean shouldShowName(net.minecraft.client.player.AbstractClientPlayer entity, double squaredDistance) {
            return false;
        }

        @Override
        protected RenderType getRenderType(PlayerRenderState state,
                                           boolean visible, boolean invisibleish, boolean hasOutline) {
            ResourceLocation texture = getTextureLocation(state);
            if (hasOutline && texture != null) return RenderType.outline(texture);
            return texture == null ? RenderType.entityTranslucent(
                net.minecraft.client.renderer.texture.TextureManager.INTENTIONAL_MISSING_TEXTURE) : RenderType.entityTranslucent(texture);
        }
    }
}
