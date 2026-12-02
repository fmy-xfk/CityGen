package cn.myfrank.citygen.forge;

import cn.myfrank.citygen.CityGen;
import cn.myfrank.citygen.client.CityGenClient;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/** 客户端初始化：注册 S2C 接收器（只在 Dist.CLIENT 加载）。 */
@Mod.EventBusSubscriber(modid = CityGen.MOD_ID, value = Dist.CLIENT)
public final class CityGenForgeClient {
    private CityGenForgeClient() {
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(CityGenClient::init);
    }
}
