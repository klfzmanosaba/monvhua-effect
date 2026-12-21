package com.kuilunfuzhe.monvhua.features.forensics.cards;

import com.kuilunfuzhe.monvhua.MonvhuaMod;
import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;

/** Personal clue bag, using the artwork's 2560 × 1440 coordinate space. */
final class ClueCardPersonalScreen extends ClueFolioScreen {
    private static final int SLOTS = 10, ROWS = 5;
    private static final Box PHOTO = new Box(367, 240, 520, 520);
    private static final Box FILM = new Box(0, 1028, 2560, 412);
    private static final Sprite BOOK = new Sprite("book", 2560, 1440), FRAME = new Sprite("frame", 814, 857),
        STRIP = new Sprite("film", 2560, 412), HEADING = new Sprite("heading", 663, 196),
        PRESENT = new Sprite("present", 505, 120), PRESENT_HOT = new Sprite("present_hover", 505, 120),
        PRESENT_LABEL = new Sprite("present_label", 272, 200), TAB = new Sprite("tab", 357, 144),
        TAB_RED = new Sprite("tab_red", 357, 144), EVIDENCE = new Sprite("evidence", 108, 62),
        EVIDENCE_RED = new Sprite("evidence_red", 108, 62), PUBLIC = new Sprite("public", 108, 62),
        PUBLIC_RED = new Sprite("public_red", 108, 62), CRAFT = new Sprite("craft", 108, 62),
        CRAFT_RED = new Sprite("craft_red", 108, 62), CLOSE = new Sprite("close", 300, 238),
        CLOSE_HOT = new Sprite("close_hover", 300, 238), CLOSE_DOWN = new Sprite("close_down", 300, 238),
        LEFT = new Sprite("left", 110, 142), RIGHT = new Sprite("right", 110, 142);

    private record Box(int x, int y, int w, int h) {}
    private record Sprite(ResourceLocation id, int w, int h) {
        Sprite(String name, int w, int h) {
            this(ResourceLocation.fromNamespaceAndPath("monvhua", "textures/forensices_ui/" + name + ".png"), w, h);
        }
    }
    private record Preview(ClueCardPackets.Detail detail, ClueSnapshotTexture texture) {}

    private String selected, session;
    private int offset, page, requestDelay;
    private double scale, wheelRemainder;
    private List<ClueCardStore.Summary> cards = List.of();
    private final List<FormattedCharSequence> description = new ArrayList<>();
    private final Map<String, Long> pending = new HashMap<>();
    private final Map<String, Preview> previews = new HashMap<>();
    private Button presentButton, previousButton, nextButton;

    ClueCardPersonalScreen(String selected) {
        super("调查卷宗");
        this.selected = selected;
    }

    @Override protected void init() {
        scale = Math.min(width / 2560.0, height / 1440.0);
        fw = (int) Math.round(2560 * scale);
        fh = (int) Math.round(1440 * scale);
        fx = (width - fw) / 2;
        fy = (height - fh) / 2;
        reload();
        clearWidgets();
        addRenderableWidget(new ArtButton("关闭", new Box(2360, 0, 200, 166), 2260, 0,
            CLOSE, CLOSE_HOT, CLOSE_DOWN, this::onClose));
        presentButton = addRenderableWidget(new ArtButton("出示", new Box(365, 880, 505, 120), 365, 880,
            PRESENT, PRESENT_HOT, null, this::present));
        addTab("证物", 2181, 263, TAB_RED, EVIDENCE, EVIDENCE_RED, () -> {});
        addTab("公开 · 打开比较板", 2287, 403, TAB, PUBLIC, PUBLIC_RED, ClueCardClient::openBoard);
        addTab("制卡 · 打开制卡台", 2287, 543, TAB, CRAFT, CRAFT_RED,
            () -> minecraft.setScreen(new ClueCardWorkshopScreen(this, card() == null ? "" : selected, false)));
        previousButton = addRenderableWidget(new ArtButton("上一页", new Box(1883, 889, 110, 142), 1883, 889,
            LEFT, LEFT, null, () -> changePage(-1)));
        nextButton = addRenderableWidget(new ArtButton("下一页", new Box(2118, 889, 110, 142), 2118, 889,
            RIGHT, RIGHT, null, () -> changePage(1)));
        addRenderableWidget(new ClueExplanationScreen.HelpButton(x(65), y(48),
            () -> minecraft.setScreen(new ClueExplanationScreen(this))));
        syncButtons();
    }

    private void addTab(String name, int left, int top, Sprite base, Sprite label, Sprite hoverLabel, Runnable action) {
        int hitX = x(left + 12), hitY = y(top + 8);
        int hitWidth = x(Math.min(2560, left + base.w())) - hitX;
        int hitHeight = y(top + 124) - hitY;
        var tab = new Button(hitX, hitY, hitWidth, hitHeight, Component.literal(name),
            button -> action.run(), narration -> narration.get()) {
            @Override protected void renderWidget(GuiGraphics g, int mx, int my, float delta) {
                sprite(g, isHoveredOrFocused() ? TAB_RED : base, left, top);
                sprite(g, isHovered() ? hoverLabel : label, left + 92, top + 35);
            }
        };
        tab.setTooltip(Tooltip.create(tab.getMessage()));
        addRenderableWidget(tab);
    }

    void receive(ClueCardPackets.State ignored) { reload(); }

    private void reload() {
        var state = ClueCardClient.state;
        String newSession = state == null ? null : state.session();
        boolean changed = !Objects.equals(session, newSession);
        if (changed) {
            if (session != null) selected = "";
            session = newSession;
            page = offset = 0;
            wheelRemainder = 0;
            pending.clear();
            releasePreviews();
        }
        cards = state == null ? List.of() : state.cards().stream().filter(c -> c.owned() || c.collected()).toList();
        offset = Math.clamp(offset, 0, maxOffset());
        int index = -1;
        for (int i = 0; i < cards.size(); i++) if (cards.get(i).id().equals(selected)) { index = i; break; }
        if (index < 0 && !cards.isEmpty()) {
            selected = cards.get(offset).id();
            page = 0;
        } else if (changed && index >= SLOTS) {
            offset = index - SLOTS + 1;
        }
        pending.keySet().removeIf(ClueCardClient.DETAILS::containsKey);
        refreshDescription();
    }

    private ClueCardStore.Summary card() {
        for (var card : cards) if (card.id().equals(selected)) return card;
        return null;
    }

    private static String title(ClueCardStore.Summary card) {
        return (card.owned() && !card.published() ? "⌈私⌋" : "")
            + (card.fields().title().isEmpty() ? "未命名线索" : card.fields().title()) + (card.copy() ? "⌈副⌋" : "");
    }

    private void present() {
        var card = card();
        if (card == null) return;
        minecraft.setScreen(new ClueCardConfirmScreen(this, "出示线索", "确认出示", "出示后该版本将公开并定稿",
            "确认直接出示“" + title(card) + "”？", () -> ClueCardClient.request("publish", card.id())));
    }

    private void refreshDescription() {
        description.clear();
        var card = card();
        if (card != null) {
            int available = Math.max(1, x(2160) - x(1400));
            description.addAll(font.split(Component.literal(card.fields().event()), available));
            if (!card.fields().inference().isEmpty())
                description.addAll(font.split(Component.literal("补充判断：" + card.fields().inference()), available));
        }
        changePage(0);
    }
    private int rows() {
        // At large GUI scales use every other printed rule to keep glyphs from overlapping.
        return rowsStep() == 2 ? 3 : ROWS;
    }
    private int rowsStep() { return 75 * scale < font.lineHeight ? 2 : 1; }
    private int pages() { return Math.max(1, (description.size() + rows() - 1) / rows()); }
    private void changePage(int step) { page = Math.clamp(page + step, 0, pages() - 1); syncButtons(); }
    private void syncButtons() {
        if (presentButton != null) presentButton.active = card() != null;
        if (previousButton == null || nextButton == null) return;
        previousButton.visible = nextButton.visible = pages() > 1;
        previousButton.active = page > 0;
        nextButton.active = page + 1 < pages();
    }

    private int x(int px) { return fx + (int) Math.round(px * scale); }
    private int y(int py) { return fy + (int) Math.round(py * scale); }
    private int maxOffset() { return Math.max(0, cards.size() - SLOTS); }
    private static Box slot(int i) { return new Box(88 + i * 240, 1184, 228, 156); }
    private boolean inside(Box b, double mx, double my) {
        return mx >= x(b.x()) && mx < x(b.x() + b.w()) && my >= y(b.y()) && my < y(b.y() + b.h());
    }

    @Override public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
        double move = horizontal == 0 ? vertical : horizontal;
        if (move != 0 && inside(FILM, mx, my)) {
            wheelRemainder = Math.clamp(wheelRemainder + move, -SLOTS, SLOTS);
            int steps = (int) wheelRemainder;
            wheelRemainder -= steps;
            offset = Math.clamp(offset - steps, 0, maxOffset());
            return true;
        }
        return super.mouseScrolled(mx, my, horizontal, vertical);
    }

    @Override public boolean mouseClicked(double mx, double my, int button) {
        if (button == 1 && inside(PHOTO, mx, my)) {
            var detail = ClueCardClient.DETAILS.get(selected);
            if (hasImage(detail)) minecraft.setScreen(new ClueCardImageScreen(this, detail));
            return true;
        }
        if (button == 0) {
            for (int i = 0; i < SLOTS && offset + i < cards.size(); i++) {
                if (!inside(slot(i), mx, my)) continue;
                selected = cards.get(offset + i).id();
                page = 0;
                refreshDescription();
                return true;
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override public void tick() {
        super.tick();
        if (requestDelay > 0) { requestDelay--; return; }
        if (card() != null && requestDetail(selected)) return;
        for (int i = offset; i < Math.min(cards.size(), offset + SLOTS); i++)
            if (requestDetail(cards.get(i).id())) return;
    }

    private boolean requestDetail(String id) {
        if (ClueCardClient.DETAILS.containsKey(id)) return false;
        long now = net.minecraft.Util.getMillis();
        Long last = pending.get(id);
        if (last != null && now - last < 5000) return false;
        pending.put(id, now);
        requestDelay = 2;
        ClueCardClient.request("view", id);
        return true;
    }

    private static boolean hasImage(ClueCardPackets.Detail detail) {
        return detail != null && (!Objects.requireNonNullElse(detail.item(), "").isEmpty()
            || !Objects.requireNonNullElse(detail.body(), "").isEmpty()
            || !Objects.requireNonNullElse(detail.scene(), "").isEmpty()
            || detail.width() == 64 && detail.height() == 48 && detail.pixels() != null
                && detail.pixels().length == 3072 && Arrays.stream(detail.pixels()).anyMatch(p -> p != 0));
    }

    private void preparePreviews() {
        var visible = new LinkedHashSet<String>();
        if (card() != null) visible.add(selected);
        for (int i = offset; i < Math.min(cards.size(), offset + SLOTS); i++) visible.add(cards.get(i).id());
        previews.entrySet().removeIf(entry -> {
            if (visible.contains(entry.getKey()) && entry.getValue().detail() == ClueCardClient.DETAILS.get(entry.getKey())) return false;
            close(entry.getValue());
            return true;
        });
        for (String id : visible) {
            var detail = ClueCardClient.DETAILS.get(id);
            if (detail == null || previews.containsKey(id)) continue;
            ClueSnapshotTexture texture = null;
            try {
                if (hasImage(detail)) {
                    texture = new ClueSnapshotTexture();
                    texture.capture(detail);
                }
            } catch (RuntimeException error) {
                if (texture != null) texture.close();
                texture = null;
                MonvhuaMod.LOGGER.warn("Unable to prepare clue preview {}", id, error);
            }
            previews.put(id, new Preview(detail, texture));
            break;
        }
    }

    private static void close(Preview preview) {
        if (preview.texture() != null) preview.texture().close();
    }
    private void releasePreviews() { previews.values().forEach(ClueCardPersonalScreen::close); previews.clear(); }
    @Override public void removed() { releasePreviews(); }

    private void sprite(GuiGraphics g, Sprite image, int left, int top) {
        int right = Math.min(2560, left + image.w()), bottom = Math.min(1440, top + image.h());
        g.blit(RenderPipelines.GUI_TEXTURED, image.id(), x(left), y(top), 0, 0,
            x(right) - x(left), y(bottom) - y(top), right - left, bottom - top, image.w(), image.h());
    }

    private void drawPreview(GuiGraphics g, Box box, ClueCardStore.Summary card, boolean large) {
        int sx = x(box.x()), sy = y(box.y());
        int w = x(box.x() + box.w()) - sx, h = y(box.y() + box.h()) - sy;
        var preview = previews.get(card.id());
        if (preview != null && preview.texture() != null) {
            int iw = Math.min(w, h * 4 / 3), ih = iw * 3 / 4;
            if (iw > 0 && ih > 0) preview.texture().draw(g, sx + (w - iw) / 2, sy + (h - ih) / 2, iw, ih);
        } else {
            line(g, preview == null ? "加载中…" : large ? "无线索图片" : title(card),
                sx + 2, sy + (h - font.lineHeight) / 2, w - 4, 0xffded0ce);
        }
    }

    @Override public void render(GuiGraphics g, int mx, int my, float delta) {
        preparePreviews();
        g.fill(0, 0, width, height, 0xff171417);
        sprite(g, BOOK, 0, 0);
        sprite(g, FRAME, 223, 91);
        sprite(g, HEADING, 1332, 93);
        var card = card();
        if (card == null) {
            line(g, "暂无线索", x(1400), y(493), x(2160)-x(1400), INK);
        } else {
            drawPreview(g, PHOTO, card, true);
            line(g, title(card), x(1514), y(160), x(2240)-x(1514), 0xff51313a);
            boolean precise = card.preciseTime() != null && !card.preciseTime().isEmpty();
            int edge = x(precise ? 1760 : 2160);
            line(g, card.fields().time(), x(1400), y(310), edge-x(1400), INK);
            line(g, card.fields().place(), x(1400), Math.max(y(369), y(310)+font.lineHeight), edge-x(1400), INK);
            if (precise) {
                g.fill(x(1780), y(310), x(2153), y(422), 0xffbac1ae);
                line(g, card.preciseTime(), x(1800), y(366)-font.lineHeight/2, x(2133)-x(1800), 0xff435646);
            }
            for (int i = 0; i < rows() && page * rows() + i < description.size(); i++)
                g.drawString(font, description.get(page * rows() + i), x(1400),
                    y(547 + i * rowsStep() * 75)-font.lineHeight, INK, false);
            if (pages() > 1) g.drawCenteredString(font, (page+1) + " / " + pages(), x(2055), y(954), INK);
        }
        sprite(g, STRIP, FILM.x(), FILM.y());
        for (int i = 0; i < SLOTS && i + offset < cards.size(); i++) {
            var clue = cards.get(i + offset);
            Box box = slot(i);
            drawPreview(g, box, clue, false);
            boolean hit = inside(box, mx, my);
            if (clue.id().equals(selected) || hit)
                g.renderOutline(x(box.x()), y(box.y()), x(box.x()+box.w())-x(box.x()), y(box.y()+box.h())-y(box.y()),
                    clue.id().equals(selected) ? 0xffd7909c : 0xffcab7b7);
            if (hit) g.setTooltipForNextFrame(font, Component.literal(title(clue)), mx, my);
        }
        super.render(g, mx, my, delta);
        if (card != null && inside(PHOTO, mx, my) && hasImage(ClueCardClient.DETAILS.get(selected)))
            g.setTooltipForNextFrame(font, Component.literal("右键查看大图"), mx, my);
    }

    private final class ArtButton extends Button {
        private final Sprite normal, hot, down;
        private final int left, top;
        private final Runnable action;
        private boolean held;

        ArtButton(String label, Box hit, int left, int top, Sprite normal, Sprite hot, Sprite down, Runnable action) {
            super(x(hit.x()), y(hit.y()), x(hit.x()+hit.w())-x(hit.x()), y(hit.y()+hit.h())-y(hit.y()),
                Component.literal(label), button -> { if (down == null) action.run(); }, DEFAULT_NARRATION);
            this.normal = normal; this.hot = hot; this.down = down;
            this.left = left; this.top = top; this.action = action;
            setTooltip(Tooltip.create(getMessage()));
        }
        @Override public boolean mouseClicked(double mx, double my, int button) {
            if (down == null) return super.mouseClicked(mx, my, button);
            if (button != 0 || !isMouseOver(mx, my)) return false;
            held = true;
            return true;
        }
        @Override public boolean mouseReleased(double mx, double my, int button) {
            if (!held || button != 0) return super.mouseReleased(mx, my, button);
            held = false;
            if (isMouseOver(mx, my)) action.run();
            return true;
        }
        @Override public boolean keyPressed(int key, int scan, int modifiers) {
            boolean handled = super.keyPressed(key, scan, modifiers);
            if (handled && down != null) action.run();
            return handled;
        }
        @Override protected void renderWidget(GuiGraphics g, int mx, int my, float delta) {
            boolean highlight = active && isHoveredOrFocused();
            sprite(g, held && isHovered() ? down : highlight ? hot : normal, left, top);
            if (normal == PRESENT) sprite(g, PRESENT_LABEL, 450, 842);
            if (!active) g.fill(getX(), getY(), getX()+getWidth(), getY()+getHeight(), 0x25232020);
        }
    }
}
