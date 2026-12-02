package cn.myfrank.citygen.client;

import cn.myfrank.citygen.network.CityGenNetwork;
import cn.myfrank.citygen.preview.PreviewScene;
import cn.myfrank.citygen.road.RoadTemplateSummary;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;

import java.util.List;

/**
 * 客户端网络接收器注册。只允许从客户端入口调用（Forge 的 Dist.CLIENT / Fabric 的 ClientModInitializer）。
 */
public final class CityGenClient {
    private CityGenClient() {
    }

    public static void init() {
        CityGenNetwork.registerClientReceiver(CityGenNetwork.OPEN_TEMPLATE_SCREEN, buf -> {
            BlockPos pos1 = buf.readBoolean() ? buf.readBlockPos() : null;
            BlockPos pos2 = buf.readBoolean() ? buf.readBlockPos() : null;
            CompoundTag payload = buf.readNbt();
            List<RoadTemplateSummary> templates = payload == null
                    ? List.of()
                    : RoadTemplateSummary.listFromNbt(payload, "templates");
            PreviewScene scene = PreviewScene.fromNbt(buf.readNbt());
            Minecraft.getInstance().execute(() -> Minecraft.getInstance().setScreen(
                    new RoadTemplateScreen(pos1, pos2, templates, scene)));
        });

        CityGenNetwork.registerClientReceiver(CityGenNetwork.OPEN_ROAD_BUILDER, buf -> {
            CompoundTag payload = buf.readNbt();
            List<RoadTemplateSummary> templates = payload == null
                    ? List.of()
                    : RoadTemplateSummary.listFromNbt(payload, "templates");
            String current = buf.readUtf();
            boolean hasStart = buf.readBoolean();
            BlockPos start = hasStart ? buf.readBlockPos() : null;
            Minecraft.getInstance().execute(() -> Minecraft.getInstance().setScreen(
                    new RoadBuilderScreen(templates, current, start)));
        });

        cn.myfrank.citygen.CityGen.LOGGER.info("[CityGen] Client road tool screens registered");
    }
}
