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

import cn.blockforge.generated.modc6a83298.client.SummonPreviewCache;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;

/**
 * 「落笔成画」的可召唤生物配置面板：手持液体操控魔法书按 \ 打开（服务端只放行管理员）。
 *
 * 一行一条召唤池条目：生物框（显示 3D 立绘 + 名字，点它换生物）、
 * 权重（份数，可编辑，回车或点别处生效）、概率（只读，实时按当前权重算）。
 * 底下 ＋ 号按钮加一条。所有改动发整表给服务端校验，服务端回发权威副本。
 * 抽取规则见 {@link WeightedEntry}；池子为空时施放退回随机兔子/狗。
 */
public final class SummonConfigScreen extends Screen {

    /** 一行的编辑控件（生物本身没有子界面控件，整块是手绘的可点区域）。 */
    private final List<EditBox> weightFields = new ArrayList<>();

    private List<String> boundIds = List.of();
    private int scrollRows;
    private int hoverSlotRow = -1; // 悬停在"生物框"上的行（-1 没有）
    private int panelX;
    private int panelW;
    private int rowsVisible;
    private int gridY;
    private static final int ROW_H = 40;
    private static final int SLOT_X_OFF = 10;
    private static final int SLOT_W = 216;
    private static final int WEIGHT_X_OFF = 234;
    private static final int WEIGHT_W = 56;
    private static final int CHANCE_X_OFF = 300;
    private static final int DELETE_X_OFF = 372;

    public SummonConfigScreen() {
        super(Component.translatable("screen.hiromagic.summon"));
    }

    @Override
    protected void init() {
        layout();
        rebuildAll();
    }

    /** 全量重建控件（行加减要跟着召唤池走）；权重草稿在重建立即按镜像值复位。 */
    private void rebuildAll() {
        clearWidgets();
        for (EditBox field : weightFields) field.setResponder(null);
        weightFields.clear();
        boundIds = List.copyOf(GeneratedModClient.summonIds());
        Button close = Button.builder(Component.translatable("gui.done"), button -> onClose()).build();
        close.setWidth(100);
        close.setHeight(20);
        close.setPosition(this.width / 2 - 50, this.height - 26);
        addRenderableWidget(close);
        Button add = Button.builder(Component.literal("＋ 添加生物"), button -> openPicker(-1)).build();
        add.setWidth(120);
        add.setHeight(20);
        add.setPosition(panelX + 10, this.height - 48);
        addRenderableWidget(add);
        buildRowFields();
    }

    private void layout() {
        panelW = Math.min(410, this.width - 24);
        panelX = (this.width - panelW) / 2;
        gridY = 60;
        rowsVisible = Math.max(3, (this.height - 96 - gridY) / ROW_H);
    }

    /** 每行一个权重编辑框（只准敲数字）。 */
    private void buildRowFields() {
        List<Integer> weights = GeneratedModClient.summonWeights();
        for (int i = 0; i < boundIds.size(); i++) {
            EditBox field = new EditBox(this.font, 0, 0, WEIGHT_W, 20,
                Component.literal("weight"));
            field.setMaxLength(5);
            field.setFilter(text -> text.matches("\\d{0,5}"));
            field.setValue(String.valueOf(weightAt(weights, i)));
            addRenderableWidget(field);
            weightFields.add(field);
        }
        scrollRows = Mth.clamp(scrollRows, 0, maxScroll());
    }

    private int maxScroll() {
        return Math.max(0, boundIds.size() - rowsVisible);
    }

    @Override
    public void tick() {
        super.tick();
        // 权重框失焦后把用户填的数结算一次（回车在 keyPressed 里结算）
        List<Integer> weights = GeneratedModClient.summonWeights();
        for (int i = 0; i < weightFields.size(); i++) {
            EditBox field = weightFields.get(i);
            if (field.isFocused()) continue;
            if (i >= weights.size()) break;
            int current = weightAt(weights, i);
            int parsed = parseWeight(field.getValue(), current);
            if (parsed != current) {
                commitWeight(i, parsed);
                return; // 保存后整表镜像会刷新，下一帧自然继续对齐
            }
        }
    }

    private int parseWeight(String text, int fallback) {
        try {
            int value = Integer.parseInt(text.trim());
            return Mth.clamp(value, SummonPoolStore.MIN_WEIGHT, SummonPoolStore.MAX_WEIGHT);
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    @Override
    public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
        layout();
        if (!GeneratedModClient.summonIds().equals(boundIds)) rebuildAll();
        super.render(context, mouseX, mouseY, delta);

        List<String> ids = boundIds;
        List<Integer> weights = GeneratedModClient.summonWeights();
        int total = 0;
        for (int i = 0; i < ids.size(); i++) total += weightAt(weights, i);

        context.drawCenteredString(this.font, this.title, this.width / 2, 8, 0xFFA8ECF2);
        context.drawCenteredString(this.font,
            Component.translatable("screen.hiromagic.summon.hint"), this.width / 2, 22, 0xFF7FB8BE);

        // 列头
        context.drawString(this.font, Component.literal("生物"), panelX + SLOT_X_OFF + 2, gridY - 12, 0xFF9FCACF);
        context.drawString(this.font, Component.literal("权重"), panelX + WEIGHT_X_OFF + 2, gridY - 12, 0xFF9FCACF);
        context.drawString(this.font, Component.literal("概率"), panelX + CHANCE_X_OFF + 2, gridY - 12, 0xFF9FCACF);

        hoverSlotRow = -1;
        context.fill(panelX, gridY, panelX + panelW, gridY + rowsVisible * ROW_H, 0xC0101820);
        for (int r = 0; r < rowsVisible; r++) {
            int i = scrollRows + r;
            if (i >= ids.size()) break;
            drawRow(context, i, gridY + r * ROW_H, mouseX, mouseY, weightAt(weights, i), total);
        }
        if (ids.isEmpty()) {
            context.drawCenteredString(this.font,
                Component.literal("召唤池是空的：点左下角「＋ 添加生物」挑几个进来"),
                panelX + panelW / 2, gridY + 12, 0xFF6FA3A8);
            context.drawCenteredString(this.font,
                Component.literal("（池子为空时施放落笔成画，照旧随机画兔子或狗）"),
                panelX + panelW / 2, gridY + 24, 0xFF5A8A8F);
        }
        if (ids.size() > rowsVisible) {
            drawScrollbar(context, ids.size());
        }
        // 底部汇总
        context.drawString(this.font,
            Component.literal("总权重 " + total + " · 共 " + ids.size() + " 条 / 上限 " + SummonPoolStore.MAX_ENTRIES),
            panelX + 2, this.height - 66, 0xFF9FCACF);
        drawTooltips(context, mouseX, mouseY, weightAt(weights, Math.max(0, hoverSlotRow)), total);
    }

    private void drawRow(GuiGraphics context, int index, int y, int mouseX, int mouseY, int weight, int total) {
        int slotX = panelX + SLOT_X_OFF;
        String idText = boundIds.get(index);
        ResourceLocation id = ResourceLocation.tryParse(idText);
        EntityType<?> type = id != null && BuiltInRegistries.ENTITY_TYPE.containsKey(id)
            ? BuiltInRegistries.ENTITY_TYPE.getValue(id) : null;

        // 生物框：立绘 + 名字（或退化的注册 ID），悬停高亮
        boolean hover = mouseX >= slotX && mouseX < slotX + SLOT_W && mouseY >= y && mouseY < y + ROW_H;
        if (hover) hoverSlotRow = index;
        context.fill(slotX, y + 2, slotX + SLOT_W, y + ROW_H - 2, hover ? 0xFF203642 : 0xFF182A34);
        context.fill(slotX, y + 2, slotX + SLOT_W, y + 3, 0xFF2E4E5C);
        context.fill(slotX, y + ROW_H - 3, slotX + SLOT_W, y + ROW_H - 2, 0xFF2E4E5C);
        context.fill(slotX, y + 2, slotX + 1, y + ROW_H - 2, 0xFF2E4E5C);
        context.fill(slotX + SLOT_W - 1, y + 2, slotX + SLOT_W, y + ROW_H - 2, 0xFF2E4E5C);

        String displayName = idText;
        if (type != null) {
            String name = type.getDescription().getString();
            if (!name.isEmpty() && !name.startsWith("entity.") && !name.startsWith("filler.")) displayName = name;
            LivingEntity preview = SummonPreviewCache.get(type, idText);
            if (preview != null) {
                SummonPreviewCache.draw(context, preview, slotX + 4, y + 4, slotX + 44, y + ROW_H - 4);
            }
        }
        context.drawString(this.font, Component.literal(trim(displayName, SLOT_W - 52)),
            slotX + 50, y + 12, 0xFFD8F4F8);

        // 权重编辑框
        if (index < weightFields.size()) {
            EditBox field = weightFields.get(index);
            field.setPosition(panelX + WEIGHT_X_OFF, y + 10);
            if (!field.isFocused() && !field.getValue().equals(String.valueOf(weight))) {
                field.setValue(String.valueOf(weight));
            }
        }

        // 概率（只读展示）
        context.drawString(this.font, Component.literal(WeightedEntry.probability(weight, total)),
            panelX + CHANCE_X_OFF + 2, y + 12, 0xFFA8ECF2);

        // 删除热区（画个 × 按钮位，点击在 mouseClicked 里判定，不占用控件避免抢焦点）
        int dx = panelX + DELETE_X_OFF;
        boolean hoverDelete = mouseX >= dx && mouseX < dx + 22 && mouseY >= y + 8 && mouseY < y + 30;
        context.fill(dx, y + 8, dx + 22, y + 30, hoverDelete ? 0x59C0455A : 0x22C0455A);
        context.drawString(this.font, Component.literal("×"), dx + 7, y + 13,
            hoverDelete ? 0xFFFFB0B0 : 0xFF8A6A74);
    }

    private void drawTooltips(GuiGraphics context, int mouseX, int mouseY, int weight, int total) {
        if (hoverSlotRow < 0 || hoverSlotRow >= boundIds.size()) return;
        String idText = boundIds.get(hoverSlotRow);
        List<Component> lines = new ArrayList<>();
        lines.add(Component.literal("生物框：" + idText).withColor(0xA8ECF2));
        lines.add(Component.literal("点一下换别的生物").withColor(0x7FB8BE));
        lines.add(Component.literal("权重 " + weight + "（份数），被抽中概率 " + WeightedEntry.probability(weight, total))
            .withColor(0x9FCACF));
        context.setComponentTooltipForNextFrame(this.font, lines, mouseX, mouseY);
    }

    private void drawScrollbar(GuiGraphics context, int total) {
        int trackH = rowsVisible * ROW_H - 6;
        int thumbH = Math.max(10, trackH * rowsVisible / total);
        int maxScroll = Math.max(1, total - rowsVisible);
        int thumbY = gridY + 3 + (int) ((double) (trackH - thumbH) * scrollRows / maxScroll);
        context.fill(panelX + panelW + 2, thumbY, panelX + panelW + 4, thumbY + thumbH, 0x66A8ECF2);
    }

    private int weightAt(List<Integer> weights, int index) {
        if (index < 0 || index >= weights.size()) return 10;
        Integer value = weights.get(index);
        return value == null || value < 1 ? 1 : value;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) return true;
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) return false;
        layout();
        for (int r = 0; r < rowsVisible; r++) {
            int i = scrollRows + r;
            if (i >= boundIds.size()) break;
            int y = gridY + r * ROW_H;
            // 点生物框 → 换这只
            if (mouseX >= panelX + SLOT_X_OFF && mouseX < panelX + SLOT_X_OFF + SLOT_W
                && mouseY >= y && mouseY < y + ROW_H) {
                openPicker(i);
                playClick(0.85F);
                return true;
            }
            // 点 × → 删这条
            int dx = panelX + DELETE_X_OFF;
            if (mouseX >= dx && mouseX < dx + 22 && mouseY >= y + 8 && mouseY < y + 30) {
                List<String> ids = new ArrayList<>(boundIds);
                List<Integer> weights = new ArrayList<>(GeneratedModClient.summonWeights());
                ids.remove(i);
                if (i < weights.size()) weights.remove(i);
                GeneratedModClient.saveSummonPool(ids, weights);
                playClick(0.7F);
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        layout();
        if (mouseY >= gridY && mouseY <= gridY + rowsVisible * ROW_H
            && mouseX >= panelX && mouseX <= panelX + panelW + 6) {
            scrollRows = Mth.clamp(scrollRows - (int) Math.round(verticalAmount), 0, maxScroll());
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            for (int i = 0; i < weightFields.size(); i++) {
                EditBox field = weightFields.get(i);
                if (!field.isFocused()) continue;
                commitWeight(i, parseWeight(field.getValue(), weightAt(GeneratedModClient.summonWeights(), i)));
                field.moveCursorToEnd(true); // 顺手把光标挪到末尾，连续编辑不别扭
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void commitWeight(int index, int parsed) {
        List<String> ids = new ArrayList<>(boundIds);
        List<Integer> weights = new ArrayList<>(ids.size());
        for (int i = 0; i < ids.size(); i++) weights.add(weightAt(GeneratedModClient.summonWeights(), i));
        if (index < 0 || index >= weights.size()) return;
        weights.set(index, parsed);
        GeneratedModClient.saveSummonPool(ids, weights);
    }

    /** row < 0：加一只新的；row >= 0：替换这一行的生物。 */
    private void openPicker(int row) {
        this.minecraft.setScreen(new SummonPickerScreen(this, picked -> {
            List<String> ids = new ArrayList<>(boundIds);
            List<Integer> weights = new ArrayList<>(ids.size());
            for (int i = 0; i < ids.size(); i++) weights.add(weightAt(GeneratedModClient.summonWeights(), i));
            if (row >= 0 && row < ids.size()) {
                ids.set(row, picked);
            } else {
                if (ids.size() >= SummonPoolStore.MAX_ENTRIES) {
                    playClick(0.5F);
                    return; // 满了：服务端会拒绝多余条目，这里干脆不发
                }
                ids.add(picked);
                weights.add(10);
            }
            GeneratedModClient.saveSummonPool(ids, weights);
        }));
    }

    /** 名字太长就按列宽截断加省略号（用字体宽度量，汉字不超框）。 */
    private String trim(String text, int maxWidth) {
        if (this.font.width(text) <= maxWidth) return text;
        StringBuilder sb = new StringBuilder(text);
        while (sb.length() > 1 && this.font.width(sb + "...") > maxWidth) {
            sb.setLength(sb.length() - 1);
        }
        return sb + "...";
    }

    private void playClick(float pitch) {
        Minecraft.getInstance().getSoundManager()
            .play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), pitch, 0.8F));
    }
}
