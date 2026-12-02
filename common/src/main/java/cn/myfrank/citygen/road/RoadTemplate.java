package cn.myfrank.citygen.road;

import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

import java.util.ArrayList;
import java.util.List;

/**
 * 一份已保存的道路模板：结构模板本体 + 道路元数据。
 *
 * <p>模板在本地坐标系中以 ({@code 0,0,0}) 为最小角，沿 {@link #axis} 方向为道路前进方向。
 * 铺路时以模板长度为单位沿曲线切分并旋转放置。</p>
 */
public record RoadTemplate(
        String name,
        StructureTemplate structure,
        Direction.Axis axis,
        ResourceLocation roadType
) {
    public int length() {
        Vec3i size = structure.getSize();
        return Math.max(1, axis == Direction.Axis.X ? size.getX() : size.getZ());
    }

    public int width() {
        Vec3i size = structure.getSize();
        return Math.max(1, axis == Direction.Axis.X ? size.getZ() : size.getX());
    }

    public int height() {
        return Math.max(1, structure.getSize().getY());
    }

    public RoadTemplateSummary summary() {
        return new RoadTemplateSummary(name, axis, roadType, length(), width(), height());
    }

    public CompoundTag toNbt() {
        CompoundTag tag = new CompoundTag();
        tag.putString("name", name);
        tag.putString("axis", axis == Direction.Axis.X ? "x" : "z");
        tag.putString("road_type", roadType.toString());
        tag.put("structure", structure.save(new CompoundTag()));
        return tag;
    }

    public static RoadTemplate fromNbt(String fallbackName, CompoundTag tag) {
        ResourceLocation type = ResourceLocation.tryParse(tag.getString("road_type"));
        StructureTemplate template = new StructureTemplate();
        CompoundTag structureTag = tag.getCompound("structure");
        if (!structureTag.isEmpty()) {
            template.load(BuiltInRegistries.BLOCK.asLookup(), structureTag);
        }
        return new RoadTemplate(
                tag.contains("name") ? tag.getString("name") : fallbackName,
                template,
                "x".equals(tag.getString("axis")) ? Direction.Axis.X : Direction.Axis.Z,
                type == null ? RoadTemplateSummary.DEFAULT_ROAD_TYPE : type
        );
    }

    /**
     * 把结构模板拆成“本地坐标 + 方块状态”的列表。
     *
     * <p>{@link StructureTemplate} 的实现字段是私有的，这里直接读取它 {@link StructureTemplate#save}
     * 生成的 NBT（1.20.1 的 {@code size / palettes / blocks} 结构）。</p>
     */
    public List<LocalBlock> blocks() {
        CompoundTag saved = structure.save(new CompoundTag());
        ListTag palettes = saved.getList("palettes", Tag.TAG_LIST);
        ListTag paletteTag = palettes.isEmpty()
                ? saved.getList("palette", Tag.TAG_COMPOUND)
                : palettes.getList(0);

        BlockState[] palette = new BlockState[paletteTag.size()];
        for (int i = 0; i < paletteTag.size(); i++) {
            palette[i] = NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), paletteTag.getCompound(i));
        }

        List<LocalBlock> result = new ArrayList<>();
        ListTag blocks = saved.getList("blocks", Tag.TAG_COMPOUND);
        for (int i = 0; i < blocks.size(); i++) {
            CompoundTag blockTag = blocks.getCompound(i);
            ListTag pos = blockTag.getList("pos", Tag.TAG_INT);
            int stateIndex = blockTag.getInt("state");
            if (pos.size() < 3 || stateIndex < 0 || stateIndex >= palette.length) {
                continue;
            }
            BlockState state = palette[stateIndex];
            if (state == null || state.isAir() || state.is(Blocks.STRUCTURE_VOID)) {
                continue;
            }
            result.add(new LocalBlock(pos.getInt(0), pos.getInt(1), pos.getInt(2), state));
        }
        return result;
    }

    /** 模板中的一个方块：相对于模板最小角的本地坐标 + 方块状态。 */
    public record LocalBlock(int x, int y, int z, BlockState state) {
    }
}
