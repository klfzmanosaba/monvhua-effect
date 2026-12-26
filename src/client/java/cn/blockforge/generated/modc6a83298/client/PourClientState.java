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

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import net.minecraft.util.Mth;

/**
 * 浇灌动画的客户端状态：不再在屏幕上贴物品图标，而是真正的"手臂动作"。
 *
 * 时间轴（与服务端 POUR_TICKS=25 对齐，单位 tick）：
 *   0 ~ 4.5   抬起：药臂抬约 90° 向前、略向内收约 25°；武器臂抬约 80°、
 *             向内约 30°，同时整臂翻转约 77°，像把剑横在身前。
 *   5 ~ 8     倾倒起手：药臂整臂（原版模型没有手腕，翻转作用在整根大臂上）
 *             向内翻约 86°，瓶口朝剑的方向倒下去；服务端同窗口喷灰白色药水粒子。
 *   8.5 ~ 16.5 保持倾倒的同时，药臂继续慢慢向内转约 31°，
 *             把瓶口移到横着的剑上方；武器臂纹丝不动。
 *   17.5 ~ 23.5 药臂放回、武器臂逆向复原。
 *
 * 姿态常量一律按"右臂坐标系"定义：yaw 负值 = 向身体内侧，roll 正值 = 向身体内侧
 * （与武器臂 WEAPON_ROLL 同号，此前 roll 写成负值导致倾倒时瓶口朝外侧拐）。
 * 左臂翻转 yaw/roll 符号，动作自然对称。
 */
public final class PourClientState {
    /** 与服务端 WitchBrewSystem.POUR_TICKS 一致。 */
    public static final int TOTAL_TICKS = 25;

    /** 药水瓶臂（副手一侧）：抬起 ~90°，起手略向内收 ~25°，倾倒翻腕 ~86°（向内），
     *  倾倒过程中再继续向内缓转 ~31°，把瓶口移到剑的上方。 */
    private static final float POTION_PITCH = -1.57F;
    private static final float POTION_INWARD_YAW = -0.45F;
    private static final float POTION_SWEEP_YAW = -0.55F;
    private static final float POTION_POUR_ROLL = 1.50F;
    private static final float POTION_DROOP_PITCH = 0.50F;
    /** 武器臂（主手一侧）：抬起 ~80°、内侧 ~30°、整臂内翻 ~77°（剑横在身前）。
     *  roll 绕"指向前方的手臂轴"拧转：右臂取正值时剑尖向身体内侧倒，横在身前。 */
    private static final float WEAPON_PITCH = -1.39F;
    private static final float WEAPON_INWARD_YAW = -0.52F;
    private static final float WEAPON_ROLL = 1.35F;

    /** 玩家 UUID -> 已走过的动画 tick。 */
    private static final Map<UUID, Integer> ACTIVE = new HashMap<>();

    private PourClientState() {
    }

    public static void start(UUID player) {
        ACTIVE.put(player, 0);
    }

    public static void stop(UUID player) {
        ACTIVE.remove(player);
    }

    public static void clearAll() {
        ACTIVE.clear();
    }

    /** 每客户端 tick 推进一次；服务端信号丢失时靠超时兜底清除。 */
    public static void tick() {
        Iterator<Map.Entry<UUID, Integer>> it = ACTIVE.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Integer> entry = it.next();
            int next = entry.getValue() + 1;
            if (next > TOTAL_TICKS + 40) it.remove();
            else entry.setValue(next);
        }
    }

    /** -1 表示该玩家没在浇灌；否则返回其动画 tick（钳在 0..TOTAL_TICKS-1）。 */
    public static int tickOf(UUID player) {
        Integer tick = ACTIVE.get(player);
        return tick == null ? -1 : Math.min(tick, TOTAL_TICKS - 1);
    }

    // ---------------------------------------------------------------- 第三人称手臂姿态

    /** 药水瓶臂的 {pitch, yaw, roll}（弧度）。leftArm=true 时翻转 yaw/roll 符号。 */
    public static float[] potionPose(int tick, boolean leftArm) {
        float up = smooth(tick / 4.5F);
        float twist = smooth((tick - 5.0F) / 3.0F);
        float sweep = smooth((tick - 8.5F) / 8.0F);
        float hold = 1.0F - smooth((tick - 17.5F) / 6.0F);

        // 倾倒时手位略沉，瓶口压向武器上方；向内转时保持倾倒角不变（持续浇）
        float pitch = (POTION_PITCH * up + POTION_DROOP_PITCH * twist * up) * hold;
        float yaw = (POTION_INWARD_YAW * up + POTION_SWEEP_YAW * up * sweep) * hold;
        float roll = POTION_POUR_ROLL * twist * up * hold;
        return mirror(pitch, yaw, roll, leftArm);
    }

    /** 武器臂的 {pitch, yaw, roll}（弧度）。 */
    public static float[] weaponPose(int tick, boolean leftArm) {
        float up = smooth(tick / 5.0F);
        float hold = 1.0F - smooth((tick - 17.5F) / 6.0F);

        float pitch = WEAPON_PITCH * up * hold;
        float yaw = WEAPON_INWARD_YAW * up * hold;
        float roll = WEAPON_ROLL * up * hold;
        return mirror(pitch, yaw, roll, leftArm);
    }

    // ---------------------------------------------------------------- 第一人称物品变换
    // 第一人称看不到手臂模型（原版如此，拉弓/三叉戟同样只动物品），
    // 这里把同样的动作节奏映射成屏幕视角下物品围绕"肩膀枢轴"的旋转+平移。

    /** 武器（主手）第一人称变换：返回 {绕Z旋转角度(度), dx, dy, dz}，s=主手在屏幕哪侧(+1右/-1左)。 */
    public static float[] weaponFirstPerson(int tick, float s) {
        float up = smooth(tick / 5.0F);
        float hold = 1.0F - smooth((tick - 17.5F) / 6.0F);
        float a = up * hold;
        return new float[] {
            55.0F * a * s,          // 抬起并把剑转到横在身前
            -0.06F * a * s,         // 略向屏幕内侧
            0.10F * a,              // 抬高
            -0.12F * a,             // 拉近一点
        };
    }

    /** 药水（副手）第一人称变换：抬到武器上方、翻腕倾倒、再慢慢向内移到剑上方。 */
    public static float[] potionFirstPerson(int tick, float s) {
        float up = smooth(tick / 4.5F);
        float twist = smooth((tick - 5.0F) / 3.0F);
        float sweep = smooth((tick - 8.5F) / 8.0F);
        float hold = 1.0F - smooth((tick - 17.5F) / 6.0F);
        float a = up * hold;
        float tilt = (35.0F * up + 95.0F * twist * up + 20.0F * twist * sweep * up) * hold;
        return new float[] {
            -tilt * s,              // 顺时针（屏幕看）把瓶口倒向武器
            (0.30F * a + 0.10F * a * sweep) * s, // 向内侧收，倾倒时再慢慢向内移到剑上方
            0.26F * a,              // 抬得比武器高一些
            -0.18F * a,             // 拉近，压在武器上方
        };
    }

    /** 第一人称里手臂动作的枢轴（把物品当成从下方肩膀伸出的杆来转）。 */
    public static float firstPersonPivotX(float s) {
        return 0.62F * s;
    }

    public static float firstPersonPivotY() {
        return -0.95F;
    }

    public static float firstPersonPivotZ() {
        return 0.40F;
    }

    private static float[] mirror(float pitch, float yaw, float roll, boolean leftArm) {
        float sign = leftArm ? -1.0F : 1.0F;
        return new float[] { pitch, yaw * sign, roll * sign };
    }

    /** 平滑起步/停住（smoothstep），夹到 0..1。 */
    private static float smooth(float v) {
        float x = Mth.clamp(v, 0.0F, 1.0F);
        return x * x * (3.0F - 2.0F * x);
    }
}
