package cn.myfrank.citygen.fabric;

import cn.myfrank.citygen.client.CityGenClient;
import net.fabricmc.api.ClientModInitializer;

/** Fabric 客户端初始化：注册 S2C 接收器。 */
public final class CityGenFabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        CityGenClient.init();
    }
}
