package cn.myfrank.citygen.platform;

import java.nio.file.Path;

/**
 * 平台差异的抽象层：common 只依赖这个接口，Forge / Fabric 模块各提供一份实现。
 *
 * <p>需要新增“只有某个加载器才做得到”的能力时，在这里加方法，再分别在
 * {@code ForgePlatform} / {@code FabricPlatform} 中实现即可。</p>
 */
public interface Platform {
    /** 人类可读的加载器名称，例如 {@code "Forge"}、{@code "Fabric"}。 */
    String name();

    /** 是否运行在客户端。 */
    boolean isClient();

    /** 指定模组是否已加载。 */
    boolean isModLoaded(String modId);

    /** 当前加载器的 config 目录（Forge: config/，Fabric: config/）。 */
    Path configDir();
}
