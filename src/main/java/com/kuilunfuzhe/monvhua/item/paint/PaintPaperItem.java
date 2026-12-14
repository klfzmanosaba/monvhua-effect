package com.kuilunfuzhe.monvhua.item.paint;

import com.kuilunfuzhe.monvhua.features.paint.PaintOverlayFeature;
import com.kuilunfuzhe.monvhua.features.paint.PaintOverlayStore;
import com.kuilunfuzhe.monvhua.features.paint.PaintPaperStore;
import com.kuilunfuzhe.monvhua.features.paint.PaintSurface;
import com.kuilunfuzhe.monvhua.item.modblock.ModBlocks;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

public class PaintPaperItem extends Item {
    private static final String DATA_ID = "paint_paper_id";
    private static final String DATA_SIZE = "paint_paper_size";
    private static final String DATA_IMPORTED_IMAGE = "paint_paper_imported_image";

    public PaintPaperItem(Properties settings) {
        super(settings);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level rawWorld = context.getLevel();
        if (!(rawWorld instanceof ServerLevel world) || !(context.getPlayer() instanceof ServerPlayer player)) {
            return InteractionResult.SUCCESS;
        }

        ItemStack stack = context.getItemInHand();
        UUID existingId = getPaperId(stack);
        if (existingId != null && isImportedImage(stack)) {
            return InteractionResult.SUCCESS;
        }
        // Temporarily disable paint paper rubbing save/paste on block use.
        // if (existingId != null && !player.isSneaking()) {
        //     paste(world, player, stack, existingId, context.getBlockPos(), context.getSide());
        //     return ActionResult.SUCCESS;
        // }
        // save(world, player, stack, context.getBlockPos(), context.getSide());
        return InteractionResult.SUCCESS;
    }

    public static int getStoredSize(ItemStack stack) {
        CompoundTag data = getData(stack);
        return data == null ? 0 : data.getIntOr(DATA_SIZE, 0);
    }

    public static boolean hasSavedGraffiti(ItemStack stack) {
        return getPaperId(stack) != null;
    }

    public static boolean isImportedImage(ItemStack stack) {
        CompoundTag data = getData(stack);
        return data != null && data.getBooleanOr(DATA_IMPORTED_IMAGE, false);
    }

    public static UUID getImportedImageId(ItemStack stack) {
        return isImportedImage(stack) ? getPaperId(stack) : null;
    }

    public static ItemStack createImportedImagePaper(ServerLevel world, String displayName, int width, int height, int[] pixels) {
        UUID id = UUID.randomUUID();
        PaintPaperStore.get(world).putImportedImage(new PaintPaperStore.ImportedImage(id, displayName, width, height, pixels));
        ItemStack stack = new ItemStack(PaintItems.PAINT_PAPER);
        writeImportedImageData(stack, id, width, height);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(displayName));
        return stack;
    }

    public static ItemStack createSavedPaper(ServerLevel world, String displayName, int size, List<PaintPaperStore.Cell> cells) {
        UUID id = UUID.randomUUID();
        PaintPaperStore.get(world).put(new PaintPaperStore.PaperData(
                id,
                size,
                cells
        ));
        ItemStack stack = new ItemStack(PaintItems.PAINT_PAPER);
        writePaperData(stack, id, size);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(displayName));
        return stack;
    }

    public static void useFromEditor(ServerLevel world, ServerPlayer player, ItemStack stack, BlockPos origin, Direction face, boolean save) {
        UUID existingId = getPaperId(stack);
        if (!save && existingId != null) {
            paste(world, player, stack, existingId, origin, face);
            return;
        }
        save(world, player, stack, origin, face);
    }

    private static void save(ServerLevel world, ServerPlayer player, ItemStack stack, BlockPos origin, Direction face) {
        int size = PaintOverlayFeature.getPaperSize(player);
        UUID id = getPaperId(stack);
        if (id == null) {
            id = UUID.randomUUID();
        }

        PaintOverlayStore overlayStore = PaintOverlayStore.get(world);
        List<PaintPaperStore.Cell> cells = new ArrayList<>();
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                int[] pixels = overlayStore.getPixels(areaPos(origin, face, x, y), face);
                if (hasPixels(pixels)) {
                    cells.add(new PaintPaperStore.Cell(x, y, pixels));
                }
            }
        }

        if (cells.isEmpty()) {
            player.displayClientMessage(Component.literal("画纸: 当前区域没有可保存的涂鸦"), true);
            return;
        }

        PaintPaperStore.get(world).put(new PaintPaperStore.PaperData(id, size, cells));
        writePaperData(stack, id, size);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("画纸 " + size + "x" + size));
        player.displayClientMessage(Component.literal("画纸: 已保存 " + size + "x" + size), true);
    }

    private static void paste(ServerLevel world, ServerPlayer player, ItemStack stack, UUID id, BlockPos origin, Direction face) {
        PaintPaperStore.PaperData data = PaintPaperStore.get(world).get(id);
        if (data == null) {
            player.displayClientMessage(Component.literal("画纸: 保存数据不存在，请潜行右键重新保存"), true);
            return;
        }

        int changed = 0;
        for (PaintPaperStore.Cell cell : data.cells()) {
            BlockPos target = areaPos(origin, face, cell.x(), cell.y());
            if (world.isEmptyBlock(target)) {
                continue;
            }
            if (PaintOverlayFeature.setFacePixels(world, target, face, cell.pixels())) {
                changed++;
            }
        }

        writePaperData(stack, id, data.size());
        player.displayClientMessage(Component.literal(changed == 0 ? "画纸: 没有可释放的目标平面" : "画纸: 已释放 " + data.size() + "x" + data.size()), true);
    }

    private static BlockPos areaPos(BlockPos origin, Direction face, int x, int y) {
        return PaintSurface.blockAt(origin, face, x, y);
    }

    private static UUID getPaperId(ItemStack stack) {
        CompoundTag data = getData(stack);
        if (data == null) {
            return null;
        }
        String id = data.getStringOr(DATA_ID, "");
        if (id.isEmpty()) {
            return null;
        }
        try {
            return UUID.fromString(id);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private static CompoundTag getData(ItemStack stack) {
        CustomData component = stack.get(DataComponents.CUSTOM_DATA);
        return component == null ? null : component.copyTag();
    }

    private static void writePaperData(ItemStack stack, UUID id, int size) {
        CompoundTag data = getData(stack);
        if (data == null) {
            data = new CompoundTag();
        }
        data.putString(DATA_ID, id.toString());
        data.putInt(DATA_SIZE, size);
        data.remove(DATA_IMPORTED_IMAGE);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
    }

    public static BlockPos areaPositionForImport(BlockPos origin, Direction face, int x, int y) {
        return areaPos(origin, face, x, y);
    }

    /** Applies an imported image with nearest-neighbor scaling to a target microcell rectangle. */
    public static boolean placeImportedImage(ServerLevel world, ServerPlayer player, PaintPaperStore.ImportedImage image,
                                             BlockPos origin, Direction face, int anchorMicroX, int anchorMicroY,
                                             int targetWidth, int targetHeight, int rotation) {
        if (image == null || !image.isUsable()) {
            return false;
        }
        rotation = Math.floorMod(rotation, 4);
        int rotatedWidth = (rotation & 1) == 0 ? image.width() : image.height();
        int rotatedHeight = (rotation & 1) == 0 ? image.height() : image.width();
        targetWidth = Mth.clamp(targetWidth, 1, rotatedWidth);
        targetHeight = Mth.clamp(targetHeight, 1, rotatedHeight);
        java.util.Map<PaintOverlayStore.FaceKey, int[]> changedFaces = new java.util.LinkedHashMap<>();
        int[] source = image.pixels();
        for (int imageY = 0; imageY < targetHeight; imageY++) {
            int rotatedY = targetHeight == rotatedHeight ? imageY : (int) ((long) imageY * rotatedHeight / targetHeight);
            for (int imageX = 0; imageX < targetWidth; imageX++) {
                int rotatedX = targetWidth == rotatedWidth ? imageX : (int) ((long) imageX * rotatedWidth / targetWidth);
                int sourceX;
                int sourceY;
                switch (rotation) {
                    case 1 -> {
                        sourceX = rotatedY;
                        sourceY = image.height() - 1 - rotatedX;
                    }
                    case 2 -> {
                        sourceX = image.width() - 1 - rotatedX;
                        sourceY = image.height() - 1 - rotatedY;
                    }
                    case 3 -> {
                        sourceX = image.width() - 1 - rotatedY;
                        sourceY = rotatedX;
                    }
                    default -> {
                        sourceX = rotatedX;
                        sourceY = rotatedY;
                    }
                }
                int color = source[sourceY * image.width() + sourceX];
                if ((color >>> 24) == 0) {
                    continue;
                }
                int globalX = anchorMicroX + imageX;
                int globalY = anchorMicroY + imageY;
                int blockX = Math.floorDiv(globalX, PaintOverlayStore.SIZE);
                int blockY = Math.floorDiv(globalY, PaintOverlayStore.SIZE);
                BlockPos target = areaPos(origin, face, blockX, blockY);
                if (world.isEmptyBlock(target)
                        || world.getBlockState(target).getBlock() == ModBlocks.DRAWING_BOARD
                        || world.getBlockState(target).getBlock() == PaintItems.PAINT_BUCKET_BLOCK
                        || !PaintOverlayFeature.canPlacePaint(world, target)) {
                    player.displayClientMessage(Component.literal("画纸: 目标平面不连续或不可绘制"), true);
                    return false;
                }
                PaintOverlayStore.FaceKey key = new PaintOverlayStore.FaceKey(target, face);
                int[] pixels = changedFaces.computeIfAbsent(key,
                        ignored -> PaintOverlayStore.get(world).getPixels(target, face));
                int localX = Math.floorMod(globalX, PaintOverlayStore.SIZE);
                int localY = Math.floorMod(globalY, PaintOverlayStore.SIZE);
                pixels[localY * PaintOverlayStore.SIZE + localX] = color;
            }
        }
        int changed = 0;
        for (java.util.Map.Entry<PaintOverlayStore.FaceKey, int[]> entry : changedFaces.entrySet()) {
            PaintOverlayStore.FaceKey key = entry.getKey();
            if (PaintOverlayFeature.setFacePixels(world, key.pos(), key.face(), entry.getValue())) {
                changed++;
            }
        }
        if (changed > 0) {
            player.displayClientMessage(Component.literal("画纸: 已按原图尺寸放置 " + image.width() + "x" + image.height()), true);
        }
        return changed > 0;
    }

    private static void writeImportedImageData(ItemStack stack, UUID id, int width, int height) {
        CompoundTag data = getData(stack);
        if (data == null) {
            data = new CompoundTag();
        }
        data.putString(DATA_ID, id.toString());
        data.putBoolean(DATA_IMPORTED_IMAGE, true);
        data.putInt("paint_paper_image_width", width);
        data.putInt("paint_paper_image_height", height);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
    }

    private static boolean hasPixels(int[] pixels) {
        for (int pixel : pixels) {
            if (pixel != 0) {
                return true;
            }
        }
        return false;
    }
}
