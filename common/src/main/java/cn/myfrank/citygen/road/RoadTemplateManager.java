package cn.myfrank.citygen.road;

import cn.myfrank.citygen.CityGen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * 加载 / 保存 {@code config/citygen/road_templates/<name>.nbt} 下的道路模板。
 *
 * <p>模板文件本身是一个带元数据的 NBT，结构见 {@link RoadTemplate#toNbt()}。</p>
 */
public final class RoadTemplateManager {
    private static final Map<String, RoadTemplate> TEMPLATES = new LinkedHashMap<>();
    private static boolean loaded;

    private RoadTemplateManager() {
    }

    public static Path directory() {
        return CityGen.platform().configDir().resolve("citygen").resolve("road_templates");
    }

    public static synchronized void ensureLoaded() {
        if (loaded) {
            return;
        }
        loaded = true;
        TEMPLATES.clear();
        Path dir = directory();
        try {
            Files.createDirectories(dir);
        } catch (IOException exception) {
            CityGen.LOGGER.error("[CityGen] Could not create road template directory {}", dir, exception);
            return;
        }
        try (var files = Files.list(dir)) {
            files.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().endsWith(".nbt"))
                    .sorted()
                    .forEach(path -> {
                        String name = path.getFileName().toString().replaceFirst("\\.nbt$", "");
                        try {
                            CompoundTag tag = NbtIo.readCompressed(path.toFile());
                            RoadTemplate template = RoadTemplate.fromNbt(name, tag);
                            TEMPLATES.put(name.toLowerCase(Locale.ROOT), template);
                            CityGen.LOGGER.info("[CityGen] Loaded road template '{}' ({}x{}, axis={})",
                                    name, template.length(), template.width(), template.axis());
                        } catch (IOException | RuntimeException exception) {
                            CityGen.LOGGER.error("[CityGen] Failed to load road template {}", path, exception);
                        }
                    });
        } catch (IOException exception) {
            CityGen.LOGGER.error("[CityGen] Failed to scan road template directory {}", dir, exception);
        }
    }

    public static synchronized void reload() {
        loaded = false;
        ensureLoaded();
    }

    public static synchronized List<RoadTemplate> all() {
        ensureLoaded();
        return new ArrayList<>(TEMPLATES.values());
    }

    public static synchronized List<RoadTemplateSummary> summaries() {
        ensureLoaded();
        List<RoadTemplateSummary> result = TEMPLATES.values().stream()
                .map(RoadTemplate::summary)
                .sorted(Comparator.comparing(RoadTemplateSummary::name))
                .toList();
        return result;
    }

    public static synchronized Optional<RoadTemplate> get(String name) {
        ensureLoaded();
        if (name == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(TEMPLATES.get(name.toLowerCase(Locale.ROOT)));
    }

    /**
     * 把世界中的一块区域保存为道路模板。
     *
     * @return 保存后的模板；名字非法或写入失败时返回 {@code null}
     */
    public static synchronized RoadTemplate save(
            String name,
            StructureTemplate structure,
            net.minecraft.core.Direction.Axis axis,
            net.minecraft.resources.ResourceLocation roadType
    ) {
        int width = Math.max(1, axis == net.minecraft.core.Direction.Axis.X
                ? structure.getSize().getZ() : structure.getSize().getX());
        return save(name, structure, axis, roadType, Map.of(), RoadProfile.defaults(width), List.of());
    }

    public static synchronized RoadTemplate save(
            String name,
            StructureTemplate structure,
            net.minecraft.core.Direction.Axis axis,
            net.minecraft.resources.ResourceLocation roadType,
            Map<net.minecraft.resources.ResourceLocation, java.util.Set<RoadBlockRole>> blockRoles,
            RoadProfile profile,
            List<LaneDefinition> lanes
    ) {
        ensureLoaded();
        String cleanName = sanitize(name);
        if (cleanName == null) {
            return null;
        }
        RoadTemplate template = new RoadTemplate(cleanName, structure, axis, roadType,
                blockRoles, profile, lanes);
        Path file = directory().resolve(cleanName + ".nbt");
        try {
            Files.createDirectories(directory());
            NbtIo.writeCompressed(template.toNbt(), file.toFile());
            TEMPLATES.put(cleanName.toLowerCase(Locale.ROOT), template);
            CityGen.LOGGER.info("[CityGen] Saved road template '{}' to {}", cleanName, file);
            return template;
        } catch (IOException exception) {
            CityGen.LOGGER.error("[CityGen] Failed to save road template '{}'", cleanName, exception);
            return null;
        }
    }

    private static String sanitize(String name) {
        if (name == null) {
            return null;
        }
        String trimmed = name.trim();
        if (trimmed.isEmpty() || !trimmed.matches("[A-Za-z0-9_\\-]{1,48}")) {
            return null;
        }
        return trimmed;
    }
}
