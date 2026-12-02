package cn.myfrank.citygen.forge;

import cn.myfrank.citygen.platform.Platform;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.loading.FMLPaths;

import java.nio.file.Path;

/**
 * {@link Platform} 的 Forge 实现。所有 Forge API 的调用都收敛在这个模块里。
 */
public final class ForgePlatform implements Platform {
    @Override
    public String name() {
        return "Forge";
    }

    @Override
    public boolean isClient() {
        return FMLEnvironment.dist.isClient();
    }

    @Override
    public boolean isModLoaded(String modId) {
        return ModList.get().isLoaded(modId);
    }

    @Override
    public Path configDir() {
        return FMLPaths.CONFIGDIR.get();
    }
}
