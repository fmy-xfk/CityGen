package cn.myfrank.citygen.fabric;

import cn.myfrank.citygen.network.CityGenNetwork;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** 只在客户端加载的 Fabric 网络辅助类。 */
final class FabricClientNetwork {
    private static final Set<ResourceLocation> REGISTERED = ConcurrentHashMap.newKeySet();

    private FabricClientNetwork() {
    }

    static void register(ResourceLocation id, CityGenNetwork.ClientReceiver receiver) {
        if (!REGISTERED.add(id)) {
            return;
        }
        ClientPlayNetworking.registerGlobalReceiver(id, (client, handler, buf, sender) -> {
            FriendlyByteBuf copy = new FriendlyByteBuf(buf.copy());
            client.execute(() -> receiver.receive(copy));
        });
    }

    static void send(ResourceLocation id, FriendlyByteBuf buf) {
        ClientPlayNetworking.send(id, new FriendlyByteBuf(buf.copy()));
    }
}
