package cn.myfrank.citygen.forge;

import cn.myfrank.citygen.CityGen;
import cn.myfrank.citygen.client.CityGenClient;
import cn.myfrank.citygen.client.RoadPreviewRenderer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Forge FORGE 事件总线上的客户端逻辑：道路预览和停止建设按键。 */
@Mod.EventBusSubscriber(modid = CityGen.MOD_ID, value = Dist.CLIENT)
public final class CityGenForgeClient {
    private CityGenForgeClient() {
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            CityGenClient.onClientTick();
        }
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            RoadPreviewRenderer.render(event.getPoseStack(), event.getCamera(), event.getPartialTick());
        }
    }
}
