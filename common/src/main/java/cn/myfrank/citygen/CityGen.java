package cn.myfrank.citygen;

import cn.myfrank.citygen.platform.Platform;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * CityGen 的加载器无关（loader-agnostic）核心入口。
 *
 * <p>这里只允许出现 Minecraft 公共 API 与纯 Java 代码；任何 Forge / Fabric 的类都不能出现在
 * {@code common} 里，否则另一侧的构建会直接编译失败。</p>
 *
 * <p>两个平台各自的入口（Forge 的 {@code CityGenForge}、Fabric 的 {@code CityGenFabric}）
 * 只负责构造一个 {@link Platform} 实现并调用 {@link #init(Platform)}，其余逻辑全部留在本模块。</p>
 */
public final class CityGen {
    /** 模组 id，必须与 mods.toml / fabric.mod.json 中的一致。 */
    public static final String MOD_ID = "citygen";

    /** 全模组共用日志器，日志名与模组 id 一致，便于过滤。 */
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    /** 按键分类的翻译键。 */
    public static final String KEY_CATEGORY = "key.categories.citygen";
    /** 停止连续道路建设的按键 id（默认 V，可在控制中修改）。 */
    public static final String STOP_BUILDING_KEY = "key.citygen.stop_building";

    private static Platform platform;

    private CityGen() {
    }

    /**
     * 由平台入口调用一次，完成核心初始化。
     *
     * @param platform 当前加载器的实现
     */
    public static void init(Platform platform) {
        if (platform == null) {
            throw new NullPointerException("platform");
        }
        if (CityGen.platform != null) {
            throw new IllegalStateException(
                    "CityGen core has already been initialised by " + CityGen.platform.name());
        }
        CityGen.platform = platform;

        LOGGER.info("[CityGen] common core initialised on {} (client={}, configDir={})",
                platform.name(), platform.isClient(), platform.configDir());
    }

    /**
     * 当前运行平台的实现，供 common 中的代码按需获取平台信息。
     *
     * @throws IllegalStateException 平台入口尚未调用 {@link #init(Platform)}
     */
    public static Platform platform() {
        Platform current = platform;
        if (current == null) {
            throw new IllegalStateException("CityGen core has not been initialised yet");
        }
        return current;
    }

    /** 以 citygen 为命名空间构造 {@link ResourceLocation}。 */
    public static ResourceLocation id(String path) {
        return new ResourceLocation(MOD_ID, path);
    }
}
