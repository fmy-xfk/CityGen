package cn.myfrank.citygen.client;

import cn.myfrank.citygen.items.RoadBuilderItem;
import cn.myfrank.citygen.network.CityGenNetwork;
import cn.myfrank.citygen.preview.PreviewScene;
import cn.myfrank.citygen.road.RoadTemplateSummary;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * 客户端网络接收器与按键处理。只允许从客户端入口调用
 * （Forge 的 Dist.CLIENT / Fabric 的 ClientModInitializer）。
 */
public final class CityGenClient {
    private static KeyMapping stopBuildingKey;

    private CityGenClient() {
    }

    /** 由平台模块在注册按键时调用，保存同一个 KeyMapping 实例供 tick 检测。 */
    public static void registerStopBuildingKey(KeyMapping mapping) {
        stopBuildingKey = mapping;
    }

    /** 客户端每 tick 调用；按下停止键时清空当前道路起点。 */
    public static void onClientTick() {
        if (stopBuildingKey == null) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        while (stopBuildingKey.consumeClick()) {
            if (minecraft.player == null) {
                continue;
            }
            ItemStack stack = minecraft.player.getMainHandItem();
            if (!(stack.getItem() instanceof RoadBuilderItem)) {
                continue;
            }
            CityGenNetwork.sendToServer(CityGenNetwork.CLEAR_START, CityGenNetwork.buf(buf -> {
            }));
        }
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

        CityGenNetwork.registerClientReceiver(CityGenNetwork.SAVE_TEMPLATE_RESULT, buf -> {
            boolean success = buf.readBoolean();
            Component message = buf.readComponent();
            Minecraft.getInstance().execute(() -> {
                Minecraft minecraft = Minecraft.getInstance();
                Screen current = minecraft.screen;
                if (current instanceof RoadTemplateScreen templateScreen) {
                    templateScreen.handleSaveResult(success, message);
                    if (minecraft.player != null) {
                        // Errors are shown on the action bar while the editor stays open;
                        // success is announced in chat after the editor closes.
                        minecraft.player.displayClientMessage(message, !success);
                    }
                } else if (minecraft.player != null) {
                    minecraft.player.displayClientMessage(message, false);
                }
            });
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
