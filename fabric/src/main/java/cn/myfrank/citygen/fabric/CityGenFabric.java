package cn.myfrank.citygen.fabric;

import cn.myfrank.citygen.CityGen;
import cn.myfrank.citygen.CityGenCommon;
import cn.myfrank.citygen.network.CityGenNetwork;
import net.fabricmc.api.ModInitializer;

/**
 * Fabric 入口：只做平台绑定，然后交给共用的 {@link CityGen} 核心。
 */
public final class CityGenFabric implements ModInitializer {
    @Override
    public void onInitialize() {
        CityGen.init(new FabricPlatform());

        CityGenNetwork.install(new FabricNetwork());
        CityGenCommon.init();

        CityGenFabricRegistry.init();
    }
}
