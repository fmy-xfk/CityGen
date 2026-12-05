package cn.myfrank.citygen.network;

import cn.myfrank.citygen.CityGen;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * 加载器无关的网络层，与 StationBuilder 的 {@code PlatformServices} 同一套思路：
 * common 只登记“逻辑频道 + 回调”，真正的 SimpleChannel / Fabric Networking 由平台模块实现。
 */
public final class CityGenNetwork {
    /** C2S：保存模板（模板工具 GUI） */
    public static final ResourceLocation SAVE_TEMPLATE = CityGen.id("save_road_template");
    /** C2S：选择模板（道路工具 GUI） */
    public static final ResourceLocation SELECT_TEMPLATE = CityGen.id("select_road_template");
    /** C2S：清除起点 */
    public static final ResourceLocation CLEAR_START = CityGen.id("clear_road_start");
    /** S2C：打开模板工具 GUI */
    public static final ResourceLocation OPEN_TEMPLATE_SCREEN = CityGen.id("open_template_screen");
    /** S2C：打开道路工具 GUI */
    public static final ResourceLocation OPEN_ROAD_BUILDER = CityGen.id("open_road_builder");
    /** S2C：模板保存校验结果（携带本地化 Component） */
    public static final ResourceLocation SAVE_TEMPLATE_RESULT = CityGen.id("save_road_template_result");

    public interface ServerReceiver {
        void receive(ServerPlayer player, FriendlyByteBuf buf);
    }

    public interface ClientReceiver {
        void receive(FriendlyByteBuf buf);
    }

    public interface Impl {
        void registerServerReceiver(ResourceLocation id, ServerReceiver receiver);

        void registerClientReceiver(ResourceLocation id, ClientReceiver receiver);

        void sendToPlayer(ServerPlayer player, ResourceLocation id, FriendlyByteBuf buf);

        void sendToServer(ResourceLocation id, FriendlyByteBuf buf);
    }

    private static final Map<ResourceLocation, ServerReceiver> SERVER_RECEIVERS = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, ClientReceiver> CLIENT_RECEIVERS = new ConcurrentHashMap<>();
    private static volatile Impl impl;

    private CityGenNetwork() {
    }

    public static void install(Impl implementation) {
        impl = implementation;
        SERVER_RECEIVERS.forEach(implementation::registerServerReceiver);
        CLIENT_RECEIVERS.forEach(implementation::registerClientReceiver);
    }

    public static void registerServerReceiver(ResourceLocation id, ServerReceiver receiver) {
        SERVER_RECEIVERS.put(id, receiver);
        if (impl != null) {
            impl.registerServerReceiver(id, receiver);
        }
    }

    public static void registerClientReceiver(ResourceLocation id, ClientReceiver receiver) {
        CLIENT_RECEIVERS.put(id, receiver);
        if (impl != null) {
            impl.registerClientReceiver(id, receiver);
        }
    }

    public static void sendToPlayer(ServerPlayer player, ResourceLocation id, FriendlyByteBuf buf) {
        if (impl == null) {
            throw new IllegalStateException("CityGen network is not installed");
        }
        impl.sendToPlayer(player, id, buf);
    }

    public static void sendToServer(ResourceLocation id, FriendlyByteBuf buf) {
        if (impl == null) {
            throw new IllegalStateException("CityGen network is not installed");
        }
        impl.sendToServer(id, buf);
    }

    public static FriendlyByteBuf buf(Consumer<FriendlyByteBuf> writer) {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        writer.accept(buffer);
        return buffer;
    }
}
