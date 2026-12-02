package cn.myfrank.citygen.forge;

import cn.myfrank.citygen.CityGen;
import cn.myfrank.citygen.items.CityGenItems;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Forge 注册表绑定：物品与创造模式标签页。 */
public final class CityGenForgeRegistry {
    private static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, CityGen.MOD_ID);
    private static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, CityGen.MOD_ID);

    public static final RegistryObject<Item> ROAD_TEMPLATE_TOOL =
            ITEMS.register("road_template_tool", () -> CityGenItems.ROAD_TEMPLATE_TOOL);
    public static final RegistryObject<Item> ROAD_BUILDER_TOOL =
            ITEMS.register("road_builder_tool", () -> CityGenItems.ROAD_BUILDER_TOOL);

    private static final RegistryObject<CreativeModeTab> TAB = TABS.register("main", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.citygen"))
            .icon(() -> new ItemStack(CityGenItems.ROAD_TEMPLATE_TOOL))
            .displayItems((parameters, output) -> {
                output.accept(CityGenItems.ROAD_TEMPLATE_TOOL);
                output.accept(CityGenItems.ROAD_BUILDER_TOOL);
            })
            .build());

    private CityGenForgeRegistry() {
    }

    static void register(IEventBus bus) {
        ITEMS.register(bus);
        TABS.register(bus);
    }
}
