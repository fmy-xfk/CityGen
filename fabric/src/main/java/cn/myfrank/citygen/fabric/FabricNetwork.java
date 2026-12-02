package cn.myfrank.citygen.fabric;

import cn.myfrank.citygen.network.CityGenNetwork;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Fabric 侧的 {@link CityGenNetwork.Impl}。
 *
 * <p>客户端相关操作委托给 {@link FabricClientNetwork}，保证专用服务端不会触碰客户端类。</p>
 */
public final class FabricNetwork implements CityGenNetwork.Impl {
    private static final Map<ResourceLocation, CityGenNetwork.ServerReceiver> SERVER = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, CityGenNetwork.ClientReceiver> CLIENT = new ConcurrentHashMap<>();

    @Override
    public void registerServerReceiver(ResourceLocation id, CityGenNetwork.ServerReceiver receiver) {
        if (SERVER.putIfAbsent(id, receiver) != null) {
            return;
        }
        ServerPlayNetworking.registerGlobalReceiver(id, (server, player, handler, buf, sender) -> {
            FriendlyByteBuf copy = new FriendlyByteBuf(buf.copy());
            server.execute(() -> receiver.receive(player, copy));
        });
    }

    @Override
    public void registerClientReceiver(ResourceLocation id, CityGenNetwork.ClientReceiver receiver) {
        if (CLIENT.putIfAbsent(id, receiver) != null) {
            return;
        }
        FabricClientNetwork.register(id, receiver);
    }

    @Override
    public void sendToPlayer(ServerPlayer player, ResourceLocation id, FriendlyByteBuf buf) {
        ServerPlayNetworking.send(player, id, new FriendlyByteBuf(buf.copy()));
    }

    @Override
    public void sendToServer(ResourceLocation id, FriendlyByteBuf buf) {
        FabricClientNetwork.send(id, buf);
    }
}
