package cn.myfrank.citygen;

import cn.myfrank.citygen.items.RoadToolActions;
import cn.myfrank.citygen.network.CityGenNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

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
            String bicycleLaneBlock = buf.readUtf();
            String sidewalkBlock = buf.readUtf();
            String curbBlock = buf.readUtf();
            String markingPrimaryBlock = buf.readUtf();
            String markingSecondaryBlock = buf.readUtf();
            String markingTertiaryBlock = buf.readUtf();
            String decorationBlock = buf.readUtf();
            int carriagewayWidth = buf.readInt();
            int bicycleLaneLeftWidth = buf.readInt();
            int bicycleLaneRightWidth = buf.readInt();
            int sidewalkLeftWidth = buf.readInt();
            int sidewalkRightWidth = buf.readInt();
            int laneCount = buf.readInt();
            double laneWidth = buf.readDouble();
            int markingWidth = buf.readInt();
            if (player.getServer() == null) {
                return;
            }
            player.getServer().execute(() -> {
                RoadToolActions.TemplateSaveResult result;
                try {
                    result = RoadToolActions.saveTemplate(
                            player, name, axis, roadType, pos1, pos2,
                            surfaceBlock, bicycleLaneBlock, sidewalkBlock, curbBlock,
                            markingPrimaryBlock, markingSecondaryBlock, markingTertiaryBlock, decorationBlock,
                            carriagewayWidth, bicycleLaneLeftWidth, bicycleLaneRightWidth,
                            sidewalkLeftWidth, sidewalkRightWidth, laneCount, laneWidth, markingWidth);
                } catch (RuntimeException exception) {
                    CityGen.LOGGER.error("Failed to validate/save road template '{}'", name, exception);
                    result = new RoadToolActions.TemplateSaveResult(false,
                            Component.translatable("message.citygen.template.internal_error"));
                }
                RoadToolActions.TemplateSaveResult responseResult = result;
                CityGenNetwork.sendToPlayer(player, CityGenNetwork.SAVE_TEMPLATE_RESULT,
                        CityGenNetwork.buf(response -> {
                            response.writeBoolean(responseResult.success());
                            response.writeComponent(responseResult.message());
                        }));
            });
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
