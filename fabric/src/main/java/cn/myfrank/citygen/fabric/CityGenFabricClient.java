package cn.myfrank.citygen.fabric;

import cn.myfrank.citygen.CityGen;
import cn.myfrank.citygen.client.CityGenClient;
import cn.myfrank.citygen.client.RoadPreviewRenderer;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.KeyMapping;
import org.lwjgl.glfw.GLFW;

/** Fabric 客户端初始化：S2C 接收器、道路预览和可改键的停止建设按键。 */
public final class CityGenFabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        CityGenClient.init();

        KeyMapping stopBuilding = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                CityGen.STOP_BUILDING_KEY,
                InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_V,
                CityGen.KEY_CATEGORY));
        CityGenClient.registerStopBuildingKey(stopBuilding);

        ClientTickEvents.END_CLIENT_TICK.register(client -> CityGenClient.onClientTick());
        WorldRenderEvents.AFTER_ENTITIES.register(context ->
                RoadPreviewRenderer.render(context.matrixStack(), context.camera(), context.tickDelta()));
    }
}
