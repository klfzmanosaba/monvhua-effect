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

package cn.blockforge.generated.modc6a83298;

import cn.blockforge.generated.modc6a83298.entity.BlackHoleOrbEntity;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * "管理员魔法一"的服务端实现：蓝色系，两档能力——
 *   能力一"茈"：空手长按释放魔法键（默认鼠标侧键5）蓄力，松手发射黑洞球（原怪力"兹"整体迁出更名）；
 *   能力二"物资透"：释放魔法键开关，开启期间周围所有容器（含其他模组的容器）出现
 *                  白色描边、隔墙可见（类似原版发光，但只作用于容器方块）。
 *
 * 两条硬规矩（按用户要求）：
 * 1) 仅限管理员：OP 等级 ≥2（单人创造模式视为管理员）。不依赖任何指令标签——
 *    拿着这本魔法书、并且是管理员，就能用；
 * 2) 不会被沉默：全程不读 Silenced 标签，别人被沉默封技能时两档能力照常使用。
 *
 * 蓄力/发射链路沿用原怪力版：蓄力段服务端零位置发包，预览球由客户端渲染器
 * 按主人准星每帧锚定（见 BlackHoleOrbRenderer），发射才一次性摆位起飞。
 *
 * 释放魔法键（侧键5 通道）的归属与轮盘选中项都记在下面的服务端内存表里（会话级）。
 * 旧版曾把它们写进记分板 hiromagic_mctx，但 1.21.8 的 Scoreboard.getScore
 * 已不再返回 Optional、addObjective 也换成 6 参数签名，旧反射链路读出来永远是 0，
 * 这就是"茈无法发动"的根源——换成内存表后彻底与记分板实现解耦。
 */
public final class AdminMagicSystem {
    /** 茈：黑洞球（蓄力发射，占用释放魔法键的蓄力通道）。 */
    public static final int ABILITY_CHI = 1;
    /** 物资透：容器透视描边（释放魔法键开关）。 */
    public static final int ABILITY_ESP = 2;
    /** 权限判定线：与快速破拆黑名单同一档（OP 等级 ≥2）。 */
    private static final int REQUIRED_PERMISSION_LEVEL = 2;
    /** 蓄力上限 3 秒（60 tick），与原怪力版"兹"一致。 */
    private static final int ORB_MAX_CHARGE = 60;
    /** 物资透扫描半径（格）。 */
    private static final int ESP_RADIUS = 28;
    /** 物资透重扫间隔（10 tick = 半秒，容器被破坏/放置最多半秒后跟上）。 */
    private static final int ESP_SCAN_INTERVAL = 10;
    /** 单玩家下发的容器上限，防止超大箱子阵刷屏。 */
    private static final int ESP_MAX_CONTAINERS = 512;

    private static final Map<UUID, Integer> ORB_CHARGE = new HashMap<>();
    /** 蓄力中的黑洞球预览实体 id（按玩家）。松手发射时直接"变身"成飞行弹体。 */
    private static final Map<UUID, Integer> ORB_PREVIEW = new HashMap<>();
    private static final Map<UUID, String> LAST_SYNCED = new HashMap<>();

    /** 释放魔法键当前归管理员魔法一的玩家集合（在管理员轮盘里选过茈）。 */
    private static final Map<UUID, Boolean> BUTTON5_OWNER = new HashMap<>();
    /** 每位玩家当前在管理员轮盘里选中的能力（1 茈 / 2 物资透）。 */
    private static final Map<UUID, Integer> SELECTED = new HashMap<>();
    /** 物资透开启中的玩家集合。 */
    private static final Map<UUID, Boolean> ESP = new HashMap<>();
    /** 物资透倒计时：每玩家的扫描节拍。 */
    private static final Map<UUID, Integer> ESP_COUNTDOWN = new HashMap<>();
    /** 上一次下发的容器清单指纹（避免每半秒重复发包）。 */
    private static final Map<UUID, String> ESP_SYNCED = new HashMap<>();
    /** 连续跳过重发的扫描次数：攒满一定次数强制重发一次，防止客户端清单意外丢失后一直空着。 */
    private static final Map<UUID, Integer> ESP_QUIET_SCANS = new HashMap<>();
    /** 强制重发周期：24 次扫描（约 12 秒）。 */
    private static final int ESP_FORCE_RESEND_SCANS = 24;

    private AdminMagicSystem() {
    }

    // ---------------------------------------------------------------- 资格判定

    /** 管理员资格：OP 等级 ≥2；创造模式（含单人开服者）视为管理员，方便测试。
     *  旁观者模式没有资格（本 bug 修复）：黑洞球是会删方块的破坏能力，幽灵态照样得封死。 */
    public static boolean isAdministrator(net.minecraft.world.entity.player.Player player) {
        if (player == null || player.isSpectator()) return false;
        if (player.getAbilities().instabuild) return true;
        MinecraftServer server = player.getServer();
        return server != null
            && server.getProfilePermissions(player.getGameProfile()) >= REQUIRED_PERMISSION_LEVEL;
    }

    /** 释放魔法键当前是否归管理员魔法一（在管理员轮盘里选过茈）。 */
    public static boolean isCurrentMagic(net.minecraft.world.entity.player.Player player) {
        return player != null && BUTTON5_OWNER.containsKey(player.getUUID());
    }

    /** 该玩家此刻是否正在蓄力茈（服务端权威，路由松手沿时必须交给这里）。 */
    public static boolean isCharging(net.minecraft.world.entity.player.Player player) {
        return player != null && ORB_CHARGE.containsKey(player.getUUID());
    }

    /** 别的魔法轮盘做过选择：上下文让位（幂等，重复调用无副作用）。 */
    public static void leaveContext(ServerPlayer player) {
        BUTTON5_OWNER.remove(player.getUUID());
    }

    /** 管理员轮盘/开关操作把上下文切到本魔法。 */
    private static void enterContext(ServerPlayer player) {
        BUTTON5_OWNER.put(player.getUUID(), Boolean.TRUE);
    }

    // ---------------------------------------------------------------- 选择与开关

    /** 轮盘选中茈/物资透（客户端只在手持管理员魔法书时才发这个包）。 */
    public static void select(ServerPlayer player, int ability) {
        if (ability != ABILITY_CHI && ability != ABILITY_ESP) return;
        if (!isAdministrator(player)) {
            GeneratedMod.feedback(player, "管理员魔法一仅限管理员使用", false);
            sync(player);
            return;
        }
        SELECTED.put(player.getUUID(), ability);
        enterContext(player);
        player.playNotifySound(SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS,
            0.45f, ability == ABILITY_ESP ? 1.2f : 0.9f);
        GeneratedMod.feedback(player, ability == ABILITY_ESP
            ? "已选择：物资透——释放魔法键开关，周围容器白色描边、隔墙可见"
            : "已选择：茈——空手按住释放魔法键蓄力，松手发射黑洞球", true);
        sync(player);
    }

    /** 开关沿：茈=确认使用并提示操作方式；物资透=开关容器透视。 */
    public static void toggle(ServerPlayer player, int ability) {
        if (ability != ABILITY_CHI && ability != ABILITY_ESP) return;
        UUID uuid = player.getUUID();
        if (!isAdministrator(player)) {
            GeneratedMod.feedback(player, "管理员魔法一仅限管理员使用", false);
            sync(player);
            return;
        }
        if (ability == ABILITY_ESP) {
            boolean on = !Boolean.TRUE.equals(ESP.get(uuid));
            if (on) {
                ESP.put(uuid, Boolean.TRUE);
                ESP_COUNTDOWN.put(uuid, 0); // 下一 tick 立刻扫一遍
            } else {
                ESP.remove(uuid);
                ESP_COUNTDOWN.remove(uuid);
                ESP_SYNCED.remove(uuid);
                ESP_QUIET_SCANS.remove(uuid);
                sendContainers(player, new long[0]);
            }
            player.playNotifySound(on
                ? SoundEvents.BEACON_ACTIVATE : SoundEvents.BEACON_DEACTIVATE,
                SoundSource.PLAYERS, 0.5f, 1.6f);
            GeneratedMod.feedback(player, on
                ? "物资透：开启——周围容器白色描边，隔墙也看得见"
                : "物资透：关闭", on);
            sync(player);
            return;
        }
        // 茈：开关沿只做确认使用 + 操作提示（黑洞球靠释放魔法键蓄力发射）
        enterContext(player);
        GeneratedMod.feedback(player, "茈：空手长按释放魔法键蓄力，松手发射黑洞球", true);
        sync(player);
    }

    /** 释放魔法键（侧键5 通道）边沿入口（GeneratedMod 按上下文/蓄力状态路由到这里）。 */
    public static void onButton5(ServerPlayer player, boolean pressed) {
        if (!isAdministrator(player)) {
            // 非管理员只按"按下沿"提示一次，不会被蓄力节奏刷屏
            if (pressed && player.getMainHandItem().is(GeneratedMod.ADMIN_ITEM)) {
                GeneratedMod.feedback(player, "管理员魔法一仅限管理员使用", false);
            }
            return;
        }
        if (pressed) {
            // 空手 + 选中的是茈才蓄力（选中物资透时释放魔法键静默，不误触发）
            if (isCurrentMagic(player) && selected(player) == ABILITY_CHI
                && player.getMainHandItem().isEmpty()) {
                beginOrbCharge(player);
            }
        } else {
            fireOrb(player);
        }
    }

    // ---------------------------------------------------------------- 每 tick

    public static void tick(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            tickOrbCharge(player);
            tickEspScan(player);
            syncIfChanged(player);
        }
    }

    public static void onJoin(ServerPlayer player) {
        UUID uuid = player.getUUID();
        BUTTON5_OWNER.remove(uuid);
        SELECTED.remove(uuid);
        ESP.remove(uuid);
        ESP_COUNTDOWN.remove(uuid);
        ESP_SYNCED.remove(uuid);
        ESP_QUIET_SCANS.remove(uuid);
        LAST_SYNCED.remove(uuid);
        sync(player);
    }

    public static void onDisconnect(ServerPlayer player) {
        UUID uuid = player.getUUID();
        ORB_CHARGE.remove(uuid);
        discardOrbPreview(player);
        LAST_SYNCED.remove(uuid);
        BUTTON5_OWNER.remove(uuid);
        SELECTED.remove(uuid);
        ESP.remove(uuid);
        ESP_COUNTDOWN.remove(uuid);
        ESP_SYNCED.remove(uuid);
        ESP_QUIET_SCANS.remove(uuid);
    }

    /** 停服清场：全是瞬态运行状态，不该带进下一次开服。 */
    public static void resetTransient() {
        ORB_CHARGE.clear();
        ORB_PREVIEW.clear();
        LAST_SYNCED.clear();
        BUTTON5_OWNER.clear();
        SELECTED.clear();
        ESP.clear();
        ESP_COUNTDOWN.clear();
        ESP_SYNCED.clear();
        ESP_QUIET_SCANS.clear();
    }

    // ---------------------------------------------------------------- 物资透扫描

    private static int selected(ServerPlayer player) {
        return SELECTED.getOrDefault(player.getUUID(), ABILITY_CHI);
    }

    /** 开启中的玩家每 10 tick 重扫一次周围容器，清单有变化才下发。 */
    private static void tickEspScan(ServerPlayer player) {
        UUID uuid = player.getUUID();
        if (!Boolean.TRUE.equals(ESP.get(uuid))) return;
        if (!isAdministrator(player)) {
            ESP.remove(uuid);
            ESP_COUNTDOWN.remove(uuid);
            ESP_SYNCED.remove(uuid);
            ESP_QUIET_SCANS.remove(uuid);
            sendContainers(player, new long[0]);
            sync(player);
            return;
        }
        int countdown = ESP_COUNTDOWN.getOrDefault(uuid, ESP_SCAN_INTERVAL) - 1;
        if (countdown > 0) {
            ESP_COUNTDOWN.put(uuid, countdown);
            return;
        }
        ESP_COUNTDOWN.put(uuid, ESP_SCAN_INTERVAL);
        scanAndSyncContainers(player);
    }

    private static void scanAndSyncContainers(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel world)) return;
        BlockPos center = player.blockPosition();
        long[] packed = collectContainers(world, center, ESP_RADIUS);
        String key = Arrays.toString(packed);
        int quiet = ESP_QUIET_SCANS.getOrDefault(player.getUUID(), 0);
        if (key.equals(ESP_SYNCED.get(player.getUUID())) && quiet < ESP_FORCE_RESEND_SCANS - 1) {
            ESP_QUIET_SCANS.put(player.getUUID(), quiet + 1);
            return;
        }
        ESP_QUIET_SCANS.put(player.getUUID(), 0);
        ESP_SYNCED.put(player.getUUID(), key);
        sendContainers(player, packed);
    }

    private static void sendContainers(ServerPlayer player, long[] positions) {
        ServerPlayNetworking.send(player, new ContainerEspPayload(positions));
    }

    /**
     * 收集半径内所有"容器"方块坐标。
     * 兼容性判定走接口而不是逐个方块名匹配，因此对其他模组的容器同样有效：
     *   - 方块实体实现 net.minecraft.inventory.Inventory（箱子/熔炉/桶类容器、
     *     绝大多数模组的存储方块都走这套接口）；
     *   - 方块本身实现 net.minecraft.block.InventoryProvider（末影箱这类
     *     "方块直接供容器"的特例）。
     */
    private static long[] collectContainers(ServerLevel world, BlockPos center, int radius) {
        long[] out = new long[ESP_MAX_CONTAINERS];
        int n = 0;
        int cx0 = (center.getX() - radius) >> 4;
        int cx1 = (center.getX() + radius) >> 4;
        int cz0 = (center.getZ() - radius) >> 4;
        int cz1 = (center.getZ() + radius) >> 4;
        double r2 = (double) radius * radius;
        for (int cx = cx0; cx <= cx1; cx++) {
            for (int cz = cz0; cz <= cz1; cz++) {
                // 只扫已加载的区块，绝不为透视去强行加载远处区块
                if (!world.areEntitiesLoaded(net.minecraft.world.level.ChunkPos.asLong(cx, cz))) continue;
                for (BlockEntity be : world.getChunk(cx, cz).getBlockEntities().values()) {
                    if (be == null || be.isRemoved()) continue;
                    BlockPos pos = be.getBlockPos();
                    if (Math.abs(pos.getX() - center.getX()) > radius
                        || Math.abs(pos.getZ() - center.getZ()) > radius) continue;
                    double dx = pos.getX() + 0.5 - (center.getX() + 0.5);
                    double dy = pos.getY() + 0.5 - (center.getY() + 0.5);
                    double dz = pos.getZ() + 0.5 - (center.getZ() + 0.5);
                    if (dx * dx + dy * dy + dz * dz > r2) continue;
                    if (!isContainer(be)) continue;
                    if (n < out.length) out[n++] = pos.asLong();
                }
            }
        }
        Arrays.sort(out, 0, n);
        return n == out.length ? out : Arrays.copyOf(out, n);
    }

    private static boolean isContainer(BlockEntity be) {
        if (be instanceof Container) return true;
        var block = be.getBlockState().getBlock();
        return block instanceof net.minecraft.world.WorldlyContainerHolder;
    }

    // ---------------------------------------------------------------- 蓄力与发射

    /** 按下释放魔法键：开始蓄力，同时放出一颗"预览态"黑洞球实体（所有玩家可见）。 */
    private static void beginOrbCharge(ServerPlayer player) {
        UUID uuid = player.getUUID();
        ORB_CHARGE.put(uuid, 0);
        discardOrbPreview(player);
        if (!(player.level() instanceof ServerLevel world)) return;
        BlackHoleOrbEntity orb = new BlackHoleOrbEntity(GeneratedMod.ORB, world);
        orb.beginCharge(player);
        // 蓄力段实体不再被服务端每 tick 拖着瞬移（那是"一抽一抽"的根源）：
        // 位置锚定交给客户端渲染器，按主人每帧的眼睛+视线实时算。
        Vec3 center = player.getEyePosition().add(player.getLookAngle().scale(2.2));
        orb.teleportTo(center.x, center.y, center.z);
        orb.setOrbRadius(0.5f);
        world.addFreshEntity(orb);
        ORB_PREVIEW.put(uuid, orb.getId());
    }

    private static void tickOrbCharge(ServerPlayer player) {
        UUID uuid = player.getUUID();
        Integer charge = ORB_CHARGE.get(uuid);
        if (charge == null) return;
        if (!isCurrentMagic(player) || selected(player) != ABILITY_CHI
            || !isAdministrator(player) || !player.isAlive()) {
            ORB_CHARGE.remove(uuid);
            discardOrbPreview(player);
            sync(player);
            return;
        }
        if (!(player.level() instanceof ServerLevel world)) return;
        charge = Math.min(ORB_MAX_CHARGE, charge + 1);
        ORB_CHARGE.put(uuid, charge);
        double ratio = charge / (double) ORB_MAX_CHARGE;
        BlackHoleOrbEntity orb = findOrbPreview(player);
        if (orb == null) {
            // 预览球被意外清掉（换维度等），补一颗接着蓄
            orb = new BlackHoleOrbEntity(GeneratedMod.ORB, world);
            orb.beginCharge(player);
            Vec3 center = player.getEyePosition().add(player.getLookAngle().scale(2.2));
            orb.teleportTo(center.x, center.y, center.z);
            world.addFreshEntity(orb);
            ORB_PREVIEW.put(uuid, orb.getId());
        }
        // 只推"进度"这一个数（大小与双球融合动画由客户端渲染器按进度演），
        // 服务端零位置发包——顺滑的关键。
        orb.setChargeProgress((float) ratio);
        orb.setOrbRadius((float) chargeRadius(ratio));
    }

    /** 蓄力期球体半径曲线：0~45% 双小球各自 0.5；45%~55% 融合成半径 1；55% 起保持半径 1。
     *  （膨胀挪到发射后：弹体在前 5 格行程内涨到半径 3，见 BlackHoleOrbEntity。） */
    static double chargeRadius(double ratio) {
        if (ratio < 0.45) return 0.5;
        if (ratio < 0.55) return 0.5 + 0.5 * (ratio - 0.45) / 0.10;
        return 1.0;
    }

    /** 松手发射：预览球直接"变身"成弹体（同一实体，位置无缝衔接），没有预览就补一颗。 */
    private static void fireOrb(ServerPlayer player) {
        UUID uuid = player.getUUID();
        Integer charge = ORB_CHARGE.remove(uuid);
        if (charge == null) return;
        BlackHoleOrbEntity orb = takeOrbPreview(player);
        sync(player);
        if (!isAdministrator(player) || !isCurrentMagic(player)) {
            if (orb != null) orb.discard();
            return;
        }
        if (!(player.level() instanceof ServerLevel world)) {
            if (orb != null) orb.discard();
            return;
        }
        double ratio = Math.max(0.15, Math.min(1.0, charge / (double) ORB_MAX_CHARGE));
        Vec3 look = player.getLookAngle();
        // 出膛半径固定为融合态的 1 格；膨胀（前 5 格涨到半径 3）由弹体自己逐 tick 推进。
        // 蓄力时长仍然决定威力（伤害 20~50）。
        float launchRadius = BlackHoleOrbEntity.START_RADIUS;
        if (orb == null) {
            orb = new BlackHoleOrbEntity(GeneratedMod.ORB, world);
            orb.beginCharge(player);
            Vec3 origin = player.getEyePosition().add(look.scale(1.7 + launchRadius));
            orb.teleportTo(origin.x, origin.y, origin.z);
            world.addFreshEntity(orb);
        } else {
            // 蓄力期球"焊"在准星上（客户端算的），服务端实体其实没挪窝；
            // 发射前用一次性的传送把它摆到准星锚点，从画面上看就是"原地起飞"。
            Vec3 origin = player.getEyePosition().add(look.scale(1.7 + launchRadius));
            orb.teleportTo(origin.x, origin.y, origin.z);
        }
        orb.launch(look.scale(0.9), launchRadius, (float) (20 + 30 * ratio), uuid);
        player.playNotifySound(SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, 0.9f, 1.7f);
    }

    private static BlackHoleOrbEntity findOrbPreview(ServerPlayer player) {
        Integer id = ORB_PREVIEW.get(player.getUUID());
        if (id == null) return null;
        return player.level().getEntity(id) instanceof BlackHoleOrbEntity orb && !orb.isRemoved() ? orb : null;
    }

    private static BlackHoleOrbEntity takeOrbPreview(ServerPlayer player) {
        BlackHoleOrbEntity orb = findOrbPreview(player);
        ORB_PREVIEW.remove(player.getUUID());
        return orb;
    }

    private static void discardOrbPreview(ServerPlayer player) {
        BlackHoleOrbEntity orb = takeOrbPreview(player);
        if (orb != null) orb.discard();
    }

    // ---------------------------------------------------------------- 状态同步

    private static void syncIfChanged(ServerPlayer player) {
        String key = stateKey(player);
        if (!key.equals(LAST_SYNCED.get(player.getUUID()))) sync(player, key);
    }

    private static void sync(ServerPlayer player) {
        sync(player, stateKey(player));
    }

    private static void sync(ServerPlayer player, String key) {
        LAST_SYNCED.put(player.getUUID(), key);
        boolean allowed = isAdministrator(player);
        ServerPlayNetworking.send(player, new AdminStatePayload(
            allowed, allowed ? 0 : (player.isSpectator() ? 3 : 1), isCharging(player),
            selected(player), Boolean.TRUE.equals(ESP.get(player.getUUID()))));
    }

    private static String stateKey(ServerPlayer player) {
        boolean allowed = isAdministrator(player);
        return (allowed ? 1 : 0) + ":" + (isCharging(player) ? 1 : 0)
            + ":" + selected(player) + ":" + (Boolean.TRUE.equals(ESP.get(player.getUUID())) ? 1 : 0);
    }
}
