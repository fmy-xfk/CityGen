package cn.myfrank.citygen.items;

import cn.myfrank.citygen.CityGen;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

/**
 * 两个道路工具共用的物品配置（保存在物品 NBT 中）。
 */
public final class RoadToolConfig {
    private static final String KEY = "citygenRoadTool";
    private static final String TEMPLATE = "template";
    private static final String START = "start";
    private static final String START_YAW = "startYaw";

    public String templateName = "";
    public BlockPos start;
    public float startYaw;

    public boolean hasStart() {
        return start != null;
    }

    public static RoadToolConfig fromItem(ItemStack stack) {
        RoadToolConfig config = new RoadToolConfig();
        if (!stack.hasTag()) {
            return config;
        }
        CompoundTag root = stack.getTag();
        if (root == null || !root.contains(KEY, Tag.TAG_COMPOUND)) {
            return config;
        }
        config.fromNbt(root.getCompound(KEY));
        return config;
    }

    public void saveToItem(ItemStack stack) {
        stack.getOrCreateTag().put(KEY, toNbt());
    }

    public CompoundTag toNbt() {
        CompoundTag tag = new CompoundTag();
        tag.putString(TEMPLATE, templateName == null ? "" : templateName);
        if (start != null) {
            tag.putLong(START, start.asLong());
            tag.putFloat(START_YAW, startYaw);
        }
        return tag;
    }

    public void fromNbt(CompoundTag tag) {
        templateName = tag.getString(TEMPLATE);
        if (tag.contains(START, Tag.TAG_LONG)) {
            start = BlockPos.of(tag.getLong(START));
            startYaw = tag.getFloat(START_YAW);
        }
    }

    public void clearStart() {
        start = null;
        startYaw = 0.0f;
    }

    public static String describe(BlockPos pos) {
        return pos == null ? "-" : pos.toShortString();
    }

    @Override
    public String toString() {
        return "RoadToolConfig{template='" + templateName + "', start=" + describe(start) + "}";
    }

    public static void log(String message) {
        CityGen.LOGGER.info("[CityGen] {}", message);
    }
}
