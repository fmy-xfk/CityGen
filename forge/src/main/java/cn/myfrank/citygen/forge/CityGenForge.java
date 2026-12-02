package cn.myfrank.citygen.forge;

import cn.myfrank.citygen.CityGen;
import cn.myfrank.citygen.CityGenCommon;
import cn.myfrank.citygen.network.CityGenNetwork;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

/**
 * Forge 入口：只做平台绑定，然后交给共用的 {@link CityGen} 核心。
 */
@Mod(CityGen.MOD_ID)
public final class CityGenForge {
    public CityGenForge() {
        CityGen.init(new ForgePlatform());

        CityGenNetwork.install(new ForgeNetwork());
        CityGenCommon.init();

        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        CityGenForgeRegistry.register(modBus);
    }
}
