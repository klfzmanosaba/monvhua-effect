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

import cn.blockforge.generated.modc6a83298.VisionFootprintsPayload;
import cn.blockforge.generated.modc6a83298.VisionStatePayload;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/**
 * 幻视魔法的客户端状态与画面表现。
 *
 * 收到服务端"遗痕"包后，只在本机在这些坐标处放灰阶 dust 粒子（不生成任何实体），
 * 每条脚印记自己的过期时刻，一分钟一到就停：服务端不再有任何持续同步，
 * 粒子飘散后不留痕迹，渲染压力极低。脚印清单只存在于这台机器上——
 * 别人的客户端根本收不到这个包，所以脚印天然"只有魔法拥有者看得见"。
 *
 * 配色（按用户要求为黑灰调）：每条脚印按"留下多久了"染色——
 * 越新的脚步越浅（近白），越老的脚步越深（近黑），以当前档位可查时长为分界。
 */
public final class VisionClientState {
    /** 一条显现中的脚印：位置 + 扫描时已留下的秒数（决定深浅） + 剩余显示 tick。 */
    private static final class Footprint {
        final double x, y, z;
        final float ageSeconds;
        int remainTicks;

        Footprint(double x, double y, double z, float ageSeconds, int remainTicks) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.ageSeconds = ageSeconds;
            this.remainTicks = remainTicks;
        }
    }

    /** 显示时长一分钟 = 1200 客户端 tick，与服务端一致。 */
    private static final int DISPLAY_TICKS = 1200;
    /** 同一批脚印最多存这么多，超出从最早的开始裁（防御恶意/异常大包）。 */
    private static final int MAX_HELD = 1024;
    /** 每条脚印每 4 tick 补放一簇（两颗）粒子：粒子寿命约 1 秒，密度足够形成一团显眼的灰雾。 */
    private static final int PARTICLE_INTERVAL = 4;
    /** 最新脚印的亮度（近白）与最老脚印的亮度（近黑）：黑灰调的两端。 */
    private static final float NEWEST_LEVEL = 0.95F;
    private static final float OLDEST_LEVEL = 0.14F;

    private static final List<Footprint> FOOTPRINTS = new ArrayList<>();

    private static boolean allowed;
    private static int reason;
    private static int selected = 1;
    private static int cd1Seconds;
    private static int cd2Seconds;
    private static int cd3Seconds;
    private static int active1Seconds;
    private static int active2Seconds;
    private static int active3Seconds;
    private static Component trackText = Component.empty();
    private static int trackLeftSeconds;
    private static int scanRadius = 5;
    private static int scanPercent = 20;
    private static int scanAgeMinutes = 6;
    private static int trackPercent = 30;
    private static int ghostPercent = 0;
    private static int tickCounter;

    private VisionClientState() {
    }

    // ---------------------------------------------------------------- 服务端同步入口

    public static void applyState(VisionStatePayload payload) {
        allowed = payload.allowed();
        reason = payload.reason();
        selected = Math.max(1, Math.min(payload.selected(), 3));
        cd1Seconds = Math.max(0, payload.cd1Seconds());
        cd2Seconds = Math.max(0, payload.cd2Seconds());
        cd3Seconds = Math.max(0, payload.cd3Seconds());
        active1Seconds = Math.max(0, payload.active1Seconds());
        active2Seconds = Math.max(0, payload.active2Seconds());
        active3Seconds = Math.max(0, payload.active3Seconds());
        trackText = payload.trackText();
        trackLeftSeconds = Math.max(0, payload.trackLeftSeconds());
        scanRadius = payload.scanRadius();
        scanPercent = payload.scanPercent();
        scanAgeMinutes = payload.scanAgeMinutes();
        trackPercent = payload.trackPercent();
        ghostPercent = Math.max(0, Math.min(payload.ghostPercent(), 100));
    }

    public static void applyFootprints(VisionFootprintsPayload payload) {
        float[] xyz = payload.xyz();
        if (xyz.length == 0) {
            // 空包 = 服务端清场指令（被沉默、失去 Vision 标签、换维度）：
            // 眼前显形的脚印立刻消失，不各自等一分钟自然到期
            FOOTPRINTS.clear();
            return;
        }
        for (int i = 0; i + 2 < xyz.length; i += 3) {
            int point = i / 3;
            float[] ages = payload.ageSeconds();
            float age = ages != null && point < ages.length ? Math.max(0f, ages[point]) : 0f;
            FOOTPRINTS.add(new Footprint(xyz[i], xyz[i + 1], xyz[i + 2], age, DISPLAY_TICKS));
        }
        while (FOOTPRINTS.size() > MAX_HELD) FOOTPRINTS.remove(0);
    }

    // ---------------------------------------------------------------- 每 tick：倒计时 + 补粒子

    public static void tick(Minecraft client) {
        if (client.level == null) {
            FOOTPRINTS.clear();
            return;
        }
        tickCounter++;
        if (!FOOTPRINTS.isEmpty()) {
            java.util.Iterator<Footprint> iterator = FOOTPRINTS.iterator();
            int index = 0;
            while (iterator.hasNext()) {
                Footprint fp = iterator.next();
                if (--fp.remainTicks <= 0) {
                    iterator.remove();
                    index++;
                    continue;
                }
                // 错峰补放：不同脚印的相位由序号决定，同一 tick 只放一部分，粒子流均匀铺开。
                // 每簇两颗粒子：一贴地"实印" + 一轻轻上浮的"灰雾"，比原来单颗更显眼。
                if ((tickCounter + index) % PARTICLE_INTERVAL == 0) {
                    DustParticleOptions dust = dustFor(fp);
                    double jitterX = (client.level.random.nextFloat() - 0.5F) * 0.14;
                    double jitterZ = (client.level.random.nextFloat() - 0.5F) * 0.14;
                    client.level.addParticle(dust,
                        fp.x + jitterX, fp.y + 0.12, fp.z + jitterZ, 0.0, 0.002, 0.0);
                    client.level.addParticle(dust,
                        fp.x - jitterX, fp.y + 0.45, fp.z - jitterZ, 0.0, 0.012, 0.0);
                }
                index++;
            }
        }
    }

    /**
     * 按"这条脚印留下多久了"算灰阶 dust 粒子：以当前档位可查时长为分界，
     * 刚留下的接近白（浅灰），快到时效上限的接近黑（深灰）——黑灰调的"越老越深"。
     * 透明度拉满（原来只有 0.5，用户嫌不明显）。
     */
    private static DustParticleOptions dustFor(Footprint fp) {
        float window = Math.max(1, scanAgeMinutes) * 60.0F;
        float t = Mth.clamp(fp.ageSeconds / window, 0.0F, 1.0F);
        int level = (int) (255.0F * Mth.lerp(t, NEWEST_LEVEL, OLDEST_LEVEL));
        int gray = (level << 16) | (level << 8) | level;
        return new DustParticleOptions(gray, 1.0F);
    }

    public static void reset() {
        FOOTPRINTS.clear();
        active1Seconds = 0;
        active2Seconds = 0;
        active3Seconds = 0;
        trackText = Component.empty();
        trackLeftSeconds = 0;
    }
    // ---------------------------------------------------------------- 查询（轮盘/HUD 用）

    public static boolean isAllowed() {
        return allowed;
    }

    public static int reason() {
        return reason;
    }

    public static int selected() {
        return selected;
    }

    /** 轮盘选择后的本地抢跑，服务端回包会再次校正。 */
    public static void localSelect(int ability) {
        if (ability >= 1 && ability <= 3) selected = ability;
    }

    public static int cd1Seconds() {
        return cd1Seconds;
    }

    public static int cd2Seconds() {
        return cd2Seconds;
    }

    public static int cd3Seconds() {
        return cd3Seconds;
    }

    public static int active1Seconds() {
        return active1Seconds;
    }

    public static int active2Seconds() {
        return active2Seconds;
    }

    public static int active3Seconds() {
        return active3Seconds;
    }

    public static boolean active(int ability) {
        return switch (ability) {
            case 1 -> active1Seconds > 0;
            case 2 -> active2Seconds > 0;
            case 3 -> active3Seconds > 0;
            default -> false;
        };
    }

    public static Component trackText() {
        return trackText;
    }

    public static int trackLeftSeconds() {
        return trackLeftSeconds;
    }

    public static int scanRadius() {
        return scanRadius;
    }

    public static int scanPercent() {
        return scanPercent;
    }

    public static int scanAgeMinutes() {
        return scanAgeMinutes;
    }

    public static int trackPercent() {
        return trackPercent;
    }

    public static int ghostPercent() {
        return ghostPercent;
    }

    /** 此刻有没有"值得占用 HUD"的动静：冷却中 / 寻迹结果展示中 / 眼前有脚印。 */
    public static boolean hasPendingState() {
        return cd1Seconds > 0 || cd2Seconds > 0 || cd3Seconds > 0
            || active1Seconds > 0 || active2Seconds > 0 || active3Seconds > 0
            || trackLeftSeconds > 0 || !FOOTPRINTS.isEmpty();
    }
}
