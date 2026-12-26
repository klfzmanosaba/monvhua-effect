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

import cn.blockforge.generated.modc6a83298.client.FloatClientState;
import cn.blockforge.generated.modc6a83298.client.GuardClientState;
import cn.blockforge.generated.modc6a83298.client.LiquidClientState;
import cn.blockforge.generated.modc6a83298.client.PerceptionClientState;
import cn.blockforge.generated.modc6a83298.client.VisionClientState;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.glfw.GLFW;

public final class AbilityWheelScreen extends Screen {
    public static final int MODE_HEAL = 0;
    public static final int MODE_POWER = 1;
    public static final int MODE_APOCALYPSE = 2;
    public static final int MODE_OVERLOAD = 3;
    public static final int MODE_PERCEPTION = 4;
    public static final int MODE_ADMIN = 5;
    public static final int MODE_VISION = 6;
    public static final int MODE_GUARD = 7;
    public static final int MODE_FLOAT = 8;
    public static final int MODE_LIQUID = 9;
    public static final int MODE_ADMIN2 = 10;

    private static final ResourceLocation WHEEL_TEXTURE = ResourceLocation.fromNamespaceAndPath(GeneratedMod.MOD_ID, "textures/gui/healing_wheel.png");
    private static final String[] HEAL_ABILITY_NAMES = {"", "自愈", "治疗", "修复", "不死魔女", "灵魂疗愈"};
    private static final String[] POWER_ABILITY_NAMES = {"", "怪力", "破门而入！", "投掷", "丟人"};
    private static final String[] APO_ABILITY_NAMES = {"", "魔女因子", "魔女杀手"};
    private static final String[] OVERLOAD_ABILITY_NAMES = {"", "超加速"};
    private static final String[] PERCEPTION_ABILITY_NAMES = {"", "模糊感知", "魔女之息"};
    private static final String[] ADMIN_ABILITY_NAMES = {"", "茈", "物资透"};
    private static final String[] ADMIN2_ABILITY_NAMES = {"", "血色天"};
    private static final String[] VISION_ABILITY_NAMES = {"", "遗痕", "寻迹", "过往之影"};
    private static final String[] GUARD_ABILITY_NAMES = {"", "残骸之力", "追猎", "极速追杀", "监管"};
    private static final String[] FLOAT_ABILITY_NAMES = {"", "漂浮", "未定", "未定", "寻空蜡翼", "回归大地"};
    private static final String[] LIQUID_ABILITY_NAMES = {"", "储液", "浸染", "避水术", "剥离", "落笔成画"};
    /** 贴图本身已经是 224x224 的圆盘，1:1 绘制才不会只取到左上角。 */
    private static final int WHEEL_SIZE = 224;
    /** 轮盘贴图固定五等分：不管当前魔法有几个能力，槽位都落在自己对应的扇区里。 */
    private static final int WHEEL_SECTORS = 5;
    private static final int SLOT_SIZE = 44;
    private static final double SLOT_RADIUS = 62.0;
    private static final double INNER_RADIUS = 26.0;
    private static final double OUTER_RADIUS = 110.0;
    private static final double CURSOR_RADIUS = 122.0;

    /** 0 治愈（绿）/ 1 怪力（紫）/ 2 灭世魔女（血红）/ 3 过载（琥珀）/ 4 感知（青蓝）/ 5 管理员魔法一（蓝）/ 6 幻视（黑灰）/ 7 看守（黄铜）/ 8 漂浮（天蓝）/ 9 液体操控（青碧）/ 10 管理员魔法二（蓝）。 */
    private final int mode;
    private final String[] names;
    private final int slotCount;

    private int hovered;
    private boolean selectionSent;

    public AbilityWheelScreen(int mode) {
        super(Component.translatable(switch (mode) {
            case MODE_POWER -> "screen.hiromagic.power_wheel";
            case MODE_APOCALYPSE -> "screen.hiromagic.apo_wheel";
            case MODE_OVERLOAD -> "screen.hiromagic.overload_wheel";
            case MODE_PERCEPTION -> "screen.hiromagic.perception_wheel";
            case MODE_ADMIN -> "screen.hiromagic.admin_wheel";
            case MODE_ADMIN2 -> "screen.hiromagic.admin2_wheel";
            case MODE_VISION -> "screen.hiromagic.vision_wheel";
            case MODE_GUARD -> "screen.hiromagic.guard_wheel";
            case MODE_FLOAT -> "screen.hiromagic.float_wheel";
            case MODE_LIQUID -> "screen.hiromagic.liquid_wheel";
            default -> "screen.hiromagic.wheel";
        }));
        this.mode = mode;
        this.names = switch (mode) {
            case MODE_POWER -> POWER_ABILITY_NAMES;
            case MODE_APOCALYPSE -> APO_ABILITY_NAMES;
            case MODE_OVERLOAD -> OVERLOAD_ABILITY_NAMES;
            case MODE_PERCEPTION -> PERCEPTION_ABILITY_NAMES;
            case MODE_ADMIN -> ADMIN_ABILITY_NAMES;
            case MODE_ADMIN2 -> ADMIN2_ABILITY_NAMES;
            case MODE_VISION -> VISION_ABILITY_NAMES;
            case MODE_GUARD -> GUARD_ABILITY_NAMES;
            case MODE_FLOAT -> FLOAT_ABILITY_NAMES;
            case MODE_LIQUID -> LIQUID_ABILITY_NAMES;
            default -> HEAL_ABILITY_NAMES;
        };
        this.slotCount = switch (mode) {
            case MODE_APOCALYPSE -> 2;
            case MODE_OVERLOAD, MODE_ADMIN2 -> 1;
            case MODE_PERCEPTION, MODE_ADMIN -> 2;
            case MODE_VISION -> 3;
            case MODE_POWER, MODE_GUARD -> 4;
            default -> 5;
        };
    }

    /** 九套配色按模式取值：heal = 治愈绿，power = 怪力紫，apo = 灭世血红，overload = 过载琥珀，perception = 感知青蓝，admin = 管理员蓝，vision = 幻视黑灰，guard = 看守黄铜，float = 漂浮天蓝。 */
    private int color(int healColor, int powerColor, int apoColor, int overloadColor, int perceptionColor,
                      int adminColor, int visionColor, int guardColor, int floatColor, int liquidColor) {
        return switch (mode) {
            case MODE_POWER -> powerColor;
            case MODE_APOCALYPSE -> apoColor;
            case MODE_OVERLOAD -> overloadColor;
            case MODE_PERCEPTION -> perceptionColor;
            case MODE_ADMIN -> adminColor;
            // 管理员魔法二与魔法一同族，共用蓝色系
            case MODE_ADMIN2 -> adminColor;
            case MODE_VISION -> visionColor;
            case MODE_GUARD -> guardColor;
            case MODE_FLOAT -> floatColor;
            case MODE_LIQUID -> liquidColor;
            default -> healColor;
        };
    }

    @Override
    protected void init() {
        this.selectionSent = false;
        this.hovered = 0;
    }

    @Override
    public void tick() {
        super.tick();
        if (!GeneratedModClient.canOpenWheel(mode)) {
            onClose();
            return;
        }
        // 兜底：万一松开轮盘键的事件没送到（切窗口丢焦点、或轮盘键改绑到了鼠标键），这里也能正常收尾
        if (!GeneratedModClient.isWheelKeyPressed()) {
            finishSelection();
            onClose();
        }
    }

    @Override
    public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
        updateHovered(mouseX, mouseY);
        int centerX = this.width / 2;
        int centerY = this.height / 2;

        context.fillGradient(0, 0, this.width, this.height, 0x50000000, 0x50000000);
        // 贴图与绘制尺寸一致，整张图都会被画出来
        context.blit(RenderPipelines.GUI_TEXTURED, WHEEL_TEXTURE,
            centerX - WHEEL_SIZE / 2, centerY - WHEEL_SIZE / 2,
            0.0F, 0.0F, WHEEL_SIZE, WHEEL_SIZE, WHEEL_SIZE, WHEEL_SIZE);

        for (int ability = 1; ability <= slotCount; ability++) {
            // 角度按五等分扇区算（正上方是第 1 扇区），槽位框才会正好压在贴图的分隔上，
            // 而不是浮在分隔线之间（感知 2 个能力、管理员 1 个能力也各占自己的扇区）
            double angle = (ability - 1) * Math.PI * 2.0 / WHEEL_SECTORS;
            int slotX = centerX + (int) Math.round(Math.sin(angle) * SLOT_RADIUS) - SLOT_SIZE / 2;
            int slotY = centerY - (int) Math.round(Math.cos(angle) * SLOT_RADIUS) - SLOT_SIZE / 2;
            boolean unlocked = isUnlocked(ability);
            boolean highlight = ability == hovered && unlocked;
            // 开关技能（治愈一/四、怪力一、管理员二、感知的两个能力）正在运行时，槽位带一层光晕底色
            boolean running = unlocked && isActive(ability);
            int background = !unlocked ? 0x66404040 : highlight
                ? color(0x884ACB72, 0x887E57C2, 0x88C25757, 0x88C27E2A, 0x882A8FC2, 0x882A6FC2, 0x884A4A4A, 0x88C2A157, 0x882A66C2, 0x882A6F72)
                : running ? color(0x881B3A25, 0x882A1B3A, 0x883A1B1B, 0x883A2A14, 0x88142A3A, 0x8814243A, 0x882E2E2E, 0x883A3218, 0x88143048, 0x8812343A) : 0x66101914;
            int border = !unlocked ? 0x554D4D4D : highlight
                ? color(0xFFB6FFBF, 0xFFD9C4FF, 0xFFFF9B9B, 0xFFFFD9A0, 0xFF9BE5FF, 0xFFA8D4FF, 0xFFEDEDED, 0xFFF5E5B6, 0xFFC4E8FF, 0xFFC0F0F4)
                : running ? color(0xFF71E59B, 0xFFC39BFF, 0xFFFF8A8A, 0xFFFFB45C, 0xFF5CC8FF, 0xFF5C9BFF, 0xFFC8C8C8, 0xFFE5C46A, 0xFF8AD8FF, 0xFF72DCE4) : 0x55486B55;
            context.fill(slotX, slotY, slotX + SLOT_SIZE, slotY + SLOT_SIZE, background);
            drawSlotBorder(context, slotX, slotY, SLOT_SIZE, border);
            if (running) {
                drawSlotBorder(context, slotX - 1, slotY - 1, SLOT_SIZE + 2,
                    color(0x4471E59B, 0x44C39BFF, 0x44FF8A8A, 0x44FFB45C, 0x445CC8FF, 0x445C9BFF, 0x44C8C8C8, 0x44E5C46A, 0x448AD8FF, 0x4472DCE4));
            }
            context.drawCenteredString(this.font, Component.literal(names[ability]),
                slotX + SLOT_SIZE / 2, slotY + (names[ability].length() > 3 ? 4 : 10),
                !unlocked ? 0xFF777777 : highlight ? 0xFFFFFFFF
                    : color(0xFFE5F7E8, 0xFFEFE5FF, 0xFFFFE5E5, 0xFFFFF0DC, 0xFFE0F5FF, 0xFFE0EEFF, 0xFFE8E8E8, 0xFFF5EFDC, 0xFFE8F4FF, 0xFFE6FAFB));
            context.drawCenteredString(this.font, running ? "开启" : String.valueOf(ability),
                slotX + SLOT_SIZE / 2, slotY + (names[ability].length() > 3 ? 26 : 24),
                !unlocked ? 0xFF666666 : running
                    ? color(0xFF71E59B, 0xFFC39BFF, 0xFFFF8A8A, 0xFFFFB45C, 0xFF5CC8FF, 0xFF9BC4FF, 0xFFDCDCDC, 0xFFE5D2A8, 0xFFB0DCFF, 0xFFA8ECF2)
                    : highlight ? color(0xFFB7FFBF, 0xFFD9C4FF, 0xFFFFC4C4, 0xFFFFE5C4, 0xFFC4EEFF, 0xFFC4E2FF, 0xFFF5F5F5, 0xFFF5EDC4, 0xFFDCF0FF, 0xFFD8F6FA)
                        : color(0xFF9BB8A4, 0xFFB8A4CC, 0xFFCC9B9B, 0xFFCCB89B, 0xFF9BC4D8, 0xFF94AACC, 0xFF9E9E9E, 0xFFB8A47A, 0xFF94B4CC, 0xFF8FC2C8));
        }

        if (hovered > 0) {
            double angle = (hovered - 1) * Math.PI * 2.0 / WHEEL_SECTORS;
            int cursorX = centerX + (int) Math.round(Math.sin(angle) * CURSOR_RADIUS);
            int cursorY = centerY - (int) Math.round(Math.cos(angle) * CURSOR_RADIUS);
            drawCursor(context, cursorX, cursorY,
                color(0xFFB6FFBF, 0xFFD9C4FF, 0xFFFF9B9B, 0xFFFFD9A0, 0xFF9BE5FF, 0xFFA8D4FF, 0xFFEDEDED, 0xFFF5E5B6, 0xFFC4E8FF, 0xFFC0F0F4));
        }
        context.drawCenteredString(this.font, Component.translatable("hud.hiromagic.release_to_select"),
            centerX, centerY - 5, color(0xFFE5F7E8, 0xFFEFE5FF, 0xFFFFE5E5, 0xFFFFF0DC, 0xFFE0F5FF, 0xFFE0EEFF, 0xFFE8E8E8, 0xFFF5EFDC, 0xFFE8F4FF, 0xFFE6FAFB));
        // 感知与漂浮的中心能量数值已按用户要求撤掉：条子/槽位够看，不再刷数字
        if (mode == MODE_VISION) {
            // 幻视各档能力的当前数值（服务端按 monvhua 分数算好下发），轮盘中心直接看得到
            context.drawCenteredString(this.font, Component.literal("幻视"),
                centerX, centerY + 8, 0xFFDCDCDC);
            String hint = switch (VisionClientState.selected()) {
                case 2 -> "寻迹：概率 " + VisionClientState.trackPercent() + "%"
                    + (VisionClientState.active2Seconds() > 0 ? " · 生效中 " + VisionClientState.active2Seconds() + "s"
                    : VisionClientState.cd2Seconds() > 0 ? " · 冷却 " + VisionClientState.cd2Seconds() + "s" : "");
                case 3 -> "过往之影：概率 " + VisionClientState.ghostPercent() + "% · 轨迹全显 1 分钟"
                    + (VisionClientState.active3Seconds() > 0 ? " · 生效中 " + VisionClientState.active3Seconds() + "s"
                    : VisionClientState.cd3Seconds() > 0 ? " · 冷却 " + VisionClientState.cd3Seconds() + "s"
                    : VisionClientState.ghostPercent() >= 100 ? " · 无冷却" : " · 结束后冷却 60s");
                default -> "遗痕：半径 " + VisionClientState.scanRadius() + " 格 · "
                    + VisionClientState.scanPercent() + "% · 查 " + VisionClientState.scanAgeMinutes()
                    + " 分钟内" + (VisionClientState.active1Seconds() > 0 ? " · 生效中 " + VisionClientState.active1Seconds() + "s"
                    : VisionClientState.cd1Seconds() > 0 ? " · 冷却 " + VisionClientState.cd1Seconds() + "s" : "");
            };
            context.drawCenteredString(this.font, Component.literal(hint),
                centerX, centerY + 19, 0xFFB8B8B8);
        }
        if (mode == MODE_GUARD) {
            // 看守中心提示：跟随当前选中的那一档，显示运行/冷却状态（黄铜色系）
            context.drawCenteredString(this.font, Component.literal("看守"),
                centerX, centerY + 8, 0xFFE5D2A8);
            String hint = switch (GuardClientState.selected()) {
                case 3 -> GuardClientState.activeSeconds(3) > 0 ? "极速追杀：进行中 " + GuardClientState.activeSeconds(3) + "s"
                    : GuardClientState.cooldownSeconds(3) > 0 ? "极速追杀：冷却 " + GuardClientState.cooldownSeconds(3) + "s"
                    : "极速追杀：10 秒速度 3，结束后 CD 20 秒";
                case 4 -> GuardClientState.activeSeconds(4) > 0 ? "监管：扫描中 " + GuardClientState.activeSeconds(4) + "s"
                    : GuardClientState.cooldownSeconds(4) > 0 ? "监管：冷却 " + GuardClientState.cooldownSeconds(4) + "s"
                    : "监管：3 秒标记附近玩家，结束后 CD 20 秒";
                case 2 -> GuardClientState.isActive(2) ? "追猎：开启中（速度 1）" : "追猎：魔法键开关（速度 1）";
                default -> GuardClientState.isActive(1) ? "残骸之力：开启中（力量 3）" : "残骸之力：魔法键开关（力量 3）";
            };
            boolean running = GuardClientState.isActive(GuardClientState.selected());
            context.drawCenteredString(this.font, Component.literal(hint),
                centerX, centerY + 19, running ? 0xFFE5D2A8 : 0xFFB8A47A);
        }
        if (mode == MODE_ADMIN) {
            // 管理员魔法一有两档能力：中心提示跟随当前选中的那一档（蓝色系配色）
            context.drawCenteredString(this.font, Component.literal("管理员魔法一"),
                centerX, centerY + 8, 0xFFA8D4FF);
            String hint = switch (GeneratedModClient.adminSelected()) {
                case 2 -> GeneratedModClient.isAdminEspOn() ? "物资透：开启中" : "物资透：释放魔法键开关";
                default -> GeneratedModClient.isAdminCharging() ? "蓄力中……松手发射" : "茈：空手长按释放魔法键蓄力";
            };
            boolean running = GeneratedModClient.adminSelected() == 2
                ? GeneratedModClient.isAdminEspOn() : GeneratedModClient.isAdminCharging();
            context.drawCenteredString(this.font, Component.literal(hint),
                centerX, centerY + 19, running ? 0xFF9BC4FF : 0xFF94AACC);
        }
        if (mode == MODE_APOCALYPSE) {
            // 灭世魔女中心提示（血红系）：血色天已迁走，两档新能力还在设计
            context.drawCenteredString(this.font, Component.literal("灭世魔女"),
                centerX, centerY + 8, 0xFFFF9B9B);
            String hint = switch (GeneratedModClient.apoSelected()) {
                case 2 -> "魔女杀手：功能设计中，敬请期待";
                default -> "魔女因子：功能设计中，敬请期待";
            };
            context.drawCenteredString(this.font, Component.literal(hint),
                centerX, centerY + 19, 0xFFCC9B9B);
        }
        if (mode == MODE_ADMIN2) {
            // 管理员魔法二中心提示（蓝色系）：血色天开关状态 + 冷却倒计时
            context.drawCenteredString(this.font, Component.literal("管理员魔法二"),
                centerX, centerY + 8, 0xFFA8D4FF);
            String hint = admin2Running()
                ? "血色天：开启中（天穹正在被污染）"
                : GeneratedModClient.admin2CooldownSeconds() > 0
                    ? "血色天：冷却 " + GeneratedModClient.admin2CooldownSeconds() + "s"
                    : "血色天：释放魔法键开关，10 秒染红整片天空";
            context.drawCenteredString(this.font, Component.literal(hint),
                centerX, centerY + 19, admin2Running() ? 0xFF9BC4FF : 0xFF94AACC);
        }
        if (mode == MODE_LIQUID) {
            // 液体操控中心：直接看两池充能（水蓝/血红），青碧色系；
            // 再跟一行"当前选中的档位怎么用"（点按耗 25；落笔成画要按住 1 秒蓄力）
            context.drawCenteredString(this.font, Component.literal("液体操控"),
                centerX, centerY + 8, 0xFFA8ECF2);
            String hint = "水 " + LiquidClientState.water() + " · 血 " + LiquidClientState.blood()
                + " / " + LiquidClientState.cap();
            String selHint = switch (LiquidClientState.selected()) {
                case 2 -> " · 浸染：点按，耗 25";
                case 5 -> " · 落笔成画：按住释放键 1 秒蓄力，耗 50（画灵存活占 50 上限，主人陨落即殉主）";
                default -> "";
            };
            context.drawCenteredString(this.font, Component.literal(hint + selHint),
                centerX, centerY + 19, 0xFF8FC2C8);
        }
        super.render(context, mouseX, mouseY, delta);
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        updateHovered(mouseX, mouseY);
        super.mouseMoved(mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        // 界面内用左键点选（原版右键不再被本模组做任何判定——旧版"轮盘里右键选中"
        // 需要配合全局右键轮询锁存来防止误触发开关，那套逻辑已整体删除）
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && hovered > 0) {
            if (!isUnlocked(hovered)) {
                GeneratedModClient.showLockedFeedback(net.minecraft.client.Minecraft.getInstance(), mode, hovered);
                return true;
            }
            select(hovered);
            selectionSent = true;
            onClose();
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (HiromagicKeyBindings.wheelMatches(keyCode, scanCode)) {
            // 关键：长按轮盘键时系统会不停地重复发送"按下"事件。
            // 这里把重复事件原样吞掉，等真正松开（keyReleased）再收尾。
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            GeneratedModClient.cancelWheel();
            onClose();
            return true;
        }
        if (keyCode >= GLFW.GLFW_KEY_1 && keyCode <= GLFW.GLFW_KEY_1 + slotCount - 1) {
            int ability = keyCode - GLFW.GLFW_KEY_0;
            if (!isUnlocked(ability)) {
                GeneratedModClient.showLockedFeedback(net.minecraft.client.Minecraft.getInstance(), mode, ability);
                return true;
            }
            select(ability);
            selectionSent = true;
            onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        if (HiromagicKeyBindings.wheelMatches(keyCode, scanCode)) {
            finishSelection();
            onClose();
            return true;
        }
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public void onClose() {
        super.onClose();
        GeneratedModClient.onWheelClosed();
    }

    private boolean admin2Running() {
        return GeneratedModClient.isAdmin2Active(1);
    }

    private boolean isUnlocked(int ability) {
        return switch (mode) {
            case MODE_POWER -> GeneratedModClient.isPowerAbilityUnlocked(ability);
            // 灭世魔女两档占位能力（魔女因子/魔女杀手）：有 GrandWitch 标签就能选中
            case MODE_APOCALYPSE -> ability >= 1 && ability <= 2;
            case MODE_OVERLOAD -> GeneratedModClient.isOverloadUnlocked(ability);
            case MODE_PERCEPTION -> GeneratedModClient.isPerceptionUnlocked(ability);
            case MODE_ADMIN -> GeneratedModClient.isAdminAbilityUnlocked(ability);
            // 管理员魔法二只有一档"血色天"：轮盘本身就有管理员闸门
            case MODE_ADMIN2 -> ability == 1;
            // 幻视三档都是"常态开启"：有 Vision 标签就能用，不设分数门槛
            case MODE_VISION -> ability >= 1 && ability <= 3;
            // 看守四档同样是常态开启：有 guard 标签就能用，不设分数门槛
            case MODE_GUARD -> ability >= 1 && ability <= 4;
            // 漂浮五格：一"漂浮"常开；二/三尚未构思；四"寻空蜡翼"与五"回归大地"仅限 MonvhuaFull
            case MODE_FLOAT -> GeneratedModClient.isFloatAbilityUnlocked(ability);
            // 液体操控五格：一/二常开；三 monvhua≥10、四 ≥45、五 ≥60（服务端算好下发）
            case MODE_LIQUID -> GeneratedModClient.isLiquidAbilityUnlocked(ability);
            default -> GeneratedModClient.isAbilityUnlocked(ability);
        };
    }

    private boolean isActive(int ability) {
        return switch (mode) {
            case MODE_POWER -> GeneratedModClient.isPowerAbilityActive(ability);
            case MODE_APOCALYPSE -> GeneratedModClient.isApocalypseActive(ability);
            case MODE_OVERLOAD -> GeneratedModClient.isOverloadActive(ability);
            case MODE_PERCEPTION -> PerceptionClientState.isActive(ability);
            case MODE_ADMIN -> GeneratedModClient.isAdminAbilityActive(ability);
            case MODE_ADMIN2 -> GeneratedModClient.isAdmin2Active(ability);
            case MODE_VISION -> VisionClientState.active(ability);
            case MODE_GUARD -> GuardClientState.isActive(ability);
            case MODE_FLOAT -> FloatClientState.isActive(ability);
            case MODE_LIQUID -> LiquidClientState.isActive(ability);
            default -> GeneratedModClient.isAbilityActive(ability);
        };
    }

    private void select(int ability) {
        switch (mode) {
            case MODE_POWER -> GeneratedModClient.selectPowerAbility(ability);
            case MODE_APOCALYPSE -> GeneratedModClient.selectApocalypseAbility(ability);
            case MODE_OVERLOAD -> GeneratedModClient.selectOverloadAbility(ability);
            case MODE_PERCEPTION -> GeneratedModClient.selectPerceptionAbility(ability);
            case MODE_ADMIN -> GeneratedModClient.selectAdminAbility(ability);
            case MODE_ADMIN2 -> GeneratedModClient.selectAdmin2Ability(ability);
            case MODE_VISION -> GeneratedModClient.selectVisionAbility(ability);
            case MODE_GUARD -> GeneratedModClient.selectGuardAbility(ability);
            case MODE_FLOAT -> GeneratedModClient.selectFloatAbility(ability);
            case MODE_LIQUID -> GeneratedModClient.selectLiquidAbility(ability);
            default -> GeneratedModClient.selectAbility(ability);
        }
    }

    private void finishSelection() {
        if (!selectionSent && hovered > 0) {
            select(hovered);
        }
    }

    private void updateHovered(double mouseX, double mouseY) {
        double centerX = this.width / 2.0;
        double centerY = this.height / 2.0;
        double dx = mouseX - centerX;
        double dy = mouseY - centerY;
        double distance = Math.sqrt(dx * dx + dy * dy);
        if (distance < INNER_RADIUS || distance > OUTER_RADIUS) {
            hovered = 0;
            return;
        }
        double angle = Math.atan2(dx, -dy);
        if (angle < 0) angle += Math.PI * 2.0;
        // 按贴图的五等分扇区判断指向哪个槽：落在没有能力的空扇区（比如感知的第 4、5 格）不选中
        int sector = (int) Math.floor((angle + Math.PI / WHEEL_SECTORS) / (Math.PI * 2.0 / WHEEL_SECTORS))
            % WHEEL_SECTORS;
        hovered = sector < slotCount ? sector + 1 : 0;
    }

    private static void drawSlotBorder(GuiGraphics context, int x, int y, int size, int color) {
        context.fill(x, y, x + size, y + 1, color);
        context.fill(x, y + size - 1, x + size, y + size, color);
        context.fill(x, y, x + 1, y + size, color);
        context.fill(x + size - 1, y, x + size, y + size, color);
    }

    private static void drawCursor(GuiGraphics context, int x, int y, int color) {
        context.fill(x - 1, y - 9, x + 2, y + 10, color);
        context.fill(x - 9, y - 1, x + 10, y + 2, color);
        context.fill(x - 2, y - 2, x + 3, y + 3, 0xFFFFFFFF);
    }
}
