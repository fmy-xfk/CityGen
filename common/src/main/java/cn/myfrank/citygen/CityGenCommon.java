package cn.myfrank.citygen;

import cn.myfrank.citygen.items.RoadToolActions;
import cn.myfrank.citygen.network.CityGenNetwork;
import net.minecraft.core.BlockPos;

/**
 * 服务端公共初始化：注册所有 C2S 逻辑频道。
 */
public final class CityGenCommon {
    private CityGenCommon() {
    }

    public static void init() {
        CityGenNetwork.registerServerReceiver(CityGenNetwork.SAVE_TEMPLATE, (player, buf) -> {
            String name = buf.readUtf();
            String axis = buf.readUtf();
            String roadType = buf.readUtf();
            BlockPos pos1 = buf.readBlockPos();
            BlockPos pos2 = buf.readBlockPos();
            String surfaceBlock = buf.readUtf();
            String sidewalkBlock = buf.readUtf();
            String curbBlock = buf.readUtf();
            String markingBlock = buf.readUtf();
            String decorationBlock = buf.readUtf();
            int carriagewayWidth = buf.readInt();
            int sidewalkLeftWidth = buf.readInt();
            int sidewalkRightWidth = buf.readInt();
            int laneCount = buf.readInt();
            double laneWidth = buf.readDouble();
            if (player.getServer() == null) {
                return;
            }
            player.getServer().execute(() ->
                    RoadToolActions.saveTemplate(player, name, axis, roadType, pos1, pos2,
                            surfaceBlock, sidewalkBlock, curbBlock, markingBlock, decorationBlock,
                            carriagewayWidth, sidewalkLeftWidth, sidewalkRightWidth, laneCount, laneWidth));
        });

        CityGenNetwork.registerServerReceiver(CityGenNetwork.SELECT_TEMPLATE, (player, buf) -> {
            String name = buf.readUtf();
            if (player.getServer() == null) {
                return;
            }
            player.getServer().execute(() -> RoadToolActions.selectTemplate(player, name));
        });

        CityGenNetwork.registerServerReceiver(CityGenNetwork.CLEAR_START, (player, buf) -> {
            if (player.getServer() == null) {
                return;
            }
            player.getServer().execute(() -> RoadToolActions.clearStart(player));
        });

        CityGen.LOGGER.info("[CityGen] Road tool server channels registered");
    }
}
