package cn.myfrank.citygen.forge;

import cn.myfrank.citygen.CityGen;
import cn.myfrank.citygen.client.CityGenClient;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import org.lwjgl.glfw.GLFW;

/** Forge MOD 事件总线上的客户端初始化：S2C 接收器与可改键的停止建设按键。 */
@Mod.EventBusSubscriber(modid = CityGen.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class CityGenForgeClientMod {
    private CityGenForgeClientMod() {
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(CityGenClient::init);
    }

    @SubscribeEvent
    public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        KeyMapping stopBuilding = new KeyMapping(
                CityGen.STOP_BUILDING_KEY,
                InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_V,
                CityGen.KEY_CATEGORY);
        CityGenClient.registerStopBuildingKey(stopBuilding);
        event.register(stopBuilding);
    }
}
