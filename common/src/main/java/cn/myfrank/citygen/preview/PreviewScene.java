package cn.myfrank.citygen.preview;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

/**
 * 一块区域在 GUI 中做三维预览所需的精简数据。
 *
 * <p>服务端在打开模板 GUI 时把选区抓成这个结构发给客户端；每个方块只记录局部坐标和
 * {@link Block#getId(BlockState)}，客户端再用 {@link Block#stateById(int)} 还原成方块状态，
 * 交给原版 {@link net.minecraft.client.renderer.block.BlockRenderDispatcher} 渲染，
 * 因此能保留材质、模型和正确的深度遮挡。</p>
 */
public record PreviewScene(int sizeX, int sizeY, int sizeZ, List<Block> blocks, boolean truncated) {
    public static final int MAX_BLOCKS = 8000;
    /** 超过这个体积就不做预览，避免在服务端遍历过大的区域。 */
    public static final long MAX_VOLUME = 262144L;

    public record Block(int x, int y, int z, int stateId) {
    }

    public static PreviewScene empty() {
        return new PreviewScene(0, 0, 0, List.of(), false);
    }

    public boolean isEmpty() {
        return blocks.isEmpty();
    }

    /**
     * 从服务端世界中抓取 {@code pos1} 和 {@code pos2} 围成的区域。
     *
     * <p>非空气方块超过 {@link #MAX_BLOCKS} 时截断，并在 GUI 里给出提示。</p>
     */
    public static PreviewScene capture(ServerLevel level, BlockPos pos1, BlockPos pos2) {
        if (pos1 == null || pos2 == null) {
            return empty();
        }
        int minX = Math.min(pos1.getX(), pos2.getX());
        int minY = Math.min(pos1.getY(), pos2.getY());
        int minZ = Math.min(pos1.getZ(), pos2.getZ());
        int maxX = Math.max(pos1.getX(), pos2.getX());
        int maxY = Math.max(pos1.getY(), pos2.getY());
        int maxZ = Math.max(pos1.getZ(), pos2.getZ());
        int sizeX = maxX - minX + 1;
        int sizeY = maxY - minY + 1;
        int sizeZ = maxZ - minZ + 1;
        if ((long) sizeX * sizeY * sizeZ > MAX_VOLUME) {
            return new PreviewScene(sizeX, sizeY, sizeZ, List.of(), true);
        }

        List<Block> blocks = new ArrayList<>();
        boolean truncated = false;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        outer:
        for (int y = 0; y < sizeY; y++) {
            for (int z = 0; z < sizeZ; z++) {
                for (int x = 0; x < sizeX; x++) {
                    cursor.set(minX + x, minY + y, minZ + z);
                    BlockState state = level.getBlockState(cursor);
                    if (state.isAir() || state.is(Blocks.STRUCTURE_VOID)) {
                        continue;
                    }
                    if (blocks.size() >= MAX_BLOCKS) {
                        truncated = true;
                        break outer;
                    }
                    blocks.add(new Block(x, y, z, net.minecraft.world.level.block.Block.getId(state)));
                }
            }
        }
        return new PreviewScene(sizeX, sizeY, sizeZ, blocks, truncated);
    }

    public CompoundTag toNbt() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("sx", sizeX);
        tag.putInt("sy", sizeY);
        tag.putInt("sz", sizeZ);
        tag.putBoolean("truncated", truncated);
        ListTag list = new ListTag();
        for (Block block : blocks) {
            CompoundTag entry = new CompoundTag();
            entry.putInt("x", block.x());
            entry.putInt("y", block.y());
            entry.putInt("z", block.z());
            entry.putInt("s", block.stateId());
            list.add(entry);
        }
        tag.put("blocks", list);
        return tag;
    }

    public static PreviewScene fromNbt(CompoundTag tag) {
        if (tag == null) {
            return empty();
        }
        int sx = tag.getInt("sx");
        int sy = tag.getInt("sy");
        int sz = tag.getInt("sz");
        boolean truncated = tag.getBoolean("truncated");
        List<Block> blocks = new ArrayList<>();
        ListTag list = tag.getList("blocks", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            blocks.add(new Block(
                    entry.getInt("x"), entry.getInt("y"), entry.getInt("z"), entry.getInt("s")));
        }
        return new PreviewScene(sx, sy, sz, blocks, truncated);
    }
}
