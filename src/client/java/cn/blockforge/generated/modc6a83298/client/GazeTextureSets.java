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
package cn.blockforge.generated.modc6a83298.client;

import cn.blockforge.generated.modc6a83298.GeneratedMod;
import net.minecraft.resources.ResourceLocation;

/**
 * "视线"眼球贴图组登记表：一组 = 一张眼眶贴图 + 一张瞳孔贴图，
 * 全部使用用户提供的原图，一个像素都不改动。
 *
 * 每组的 uv 裁剪框记录"图上图形实际占的矩形"（0~1 画布坐标）：
 * 渲染时只把这块画到面片上，图形四周的透明留白不参与，
 * 这样"眼球大小"就是眼球的可见大小，不会被留白稀释。
 *
 * 以后要加新的一组：贴图放进 textures/block/（命名 gaze_socket_N / gaze_pupil_N），
 * 往 SETS 里加一行并填上两张图的图形边界框（用脚本量一下不透明像素的范围即可），
 * 渲染器和随机逻辑都不用改。
 */
public final class GazeTextureSets {
    /** 一组眼球贴图：眼眶 + 瞳孔，各带图形在画布上的裁剪框。 */
    public record Set(ResourceLocation socket, ResourceLocation pupil,
                      float su0, float sv0, float su1, float sv1,
                      float pu0, float pv0, float pu1, float pv1,
                      float canvasW, float canvasH) {

        /** 眼眶可见图形的高宽比（贴图裁剪框换算）。 */
        public float socketAspect() {
            return ((sv1 - sv0) * canvasH) / ((su1 - su0) * canvasW);
        }

        /** 瞳孔宽 / 眼眶宽（两张图的边界框直接推，不做手工修正）。 */
        public float pupilWRel() {
            return (pu1 - pu0) / (su1 - su0);
        }

        /** 瞳孔高 / 眼眶高。 */
        public float pupilHRel() {
            return (pv1 - pv0) / (sv1 - sv0);
        }

        /** 瞳孔中心相对眼眶中心的横向偏移（眼眶宽为单位，向右为正）。 */
        public float pupilOffX() {
            return ((pu0 + pu1) - (su0 + su1)) / 2.0f / (su1 - su0);
        }

        /** 瞳孔中心相对眼眶中心的纵向偏移（眼眶高为单位，贴图 v 向下为正）。 */
        public float pupilOffY() {
            return ((pv0 + pv1) - (sv0 + sv1)) / 2.0f / (sv1 - sv0);
        }
    }

    private static final Set[] SETS = {
        // 第 1 组：用户提供的杏仁形眼眶（含睫毛，中间透明）+ 小圆虹膜瞳孔，
        // 300×300 原图；眼眶图形边界 (57,96)-(276,208)、瞳孔 (129,127)-(187,182)
        new Set(
            ResourceLocation.fromNamespaceAndPath(GeneratedMod.MOD_ID, "textures/block/gaze_socket_1.png"),
            ResourceLocation.fromNamespaceAndPath(GeneratedMod.MOD_ID, "textures/block/gaze_pupil_1.png"),
            0.1900f, 0.3200f, 0.9233f, 0.6967f,
            0.4300f, 0.4233f, 0.6267f, 0.6100f,
            300f, 300f),
        // 第 2 组：本轮提供的小瞳孔 + 带睫毛的菱形眼眶，300×300 原图；
        // 眼眶图形边界 (86,121)-(174,176)，瞳孔 (119,144)-(141,163)。
        new Set(
            ResourceLocation.fromNamespaceAndPath(GeneratedMod.MOD_ID, "textures/block/gaze_socket_2.png"),
            ResourceLocation.fromNamespaceAndPath(GeneratedMod.MOD_ID, "textures/block/gaze_pupil_2.png"),
            0.2867f, 0.4033f, 0.5833f, 0.5900f,
            0.3967f, 0.4800f, 0.4733f, 0.5467f,
            300f, 300f),
        // 第 3 组：本轮提供的尖刺杏仁眼眶 + 小圆瞳孔，300×300 原图；
        // 眼眶图形边界 (60,105)-(200,189)，瞳孔 (119,135)-(145,161)。
        new Set(
            ResourceLocation.fromNamespaceAndPath(GeneratedMod.MOD_ID, "textures/block/gaze_socket_3.png"),
            ResourceLocation.fromNamespaceAndPath(GeneratedMod.MOD_ID, "textures/block/gaze_pupil_3.png"),
            0.2000f, 0.3500f, 0.6667f, 0.6300f,
            0.3967f, 0.4500f, 0.4833f, 0.5367f,
            300f, 300f),
        // 第 4 组：本轮提供的睫毛柳叶眼眶 + 小环瞳孔，300×300 原图；
        // 眼眶图形边界 (57,83)-(235,186)，瞳孔 (113,102)-(171,158)。
        new Set(
            ResourceLocation.fromNamespaceAndPath(GeneratedMod.MOD_ID, "textures/block/gaze_socket_4.png"),
            ResourceLocation.fromNamespaceAndPath(GeneratedMod.MOD_ID, "textures/block/gaze_pupil_4.png"),
            0.1900f, 0.2767f, 0.7833f, 0.6200f,
            0.3767f, 0.3400f, 0.5700f, 0.5267f,
            300f, 300f),
        // 第 5 组：本轮提供的尖刺椭圆眼眶（上下各有短睫毛）+ 小环瞳孔，300×300 原图；
        // 眼眶图形边界 (88,79)-(207,174)，瞳孔 (127,108)-(166,148)。
        new Set(
            ResourceLocation.fromNamespaceAndPath(GeneratedMod.MOD_ID, "textures/block/gaze_socket_5.png"),
            ResourceLocation.fromNamespaceAndPath(GeneratedMod.MOD_ID, "textures/block/gaze_pupil_5.png"),
            0.2933f, 0.2633f, 0.6933f, 0.5833f,
            0.4233f, 0.3600f, 0.5567f, 0.4967f,
            300f, 300f),
        // 第 6 组：本轮提供的荆棘圆环眼眶（一圈带刺的灰环）+ 扁环瞳孔，300×300 原图；
        // 眼眶图形边界 (72,86)-(198,208)，瞳孔 (117,147)-(163,178)。
        new Set(
            ResourceLocation.fromNamespaceAndPath(GeneratedMod.MOD_ID, "textures/block/gaze_socket_6.png"),
            ResourceLocation.fromNamespaceAndPath(GeneratedMod.MOD_ID, "textures/block/gaze_pupil_6.png"),
            0.2400f, 0.2867f, 0.6633f, 0.6967f,
            0.3900f, 0.4900f, 0.5467f, 0.5967f,
            300f, 300f),
        // 第 7 组：本轮提供的尖刺方框眼眶（微歪的四边形带刺边框）+ 小圆瞳，300×300 原图；
        // 眼眶图形边界 (79,134)-(163,193)，瞳孔 (121,155)-(146,177)。
        new Set(
            ResourceLocation.fromNamespaceAndPath(GeneratedMod.MOD_ID, "textures/block/gaze_socket_7.png"),
            ResourceLocation.fromNamespaceAndPath(GeneratedMod.MOD_ID, "textures/block/gaze_pupil_7.png"),
            0.2633f, 0.4467f, 0.5467f, 0.6467f,
            0.4033f, 0.5167f, 0.4900f, 0.5933f,
            300f, 300f),
    };

    private GazeTextureSets() {
    }

    public static int count() {
        return SETS.length;
    }

    public static Set set(int index) {
        return SETS[Math.floorMod(index, SETS.length)];
    }
}
