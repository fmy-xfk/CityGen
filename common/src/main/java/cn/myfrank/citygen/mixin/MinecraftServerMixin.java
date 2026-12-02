package cn.myfrank.citygen.mixin;

import cn.myfrank.citygen.CityGen;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 来自 Fabric 示例的 mixin，放在 common 中由两个平台的构建各自做 remap。
 *
 * <p>方法名使用 Mojang official mappings 中的名字（1.20.1 为 {@code loadLevel}），与两个平台
 * 的映射保持一致。</p>
 */
@Mixin(MinecraftServer.class)
public class MinecraftServerMixin {
    @Inject(method = "loadLevel", at = @At("HEAD"))
    private void citygen$onLoadLevel(CallbackInfo info) {
        CityGen.LOGGER.info("[CityGen] server level is loading");
    }
}
