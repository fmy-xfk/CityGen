package cn.myfrank.citygen.fabric;

import cn.myfrank.citygen.CityGen;
import cn.myfrank.citygen.items.CityGenItems;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.Registry;

/** Fabric 注册表绑定：物品与创造模式标签页。 */
public final class CityGenFabricRegistry {
    private CityGenFabricRegistry() {
    }

    public static void init() {
        Registry.register(BuiltInRegistries.ITEM, CityGenItems.ROAD_TEMPLATE_TOOL_ID, CityGenItems.ROAD_TEMPLATE_TOOL);
        Registry.register(BuiltInRegistries.ITEM, CityGenItems.ROAD_BUILDER_TOOL_ID, CityGenItems.ROAD_BUILDER_TOOL);

        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, CityGen.id("main"),
                FabricItemGroup.builder()
                        .title(Component.translatable("itemGroup.citygen"))
                        .icon(() -> new ItemStack(CityGenItems.ROAD_TEMPLATE_TOOL))
                        .displayItems((parameters, output) -> {
                            output.accept(CityGenItems.ROAD_TEMPLATE_TOOL);
                            output.accept(CityGenItems.ROAD_BUILDER_TOOL);
                        })
                        .build());
    }
}
