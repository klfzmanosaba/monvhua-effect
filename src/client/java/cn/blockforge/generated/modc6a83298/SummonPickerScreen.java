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
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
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
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;

/**
 * 选择生物界面（从「可召唤生物配置面板」点框进来）：
 * 直接遍历实体注册表，所以别的模组加的生物也统统在列。
 * 顶上搜索框可按生物 ID 或名字模糊过滤；一屏约 20 格（5 列 × 4 行，
 * 窗口更高会更挤得下几行），滚轮上下翻页；每格用 EntityRenderDispatcher
 * 画 3D 立绘（固定正面），画不了的（船、展示框这类非活体）退化为 ID 文字。
 * 名字优先显示生物本名，模组没提供翻译就显示注册 ID。点一格 = 选它，
 * 带着结果回到上一界面。
 */
public final class SummonPickerScreen extends Screen {
    /** 一行可挑选的生物（界面缓存，实体注册表整个游戏会话基本不变）。 */
    private record Row(String idText, EntityType<?> type, String displayName, String modName, String searchKey) {
    }

    private static final int MAX_FILTERED_RESULTS = 800;
    private static final int CELL_W = 56;
    private static final int CELL_H = 66;
    private static List<Row> allRows;
    private static int cachedRegistrySize = -1;

    private final Screen parent;
    private final Consumer<String> onPick;
    private EditBox search;
    private List<Row> results = List.of();
    private boolean resultsTruncated;
    private String lastQuery = "";
    private int scrollRows;
    private int cols = 5;
    private int rows = 4;
    private int gridX;
    private int gridY;
    private int gridW;
    private int gridH;
    private int hoverIdx = -1;

    public SummonPickerScreen(Screen parent, Consumer<String> onPick) {
        super(Component.translatable("screen.hiromagic.summon.picker"));
        this.parent = parent;
        this.onPick = onPick;
    }

    @Override
    protected void init() {
        layout();
        int searchW = Math.min(340, gridW);
        search = new EditBox(this.font, gridX + (gridW - searchW) / 2, 34, searchW, 20,
            Component.translatable("screen.hiromagic.summon.picker.input_hint"));
        search.setHint(Component.translatable("screen.hiromagic.summon.picker.search_placeholder"));
        search.setMaxLength(128);
        search.setResponder(q -> lastQuery = "\u0000"); // 强制下次渲染重建结果
        addRenderableWidget(search);
        setInitialFocus(search);
        // 打开界面就先按默认排序（注册 ID）铺满一屏——不这么做，空搜索框
        // 会被当成"已搜索、无结果"，进来的第一眼是空白一片。
        lastQuery = "\u0000";
    }

    private void layout() {
        int margin = 14;
        gridX = margin;
        gridW = this.width - margin * 2;
        cols = Mth.clamp(Math.max(3, (gridW - 8) / CELL_W), 3, 9);
        gridW = cols * CELL_W + 8;
        gridX = (this.width - gridW) / 2;
        gridY = 62;
        gridH = this.height - gridY - 44;
        rows = Mth.clamp(Math.max(2, gridH / CELL_H), 2, 7);
        gridH = rows * CELL_H;
    }

    @Override
    public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        layout();
        if (search != null && !search.getValue().trim().toLowerCase().equals(lastQuery)) {
            rebuildResults();
        }
        context.drawCenteredString(this.font, this.title, this.width / 2, 8, 0xFFA8ECF2);
        context.drawCenteredString(this.font,
            Component.translatable("screen.hiromagic.summon.picker.hint"), this.width / 2, 22, 0xFF7FB8BE);

        hoverIdx = -1;
        context.fill(gridX, gridY, gridX + gridW, gridY + gridH, 0xE0101820);
        drawGrid(context, mouseX, mouseY);
        drawTooltips(context, mouseX, mouseY);
        if (resultsTruncated) {
            context.drawCenteredString(this.font,
                Component.literal("结果太多，只显示前 " + MAX_FILTERED_RESULTS + " 个，输入更精确的关键词"),
                this.width / 2, gridY + gridH + 6, 0xFF6FA3A8);
        }
    }

    private void drawGrid(GuiGraphics context, int mouseX, int mouseY) {
        context.enableScissor(gridX, gridY, gridX + gridW, gridY + gridH);
        if (results.isEmpty()) {
            context.drawCenteredString(this.font,
                Component.literal("没有匹配的生物，换个关键词试试"), gridX + gridW / 2, gridY + gridH / 2 - 6,
                0xFF6FA3A8);
        }
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                int idx = (scrollRows + r) * cols + c;
                if (idx >= results.size()) continue;
                Row row = results.get(idx);
                int x = gridX + 4 + c * CELL_W;
                int y = gridY + 2 + r * CELL_H;
                boolean hover = mouseX >= x && mouseX < x + CELL_W - 4 && mouseY >= y && mouseY < y + CELL_H - 2;
                if (hover) hoverIdx = idx;
                if (hover) context.fill(x, y, x + CELL_W - 4, y + CELL_H - 2, 0x39FFFFFF);
                int previewBottom = y + CELL_H - 16;
                LivingEntity preview = SummonPreviewCache.get(row.type(), row.idText());
                if (preview != null) {
                    SummonPreviewCache.draw(context, preview, x + 1, y, x + CELL_W - 5, previewBottom);
                } else {
                    // 画不出 3D（非活体实体/创建失败）：格子中间显示注册 ID 的路径部分
                    String path = row.idText();
                    int colon = path.indexOf(':');
                    if (colon >= 0) path = path.substring(colon + 1);
                    context.drawCenteredString(this.font, Component.literal(path),
                        x + (CELL_W - 4) / 2, y + (previewBottom - y) / 2 - 5, 0xFF6FA3A8);
                }
                String shortName = trim(row.displayName(), CELL_W - 8);
                context.drawCenteredString(this.font, Component.literal(shortName),
                    x + (CELL_W - 4) / 2, previewBottom + 2, hover ? 0xFFE8FBFF : 0xFFB8DCE0);
            }
        }
        context.disableScissor();
        drawScrollbar(context);
    }

    /** 细滚动条（按行）。 */
    private void drawScrollbar(GuiGraphics context) {
        int totalRows = (results.size() + cols - 1) / cols;
        if (totalRows <= rows) return;
        int trackH = gridH - 6;
        int thumbH = Math.max(8, trackH * rows / totalRows);
        int maxScroll = Math.max(1, totalRows - rows);
        int thumbY = gridY + 3 + (int) ((double) (trackH - thumbH) * scrollRows / maxScroll);
        context.fill(gridX + gridW + 2, thumbY, gridX + gridW + 4, thumbY + thumbH, 0x66A8ECF2);
    }

    private void drawTooltips(GuiGraphics context, int mouseX, int mouseY) {
        if (hoverIdx < 0 || hoverIdx >= results.size()) return;
        Row row = results.get(hoverIdx);
        List<Component> lines = new ArrayList<>();
        lines.add(Component.literal(row.displayName()));
        lines.add(Component.literal(row.idText()).withColor(0x7FB8BE));
        lines.add(Component.literal("模组：" + row.modName()).withColor(0x8A9AA0));
        lines.add(Component.literal("点一下：加入召唤池（默认权重 10，回去可改）").withColor(0xA8ECF2));
        context.setComponentTooltipForNextFrame(this.font, lines, mouseX, mouseY);
    }

    /** 全部实体：按注册 ID 排序；玩家类型不可召唤，不列出来。 */
    private static List<Row> allRows() {
        int size = BuiltInRegistries.ENTITY_TYPE.keySet().size(); // registry 变动（换存档）后重建缓存
        if (allRows == null || cachedRegistrySize != size) {
            List<Row> list = new ArrayList<>();
            for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
                ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(type);
                if (id.equals(ResourceLocation.fromNamespaceAndPath("minecraft", "player"))) continue;
                String idText = id.toString();
                String name = type.getDescription().getString();
                // 没翻译就退回注册名：translatable 取不到译文时 getString 返回键本身
                if (name.isEmpty() || name.startsWith("entity.") || name.startsWith("filler.")) name = idText;
                list.add(new Row(idText, type, name, modName(id.getNamespace()), (name + " " + idText).toLowerCase()));
            }
            list.sort(Comparator.comparing(Row::idText));
            allRows = List.copyOf(list);
            cachedRegistrySize = size;
        }
        return allRows;
    }

    private static String modName(String namespace) {
        if (namespace.equals("minecraft")) return "Minecraft";
        return FabricLoader.getInstance().getModContainer(namespace)
            .map(container -> container.getMetadata().getName())
            .orElse(namespace);
    }

    private void rebuildResults() {
        String q = search == null ? "" : search.getValue().trim().toLowerCase();
        lastQuery = q;
        List<Row> all = allRows();
        if (q.isEmpty()) {
            results = all;
            resultsTruncated = false;
        } else {
            List<Row> byIdPath = new ArrayList<>();
            List<Row> byName = new ArrayList<>();
            List<Row> byRest = new ArrayList<>();
            for (Row row : all) {
                int colon = row.idText().indexOf(':');
                String path = colon >= 0 ? row.idText().substring(colon + 1) : row.idText();
                if (path.startsWith(q)) byIdPath.add(row);
                else if (row.displayName().toLowerCase().startsWith(q)) byName.add(row);
                else if (row.searchKey().contains(q)) byRest.add(row);
            }
            int total = byIdPath.size() + byName.size() + byRest.size();
            resultsTruncated = total > MAX_FILTERED_RESULTS;
            List<Row> out = new ArrayList<>(Math.min(total, MAX_FILTERED_RESULTS));
            for (List<Row> part : List.of(byIdPath, byName, byRest)) {
                for (Row row : part) {
                    if (out.size() >= MAX_FILTERED_RESULTS) break;
                    out.add(row);
                }
            }
            results = out;
        }
        scrollRows = Mth.clamp(scrollRows, 0, maxScroll());
    }

    private int maxScroll() {
        return Math.max(0, (results.size() + cols - 1) / cols - rows);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) return true;
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT || hoverIdx < 0 || hoverIdx >= results.size()) return false;
        pick(results.get(hoverIdx));
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        layout();
        if (mouseY >= gridY && mouseY <= gridY + gridH && mouseX >= gridX && mouseX <= gridX + gridW) {
            scrollRows = Mth.clamp(scrollRows - (int) Math.round(verticalAmount), 0, maxScroll());
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if ((keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER)
            && search != null && search.isFocused() && !results.isEmpty()) {
            // 回车：输入的是完整 ID 就精确选它，否则选当前排在最前面的
            String q = search.getValue().trim().toLowerCase();
            ResourceLocation id = ResourceLocation.tryParse(q);
            if (id != null && BuiltInRegistries.ENTITY_TYPE.containsKey(id) && !id.equals(ResourceLocation.fromNamespaceAndPath("minecraft", "player"))) {
                pick(new Row(id.toString(), BuiltInRegistries.ENTITY_TYPE.getValue(id), q, modName(id.getNamespace()), q));
                return true;
            }
            pick(results.get(Math.min(scrollRows * cols, results.size() - 1)));
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    /** 名字太长就按列宽截断加省略号。 */
    private String trim(String text, int maxWidth) {
        if (this.font.width(text) <= maxWidth) return text;
        StringBuilder sb = new StringBuilder(text);
        while (sb.length() > 1 && this.font.width(sb + "...") > maxWidth) {
            sb.setLength(sb.length() - 1);
        }
        return sb + "...";
    }

    private void pick(Row row) {
        Minecraft.getInstance().getSoundManager()
            .play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 0.9F, 0.8F));
        onPick.accept(row.idText());
        this.minecraft.setScreen(parent);
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) this.minecraft.setScreen(parent);
    }
}
