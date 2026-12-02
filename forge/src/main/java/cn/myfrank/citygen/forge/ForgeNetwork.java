package cn.myfrank.citygen.forge;

import cn.myfrank.citygen.CityGen;
import cn.myfrank.citygen.network.CityGenNetwork;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Forge 侧的 {@link CityGenNetwork.Impl}：单一 SimpleChannel，内层按 {@link ResourceLocation} 分发。
 */
public final class ForgeNetwork implements CityGenNetwork.Impl {
    private static final String PROTOCOL_VERSION = "1";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(CityGen.MOD_ID, "main"),
            () -> PROTOCOL_VERSION,
            PROTOCOL_VERSION::equals,
            PROTOCOL_VERSION::equals);

    private static final Map<ResourceLocation, CityGenNetwork.ServerReceiver> SERVER = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, CityGenNetwork.ClientReceiver> CLIENT = new ConcurrentHashMap<>();
    private static boolean initialized;

    private static synchronized void initChannel() {
        if (initialized) {
            return;
        }
        initialized = true;
        CHANNEL.registerMessage(0, ServerboundRawPacket.class,
                ServerboundRawPacket::encode, ServerboundRawPacket::decode, ForgeNetwork::handleServer);
        CHANNEL.registerMessage(1, ClientboundRawPacket.class,
                ClientboundRawPacket::encode, ClientboundRawPacket::decode, ForgeNetwork::handleClient);
    }

    private record ServerboundRawPacket(ResourceLocation id, byte[] payload) {
        static void encode(ServerboundRawPacket packet, FriendlyByteBuf buf) {
            buf.writeResourceLocation(packet.id);
            buf.writeByteArray(packet.payload);
        }

        static ServerboundRawPacket decode(FriendlyByteBuf buf) {
            return new ServerboundRawPacket(buf.readResourceLocation(), buf.readByteArray());
        }
    }

    private record ClientboundRawPacket(ResourceLocation id, byte[] payload) {
        static void encode(ClientboundRawPacket packet, FriendlyByteBuf buf) {
            buf.writeResourceLocation(packet.id);
            buf.writeByteArray(packet.payload);
        }

        static ClientboundRawPacket decode(FriendlyByteBuf buf) {
            return new ClientboundRawPacket(buf.readResourceLocation(), buf.readByteArray());
        }
    }

    private static void handleServer(ServerboundRawPacket packet, Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        context.enqueueWork(() -> {
            ServerPlayer player = context.getSender();
            CityGenNetwork.ServerReceiver receiver = SERVER.get(packet.id);
            if (player != null && receiver != null) {
                receiver.receive(player, new FriendlyByteBuf(Unpooled.wrappedBuffer(packet.payload)));
            }
        });
        context.setPacketHandled(true);
    }

    private static void handleClient(ClientboundRawPacket packet, Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        context.enqueueWork(() -> {
            CityGenNetwork.ClientReceiver receiver = CLIENT.get(packet.id);
            if (receiver != null) {
                receiver.receive(new FriendlyByteBuf(Unpooled.wrappedBuffer(packet.payload)));
            }
        });
        context.setPacketHandled(true);
    }

    @Override
    public void registerServerReceiver(ResourceLocation id, CityGenNetwork.ServerReceiver receiver) {
        initChannel();
        SERVER.put(id, receiver);
    }

    @Override
    public void registerClientReceiver(ResourceLocation id, CityGenNetwork.ClientReceiver receiver) {
        initChannel();
        CLIENT.put(id, receiver);
    }

    @Override
    public void sendToPlayer(ServerPlayer player, ResourceLocation id, FriendlyByteBuf buf) {
        initChannel();
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new ClientboundRawPacket(id, readAll(buf)));
    }

    @Override
    public void sendToServer(ResourceLocation id, FriendlyByteBuf buf) {
        initChannel();
        CHANNEL.send(PacketDistributor.SERVER.noArg(), new ServerboundRawPacket(id, readAll(buf)));
    }

    private static byte[] readAll(FriendlyByteBuf buf) {
        byte[] data = new byte[buf.readableBytes()];
        buf.getBytes(buf.readerIndex(), data);
        return data;
    }
}
