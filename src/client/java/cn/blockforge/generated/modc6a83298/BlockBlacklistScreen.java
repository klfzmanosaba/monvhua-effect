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

import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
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
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;

/**
 * 暴力破拆（怪力被动）的方块黑名单界面：名单内的方块【拆不动】，名单外的统统能被拆。
 * 手持「怪力」魔法书时按 \ 键才打开（先检测手中物品，再拦截按键）。
 * 做成"创造物品栏"那种手感——
 * 左边是一格一格的方块图标网格（带搜索框、滚轮翻页），点一个图标就拉入黑名单，已拉黑的格子标红、再点取消；
 * 右边是背包样式的槽位网格，装着当前黑名单，点哪个槽就把那个方块移出黑名单（移出后马上又能拆）；
 * 鼠标停在格子上有悬浮提示（方块名 + ID + 该点什么操作）。
 * 添加/移除只发请求，服务端校验管理员权限后广播新列表并回执，回执显示在底部状态条。
 */
public final class BlockBlacklistScreen extends Screen {
    /** 一个可展示/可搜索的方块条目（图标用它的物品形态）。 */
    private record Entry(ResourceLocation id, ItemStack stack, String idText, String displayName, String searchKey) {
    }

    /** 格子外观 18x18，排布间距 20（留 2px 缝），和原版物品栏手感一致。 */
    private static final int CELL = 18;
    private static final int PITCH = 20;
    private static final int MAX_FILTERED_RESULTS = 600;
    private static final int BLACKLIST_CAP = 64;
    /** 全部方块清单：方块注册表在一次游戏会话里不变，建一次缓存复用。 */
    private static List<Entry> allEntries;

    private EditBox search;
    private List<Entry> results = List.of();
    private boolean resultsTruncated;
    private String lastQuery = "";
    private int leftScrollRows;
    private int rightScrollRows;

    private List<String> shown = List.of();
    private List<Entry> shownEntries = List.of();
    private Set<String> shownIds = Set.of();

    // 布局在 render 与鼠标事件里统一按同一条 layout() 计算
    private int leftX;
    private int leftW;
    private int rightX;
    private int rightW;
    private int panelY;
    private int panelH;
    private int leftCols;
    private int leftRows;
    private int rightCols;
    private int rightRows;
    private int lGridX;
    private int lGridY;
    private int rGridX;
    private int rGridY;
    // 本帧悬停的格子（-1 表示没有），渲染末尾用来画悬浮提示
    private int hoverLeftIdx = -1;
    private int hoverRightIdx = -1;

    public BlockBlacklistScreen() {
        super(Component.translatable("screen.hiromagic.blacklist"));
    }

    @Override
    protected void init() {
        layout();
        int searchW = Math.min(300, Math.max(120, leftW));
        search = new EditBox(this.font, leftX + (leftW - searchW) / 2, 42, searchW, 20,
            Component.translatable("screen.hiromagic.blacklist.input_hint"));
        search.setHint(Component.translatable("screen.hiromagic.blacklist.search_placeholder"));
        search.setMaxLength(128);
        search.setResponder(q -> lastQuery = "\u0000"); // 强制下次渲染重建结果
        addRenderableWidget(search);
        Button close = Button.builder(Component.translatable("gui.done"), button -> onClose()).build();
        close.setWidth(100);
        close.setHeight(20);
        close.setPosition(this.width / 2 - 50, this.height - 26);
        addRenderableWidget(close);
        setInitialFocus(search);
    }

    private void layout() {
        int margin = 12;
        // 右栏黑名单网格：默认一行 8 个槽（正好 8x8=64），窗口太窄就减到 6/4
        rightCols = 8;
        while (rightCols > 4 && this.width - margin * 2 - 10 - (rightCols * PITCH + 8) < 3 * PITCH) {
            rightCols -= 2;
        }
        rightW = rightCols * PITCH + 8;
        rightX = this.width - margin - rightW;
        leftX = margin;
        leftW = Math.max(PITCH * 2 + 8, rightX - 10 - leftX);
        panelY = 70;
        panelH = Math.max(PITCH * 2, this.height - 46 - panelY);

        leftCols = Math.max(1, (leftW - 6) / PITCH);
        leftRows = Math.max(1, (panelH - 6) / PITCH);
        rightRows = Math.max(1, (panelH - 6) / PITCH);
        lGridX = leftX + (leftW - leftCols * PITCH) / 2;
        lGridY = panelY + 3;
        rGridX = rightX + (rightW - rightCols * PITCH) / 2;
        rGridY = panelY + 3;
    }

    private int maxLeftScroll() {
        return Math.max(0, (results.size() + leftCols - 1) / leftCols - leftRows);
    }

    private int maxRightScroll() {
        return Math.max(0, (shownEntries.size() + rightCols - 1) / rightCols - rightRows);
    }

    @Override
    public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        layout();
        if (search != null && !search.getValue().trim().toLowerCase().equals(lastQuery)) {
            rebuildResults();
        }

        List<String> current = GeneratedModClient.blacklist();
        if (!current.equals(shown)) {
            shown = List.copyOf(current);
            shownIds = new HashSet<>(shown);
            List<Entry> entries = new ArrayList<>(shown.size());
            for (String id : shown) entries.add(entryForId(id));
            shownEntries = entries;
            clampScrolls();
        }

        context.drawCenteredString(this.font, this.title, this.width / 2, 8, 0xFFD9C4FF);
        context.drawCenteredString(this.font,
            Component.translatable("screen.hiromagic.blacklist.hint"), this.width / 2, 22, 0xFFB8A4CC);

        hoverLeftIdx = -1;
        hoverRightIdx = -1;
        drawPanel(context, leftX, leftW, "方块库（点图标拉黑，再点取消）");
        drawBlockGrid(context, mouseX, mouseY);
        drawPanel(context, rightX, rightW, "黑名单（" + shown.size() + " / " + BLACKLIST_CAP + "）");
        drawBlacklistGrid(context, mouseX, mouseY);
        drawTooltips(context, mouseX, mouseY);

        Component status = GeneratedModClient.blacklistStatus();
        if (status != null) {
            context.drawCenteredString(this.font, status, this.width / 2, this.height - 42,
                GeneratedModClient.blacklistStatusColor());
        }
    }

    /** 面板底板 + 描边 + 标题。 */
    private void drawPanel(GuiGraphics context, int x, int w, String header) {
        context.drawString(this.font, header, x, panelY - 12, 0xFFC9B6E4);
        context.fill(x, panelY, x + w, panelY + panelH, 0xE0140F1E);
        int border = 0xFF4B3A66;
        context.fill(x, panelY, x + w, panelY + 1, border);
        context.fill(x, panelY + panelH - 1, x + w, panelY + panelH, border);
        context.fill(x, panelY, x + 1, panelY + panelH, border);
        context.fill(x + w - 1, panelY, x + w, panelY + panelH, border);
    }

    /** 左栏：创造物品栏样式的方块图标网格。 */
    private void drawBlockGrid(GuiGraphics context, int mouseX, int mouseY) {
        context.enableScissor(leftX + 1, panelY + 1, leftX + leftW - 1, panelY + panelH - 1);
        if (results.isEmpty()) {
            context.drawCenteredString(this.font,
                Component.literal("没有匹配的方块，换个关键词试试"), leftX + leftW / 2, lGridY + 8, 0xFF8877AA);
        }
        int gridH = leftRows * PITCH;
        for (int r = 0; r < leftRows; r++) {
            for (int c = 0; c < leftCols; c++) {
                int idx = (leftScrollRows + r) * leftCols + c;
                if (idx >= results.size()) continue;
                Entry e = results.get(idx);
                int x = lGridX + c * PITCH;
                int y = lGridY + r * PITCH;
                if (y >= lGridY + gridH) continue;
                boolean added = shownIds.contains(e.idText());
                boolean hover = mouseX >= x && mouseX < x + CELL && mouseY >= y && mouseY < y + CELL;
                if (hover) hoverLeftIdx = idx;
                if (added) {
                    context.fill(x, y, x + CELL, y + CELL, 0x4DC93E3E);
                    context.fill(x, y, x + CELL, y + 1, 0x80E05858);
                    context.fill(x, y + CELL - 1, x + CELL, y + CELL, 0x80E05858);
                    context.fill(x, y, x + 1, y + CELL, 0x80E05858);
                    context.fill(x + CELL - 1, y, x + CELL, y + CELL, 0x80E05858);
                }
                if (hover) context.fill(x, y, x + CELL, y + CELL, 0x40FFFFFF);
                if (!e.stack().isEmpty()) context.renderItem(e.stack(), x + 1, y + 1);
            }
        }
        context.disableScissor();
        drawScrollbar(context, leftX + leftW - 4, results.size(), leftCols, leftScrollRows, leftRows);
        if (resultsTruncated) {
            context.drawCenteredString(this.font,
                Component.literal("结果太多，只显示前 " + MAX_FILTERED_RESULTS + " 个，输入更精确的关键词"),
                leftX + leftW / 2, panelY + panelH + 2, 0xFF8877AA);
        }
    }

    /** 右栏：背包槽位样式的黑名单网格，点槽位移出。 */
    private void drawBlacklistGrid(GuiGraphics context, int mouseX, int mouseY) {
        context.enableScissor(rightX + 1, panelY + 1, rightX + rightW - 1, panelY + panelH - 1);
        for (int r = 0; r < rightRows; r++) {
            for (int c = 0; c < rightCols; c++) {
                int slotIdx = (rightScrollRows + r) * rightCols + c;
                int x = rGridX + c * PITCH;
                int y = rGridY + r * PITCH;
                Entry e = slotIdx < shownEntries.size() ? shownEntries.get(slotIdx) : null;
                drawSlot(context, x, y, e != null);
                boolean hover = mouseX >= x && mouseX < x + CELL && mouseY >= y && mouseY < y + CELL;
                if (e != null) {
                    if (hover) {
                        hoverRightIdx = slotIdx;
                        context.fill(x, y, x + CELL, y + CELL, 0x59C0455A); // 悬停发红 = 可移除
                    }
                    if (!e.stack().isEmpty()) context.renderItem(e.stack(), x + 1, y + 1);
                }
            }
        }
        if (shownEntries.isEmpty()) {
            context.drawCenteredString(this.font,
                Component.literal("黑名单现在是空的"), rightX + rightW / 2, rGridY + 4, 0xFF8877AA);
            context.drawCenteredString(this.font,
                Component.literal("在左边点方块图标拉黑"), rightX + rightW / 2, rGridY + 16, 0xFF8877AA);
        }
        context.disableScissor();
        drawScrollbar(context, rightX + rightW - 4, shownEntries.size(), rightCols, rightScrollRows, rightRows);
    }

    /** 一个凹陷的原版风槽位底色。 */
    private void drawSlot(GuiGraphics context, int x, int y, boolean filled) {
        context.fill(x, y, x + CELL, y + CELL, filled ? 0xFF2A2038 : 0xFF1C1527);
        context.fill(x, y, x + CELL, y + 1, 0xFF0E0A16);
        context.fill(x, y, x + 1, y + CELL, 0xFF0E0A16);
        context.fill(x, y + CELL - 1, x + CELL, y + CELL, 0xFF54426F);
        context.fill(x + CELL - 1, y, x + CELL, y + CELL, 0xFF54426F);
    }

    /** 悬停提示：方块名 + ID + 该点一下会做什么。 */
    private void drawTooltips(GuiGraphics context, int mouseX, int mouseY) {
        if (hoverLeftIdx >= 0 && hoverLeftIdx < results.size()) {
            Entry e = results.get(hoverLeftIdx);
            boolean added = shownIds.contains(e.idText());
            List<Component> lines = new ArrayList<>();
            lines.add(Component.literal(e.displayName()));
            lines.add(Component.literal(e.idText()).withColor(0x9A88B4));
            if (added) {
                lines.add(Component.literal("已拉黑 · 点一下移出（移出即可拆）").withColor(0xFFB0B0));
            } else if (shown.size() >= BLACKLIST_CAP) {
                lines.add(Component.literal("黑名单已满（" + BLACKLIST_CAP + "），先移除一些").withColor(0xFF8A8A));
            } else {
                lines.add(Component.literal("点一下拉黑：这个方块就不怕暴力破拆").withColor(0xC9B6E4));
            }
            context.setComponentTooltipForNextFrame(this.font, lines, mouseX, mouseY);
        } else if (hoverRightIdx >= 0 && hoverRightIdx < shownEntries.size()) {
            Entry e = shownEntries.get(hoverRightIdx);
            List<Component> lines = new ArrayList<>();
            lines.add(Component.literal(e.displayName()));
            lines.add(Component.literal(e.idText()).withColor(0x9A88B4));
            lines.add(Component.literal("点一下移出黑名单").withColor(0xFF8A8A));
            context.setComponentTooltipForNextFrame(this.font, lines, mouseX, mouseY);
        }
    }

    /** 细滚动条：网格超过一屏时显示当前位置（按"行"滚动）。 */
    private void drawScrollbar(GuiGraphics context, int x, int total, int cols, int scrollRows, int visibleRows) {
        int totalRows = (total + cols - 1) / cols;
        if (totalRows <= visibleRows) return;
        int trackH = panelH - 6;
        int thumbH = Math.max(8, trackH * visibleRows / totalRows);
        int maxScroll = Math.max(1, totalRows - visibleRows);
        int thumbY = panelY + 3 + (int) ((double) (trackH - thumbH) * scrollRows / maxScroll);
        context.fill(x, thumbY, x + 2, thumbY + thumbH, 0x66C9B6E4);
    }

    /** 全部方块：只要"有物品形态"的方块（能显示图标，也才谈得上被破坏后捡起），并按 ID 排序。 */
    private static List<Entry> allEntries() {
        if (allEntries == null) {
            List<Entry> list = new ArrayList<>();
            for (Block block : BuiltInRegistries.BLOCK) {
                Item item = block.asItem();
                if (item == Items.AIR) continue;
                ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
                ItemStack stack = new ItemStack(item);
                String name = stack.getHoverName().getString();
                list.add(new Entry(id, stack, id.toString(), name, (name + " " + id).toLowerCase()));
            }
            list.sort(Comparator.comparing(Entry::idText));
            allEntries = List.copyOf(list);
        }
        return allEntries;
    }

    /** 黑名单里的 ID → 展示条目；极端情况（ID 已不存在/没有物品）退化为纯文字行。 */
    private static Entry entryForId(String idText) {
        ResourceLocation id = ResourceLocation.tryParse(idText);
        if (id != null && BuiltInRegistries.BLOCK.containsKey(id)) {
            Item item = BuiltInRegistries.BLOCK.getValue(id).asItem();
            if (item != Items.AIR) {
                ItemStack stack = new ItemStack(item);
                return new Entry(id, stack, idText, stack.getHoverName().getString(), "");
            }
        }
        return new Entry(id, ItemStack.EMPTY, idText, idText, "");
    }

    /** 搜索：名称/ID 模糊匹配；名称开头命中排最前，其次名称包含，最后 ID 包含。 */
    private void rebuildResults() {
        String q = search == null ? "" : search.getValue().trim().toLowerCase();
        lastQuery = q;
        List<Entry> all = allEntries();
        if (q.isEmpty()) {
            results = all;
            resultsTruncated = false;
        } else {
            List<Entry> byNameStart = new ArrayList<>();
            List<Entry> byName = new ArrayList<>();
            List<Entry> byId = new ArrayList<>();
            for (Entry e : all) {
                String name = e.displayName().toLowerCase();
                if (name.startsWith(q)) byNameStart.add(e);
                else if (name.contains(q)) byName.add(e);
                else if (e.searchKey().contains(q)) byId.add(e);
            }
            int total = byNameStart.size() + byName.size() + byId.size();
            resultsTruncated = total > MAX_FILTERED_RESULTS;
            List<Entry> out = new ArrayList<>(Math.min(total, MAX_FILTERED_RESULTS));
            for (List<Entry> part : List.of(byNameStart, byName, byId)) {
                for (Entry e : part) {
                    if (out.size() >= MAX_FILTERED_RESULTS) break;
                    out.add(e);
                }
            }
            results = out;
        }
        clampScrolls();
    }

    private void clampScrolls() {
        leftScrollRows = Mth.clamp(leftScrollRows, 0, maxLeftScroll());
        rightScrollRows = Mth.clamp(rightScrollRows, 0, maxRightScroll());
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) return true;
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) return false;
        layout();
        // 左栏网格：点图标 = 未加入则加入，已加入则移出
        if (mouseX >= lGridX && mouseY >= lGridY
            && mouseX < lGridX + leftCols * PITCH && mouseY < lGridY + leftRows * PITCH) {
            int c = (int) ((mouseX - lGridX) / PITCH);
            int r = (int) ((mouseY - lGridY) / PITCH);
            if (c >= 0 && c < leftCols && r >= 0 && r < leftRows) {
                int idx = (leftScrollRows + r) * leftCols + c;
                if (idx >= 0 && idx < results.size()) {
                    Entry e = results.get(idx);
                    if (shownIds.contains(e.idText())) {
                        GeneratedModClient.requestBlacklistRemove(e.idText());
                        playClick(0.8F, 0.7F);
                    } else {
                        GeneratedModClient.requestBlacklistAdd(e.idText());
                        playClick(0.8F, 1.05F);
                    }
                    return true;
                }
            }
        }
        // 右栏槽位：点有方块的槽 = 移出黑名单
        if (mouseX >= rGridX && mouseY >= rGridY
            && mouseX < rGridX + rightCols * PITCH && mouseY < rGridY + rightRows * PITCH) {
            int c = (int) ((mouseX - rGridX) / PITCH);
            int r = (int) ((mouseY - rGridY) / PITCH);
            if (c >= 0 && c < rightCols && r >= 0 && r < rightRows) {
                int idx = (rightScrollRows + r) * rightCols + c;
                if (idx >= 0 && idx < shownEntries.size()) {
                    GeneratedModClient.requestBlacklistRemove(shownEntries.get(idx).idText());
                    playClick(0.8F, 0.7F);
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        layout();
        boolean inLeft = mouseX >= leftX && mouseX <= leftX + leftW && mouseY >= panelY && mouseY <= panelY + panelH;
        boolean inRight = mouseX >= rightX && mouseX <= rightX + rightW && mouseY >= panelY && mouseY <= panelY + panelH;
        if (inLeft || inRight) {
            int step = (int) Math.round(verticalAmount);
            if (inLeft) leftScrollRows -= step;
            else rightScrollRows -= step;
            clampScrolls();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if ((keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER)
            && search != null && search.isFocused()) {
            // 回车优先按"完整 ID 精确添加"，否则加当前网格第一个可见图标
            String q = search.getValue().trim().toLowerCase();
            if (!q.isEmpty()) {
                ResourceLocation id = ResourceLocation.tryParse(q);
                if (id != null && BuiltInRegistries.BLOCK.containsKey(id)) {
                    GeneratedModClient.requestBlacklistAdd(id.toString());
                    search.setValue("");
                    lastQuery = "\u0000";
                    playClick(0.8F, 1.05F);
                    return true;
                }
            }
            if (!results.isEmpty()) {
                Entry top = results.get(Math.min(leftScrollRows * leftCols, results.size() - 1));
                if (!shownIds.contains(top.idText())) {
                    GeneratedModClient.requestBlacklistAdd(top.idText());
                    playClick(0.8F, 1.05F);
                }
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void playClick(float pitch, float volume) {
        Minecraft.getInstance().getSoundManager()
            .play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), pitch, volume));
    }
}
