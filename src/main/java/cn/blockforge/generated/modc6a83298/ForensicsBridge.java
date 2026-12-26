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

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * 「血迹」联动桥：对接 monvhua 模组 forensics 包的血迹接口
 * （com.kuilunfuzhe.monvhua.features.forensics.*，见用户给的接口说明文件）。
 *
 * 本模组编译期不依赖那个模组，全部走反射 + MethodHandle：
 * 按接口说明里的类名/方法名逐个解析，任何一个环节找不到就整体判定"联动不可用"，
 * 所有方法安全返回空/false——没有联动模组时血充能吸不了、血球不生成血迹，
 * 但水球、粒子、染血效果等本模组自身功能照常。
 *
 * 用法边界（照接口说明）：
 * · 只在服务器线程调用；
 * · 读取前先 validate 不是必须的（我们只做吸储与投放，不做调查）；
 * · 写入一律走 BloodTraceService.submit，不碰存档 NBT；
 * · 吸取用 ForensicCleaningApi.cleanPatch 计算"变小后的补丁"再提交，
 *   吸收满 20 充能时按 strength=1.0 清洗掉；
 * · 事件 ID 唯一：本模组用 hiromagic_orb_&lt;序号&gt; 关联同一次砸出的血迹。
 */
public final class ForensicsBridge {
    private static final String PKG = "com.kuilunfuzhe.monvhua.features.forensics";
    private static final String CLASS_STORE = PKG + ".blood.BloodTraceStore";
    private static final String CLASS_ENTRY = PKG + ".blood.BloodTraceStore$Entry";
    private static final String CLASS_PATCH = PKG + ".blood.BloodPatch";
    private static final String CLASS_SERVICE = PKG + ".blood.BloodTraceService";
    private static final String CLASS_PROJECTION = PKG + ".blood.BloodSurfaceProjection";
    private static final String CLASS_CLEANING = PKG + ".cleaning.ForensicCleaningApi";

    /** 一处血迹吸收满 20 点血充能即消失（用户定的数）。 */
    public static final float ABSORB_LIMIT = 20.0F;

    private static boolean probed;
    private static boolean available;

    private static MethodHandle storeGet;        // BloodTraceStore.get(world)
    private static MethodHandle storeAt;         // store.at(blockPos) -> Collection<Entry>
    private static MethodHandle serviceSubmit;   // BloodTraceService.submit(world, entry) -> boolean
    private static MethodHandle projectionCast;  // BloodSurfaceProjection.cast(world, from, to, entity) -> BlockHitResult
    private static MethodHandle projectionImpact;// BloodSurfaceProjection.impact(hit, radius, seed) -> BloodPatch
    private static MethodHandle cleanPatch;      // ForensicCleaningApi.cleanPatch(patch, center, radius, strength) -> BloodPatch
    private static MethodHandle entryCtor;       // new Entry(patch, source, event, support, directional)
    private static MethodHandle entryPatch, entrySource, entryEvent, entrySupport, entryDirectional;
    private static MethodHandle patchId, patchPos, patchCenter, patchRadius;
    /** impact 的 seed 参数实际类型（int/long…），构造种子时按它装箱。 */
    private static Class<?> seedType = long.class;
    /** impact 的 radius 参数实际类型（float/double）。 */
    private static Class<?> radiusType = float.class;
    /** cleanPatch 的数值参数实际类型（float/double）。 */
    private static Class<?> numberType = float.class;

    private ForensicsBridge() {
    }

    /** 联动模组在场且接口解析成功才为 true；首次调用时惰性探测。 */
    public static boolean isAvailable() {
        if (!probed) probe();
        return available;
    }

    // ---------------------------------------------------------------- 反射解析

    private static synchronized void probe() {
        if (probed) return;
        probed = true;
        try {
            Class<?> store = Class.forName(CLASS_STORE);
            Class<?> entry = Class.forName(CLASS_ENTRY);
            Class<?> patch = Class.forName(CLASS_PATCH);
            Class<?> service = Class.forName(CLASS_SERVICE);
            Class<?> projection = Class.forName(CLASS_PROJECTION);
            Class<?> cleaning = Class.forName(CLASS_CLEANING);
            MethodHandles.Lookup lookup = MethodHandles.lookup();

            storeGet = findStatic(lookup, store, "get", 1);
            storeAt = findVirtual(lookup, store, "at", 1);
            serviceSubmit = findStatic(lookup, service, "submit", 2);
            projectionCast = findStatic(lookup, projection, "cast", 4);
            projectionImpact = findStatic(lookup, projection, "impact", 3);
            cleanPatch = findStatic(lookup, cleaning, "cleanPatch", 4);

            entryPatch = findVirtual(lookup, entry, "patch", 0);
            entrySource = findVirtual(lookup, entry, "source", 0);
            entryEvent = findVirtual(lookup, entry, "event", 0);
            entrySupport = findVirtual(lookup, entry, "support", 0);
            entryDirectional = findVirtual(lookup, entry, "directional", 0);
            for (java.lang.reflect.Constructor<?> ctor : entry.getDeclaredConstructors()) {
                if (ctor.getParameterCount() == 5) {
                    entryCtor = lookup.unreflectConstructor(ctor);
                    break;
                }
            }

            patchId = findVirtual(lookup, patch, "id", 0);
            patchPos = findVirtual(lookup, patch, "pos", 0);
            patchCenter = findVirtual(lookup, patch, "center", 0);
            patchRadius = findVirtual(lookup, patch, "radius", 0);

            if (projectionImpact != null) {
                Class<?>[] params = projectionImpact.type().parameterArray();
                if (params.length == 3) seedType = params[2];
                if (params.length >= 2) radiusType = params[1];
            }
            if (cleanPatch != null) {
                Class<?>[] params = cleanPatch.type().parameterArray();
                if (params.length == 4) numberType = params[3];
            }

            available = storeGet != null && storeAt != null && serviceSubmit != null
                && entryCtor != null && entryPatch != null && patchId != null
                && patchPos != null && patchCenter != null;
        } catch (Throwable ignored) {
            available = false;
        }
    }

    private static MethodHandle findStatic(MethodHandles.Lookup lookup, Class<?> owner, String name, int params) {
        for (java.lang.reflect.Method method : owner.getDeclaredMethods()) {
            if (method.getName().equals(name) && method.getParameterCount() == params
                && java.lang.reflect.Modifier.isStatic(method.getModifiers())) {
                try {
                    return lookup.unreflect(method);
                } catch (IllegalAccessException ignored) {
                }
            }
        }
        return null;
    }

    private static MethodHandle findVirtual(MethodHandles.Lookup lookup, Class<?> owner, String name, int params) {
        for (java.lang.reflect.Method method : owner.getDeclaredMethods()) {
            if (method.getName().equals(name) && method.getParameterCount() == params
                && !java.lang.reflect.Modifier.isStatic(method.getModifiers())) {
                try {
                    return lookup.unreflect(method);
                } catch (IllegalAccessException ignored) {
                }
            }
        }
        return null;
    }

    private static Object boxNumber(double value, Class<?> type) {
        if (type == float.class || type == Float.class) return (float) value;
        if (type == double.class || type == Double.class) return value;
        if (type == int.class || type == Integer.class) return (int) Math.round(value);
        if (type == short.class || type == Short.class) return (short) Math.round(value);
        if (type == byte.class || type == Byte.class) return (byte) Math.round(value);
        if (type == long.class || type == Long.class) return Math.round(value);
        return value;
    }

    // ---------------------------------------------------------------- 对外 API

    /** 一处血迹的引用快照（全是对方对象的不透明引用）。 */
    public record Ref(Object entry, Object patch, double distance, String key) {
    }

    /** 找 center 半径内的全部血迹补丁（按距离排序、按 id 去重）。 */
    public static List<Ref> patchesNear(ServerLevel world, Vec3 center, double radius) {
        List<Ref> result = new ArrayList<>();
        if (!isAvailable()) return result;
        try {
            Object store = storeGet.asType(MethodType.methodType(Object.class, Object.class)).invoke(world);
            if (store == null) return result;
            MethodHandle at = storeAt.asType(MethodType.methodType(Object.class, Object.class, Object.class));
            MethodHandle getPatch = entryPatch.asType(MethodType.methodType(Object.class, Object.class));
            MethodHandle getCenter = patchCenter.asType(MethodType.methodType(Object.class, Object.class));
            MethodHandle getId = patchId.asType(MethodType.methodType(Object.class, Object.class));
            MethodHandle getPos = patchPos.asType(MethodType.methodType(Object.class, Object.class));
            int span = (int) Math.ceil(radius) + 1;
            BlockPos origin = BlockPos.containing(center);
            Set<String> seen = new HashSet<>();
            for (int dx = -span; dx <= span; dx++) {
                for (int dy = -span; dy <= span; dy++) {
                    for (int dz = -span; dz <= span; dz++) {
                        Object entries = at.invoke(store, origin.offset(dx, dy, dz));
                        if (!(entries instanceof Collection<?> collection)) continue;
                        for (Object entry : collection) {
                            Object patch = getPatch.invoke(entry);
                            if (patch == null) continue;
                            Object pos = getPos.invoke(patch);
                            // 记账 key 用"血迹所在方块"而不是补丁 id：对方 cleanPatch 重写补丁后
                            // id/引用可能变化，按 id 累计永远到不了 20，一处血迹就会被无限续吸
                            // 且不消失（本 bug 修复的主体）。同一方块的多片血迹合并按 20 封顶，
                            // 吸满后由调用方逐片补发整片清洗，直到从账本消失。
                            String key = pos instanceof BlockPos blockPos
                                ? blockPos.getX() + "," + blockPos.getY() + "," + blockPos.getZ()
                                : String.valueOf(getId.invoke(patch));
                            if (!seen.add(key)) continue;
                            if (pos instanceof BlockPos blockPos
                                && outsideBox(blockPos, center, radius + 1.5)) continue;
                            Object patchCenter = getCenter.invoke(patch);
                            double distance = patchCenter instanceof Vec3 vec
                                ? vec.distanceTo(center) : radius;
                            if (distance > radius) continue;
                            result.add(new Ref(entry, patch, distance, key));
                        }
                    }
                }
            }
            result.sort((a, b) -> Double.compare(a.distance(), b.distance()));
        } catch (Throwable ignored) {
            // 联动侧异常：本次查询按"没有血迹"处理，不影响其他功能
        }
        return result;
    }

    /** BlockPos 与向量的盒距离粗筛：明显超出半径的补丁直接跳过，省一次 center 反射。 */
    private static boolean outsideBox(BlockPos pos, Vec3 center, double limit) {
        return Math.abs(pos.getX() + 0.5 - center.x) > limit
            || Math.abs(pos.getY() + 0.5 - center.y) > limit
            || Math.abs(pos.getZ() + 0.5 - center.z) > limit;
    }

    /** 吸取 amount 点血充能：血迹按 strength=amount/20 被"清洗"变小，返回是否成功提交。 */
    public static boolean absorb(ServerLevel world, Ref ref, float amount) {
        if (!isAvailable()) return false;
        float strength = Math.min(1.0F, Math.max(0.0F, amount / ABSORB_LIMIT));
        return rewritePatch(world, ref, strength);
    }

    /** 一处血迹被吸满：strength=1.0 彻底清洗掉（看不见、也再吸不了）。 */
    public static boolean removePatch(ServerLevel world, Ref ref) {
        if (!isAvailable()) return false;
        return rewritePatch(world, ref, 1.0F);
    }

    private static boolean rewritePatch(ServerLevel world, Ref ref, float strength) {
        try {
            MethodHandle getCenter = patchCenter.asType(MethodType.methodType(Object.class, Object.class));
            MethodHandle getRadius = patchRadius.asType(MethodType.methodType(Object.class, Object.class));
            Object center = getCenter.invoke(ref.patch());
            Object radius = getRadius != null ? getRadius.invoke(ref.patch()) : boxNumber(0.15, numberType);
            Object cleaned = cleanPatch.asType(MethodType.methodType(Object.class,
                    Object.class, Object.class, Object.class, Object.class))
                .invoke(ref.patch(), center, radius, boxNumber(strength, numberType));
            if (cleaned == null) return false;
            submit(world, cleaned, ref.entry());
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** 血球砸落：在落点附近投出 count 片血迹（同一 eventId 关联，便于对方扩散/清洗记账）。 */
    public static void spawnBloodSplash(ServerLevel world, Vec3 impact, Entity source, String eventId, int count) {
        if (!isAvailable() || projectionCast == null || projectionImpact == null) return;
        for (int i = 0; i < count; i++) {
            double angle = world.getRandom().nextDouble() * Math.PI * 2.0;
            double reach = 0.35 + world.getRandom().nextDouble() * 1.15;
            Vec3 to = impact.add(Math.cos(angle) * reach, -0.8 - world.getRandom().nextDouble() * 0.6,
                Math.sin(angle) * reach);
            castAndSubmit(world, impact.add(0.0, 0.35, 0.0), to, source, eventId,
                0.09F + world.getRandom().nextFloat() * 0.07F);
        }
    }

    /** 自然扩散：在 center 附近再投一片血迹（每秒一次，由 LiquidControlSystem 排程）。 */
    public static void spawnBloodSpread(ServerLevel world, Vec3 center, Entity source, String eventId) {
        if (!isAvailable() || projectionCast == null || projectionImpact == null) return;
        double angle = world.getRandom().nextDouble() * Math.PI * 2.0;
        double reach = 0.6 + world.getRandom().nextDouble() * 1.4;
        Vec3 from = center.add(Math.cos(angle) * reach, 0.7, Math.sin(angle) * reach);
        Vec3 to = center.add(Math.cos(angle) * reach, -0.9, Math.sin(angle) * reach);
        castAndSubmit(world, from, to, source, eventId, 0.07F + world.getRandom().nextFloat() * 0.06F);
    }

    private static void castAndSubmit(ServerLevel world, Vec3 from, Vec3 to, Entity source,
                                      String eventId, float radius) {
        try {
            MethodHandle getPos = patchPos.asType(MethodType.methodType(Object.class, Object.class));
            Object hit = projectionCast.asType(MethodType.methodType(Object.class,
                    Object.class, Object.class, Object.class, Object.class))
                .invoke(world, from, to, source);
            if (hit == null) return;
            Object patch = projectionImpact.asType(MethodType.methodType(Object.class,
                    Object.class, Object.class, Object.class))
                .invoke(hit, boxNumber(radius, radiusType),
                    boxNumber(world.getRandom().nextLong(), seedType));
            if (patch == null) return;
            Object patchPos = getPos.invoke(patch);
            String support = patchPos instanceof BlockPos blockPos
                ? world.getBlockState(blockPos).toString() : "";
            Object entry = entryCtor.asType(MethodType.methodType(Object.class,
                    Object.class, Object.class, Object.class, Object.class, Object.class))
                .invoke(patch, "hiromagic:liquid_orb", eventId, support, true);
            serviceSubmit.asType(MethodType.methodType(Object.class, Object.class, Object.class))
                .invoke(world, entry);
        } catch (Throwable ignored) {
            // 单次投放失败不影响其余血迹与本体功能
        }
    }

    private static void submit(ServerLevel world, Object patch, Object oldEntry) throws Throwable {
        MethodHandle source = entrySource.asType(MethodType.methodType(Object.class, Object.class));
        MethodHandle event = entryEvent.asType(MethodType.methodType(Object.class, Object.class));
        MethodHandle support = entrySupport.asType(MethodType.methodType(Object.class, Object.class));
        MethodHandle directional = entryDirectional.asType(MethodType.methodType(Object.class, Object.class));
        Object entry = entryCtor.asType(MethodType.methodType(Object.class,
                Object.class, Object.class, Object.class, Object.class, Object.class))
            .invoke(patch, source.invoke(oldEntry), event.invoke(oldEntry),
                support.invoke(oldEntry), directional.invoke(oldEntry));
        serviceSubmit.asType(MethodType.methodType(Object.class, Object.class, Object.class))
            .invoke(world, entry);
    }
}
