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
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.Set;
import java.util.List;
import java.util.Map;

/** 已保存的道路模板：结构方块 + 语义角色 + 道路剖面 + 车道定义。 */
public record RoadTemplate(
        String name,
        StructureTemplate structure,
        Direction.Axis axis,
        ResourceLocation roadType,
        Map<ResourceLocation, Set<RoadBlockRole>> blockRoles,
        RoadProfile profile,
        List<LaneDefinition> lanes
) {
    public RoadTemplate {
        blockRoles = RoadBlockRoles.immutableCopy(blockRoles);
        profile = profile == null ? RoadProfile.defaults(widthOf(structure, axis)) : profile;
        lanes = lanes == null || lanes.isEmpty() ? LaneDefinition.defaults(profile) : List.copyOf(lanes);
    }

    /** 兼容旧调用；旧模板默认把模板内所有实心方块视为路面。 */
    public RoadTemplate(String name, StructureTemplate structure, Direction.Axis axis, ResourceLocation roadType) {
        this(name, structure, axis, roadType, Map.of(), null, null);
    }

    private static int widthOf(StructureTemplate structure, Direction.Axis axis) {
        Vec3i size = structure.getSize();
        return Math.max(1, axis == Direction.Axis.X ? size.getZ() : size.getX());
    }

    public int length() {
        Vec3i size = structure.getSize();
        return Math.max(1, axis == Direction.Axis.X ? size.getX() : size.getZ());
    }

    public int width() {
        return widthOf(structure, axis);
    }

    public int height() {
        return Math.max(1, structure.getSize().getY());
    }

    /** 路面语义方块相对道路中心线基准层的最低 Y 偏移。 */
    public int surfaceYOffset() {
        return blocks().stream()
                .filter(block -> block.hasRole(RoadBlockRole.ROAD_SURFACE))
                .mapToInt(LocalBlock::y)
                .min().orElse(0);
    }

    /** 模板中指定语义角色的最低 Y 层；未配置时回退到路面层。 */
    public int yOffsetForRole(RoadBlockRole role) {
        return blocks().stream().filter(block -> block.hasRole(role))
                .mapToInt(LocalBlock::y).min().orElse(surfaceYOffset());
    }

    /** 模板中所有非空气方块的最高 Y 层，用于路口清除原道路的标线/装饰层。 */
    public int maxBlockYOffset() {
        return blocks().stream().mapToInt(LocalBlock::y).max().orElse(surfaceYOffset());
    }

    public RoadTemplateSummary summary() {
        return new RoadTemplateSummary(name, axis, roadType, length(), width(), height(),
                blockRoles, profile, lanes);
    }

    public CompoundTag toNbt() {
        CompoundTag tag = new CompoundTag();
        tag.putString("name", name);
        tag.putString("axis", axis == Direction.Axis.X ? "x" : "z");
        tag.putString("road_type", roadType.toString());
        tag.put("structure", structure.save(new CompoundTag()));
        tag.put("profile", profile.toNbt());

        ListTag roles = new ListTag();
        for (Map.Entry<ResourceLocation, Set<RoadBlockRole>> entry : blockRoles.entrySet()) {
            for (RoadBlockRole assignedRole : entry.getValue()) {
                CompoundTag role = new CompoundTag();
                role.putString("block", entry.getKey().toString());
                role.putString("role", assignedRole.name());
                roles.add(role);
            }
        }
        tag.put("block_roles", roles);

        ListTag laneList = new ListTag();
        for (LaneDefinition lane : lanes) laneList.add(lane.toNbt());
        tag.put("lanes", laneList);
        return tag;
    }

    public static RoadTemplate fromNbt(String fallbackName, CompoundTag tag) {
        ResourceLocation type = ResourceLocation.tryParse(tag.getString("road_type"));
        StructureTemplate template = new StructureTemplate();
        CompoundTag structureTag = tag.getCompound("structure");
        if (!structureTag.isEmpty()) template.load(BuiltInRegistries.BLOCK.asLookup(), structureTag);
        Direction.Axis axis = "x".equals(tag.getString("axis")) ? Direction.Axis.X : Direction.Axis.Z;
        int width = widthOf(template, axis);

        Map<ResourceLocation, Set<RoadBlockRole>> roles = new LinkedHashMap<>();
        ListTag roleList = tag.getList("block_roles", Tag.TAG_COMPOUND);
        for (int i = 0; i < roleList.size(); i++) {
            CompoundTag role = roleList.getCompound(i);
            ResourceLocation block = ResourceLocation.tryParse(role.getString("block"));
            if (block != null) roles.computeIfAbsent(block, ignored -> EnumSet.noneOf(RoadBlockRole.class))
                    .add(RoadBlockRole.fromName(role.getString("role")));
        }

        RoadProfile profile = RoadProfile.fromNbt(tag.getCompound("profile"), width);
        List<LaneDefinition> lanes = new ArrayList<>();
        ListTag laneList = tag.getList("lanes", Tag.TAG_COMPOUND);
        for (int i = 0; i < laneList.size(); i++) lanes.add(LaneDefinition.fromNbt(laneList.getCompound(i)));
        return new RoadTemplate(
                tag.contains("name") ? tag.getString("name") : fallbackName,
                template,
                axis,
                type == null ? RoadTemplateSummary.DEFAULT_ROAD_TYPE : type,
                roles,
                profile,
                lanes
        );
    }

    /** 从结构 NBT 读取方块列表，并按用户配置的 block id 赋予语义。 */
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
            if (pos.size() < 3 || stateIndex < 0 || stateIndex >= palette.length) continue;
            BlockState state = palette[stateIndex];
            if (state == null || state.isAir() || state.is(Blocks.STRUCTURE_VOID)) continue;
            ResourceLocation blockId = BuiltInRegistries.BLOCK.getKey(state.getBlock());
            // 无分类的老模板保持兼容：模板内实心方块默认按路面处理。
            Set<RoadBlockRole> roles = blockRoles.isEmpty()
                    ? Set.of(RoadBlockRole.ROAD_SURFACE)
                    : blockRoles.getOrDefault(blockId, Set.of(RoadBlockRole.OTHER));
            result.add(new LocalBlock(pos.getInt(0), pos.getInt(1), pos.getInt(2), state, roles));
        }
        return result;
    }

    public record LocalBlock(int x, int y, int z, BlockState state, Set<RoadBlockRole> roles) {
        public LocalBlock {
            roles = roles == null || roles.isEmpty() ? Set.of(RoadBlockRole.OTHER)
                    : Collections.unmodifiableSet(EnumSet.copyOf(roles));
        }
        public LocalBlock(int x, int y, int z, BlockState state) {
            this(x, y, z, state, Set.of(RoadBlockRole.ROAD_SURFACE));
        }
        public boolean hasRole(RoadBlockRole role) { return roles.contains(role); }
        /** Compatibility convenience for callers that still need one display role. */
        public RoadBlockRole role() { return roles.iterator().next(); }
    }
}
