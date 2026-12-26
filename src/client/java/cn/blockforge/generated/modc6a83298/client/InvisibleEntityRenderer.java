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

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;

/**
 * 兜底渲染器：什么都不画。
 *
 * 我们自己的实体渲染器万一在创建阶段抛异常，原版会把"资源包加载失败"整个吞下来，
 * 表现为进游戏黑屏（音乐还在、按钮点得到但看不见），随后闪退。所以注册时包一层：
 * 创建失败就换成这个空渲染器——顶多某个特效看不见，游戏本体不受影响。
 */
public final class InvisibleEntityRenderer<T extends Entity> extends EntityRenderer<T, EntityRenderState> {

    public InvisibleEntityRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.0f;
        this.shadowStrength = 0.0f;
    }

    @Override
    public EntityRenderState createRenderState() {
        return new EntityRenderState();
    }

    /** 不画本体，也不画脚下阴影。 */
    @Override
    public void render(EntityRenderState state, PoseStack matrices, MultiBufferSource providers, int light) {
    }

    @Override
    protected float getShadowRadius(EntityRenderState state) {
        return 0.0f;
    }

    @Override
    protected float getShadowStrength(EntityRenderState state) {
        return 0.0f;
    }
}
