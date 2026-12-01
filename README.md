<h1 align="center">Meldrite</h1>

<p align="center">
  <a href="https://github.com/VasilyZa/Meldrite/actions/workflows/runtime.yml"><img src="https://github.com/VasilyZa/Meldrite/actions/workflows/runtime.yml/badge.svg?branch=1.20.1" alt="CI"></a>
  <img src="https://img.shields.io/badge/Minecraft-1.20.1-62a65a?logo=minecraft&logoColor=white" alt="Minecraft 1.20.1">
  <img src="https://img.shields.io/badge/Java-17--21-f89820?logo=openjdk&logoColor=white" alt="Java 17–21">
  <img src="https://img.shields.io/badge/Loader-Fabric-dbd0b4?logo=fabric&logoColor=black" alt="Fabric Loader">
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-GPL--3.0-blue" alt="GPL-3.0"></a>
</p>

## 这个项目是什么

Meldrite 是一个 Minecraft Java 版服务端，在同一个服务端进程里同时加载两类内容

- Fabric Mod，与原版 Fabric 服务端一样放在 `mods/` 目录
- Bukkit/Paper 插件，放在 `plugins/` 目录，由服务端提供的 API 适配层运行

普通 Fabric 服务端不能加载 Bukkit/Paper 插件，普通 Paper 服务端不能加载 Fabric Mod

Meldrite 的目标是让两者在同一个世界里共存，插件与 Mod 共享同一份世界、实体、玩家和注册表

当前主要开发目标是 `1.20.1-fabric`，使用 `paper-1.20.1` API Profile

仓库里也有 1.21.1 的目录，但只有入口和适配骨架，不能当作可用的 1.21.1 服务端

### 使用方式

1. 下载发行页的 `meldrite-<版本>.jar`，放进一个空目录
2. 用 JDK 17–21 启动，发行清单的 `javaFeature` 为 17，启动器低于该版本时直接报错。插件 JAR 含 Java 21 字节码时需要使用 Java 21

   ```bash
   java -Xms2G -Xmx6G -jar meldrite-1.20.1-fabric.jar nogui
   ```

   如果下载的是带完整版本号的文件，使用实际文件名

3. 首次启动会创建 `mods/`、`plugins/`、`libraries/meldrite/` 和 `eula.txt`，把 `eula.txt` 中的 `eula=false` 改成 `eula=true` 后再次启动
4. Mod 放进 `mods/`，插件放进 `plugins/`，重启服务端
5. `server.properties`、`bukkit.yml`、`spigot.yml`、`paper.yml` 位于服务端根目录，与对应的服务端软件同名同位置

依赖库在首次启动时从包内解出或按锁定清单下载到 `libraries/meldrite/`，之后按 SHA-256 复用，不需要 Gradle 或额外的安装器

### Forge 安装与启动

`1.20.1-forge` 同样使用 JDK 17–21，由 Meldrite 启动器调用官方 Forge 47.4.29 安装器并管理启动。安装时终端显示“正在安装 FML”等阶段提示，详细输出保存在 `logs/forge-install-<随机目录>/installer.log`，失败提示包含日志路径。

安装直接使用启动 Meldrite 的当前 JDK。启动器预先准备并校验官方依赖、Minecraft 服务端和 Mojang 映射，再执行预处理后的官方安装器。下载文件按固定摘要校验，slim、extra、SRG 和 patched 服务端按固定的 ZIP 条目名称、长度及解压内容 SHA-256 校验，兼容宿主 zlib 压缩字节差异。首次依赖下载详情写入 `logs/forge-bootstrap.log`，后续安装详情写入各次 `installer.log`。

官方安装在 `libraries/meldrite/forge/1.20.1-47.4.29/installation/` 内完成，运行库和参数文件通过官方摘要及内容校验后发布到 `libraries/`。默认 `run.sh`、`run.bat`、`user_jvm_args.txt` 随内部暂存目录清理。根目录中与官方模板完全一致的历史默认文件也会清理，用户定制文件按其原内容保留。服务端控制台与终端上色沿用 Meldrite 的公共实现。

Forge 启动链使用锁定的官方 SpongePowered Mixin 0.8.7，以支持共享接口 Mixin。启动器校验下载该运行库，并在 `libraries/meldrite/forge/1.20.1-47.4.29/launch_args.txt` 中绑定运行类路径。发行包嵌入与 Fabric 相同的四份锁定 JLine 3.25.1 原始 JAR，并在 JDK boot module layer 绑定 JLine 与官方 JNA 库。Meldrite 生成的日志配置位于同一缓存目录的 `log4j2.xml`，启动早期日志、JUL 和交互终端统一使用 Meldrite 格式。

### 插件与 Mod 的支持范围

- 插件通过锁定版本的 Paper API 运行，插件描述文件为 `plugin.yml` 或 `paper-plugin.yml`，`api-version` 支持 `1.19` 与 `1.20`
- 插件与 Mod 的权限检查可接入 Fabric Permissions API，安装 Mod 版 LuckPerms 后可用其命令管理 Bukkit 权限节点，服务端未提供 Vault 服务
- Paper API 基线在 `contracts/profiles/paper-1.20.1/`，实现状态逐项记录在本地 `contracts/targets/1.20.1-fabric/bindings.json`；清单收录某个符号并不表示实现了对应行为
- 插件启动成功只说明发现、类加载与启用流程完成，插件业务功能与客户端表现需要各自验证

### 给开发者

仓库使用 Gradle 多项目构建，Java 编写

源码分为通用模块、Paper API 适配、Minecraft 原生实现与发行打包四层，构建、契约审计与验证命令见下文

仓库登记 `1.20.1-fabric`、`1.20.1-forge` 和 `1.21.1-fabric`。Forge 47.4.29 接入共享 Paper 插件宿主、原生 Bridge、SRG 插件映射和业务 Mixin。1.21.1 使用 official mappings，提供入口与适配骨架。模块职责及 Loader 边界见 [Target 布局](docs/architecture/target-layout.md)。

## 构建目标

**Target = Minecraft 版本 + Mod Loader**，通过 `-Ptarget=<minecraft>-<loader>` 选择，默认 `1.20.1-fabric`；旧 `-Pmc` 已被拒绝。API Profile 单独标识插件 API 基线，负责 Paper API 锁和适配器。只登记有实际源码和构建入口的组合。

| Target | API Profile | 游戏运行 Java | 实现范围 |
| --- | --- | --- | --- |
| `1.20.1-fabric` | `paper-1.20.1` | 17–21 | 主要实现，有单 JAR 打包和独立运行集成套件 |
| `1.20.1-forge` | `paper-1.20.1` | 17–21 | Forge 47.4.29，共享宿主与原生端口、SRG 插件映射及业务 Mixin |
| `1.21.1-fabric` | `paper-1.21.1` | 21+ | 入口、适配、remap Mod 与清单骨架 |

以下依赖基线对应 `1.20.1-fabric`。

| 项目 | 值 |
| --- | --- |
| Minecraft | 1.20.1 |
| 模组加载器 | Fabric Loader 0.19.5 |
| Fabric API | 0.92.12+1.20.1 |
| 开发映射 | Mojmap（官方 Mojang mappings） |
| Fabric 映射生成与审计输入 | Yarn 1.20.1+build.10:v2 |
| Loom | 1.17.21 |
| Gradle Wrapper | 9.8.0 |
| 构建 daemon JDK | 21 |
| 公共字节码目标 | Java 17 |
| 发行清单 javaFeature | 17 |
| Paper API 契约 | 1.20.1-R0.1-20230921.165944-178 |
| Paper 上游提交 | 773dd724469bae89d0c2075edc3d1ddc8d5b0b18 |
| 控制台库 | JLine 3.25.1 |
| 许可证 | GPL-3.0 |

`build-logic` 中的 `meldrite.java` 约定统一设置工具链、`--release 17`、依赖锁定与 JUnit 5

`gradle/gradle-daemon-jvm.properties` 指定 daemon 使用 JDK 21，CI 同时安装 17 与 21 两套工具链

## 仓库结构

| 目录 | 内容 |
| --- | --- |
| `build-logic/` | `meldrite.java`、`meldrite.contract` 两个约定插件 |
| `modules/` | 通用模型、SPI、服务、调度器与插件运行时 |
| `adapters/` | Bukkit/Paper API 适配、门面与插件宿主 |
| `versions/` | 同版本 common 共享原生源码与插件映射，各 Loader Target 的入口、Mixin 配置和装配 |
| `distributions/` | 按 Target 组织的发行清单、依赖安装与可执行服务端启动器 |
| `contracts/` | Profile 依赖锁与 API 数据、Target 的本地实现契约、发布策略 |
| `build-tools/contracts/` | 契约、架构与发行审计工具，Gradle 项目 `:testkit-contract` |
| `testkit/` | 测试运行支持、集成任务与 fixture 构建配置 |
| `tools/` | 静态审计、代码生成与真实服务端验证脚本 |
| `docs/` | ADR、兼容性说明与运维文档 |
| `compat-packs/` | 兼容包元数据与入口 |

`settings.gradle.kts` 读取 [gradle/targets.json](gradle/targets.json)，注册共享项目和各 Target 的 bridge、bootstrap 与发行项目

Gradle 项目名与目录名不总相同，例如 `:paper-1201` 对应 `adapters/paper-1.20.1`

## 原生源码复用范围

1.20.1 common 的 main 与 vector 源集维护 Craft、hook、compat、console、perf、bridge 与 Paper 扩展类型，以及共享宿主装配、插件路由和反射资源生成。源码目录与 Loader 职责见 [Target 布局](docs/architecture/target-layout.md)。

共享 Craft、原生兼容、Mixin、控制台、性能内核与 `NativeServerComposition` 位于 common/bootstrap，原生端口及 `VersionBridgeBundle` 位于 common/bridge。两个 Target 各自保留 Loader 入口、映射和加载域绑定，并分别编译、处理资源及生成生产运行映射。

## 通用模块

| Gradle 项目 | 目录 | 主要类型 |
| --- | --- | --- |
| `:foundation` | `modules/foundation` | `ResourceKey`、`CapabilitySet`、`Diagnostic`、`EntityHandle`、`ItemSnapshot` |
| `:bridge-spi` | `modules/bridge-spi` | `BridgeBundle`、`ExecutionPort`、`WorldPort`、`EntityPort`、`RegistryPort` |
| `:plugin-spi` | `modules/plugin-spi` | `PluginDescriptor`、`LoadPlan`、`PluginScope`、`ClassTransform`、`GlobalLibraryAccess` |
| `:plugin-runtime` | `modules/plugin-runtime` | `PluginDiscovery`、`DependencyPlanner`、`PluginController`、`PluginState` |
| `:plugin-classloading` | `modules/plugin-classloading` | `PluginLoaderEngine`、`ApiAuthority`、`PluginRealm`、`LibraryRealm` |
| `:api-services` | `modules/api-services` | `ServiceDirectory` 与 11 个领域 Service |
| `:craft-common` | `modules/craft-common` | `FacadeFactory`、`WrapperCache`、`WorldDelegate`、`EntityDelegate` |
| `:registry` | `modules/registry` | `RegistryCatalog`、`RegistrySnapshot`、`ReloadCoordinator` |
| `:adventure` | `modules/adventure` | `AudienceService`、`ComponentCodec`、`MessagePolicy` |
| `:events` | `modules/events` | `EventCoordinator`、`EventPolicy`、`ListenerRegistry` |
| `:scheduler` | `modules/scheduler` | `TickScheduler`、`AsyncScheduler`、`ComputeService`、`WorkerSettings` |
| `:commands` | `modules/commands` | `CommandRegistry`、`CommandDispatcher`、`PermissionPolicy` |
| `:bootstrap-common` | `modules/bootstrap-common` | `BootstrapCoordinator`、`DistributionVerifier`、`StartupBanner`、`StartupWatchdog` |
| `:extension-api` | `modules/extension-api` | `InteropServices`、`ContentAccess`、`ServerExecutor` |
| `:remap-engine` | `modules/remap-engine` | `RemapPlanner`、`BytecodeRemapper`、`ReflectionRewritePolicy`、`RemapCache` |
| `:compatibility-spi` | `modules/compatibility-spi` | `CompatibilityPack`、`CompatibilityContext`、`CompatibilityStage` |
| `:compatibility-engine` | `modules/compatibility-engine` | `PackMatcher`、`PackPlanner`、`PackAudit` |

依赖边界记录在 `contracts/architecture-rules.json`，`verifyArchitecture` 按该文件检查项目依赖、外部依赖与常量池中的禁用前缀

## 版本实现

### 1.20.1 共享 Mojmap 源码

`versions/v1_20_1-common/bridge` 和 `versions/v1_20_1-common/bootstrap` 经 `sourceSets` 分别纳入 `1.20.1-fabric`、`1.20.1-forge` 的 bridge 和 bootstrap 项目，由两个 Target 各自编译与重映射。共享目录承载同版本原生实现，Loader 入口、生命周期接线和发行配置位于对应 Target。

| 共享目录 | 内容 |
| --- | --- |
| `versions/v1_20_1-common/bridge` | `ExecutionBridge`、`LifecycleBridge`、`HookGateway`、原生端口与数据 codec |
| `versions/v1_20_1-common/bootstrap` | Craft 实现、原生兼容、共享 Mixin、控制台与性能内核 |
| `versions/v1_20_1-common/mappings` | legacy 插件映射资源、生成工具、来源与哈希 |
| `versions/v1_20_1-common/access` | Mojmap 访问定义，生成 Fabric AW 与 Forge AT |

开发源码使用 Mojmap。共享插件表以 intermediary 作为中立存储规范，资源路径为 `meldrite/mappings/1.20.1/`。Fabric 的 MappingResolver 与 Forge 的 `ForgeRuntimeMappings` 分别注入 `LegacyMappings.RuntimeNamespace`，将插件类名、成员名和 NMS 反射映射到实际运行命名空间。插件和反射资源缓存按 Target 隔离。

共享 `VersionBridgeBundle` 装配 execution、lifecycle、世界、实体、注册表、物品与数据端口，`NativeServerComposition` 接入 ProfileBootstrap、CraftServer、原生门面和网关。Forge 已接入容器与配方、实体状态、维度传送、权限、伤害和酿造业务，当前批次及性能路径的验证范围按各自产物与执行记录维护。

### 1.20.1 Fabric

| Gradle 项目 | 目录 | 内容 |
| --- | --- | --- |
| `:paper-1201` | `adapters/paper-1.20.1` | Bukkit/Paper 门面、事件、命令、调度器、物品工厂、插件宿主与兼容变换 |
| `:v1201-bridge-fabric` | `versions/v1_20_1-fabric/bridge` | 编译 common/bridge，装配原生端口、数据 codec 与事件网关 |
| `:v1201-bootstrap-fabric` | `versions/v1_20_1-fabric/bootstrap` | 编译 common/bootstrap，提供 Fabric 入口、装配根、Loader 专属实现与 Mixin 配置 |
| `:mc1201-fabric` | `distributions/mc-1.20.1-fabric` | 依赖安装、运行类路径、可执行服务端 JAR |

- `versions/v1_20_1-fabric/bootstrap/src/main/resources/meldrite.mixins.json` 登记 554 个 Mixin，其中 common 537 项，配置插件为 `dev.meldrite.v1201.hook.MeldriteMixinPlugin`，访问放宽文件为 `meldrite.accesswidener`
- `versions/v1_20_1-fabric/craft-bindings/craft-abi.json` 记录 Craft 类名与原生句柄的对应关系
- `versions/v1_20_1-common/mappings` 存放 `legacy-names.bin.gz`、`reflection-names.tiny.gz`、被拒绝成员清单与生成工具，`provenance.properties` 记录输入来源与哈希
- `versions/v1_20_1-fabric/mappings` 保存 Fabric 专属 namespace graph、mapping lock、Craft 别名与 Yarn probe 工具

### 1.20.1 Forge

Forge 47.4.29 使用 ForgeGradle 7.0.41、Renamer 1.1.8、Mavenizer 0.5.21，与 Fabric 共用唯一根 Gradle 9.8.0 工程。`:v1201-bridge-forge` 和 `:v1201-bootstrap-forge` 直接消费 common 源码，生产运行采用 SRG。`:mc1201-forge` 打包独立启动器、官方安装器与运行参数。

实际链路为 Forge 入口 → ServerAboutToStartEvent → Target VersionComposition → common VersionBridgeBundle/NativeServerComposition → ProfileBootstrap/PluginController。ServerStartedEvent 启用 POSTWORLD 插件，tick START 驱动调度，关闭回调和原生兜底释放宿主资源。ModLauncher 模块层、全局库 fallback、SRG resolver、Forge 事件协调和 Capability 由 Forge 专属实现绑定。业务配置登记 534 个 common 和 1 个 Target 专属 Mixin，生命周期配置登记 52 个 Target 专属项，合计 587 项。接线覆盖世界存储、容器配方、实体状态、维度传送、权限、伤害、酿造、转换、插件世界生命周期、modern 世界生成及原生 ABI。

### 1.21.1 Fabric

1.21.1 已改用 `officialMojangMappings()`，当前提供入口、适配与发行骨架，原生业务功能仍待实现

| Gradle 项目 | 路径 | 内容 |
| --- | --- | --- |
| `:v1211-bootstrap-fabric` | `versions/v1_21_1-fabric/bootstrap` | `MeldriteInitializer` 注册 `SERVER_STARTED`、`SERVER_STOPPING` 并记录运行状态；Mixin 和 access widener 配置无实际条目 |
| `:v1211-bridge-fabric` | `versions/v1_21_1-fabric/bridge` | `VersionBridge` 返回版本号并合并内存中的数据映射，不是已接入游戏的组件 codec |
| `:paper-1211` | `adapters/paper-1.21.1` | `ProfileFactory`、`EventFactory`、`PaperProviderAdapter`、`CommandLifecycleAdapter`、`RegistryAdapter` |
| `:mc1211-fabric` | `distributions/mc-1.21.1-fabric` | `DistributionDescriptor` 与 remap Mod、生成清单的任务；源 `distribution.json` 的 artifact 哈希为空 |

`hook-manifest.json` 声明的 `block-break.pre-commit` 与 `native-data.component-codec` 没有对应的 Mixin 实现，`craft-abi.json` 也只是声明。见 [Target 布局与迁移参考](docs/architecture/target-layout.md)

`versions/v1_21_1-fabric` 与 `adapters/paper-1.21.1` 的模块以 Java 21 为目标，`contracts/profiles/paper-1.21.1` 包含该 profile 的 API 索引、delta、生命周期与插件生命周期文件

## 1.20.1 Fabric 启动流程

1. `ServerLauncher.main` 读取 `META-INF/meldrite/bundle.properties`，检查 Target、Loader、Minecraft 版本、Profile 与 `javaFeature`，调用通用 `modules/bootstrap-common` 的 `DependencyInstaller.install` 把依赖写入 `libraries/meldrite/<sha256>/<文件名>`
2. 设置 `fabric.gameJarPath`、`fabric.addMods`、`java.class.path`，通过 `RuntimeClasspath` 把已验证 JAR 加入系统类加载器搜索路径
3. 调用 `net.fabricmc.loader.impl.launch.server.FabricServerLauncher`
4. Fabric 加载 `meldrite` 模组，`MeldriteInitializer.onInitialize` 安装控制台日志与权限桥接，注册命令与生命周期回调
5. `SERVER_STARTING` 阶段由 `VersionComposition.start` 依次执行原生绑定、`DistributionVerifier.verify`、`BootstrapCoordinator` 的阶段推进、`ProfileBootstrap` 的发现、bootstrap、加载与启用
6. `SERVER_STARTED` 阶段执行 `HookHealthVerifier.verify` 与 `worldsReady`，随后进入 `READY`
7. `SERVER_STOPPING` 阶段关闭审计执行器与装配根

`BootstrapCoordinator.Phase` 的取值为 `NEW`、`DISTRIBUTION_VERIFIED`、`TRANSFORMS_REGISTERED`、`SERVICES_BOUND`、`PLUGINS_DISCOVERED`、`PLUGIN_BOOTSTRAP`、`PLUGINS_LOADED`、`STARTUP_ENABLED`、`WORLDS_READY`、`READY`、`STOPPING`、`STOPPED`、`FAILED`

两个 Target 共用 `VersionBridgeBundle.create` 装配 `BridgeBundle`，`execution`、`registry`、`eventIngress`、`itemCodec`、`networkAudience`、`world`、`entity`、`dataFix`、`serverLifecycle` 为 `Optional.of`，`commandTree` 与 `inventory` 为 `Optional.empty()`。`networkAudience` 通过共享 `NativeAudienceTransport` 在原生主线程发送系统消息、action bar、标题、tab 列表及 boss bar 数据包。`SignedMessageContext` 与 `NativeSignedChat` 保留完整原生签名消息，bound chat 沿真实 CHAT_TYPE 注册表与 `OutgoingChatMessage` 发送。`dataFix` 已接入原生 DFU，支持命名二进制 NBT 的 raw/GZIP 编码及向前数据版本转换，校验源和目标 schema，并保留根名称及 Mod 扩展字段。Mod 自定义数据迁移边界继续独立验证

能力集合包含 `execution.primary`、`server.lifecycle.start-stop`、`events.block-break`、`hook.block-break.pre-commit`、`registry.snapshot`、`item.nbt-opaque`、`datafix.identity`

## 发行包与运行

`./gradlew :mc1201-fabric:assemble -Ptarget=1.20.1-fabric` 打包输出到 `distributions/mc-1.20.1-fabric/build/server/`：短文件名为 `meldrite-1.20.1-fabric.jar`，另有带完整发行版本号的文件副本

该 JAR 的 `Main-Class` 为 `dev.meldrite.distribution.mc1201.ServerLauncher`，`Launcher-Agent-Class` 为 `dev.meldrite.distribution.mc1201.RuntimeClasspath`

```bash
java -Xms2G -Xmx6G -jar meldrite-1.20.1-fabric.jar nogui
```

- 启动器在参数中没有 `nogui` 或 `--nogui` 时自动追加 `nogui`
- 运行目录下的 `mods/` 与 `plugins/` 在启动时创建
- 依赖缓存位于 `libraries/meldrite/`，按 SHA-256 与文件大小校验后复用，缺失或校验失败时从发行清单记录的 URL 下载
- `eula.txt` 由原版服务端生成，发行清单的 `eulaPath` 指向该文件，首次启动后修改为 `eula=true` 并再次启动
- Windows 上 JVM 原生类路径接口对非 ASCII 与超长路径有限制，启动器会把受影响的 JAR 按 SHA-256 复制到 `java.io.tmpdir/meldrite-runtime/` 并复用同一份字节，可用 `-Djava.io.tmpdir=<短 ASCII 路径>` 指定临时目录

## 控制台

1.20.1 Fabric 与 Forge 共用 common 中的 `DedicatedConsole`、`ConsoleLogging`、JLine 3.25.1 和启动横幅。`DedicatedConsole` 接管专用服务端的 stdin 读取，命令交给原生 dispatcher 执行。

- `--nojline` 关闭 JLine，`--noconsole` 关闭 stdin 命令输入，两个参数由 `MainConsoleOptionsMixin` 在解析前移除
- 交互模式提供方向键编辑、历史回溯、Tab 补全与语法着色，历史写入运行目录的 `.console_history`
- Ctrl+C 触发正常停服，Ctrl+D 只关闭输入
- `ConsoleText` 把 `§` 颜色与 RGB 序列转换为 ANSI，`-Dterminal.ansi=false` 关闭转换
- 日志统一为 `[HH:mm:ss] [线程名/级别]: 消息`，JUL 的 INFO、WARNING、SEVERE 映射为 INFO、WARN、ERROR
- `ConsoleLogging` 把 JUL 与标准输出、标准错误接入同一 Log4j 上下文，日志在输入行上方重绘

| 命令 | 权限 | 作用 |
| --- | --- | --- |
| `/meldrite version` | 无 | 输出 Meldrite、Minecraft、当前 Loader、Java 版本 |
| `/meldrite workers` | 等级 2 | 输出异步线程、队列、完成数、拒绝数、计算并行度与向量宽度 |
| `/meldrite audit` | 等级 2 | 在单个后台线程执行原生 ABI 结构审计，报告写入 `reports/meldrite/native-abi.json` |

两个 1.20.1 Target 通过 common 的 `MeldriteCommands` 提供上述命令，版本和 ABI 报告采用所属 Target 的 Loader 身份与运行映射。

`CraftCommandMap` 把原生命令根同步到 Bukkit 命令表，`BukkitCommandTree` 把 Bukkit 命令投影回 Brigadier，`CraftServer.syncCommands` 在命令变化后重新发布并推送在线玩家的命令树

## 插件加载

| 阶段 | 实现 |
| --- | --- |
| 发现 | `PluginDiscovery` 读取 `paper-plugin.yml` 与 `plugin.yml`，计算完整 SHA-256，描述文件解析按排序顺序回到调用线程 |
| 依赖规划 | `DependencyPlanner` 生成 `LoadPlan`，`PluginController` 校验宿主与计划一致 |
| 类加载 | `PluginLoaderEngine` 为每个插件建立 `PluginRealm`，`ApiAuthority` 以锁定的 API 类路径作为定义权威 |
| 变换 | `LegacyNameTransform`、`EntityAbiTransform`、`LegacyTextConstructorTransform`、`WorldSpawnAbiTransform` 在 `ClassTransform` 阶段执行 |
| 生命周期 | `PluginController` 的 `PREPARE`、`CONSTRUCT`、`LOAD`、`ENABLE`、`DISABLE`、`CLEANUP` 步骤串行执行 |
| 重载 | `ProfileServer.reload` 分阶段执行配置重载、类加载器退役、插件清理、资源重载、重新发现与启用，日志记录在 `Meldrite.Reload` |

- `PluginState` 取值为 `RESOLVED`、`CONSTRUCTED`、`LOADED`、`ENABLED`、`DISABLING`、`DISABLED`、`FAILED`、`BLOCKED_DEPENDENCY`
- `ProfileBootstrap` 的 `discover`、`bootstrapPlugins`、`loadPlugins`、`enableStartup`、`worldsReady` 均在主线程调用，非主线程调用抛出 `PROFILE_BOOTSTRAP_OFF_PRIMARY`
- 插件异步任务由 `AsyncScheduler` 承载，队列满时拒绝提交
- `MeldriteConfiguredClassLoader` 实现 `ConfiguredPluginClassLoader`，`libraryLoader` 字段指向插件私有依赖域，`InternalAccessDetector` 索引库中的内部访问，`GlobalLibraryRegistry` 处理运行时全局库

## 契约与审计

| 路径 | 内容 |
| --- | --- |
| `contracts/locks/paper-1.20.1.lock.json` | Paper API 根坐标、解析版本、URL、SHA-256、传递依赖 |
| `contracts/locks/paper-1.21.1.lock.json` | 1.21.1 profile 的对应锁 |
| `contracts/locks/tools.lock.json` | 构建工具依赖锁 |
| `contracts/locks/console-3.25.1.lock.json` | JLine 构件与哈希 |
| `contracts/profiles/paper-1.20.1/api-index.json` | 45 个构件的类与符号清单索引，合计 472025 个符号 |
| `contracts/profiles/paper-1.20.1/runtime-providers.json` | 服务端提供给插件的运行库版本、来源与 SHA-256 |
| `contracts/profiles/paper-1.20.1/internal-access-policy.json` | 反射改写策略与失败码 |
| `contracts/targets/<target>/` | 该 Target 的本地 `bindings.json`、`capabilities.json`、`domain-batches.json`、`evidence.json` 与 `evidence-reports/`，保持 Git 忽略 |
| `contracts/release-policy.json` | 发行审计使用的 Target → Profile 映射与 EULA 策略 |
| `contracts/architecture-rules.json` | 每个模块允许的项目依赖、外部依赖与禁用前缀 |

`build-tools/contracts` 提供 `ContractAudit`、`LockVerifier`、`ArchitectureVerifier`、`ReleaseVerifier`、`ArtifactLocker`、`ApiInventory`、`BindingVerifier`、`CapabilityWorklist`、`ProfileAdapterGenerator` 与 `CompatibilityReport`

`ProfileAdapterGenerator` 从 ABI 清单生成接口实现骨架，可确定的签名生成类型化覆写，无法确定的返回类型与泛型替换直接拒绝，不生成反射代理

旧本地生成表需要从 Profile 目录显式迁移到对应 Target，API 数据仍留在 Profile。不要用重新初始化覆盖绑定，也不能只更新旧 `PASS` 的哈希来通过审计；应重新运行同一 Target 的行为场景并出具新证据。详见 [生成表迁移](docs/architecture/target-layout.md#迁移旧本地生成表)。

## 构建与验证命令

以下命令在仓库根目录执行

| 目的 | 命令 |
| --- | --- |
| 准备锁定依赖缓存 | `python3 .github/scripts/prepare-build.py` |
| 仅检查现有缓存 | `python3 .github/scripts/prepare-build.py --check-cache` |
| 编译单个模块 | `./gradlew :foundation:compileJava --configure-on-demand` |
| 运行单个模块测试 | `./gradlew :foundation:test --configure-on-demand` |
| 构建 1.20.1 可执行服务端 | `./gradlew :mc1201-fabric:assemble -Ptarget=1.20.1-fabric --configure-on-demand` |
| 运行共享测试和所选 Target 的测试 | `./gradlew :testTarget -Ptarget=1.20.1-fabric --configure-on-demand` |
| 运行本地集成场景（仅 1.20.1 Fabric） | `./gradlew :integrationTest -Ptarget=1.20.1-fabric -Pmodset=fixture -Pscenario=all` |
| 按 Profile 校验锁定的依赖 | `./gradlew :verifyContractArtifacts -Pprofile=paper-1.20.1 --configure-on-demand` |
| 按 Target 校验 API 清单、绑定与证据 | `./gradlew :verifyContracts -Ptarget=1.20.1-fabric --configure-on-demand` |
| 校验模块依赖边界 | `./gradlew verifyArchitecture --configure-on-demand` |
| 显式生成清单和初始绑定（非迁移命令） | `./gradlew generateContracts -Ptarget=1.20.1-fabric --configure-on-demand` |
| 按 Profile 更新依赖锁（仅限有意更新） | `./gradlew lockContracts -Pprofile=paper-1.20.1 --configure-on-demand` |
| 差异格式检查 | `git diff --check` |

- `verifyContracts` 和 `verifyRelease` 按 Target 派生 Profile；显式传入的 `-Pprofile` 或发行审计的 `-Pdistribution` 必须匹配。静态审计、打包与真实服务端行为各有验证范围，行为证据按实际执行的 Target 记录
- 发行版本号由日期、Git 提交数、Target 与通道组成，形如 `2026.11.14.47-1.20.1-fabric-release`
- 日期按 Asia/Shanghai 生成，通道取 `dev`、`release`、`pre-release`，通过 `-Pmeldrite.channel` 选择
- 无 Git 历史时可用 `-Pmeldrite.buildDate` 与 `-Pmeldrite.commitCount` 指定
- 每次发行构建只选择一个 Target；Target 所属项目的 `assemble`、`remapJar`、`runServer` 在选择不匹配时失败

## 运行时参数

| 属性或环境变量 | 默认 | 作用 |
| --- | --- | --- |
| `-Dmeldrite.async.threads` | 自动 | 插件异步线程数，手动范围 1–64 |
| `-Dmeldrite.async.queue-capacity` | 自动 | 异步任务队列上限，手动范围 1–65536 |
| `-Dmeldrite.compute.threads` | 自动 | 纯计算并行度，手动范围 1–64 |
| `-Dmeldrite.compute.minimum-batch` | 4096 | 计算分片的最小输入量 |
| `-Dmeldrite.discovery.threads` | 自动 | 插件 JAR 读取与哈希线程数，手动范围 1–16 |
| `-Dmeldrite.vector.disabled` | false | 关闭 Vector API 内核，回退标量实现 |
| `-Dmeldrite.performance.disabled` | false | 关闭 `fluid`、`tracking`、`path-index`、`snapshot-copy`、`collision-cache` 五项可选优化 |
| `-Dmeldrite.performance.experimental` | false | 显式启用上述五项可选优化，Forge 默认关闭，Fabric 默认开启，各项 disabled 参数继续优先 |
| `-Dmeldrite.performance.<name>.disabled` | false | 单独关闭 `fluid`、`tracking`、`path-index`、`snapshot-copy`、`collision-cache` |
| `-Dmeldrite.abi.requests` | 未设置 | 原生 ABI 审计的外部请求清单路径 |
| `-Dmeldrite.console.enabled` | true | 由 `--noconsole` 设为 false |
| `-Dmeldrite.console.jline` | true | 由 `--nojline` 设为 false |
| `-Dterminal.ansi` | 未设置 | 设为 false 时关闭控制台 ANSI 转换 |
| `MELDRITE_PROFILE` | `paper-1.20.1` | 发行校验读取的 profile 名 |
| `MELDRITE_DISABLE_LIFECYCLE` | false | 移除 `server.lifecycle.start-stop` 能力与生命周期端口 |

自动值的计算规则见 `WorkerSettings.resolve`：

- 并发名额上限为 `min(64, 最大堆 / 256 MiB)`
- 异步线程取 `min(名额, min(8, max(1, 处理器数 / 2)))`
- 计算并行度取 `min(名额, min(16, max(1, 处理器数 / 2)))`
- 队列容量取 `max(32, 异步线程数 * 8)`
- `PluginDiscovery.scanThreads` 的自动值为 `min(4, max(1, 处理器数 - 1))`
- `ComputeService.forEach` 在剩余堆低于 `min(256 MiB, 最大堆 / 8)` 时按串行执行

## 测试与验证工具

测试源码、fixture 与部分 probe 工具和输入由 `.gitignore` 排除，运行相应任务前需准备本地输入

克隆后的仓库可能没有测试源码，此时对应任务为 `NO-SOURCE`

| 工具 | 用途 |
| --- | --- |
| `tools/verify-executable-server.py` | 启动重定位后的发行 JAR，验证首次启动、世界保存与同世界重启 |
| `tools/probe-console-pty.py` | 在真实 PTY 中驱动 JLine 控制台，不启动 Minecraft，配合 `:v1201-bootstrap-fabric:consoleProbeClasspath` |
| `tools/probe-production-mixins.py` | 用真实 Mod JAR 加载发行包的 Mixin 目标 |
| `tools/audit-native-extensions.sh` | 扫描插件 JAR 的原生与 Paper 内部成员引用，可导出运行时审计请求清单 |
| `tools/audit-plugin-apis.sh` | 统计 Bukkit API 调用点与显式拒绝路径，`--self-test` 运行自检 |
| `tools/audit-craft-sources.mjs` | 对照上游 Craft 源码与本地实现 |
| `tools/fabric-mod-parity.py` | 在 stock Fabric 与 Meldrite 上运行同一 Mod 集合与探针 |
| `tools/fabric-baseline.mjs` | 采集 stock Fabric 基线 |
| `tools/compile-entity-subtypes.mjs` | 编译实体子类型探针 |
| `tools/GenerateEntityApi.java`、`GenerateCraftPlayer.java`、`GenerateCraftBlockData.java`、`GenerateCraftBlockTemplates.java` | 生成门面与方块数据代码 |
| `versions/v1_20_1-common/mappings/tools/regenerate.sh` | 重新生成同版本共享 legacy 插件映射资源 |

`verify-executable-server.py` 面向 `1.20.1-fabric` 的可执行 JAR，参数见 `--help`，报告默认写入 `build/reports/meldrite/executable-server/`

契约与发行审计把过程日志写入 `build/reports/meldrite/<task>/<target>/process.log`，并以进程退出码判断审计结果

## CI

`.github/workflows/runtime.yml` 在推送与拉取请求时分别构建 `1.20.1-fabric` 与 `1.20.1-forge` 发行 JAR，按 Loader 校验归档、生成 SHA-256 并上传带 Target 身份的产物

手动触发时可选 `dev`、`release`、`pre-release` 通道，非 `dev` 通道在构建成功并校验产物后分别创建 Target Release。稳定版的 Latest 保持指向 Fabric，以兼容锁定依赖的发行归档恢复入口

## 许可证

项目采用 [GNU GPL v3](LICENSE)

CraftBukkit 相关代码的额外声明见 [UPSTREAM-CraftBukkit-LICENSE.txt](versions/v1_20_1-common/bootstrap/UPSTREAM-CraftBukkit-LICENSE.txt)
