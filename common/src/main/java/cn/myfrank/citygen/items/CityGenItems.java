package cn.myfrank.citygen.items;

import cn.myfrank.citygen.CityGen;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

/**
 * 物品实例本身与加载器无关；各平台模块只负责把它们注册进自己的注册表。
 */
public final class CityGenItems {
    public static final ResourceLocation ROAD_TEMPLATE_TOOL_ID = CityGen.id("road_template_tool");
    public static final ResourceLocation ROAD_BUILDER_TOOL_ID = CityGen.id("road_builder_tool");

    public static final Item ROAD_TEMPLATE_TOOL =
            new RoadTemplateItem(new Item.Properties().stacksTo(1));
    public static final Item ROAD_BUILDER_TOOL =
            new RoadBuilderItem(new Item.Properties().stacksTo(1));

    private CityGenItems() {
    }
}
