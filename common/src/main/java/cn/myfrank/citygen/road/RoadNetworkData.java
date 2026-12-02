package cn.myfrank.citygen.road;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 每个维度一份的道路数据库，保存在 {@code <level>/data/citygen_roads.dat}。
 *
 * <p>道路的完整三维中心线、宽度、类型都在这里，后续路口计算直接从这份数据取用即可。</p>
 */
public final class RoadNetworkData extends SavedData {
    public static final String DATA_NAME = "citygen_roads";

    private final List<RoadSegment> roads = new ArrayList<>();

    public static RoadNetworkData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
                RoadNetworkData::load,
                RoadNetworkData::new,
                DATA_NAME);
    }

    public void addRoad(RoadSegment segment) {
        roads.add(segment);
        setDirty();
    }

    public List<RoadSegment> roads() {
        return Collections.unmodifiableList(roads);
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        for (RoadSegment road : roads) {
            list.add(road.toNbt());
        }
        tag.put("roads", list);
        return tag;
    }

    public static RoadNetworkData load(CompoundTag tag) {
        RoadNetworkData data = new RoadNetworkData();
        ListTag list = tag.getList("roads", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            try {
                data.roads.add(RoadSegment.fromNbt(list.getCompound(i)));
            } catch (RuntimeException exception) {
                cn.myfrank.citygen.CityGen.LOGGER.warn("[CityGen] Skipping invalid road entry #{}", i, exception);
            }
        }
        return data;
    }
}
