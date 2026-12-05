# CityGen

Minecraft **1.20.1** 的 Forge / Fabric 双加载器模组骨架，由两个官方示例合并而来：

- `citygen-template-1.20.1`（Fabric 模板：Loom + `officialMojangMappings`）
- `forge-1.20.1-47.4.28-mdk`（Forge MDK：ForgeGradle + `official` 映射）

| 项 | 值 |
| --- | --- |
| Mod id | `citygen` |
| 根命名空间 | `cn.myfrank` |
| 基础包名 | `cn.myfrank.citygen` |
| Minecraft | 1.20.1 |
| 映射 | Mojang official mappings（两侧一致） |
| Java | 17 |
| Forge | 47.4.10（ForgeGradle 6） |
| Fabric Loader | 0.20.1（Loom 1.16.3，Gradle 9.8.2） |

## 目录结构

```
CityGen/
├── common/                                  # 共享核心，只写一份
│   └── src/main/
│       ├── java/cn/myfrank/citygen/
│       │   ├── CityGen.java                 # 核心入口：MOD_ID / LOGGER / id() / init(Platform)
│       │   ├── platform/Platform.java       # 平台差异抽象（common 只依赖它）
│       │   └── mixin/MinecraftServerMixin.java
│       └── resources/assets/citygen/icon.png
├── fabric/                                  # Fabric 平台模块
│   ├── build.gradle / settings.gradle / gradle.properties / gradlew
│   └── src/main/
│       ├── java/cn/myfrank/citygen/fabric/
│       │   ├── CityGenFabric.java           # ModInitializer 入口
│       │   └── FabricPlatform.java
│       └── resources/fabric.mod.json, citygen.mixins.json
└── forge/                                   # Forge 平台模块
    ├── build.gradle / settings.gradle / gradle.properties / gradlew
    └── src/main/
        ├── java/cn/myfrank/citygen/forge/
        │   ├── CityGenForge.java            # @Mod 入口
        │   └── ForgePlatform.java
        └── resources/META-INF/mods.toml, pack.mcmeta, citygen.mixins.json
```

两个平台模块的 `build.gradle` 都用 `sourceSets.main { java.srcDir '../common/src/main/java' }`
**直接编译同一份源码**，所以不存在“两份 core 要手动同步”的问题，也没有引入 Architectury。
代价是 `common` 里不能出现任何 Forge / Fabric 的 import——这正是“核心代码共用、平台代码分开”的边界。

## 构建

需要 JDK 17（Gradle 会自动下载 toolchain）。

```bash
# 两个平台一起构建，产物收集到 dist/
python build.py

# 只构建其中一个
python build.py fabric
python build.py forge
```

也可以进入子目录直接用 Gradle：

```bash
cd fabric && ./gradlew build        # build/libs/citygen-FABRIC-1.0.0+1.20.1.jar
cd forge  && ./gradlew build        # build/libs/citygen-FORGE-1.0.0+1.20.1.jar
```

开发环境运行：

```bash
cd fabric && ./gradlew runClient
cd forge  && ./gradlew runClient     # runServer / runData 同理
```

> 两个平台是彼此独立的 Gradle 工程。用 IDEA 时，分别 “Link Gradle Project”
> `fabric/build.gradle` 与 `forge/build.gradle` 即可；`common/src` 会被两个工程同时挂载。

## 代码该放哪里

### 1. 平台无关的内容 → `common`

纯逻辑、数据、算法、网络包结构、`ResourceLocation` 常量等，都放在 `cn.myfrank.citygen.*`。
注意：**注册表操作不算平台无关**，方块/物品/实体等注册要放到平台模块（见下一条）。

### 2. 平台相关的内容 → `fabric` / `forge`

- Fabric：`cn.myfrank.citygen.fabric.*`，使用 `net.fabricmc.*`、`Registry.register(...)`。
- Forge：`cn.myfrank.citygen.forge.*`，使用 `net.minecraftforge.*`、`DeferredRegister`、
  `@Mod.EventBusSubscriber`、`ForgeConfigSpec` 等。

MDK 里的示例方块 / 物品 / 创造模式标签页 / `ForgeConfigSpec` 都是 Forge 专有写法，没有原样搬进
`common`；需要时直接加在 `forge` 模块的 `cn.myfrank.citygen.forge` 下即可。

### 3. 需要加载器能力时 → 扩展 `Platform`

`common` 通过 `CityGen.platform()` 拿到平台实现。要新增能力时：

1. 在 `cn.myfrank.citygen.platform.Platform` 加方法；
2. 在 `FabricPlatform` / `ForgePlatform` 各实现一次。

现有的四个方法（`name` / `isClient` / `isModLoaded` / `configDir`）就是最小示例。

### 4. Mixin

`MinecraftServerMixin` 放在 `common`，两个平台各自提供 `citygen.mixins.json`：

- Fabric 侧不写 `refmap`，由 Loom 自动生成并注入；
- Forge 侧写明 `"refmap": "citygen.refmap.json"`，由 `org.spongepowered.mixin` 插件 +
  `annotationProcessor` 生成，并写入 jar 的 `MixinConfigs` 清单项。

新增 mixin 类只需在两个 JSON 的 `mixins` 数组里同时登记。

## 道路系统（第一步）

当前实现“道路本体”的两件套，路口计算留到后续（存档里已经预留了所需数据）。

两个工具都使用 CityGen 自己的 16×16 图标（模板工具：选中框 + 道路板；建设工具：弯曲道路 + 起终点），
不再复用 StationBuilder 的素材。

### 物品

| 物品 id | 用途 |
| --- | --- |
| `citygen:road_template_tool` | 框选区域，保存为道路模板；指定延伸方向与道路类型 |
| `citygen:road_builder_tool` | 选模板、点起点/终点，沿曲线平铺模板并写入道路数据库 |

**模板工具**

1. 右键点两下方块，设置角点 A / B（第三次点击重新从 A 开始）。
2. 潜行 + 右键打开 GUI：可以选列表里的已有模板来查看/覆盖，也可以填写名称、`X`/`Z` 延伸方向、
   道路类型（任意 `ResourceLocation`，默认 `citygen:double_concrete`），然后保存。
3. 模板写到 `config/citygen/road_templates/<name>.nbt`，元数据和结构本体在同一个文件里。
4. GUI 左侧是选中区域的**真实方块预览**（透视相机、原版模型与材质、深度遮挡），
   根据当前选择只画一条轴：选择 X 时红色箭头沿模型 X 方向，选择 Z 时蓝色箭头沿模型 Z 方向；
   箭头使用与方块相同的相机投影；离屏纹理按 GUI 坐标正确翻转 UV，确保模型与箭头方向一致。

**道路工具**

1. 潜行 + 右键打开 GUI，选择一个模板（模板自带的道路类型/延伸方向会一起被选中）。
2. 右键记录起点（同时记录玩家朝向，作为起点切线）。
3. 再从另一个方块右键：按 `起点 + 起点方向 → 终点 + 终点方向` 计算 `VanillaCurveData`
   （QUADRATIC）。方向按 22.5° 档记录（0° = 东、90° = 南），并像 StationBuilder 的
   MTR `Rail.getAngles` 一样根据两端连线自动做 180° 翻转。
4. **连续建设**：本段终点自动成为下一段起点（保留终点方向），可以一直右键延伸；
   按 **V**（默认键，可在“控制 → CityGen”里修改）停止连续建设，物品 tooltip 会显示当前按键名；
   也可以潜行 + 右键打开 GUI 后点“清除起点”。
5. 建设过程中会在世界内显示起点框、目标框、连接曲线以及起点/终点/Δ 坐标和长度文字；
   曲线与框都以方块中心为基准，每次点击还会在动作栏显示当前段信息和下一段起点。
6. 曲线处按 1 格横截面铺设，并在半格位置补两侧边缘块，避免整块模板直线弦铺造成的楔形缝隙。
7. 建成的道路写入当前维度的 `data/citygen_roads.dat`。

### 目录

```
common/src/main/java/cn/myfrank/citygen/
├── road/
│   ├── RoadTemplate.java            # 模板 + 元数据（名称/延伸轴/道路类型）
│   ├── RoadTemplateManager.java     # config/citygen/road_templates 读写
│   ├── RoadTemplateSummary.java     # 可网络传输的模板摘要
│   ├── RoadMath.java                # 起终点 → 曲线，切线、1 格采样
│   ├── VanillaCurveData.java        # 复用 StationBuilder 的曲线实现
│   ├── CurveData.java / LineCurve.java
│   ├── RoadBuilder.java             # 沿曲线平铺模板并落方块
│   ├── RoadSegment.java             # 一条道路的完整三维数据
│   └── RoadNetworkData.java         # 维度级 SavedData
├── items/RoadTemplateItem.java, RoadBuilderItem.java, RoadToolActions.java, RoadToolConfig.java
├── network/CityGenNetwork.java      # 逻辑频道（同 StationBuilder PlatformServices 思路）
├── gui/                             # 从 StationBuilder 复用的 GUI 框架
├── preview/PreviewScene.java        # 选区方块的精简快照（服务端抓取、网络传输）
└── client/
    ├── RoadTemplateScreen.java, RoadBuilderScreen.java, CityGenClient.java
    ├── RoadPreviewRenderer.java     # 世界内起点/终点框、连接曲线、坐标文字
    └── preview/
        ├── BlockPreviewRenderer.java   # 离屏 FBO + 原版方块渲染 + 轴箭头叠加
        └── BlockPreviewWidget.java     # 可直接放进 GuiPanel 的预览控件
```

### 方块预览渲染器（可复用）

![道路模板界面与方块预览](docs/preview.png)

> 上图为合成测试场景（17×1×6：石砖路缘 + 黑色混凝土 + 白色车道线）下的旧版界面截图；
> 当前实现只绘制选中的坐标轴，并修正离屏预览纹理的上下翻转，使 X/Z 箭头与模型坐标轴保持一致。

- `PreviewScene`：服务端抓取选区非空气方块并记录 `Block.getId(state)`，经网络发给客户端。
- `BlockPreviewRenderer`：绑定一个带深度缓冲的 `TextureTarget`，用透视相机和原版
  `BlockRenderDispatcher#renderSingleBlock` 渲染真实方块模型/材质，再把颜色纹理贴到 GUI 上。
  遮挡由深度缓冲保证，不需要手写排序或面剔除。
- `BlockPreviewWidget`：`GuiControl` 子类，任何 `GuiPanel` 布局里都能直接使用；
  只需要 `setScene(PreviewScene)`（可选 `setAxis(...)`）。
- 渲染结果按场景和控件尺寸缓存，只有换模板或窗口尺寸变化才会重绘；当前选中轴的箭头是 2D 叠加层，
  切换 X/Z 不会重绘方块，只会更新箭头的位置和方向。
- 预览最多 8000 个非空气方块 / 262144 体积；超过上限会标记 `truncated` 并在 GUI 中提示。

### 存档数据（为路口计算准备）

每个维度一份 `RoadNetworkData`（`citygen_roads`），每条 `RoadSegment` 保存：

- `id`、模板名、道路类型、模板延伸轴、道路宽度、中心线长度
- `start` / `end`
- `path`：沿中心线以 1 格为间隔采样的三维点列表

后续做路口时，只要取同一维度里两条 `RoadSegment` 的 `path + width` 求交即可，无需再扫描世界。

### 实现说明与当前限制

- 曲线计算直接复用 StationBuilder 的 `VanillaCurveData`（official mappings 下方法名一致）。
- 平铺按模板长度切段，每段以切线方向旋转本地坐标；方块位置支持任意角度，
  方块状态按最接近的 90° 旋转（原版 `Rotation` 的限制），所以楼梯/墙的朝向在斜弯处是近似的。
- 铺路会直接覆盖目标位置的方块（模板里的空气不会清除世界方块），适合在已平整的地面上使用。
- 建造在主线程同步完成，超长道路会有卡顿；后续可改成逐 tick 队列。
- 路口（交叉口）尚未实现，但数据模型已经按“中心线 + 宽度 + 类型”落盘。

## 版本与映射说明

- 两侧都固定使用 Mojang official mappings，所以 `common` 里的 Minecraft API 名字完全一致
  （例如 `MinecraftServer#loadLevel`、`ResourceLocation`）。
- Forge 使用 `47.4.10`（与现有 1.20.1 工程一致，构建缓存命中更快）。要升级只需改
  `forge/gradle.properties` 的 `forge_version`。
- ForgeGradle 6 需要 Gradle 8.x（wrapper 为 8.12.1）；Loom 需要 Gradle 9.x
  （wrapper 为 9.8.2）。因此两个平台是**两个独立 Gradle 构建**，由根目录 `build.py` 统一驱动。
- Fabric 侧原本的模板使用 Loom `1.19-SNAPSHOT`，该版本要求 **JDK 25**；为了让工程在常见的
  JDK 21 下即可构建，这里固定为 `1.16.3`（同样完整支持 1.20.1 + official mappings）。
  如果你的环境是 JDK 25，可以自行改回 `1.19-SNAPSHOT`。
- 两个加载器的 jar 是分开的，文件名分别为 `citygen-FABRIC-<version>+1.20.1.jar` 与
  `citygen-FORGE-<version>+1.20.1.jar`，不要混装。
