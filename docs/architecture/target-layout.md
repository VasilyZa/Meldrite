# 构建 Target 与 API Profile

**Target = Minecraft 版本 + Mod Loader**，ID 形如 `<minecraft>-<loader>`。它决定原生 bridge、bootstrap、映射、运行时 Java 要求和发行包。**API Profile** 是插件侧 API 基线（例如 `paper-1.20.1`），决定 Paper API 锁、API 清单和适配器。同一 API Profile 可被同 Minecraft 版本的多个真实 Target 复用，每个 Target 绑定一个 Profile。

[gradle/targets.json](../../gradle/targets.json) 是 Target 注册表，[settings.gradle.kts](../../settings.gradle.kts) 据此注册 Gradle 项目。[BuildTarget](../../modules/foundation/src/main/java/dev/meldrite/foundation/BuildTarget.java) 表示运行侧的 Minecraft/Loader 身份，不把 Gradle 项目名或 API Profile 编进这个值。

| Target | Loader | API Profile | 游戏运行 Java | 实现范围 |
| --- | --- | --- | --- | --- |
| `1.20.1-fabric`（默认） | Fabric | `paper-1.20.1` | 21+（`javaFeature=21`） | 主要实现，有可执行服务端打包和独立的运行集成套件 |
| `1.20.1-forge` | Forge 47.4.29 | `paper-1.20.1` | 21+（`javaFeature=21`） | 同版本共享 Mojmap 源码，独立编译与生产重映射，接入共享 Paper 宿主、原生端口、业务 Mixin 和 Forge 平台差异 |
| `1.21.1-fabric` | Fabric | `paper-1.21.1` | 21+（`javaFeature=21`） | Fabric 生命周期入口、bridge/adapter 骨架、remap Mod 与发行清单；无单 JAR 启动器或同等行为覆盖 |

注册表按实际源码和构建入口登记组合。1.20.1 Fabric 与 Forge 共享同版本原生主体，各自管理 Loader 入口、运行命名空间、加载域和发行。功能契约及行为证据按 Target 维护。1.21.1 Fabric 提供独立的入口、适配与发行骨架。

## 目录与 Gradle 项目迁移表

旧路径用于迁移对照。资源与锁随所属目录移动，其归属按注册表及构建定义维护。

| 用途 | 旧目录 | 新目录 | 旧 Gradle 项目 | 新 Gradle 项目 |
| --- | --- | --- | --- | --- |
| 1.20.1 Target 根目录 | `versions/v1_20_1/` | `versions/v1_20_1-fabric/` | — | — |
| 1.20.1 共享 bridge 源码 | `versions/v1_20_1/bridge/` | `versions/v1_20_1-common/bridge/` | `:v1201-bridge` | `:v1201-bridge-fabric`、`:v1201-bridge-forge` 经 `sourceSets` 编译 |
| 1.20.1 共享 bootstrap 源码 | `versions/v1_20_1/bootstrap/` | `versions/v1_20_1-common/bootstrap/` | `:v1201-bootstrap` | `:v1201-bootstrap-fabric`、`:v1201-bootstrap-forge` 经 `sourceSets` 编译 |
| 1.20.1 共享插件映射、生成工具与来源 | `versions/v1_20_1/mappings/` | `versions/v1_20_1-common/mappings/` | — | — |
| 1.20.1 打包插件映射资源 | `versions/v1_20_1/mappings/resources/meldrite/mappings/1.20.1/` | `versions/v1_20_1-common/mappings/resources/meldrite/mappings/1.20.1/` | — | — |
| 1.20.1 Fabric 运行映射元数据 | `versions/v1_20_1/mappings/` | `versions/v1_20_1-fabric/mappings/` | — | — |
| 1.20.1 Craft ABI 清单 | `versions/v1_20_1/craft-bindings/` | `versions/v1_20_1-fabric/craft-bindings/` | — | — |
| 1.20.1 发行与启动器 | `distributions/mc-1.20.1/` | `distributions/mc-1.20.1-fabric/` | `:mc1201` | `:mc1201-fabric` |
| 1.21.1 Target 根目录 | `versions/v1_21_1/` | `versions/v1_21_1-fabric/` | — | — |
| 1.21.1 bridge | `versions/v1_21_1/bridge/` | `versions/v1_21_1-fabric/bridge/` | `:v1211-bridge` | `:v1211-bridge-fabric` |
| 1.21.1 bootstrap | `versions/v1_21_1/bootstrap/` | `versions/v1_21_1-fabric/bootstrap/` | `:v1211-bootstrap` | `:v1211-bootstrap-fabric` |
| 1.21.1 发行骨架 | `distributions/mc-1.21.1/` | `distributions/mc-1.21.1-fabric/` | `:mc1211` | `:mc1211-fabric` |
| Paper 1.20.1 adapter（不变） | `adapters/paper-1.20.1/` | `adapters/paper-1.20.1/` | `:paper-1201` | `:paper-1201` |
| Paper 1.21.1 adapter（不变） | `adapters/paper-1.21.1/` | `adapters/paper-1.21.1/` | `:paper-1211` | `:paper-1211` |

`versions/v1_20_1-common/bridge` 和 `versions/v1_20_1-common/bootstrap` 是同版本共享 Mojmap 源目录，注册表通过 `sharedNativeDirectory` 定位。构建约定经 `sourceSets` 将其分别纳入 Fabric、Forge 两个 Target 的 bridge 和 bootstrap 项目，由各自工具链编译和重映射。common/bridge 的 `VersionBridgeBundle` 统一创建 ExecutionBridge、LifecycleBridge、HookGateway、世界、实体、注册表和数据端口，common/bootstrap 的 `NativeServerComposition` 装配 ProfileBootstrap、CraftServer、原生门面、调度和关闭资源。Loader 入口、运行命名空间转换、加载域与生命周期事件绑定位于各 Target。

1.20.1 的同版本原生主体位于 common，开发源码使用 Mojmap。`MeldriteNativeSources.kt` 向 Target 已有源集加入 common Java/resources，common 的 vector 目录由实际建立的 vector 源集消费。`versions/v1_20_1-common/access/meldrite.accesswidener` 统一维护 Mojmap 访问定义，`MeldriteNativeAccess.kt` 生成 Fabric AW 与 Forge AT，各 Target 的派生文件位于 `build/generated/meldrite/native-access/<target>/`。

根工程固定 Gradle 9.8.0，Fabric 使用 Loom 1.17.21 与 officialMojangMappings，Forge 使用 ForgeGradle 7.0.41、Renamer 1.1.8、Mavenizer 0.5.21 与 official mappings。Forge 直接编译 common，输出目录、映射缓存和生产重映射归属自身 Target。

共享 Craft 实现的上游声明见 [UPSTREAM-CraftBukkit-LICENSE.txt](../../versions/v1_20_1-common/bootstrap/UPSTREAM-CraftBukkit-LICENSE.txt)。

通用模型、服务和 SPI 继续放在 `modules/`，不复制插件运行时。所有登记项目都可供静态检查，Target 项目的归属由注册表固定，不随 `-Ptarget` 改变。构建守卫在 Target 所属项目的 `assemble`、`remapJar`、`runServer` 执行前检查两者是否匹配。旧 `-Pmc` 已被拒绝；用 `-Ptarget=1.20.1-fabric` 等 ID 选择。一轮发行构建只选择一个 Target，不用根 `assemble` 同时打包两份。

用 `testTarget` 或 `fixtureTestTarget` 聚合共享和所选 Target 的测试，不用会递归选择子项目同名任务的裸 `test` / `fixtureTest`。模块测试仍可通过完整 Gradle 任务路径运行；`verifyArchitecture` 仍检查所有已注册项目，并检查 Loom 的嵌套项目依赖没有跨 Target。

并行构建中的依赖解析由所属项目任务负责。Fabric bootstrap 的 `distributionLibraries` 输出含 SHA-256 的运行库清单，发行模块读取后核验。各项目的 `architectureProjectGraph` 输出自身 compile/runtime 图，根 `verifyArchitecture` 汇总检查。根审计工具通过根项目的 `contractAuditClasspath` 解析。

## 不随目录改名的运行时边界

- **Java**：Gradle daemon 仍为 Java 21，通用代码仍以 Java 17 为默认编译目标；1.20.1 的运行下限为 Java 21，现有 Java 17 编译和契约审计基线保留，1.21.1 的 bootstrap、bridge 和 Paper adapter 保留 Java 21 目标。目录后缀不改 Java 包名，例如原生实现继续用 `dev.meldrite.v1201.*`、`dev.meldrite.v1211.*`，现有发行类仍用 `dev.meldrite.distribution.mc1201.*`、`dev.meldrite.distribution.mc1211.*`。
- **Craft**：不因 Target 改名而迁移 Java 类或成员描述符。1.20.1 canonical 前缀仍为 `org.bukkit.craftbukkit.v1_20_R1`，既有别名与例外见 [craft-aliases.json](../../versions/v1_20_1-fabric/mappings/craft-aliases.json)。1.21.1 的 `craft-abi.json` 是声明，不是门面实现或 ABI 等价证据。
- **Fabric** 的 Mod ID 为 `meldrite`，`fabric.mod.json` 的入口是各自包内的 `MeldriteInitializer`，Mixin 和访问放宽资源由 Fabric Target 配置。1.20.1 开发源码使用 Mojmap，Fabric 发行 Mod 使用 intermediary。1.20.1 单 JAR 使用 `dev.meldrite.distribution.mc1201.ServerLauncher` 与 `dev.meldrite.distribution.mc1201.RuntimeClasspath`，短文件名为 `meldrite-1.20.1-fabric.jar`，发行版本后缀纳入 Target。
- 映射与反射的同版本共享资源及生成器位于 [common/mappings](../../versions/v1_20_1-common/mappings/README.md)。Paper adapter 直接从该目录打包 `/meldrite/mappings/1.20.1/` 下的 `legacy-names.bin.gz` 和 `reflection-names.tiny.gz`。intermediary 是这些已校验插件表的中立存储规范，开发源码使用 Mojmap。Fabric 的 MappingResolver 与 Forge 的 `ForgeRuntimeMappings` 分别注入 `LegacyMappings.RuntimeNamespace`，转换插件和 NMS 反射到实际运行符号。Forge 生产原生命名空间为 SRG，开发为 mcp。共享 `NativeReflectionMappings` 生成 `META-INF/mappings/reobf.tiny`，Tiny 的目标列名为 `spigot`，其值由实际运行命名空间决定。现有 Fabric 专属 namespace graph、mapping lock 与 Craft 别名位于 Fabric Target 目录。
- 缓存与 ABI 报告按 Target 归属。共享装配通过 `new LegacyPluginRemapping(target)` 为插件声明、继承与查找缓存注入 `BuildTarget` 作用域，`RuntimeNamespace` 在 adapter classloader 内使用单个全局绑定。两端反射映射缓存位于 `cache/meldrite/reflection-mappings/<target>/`，各自通过 Loader 运行加载域发布资源。通用 `RemapCache` 提供包含 Target 的缓存键重载，生产插件链路的元数据缓存由上述 adapter 入口隔离。已校验的原始运行库按 SHA-256 复用。内置 ABI 清单及报告内容带 Target 身份，`reports/meldrite/native-abi.json` 属于现有 1.20.1 Fabric 命令，外部无 Target 请求由该审计器按旧 `intermediary` 格式接收。

## 锁、契约和结果的归属

| 归属 | 文件和用途 |
| --- | --- |
| API Profile | `adapters/<profile>/`、`contracts/locks/<profile>.lock.json` 和 `contracts/profiles/<profile>/`：上游 API 的锁、`api-index.json`、`inventory/`、`vendor-bindings/`、生命周期和已有的 API/运行库策略。Profile 数据不随 Loader 重命名。 |
| Target | `contracts/targets/<target>/`：`bindings.json`、`capabilities.json`、`domain-batches.json`、`evidence.json`、`evidence-reports/`。四张 JSON 表的头部必须匹配注册表的 `target`、`minecraftVersion`、`loader`、`profile`；报告与执行身份文件也必须位于所属 Target 内。 |
| Target 发行 | `distributions/mc-<target>/distribution.json`、`required-capabilities.json` 和 [release-policy.json](../../contracts/release-policy.json) 的 Target → Profile 映射。源清单描述身份和要求，不是构建产物的签名或能力通过报告；生成清单位于对应发行模块的 `build/distribution.json`。 |
| 同版本共享插件映射 | `versions/v1_20_1-common/mappings/` 的资源、生成器和 `provenance.properties`，记录已校验映射输入与输出哈希。各 Loader 的运行映射锁归属相应 Target。 |
| 构建、原生工具链 | 各模块已有的 `gradle.lockfile`、[Gradle 校验元数据](../../gradle/verification-metadata.xml)、[构建依赖锁](../../.github/build-dependencies.lock.json)、[工具锁目录](../../contracts/locks/)；1.20.1 Target 另有 [toolchain-lock.json](../../versions/v1_20_1-fabric/toolchain-lock.json) 和 [mapping-lock.json](../../versions/v1_20_1-fabric/mappings/mapping-lock.json)。迁移路径不等于更新依赖坐标、来源或哈希。 |

`verifyContracts`、`generateContracts`、`contractBehaviorFingerprint` 和 `verifyRelease` 都选 Target，Profile 从注册表派生；如额外传 `-Pprofile`，必须吻合。`verifyRelease` 的可选 `-Pdistribution` 也只作一致性检查。相对地，`verifyContractArtifacts`、`lockContracts` 是 Profile 任务，可用 `-Pprofile` 显式选择要校验或更新的 API 依赖，而不是改选 Target。

`generateContracts` 与 `verifyContracts` 保持原有 Java 17 审计基线：锁定清单包含继承的 JDK 符号，不能随游戏的运行时 Java 版本切换。游戏构建和测试仍按各自的工具链配置执行，原生场景使用对应 Target 的运行时。

各 Target 的契约与发行**静态审计任务**按所选身份执行。`verifyContracts` 核对锁、清单、绑定和既有证据，`verifyRelease` 核对策略、源发行清单、要求能力清单的身份、锁文件是否存在，并只读检查已有 EULA。报告分别在 `build/reports/meldrite/verifyContracts/<target>/api-report.json`、`build/reports/meldrite/verifyRelease/<target>/compatibility-report.json`。实际归档和能力行为需通过相应 Target 的运行场景验证。`integrationTest` 目前登记于 `1.20.1-fabric`，需要本地测试与 fixture。契约登记要求对应的 JUnit XML 和执行身份。

兼容包的适用范围也单独匹配 Target、Minecraft、Profile 和插件 JAR 哈希。旧包未声明 `target` 时只能匹配同样未指定 Target 的旧上下文，不是任意 Loader 的通配符；见 [兼容包 schema](../../contracts/schemas/compat-pack.schema.json) 和 [PackMatcher](../../modules/compatibility-engine/src/main/java/dev/meldrite/compat/engine/PackMatcher.java)。

## 迁移旧本地生成表

1. 先备份 `contracts/profiles/<profile>/` 下旧的四张实现表和 `evidence-reports/`。按原证据实际所属的 Target 迁入 `contracts/targets/<target>/`，不要把同一份实现结果分给多个 Loader。API 索引、API 清单分片、供应商绑定分片与 Profile 锁不迁移。这些生成表及证据报告保持 Git 忽略；新 checkout 不一定有它们。
2. 补齐四张表的 Target 身份；按迁移表检查 `adapterFile`、`implementation.classFile`、批次中的源码路径及证据的 `reportFile`。旧报告只作历史记录。审计不会回退读取旧 Profile 实现表；`generateContracts` 是显式初始化/重建清单的入口，拒绝把初始表覆盖到未迁移或已有 `SUPPORTED` / `PARTIAL` 的绑定上，不拿它代替手工迁移。
3. 在相应 Target 上重新构建并运行真实行为和回归场景，保存含实际通过用例的 JUnit XML（不能是跳过、失败或未执行），用新报告、实际实现类与当前源码重新出具证据。1.20.1 的 S7 场景来自 `./gradlew :api-services:test --tests '*ApiDomainS7*' -Ptarget=1.20.1-fabric`；Gradle 在成功执行后生成相邻的 `<报告>.target.json`，记录 fixture 的 Target、Profile、测试 Java、工作区和报告摘要。复制 XML 时必须一并原样复制该文件；若重命名报告，则保持相邻文件名对应。S7 只验证 API/服务 fixture，不证明原生服行为。未来原生场景还应核对实际加载器、运行命名空间和被测发行物。**不能直接刷新旧 `PASS` 的哈希或手写执行身份来维持通过。** `contractBehaviorFingerprint` 只打印指纹，不出具证据。

## 手工扩展新 Target

1. 确定真实的 Minecraft/Loader 组合与 Java 基线。相同 Minecraft/API 基线复用现有 Profile；只有新 API 基线才增加 Profile、适配器、上游锁输入与锁文件，不在 adapter 项目名中拼 Loader 后缀。
2. 为实际组合实现 `versions/v<mc_下划线>-<loader>/{bridge,bootstrap}/` 和 `distributions/mc-<target>/`，接入原生端口、生命周期、加载/重映射、真实能力与打包。用 `gradle/targets.json` 显式登记项目和 Profile，并按实际依赖维护工具链锁、映射来源、模块锁、构建准备和架构允许边界；不要复制通用源码或放宽现有校验来填空。
3. 创建独立的 Target 契约及发行身份清单；发行策略和 CI 只为计划接受审计或发布的组合接入，区分静态矩阵与有可执行运行时、fixture 和场景的行为矩阵。先验证锁、架构和契约，再对实际归档、原生回调、插件生命周期及关键失败路径分别出具证据；仅能编译或打包时就只记录到该程度。
