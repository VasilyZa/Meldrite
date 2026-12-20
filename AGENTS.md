# Meldrite Agent 开发规范

本文件适用于整个仓库。沟通和项目说明默认使用中文，代码命名、格式和错误码沿用所在模块的约定。具体任务中用户明确提出的要求优先。

## 开发流程

1. 开始前阅读本文件、[README.md](README.md) 和相关实现；检查 `git status --short --untracked-files=all`、`git diff`、`git diff --cached`，了解整个工作区已有的修改。
2. 目标明确时，简述方案后自主完成实现和验证。需求有歧义、影响公共接口或涉及重要架构取舍时，先提出具体问题确认。
3. 沿调用链了解通用服务、Paper 适配和版本实现之间的关系，再确定修改位置。遵循现有模块职责，避免无关重构和全仓格式化。
4. 根据实际风险选择验证方式。交付时说明改动、验证命令及结果、尚未覆盖的行为和阻塞原因。
5. 新增、移动模块或关键入口时，同步维护本文件索引，使后续 Agent 能按功能定位代码。

## 功能真实性：强制要求

- 禁止用空实现伪装兼容或声称功能已经实现。不得通过无操作方法、固定成功值、`null`、空集合、吞掉异常等方式掩盖缺失行为。
- 只有接口契约本身要求无操作或空返回时，才可采用相应实现，并明确其语义。方法存在、签名匹配、代码编译通过，都不能单独证明功能可用。
- 暂不支持的行为必须通过明确异常、诊断或能力状态体现；报告准确描述支持范围、限制和未完成部分。
- 兼容性声明必须有真实调用链和行为验证。涉及 `SUPPORTED`、`PARTIAL` 等契约状态时，应满足对应审计规则，不得伪造证据、降低断言或禁用检查来制造通过结果。

## 架构与运行约束

- 默认且主要开发的 Target 是 `1.20.1-fabric`。`1.20.1-forge` 使用 Forge 47.4.29，两端共享 Paper 插件宿主、原生端口和业务实现，由各 Target 绑定运行映射、加载域、生命周期与平台差异。`1.21.1-fabric` 使用 official mappings，提供入口、适配与发行骨架。修改共享模块时检查所有相关 Target 调用方，只登记有实际源码和构建入口的组合。
- Target = Minecraft 版本 + Loader，和 API Profile 分开。`modules/` 承载通用模型、SPI 和服务，`adapters/<profile>/` 承载 Bukkit/Paper API 适配。`versions/v1_20_1-common/{bridge,bootstrap}/` 的共享 Mojmap 源码经 `sourceSets` 由 1.20.1 Fabric、Forge 两个 Target 分别编译。`versions/v<mc_下划线>-<loader>/` 承载 Loader 专属入口、Mixin 配置和装配，`distributions/mc-<target>/` 负责发行包和启动器。见 [Target 布局与迁移参考](docs/architecture/target-layout.md)。
- 1.20.1 开发源码使用 Mojmap。共享插件映射位于 `versions/v1_20_1-common/mappings/`，以 intermediary 作为中立存储规范，打包资源路径为 `meldrite/mappings/1.20.1/`。Fabric 的 MappingResolver 与 Forge 的 `ForgeRuntimeMappings` 分别注入 `LegacyMappings.RuntimeNamespace`，插件与 NMS 反射重映射沿原有调用链执行，缓存按 Target 隔离。共享访问定义位于 `versions/v1_20_1-common/access/`，派生 Fabric AW 和 Forge AT。`VersionBridgeBundle` 位于 common/bridge，插件宿主装配主体 `NativeServerComposition` 位于 common/bootstrap，两个 Target 保留 Loader 核验、映射、加载域与生命周期绑定。
- 新增依赖或跨层引用前，检查 [contracts/architecture-rules.json](contracts/architecture-rules.json) 和相应 Gradle 配置。保持 `foundation`、通用 SPI 和服务的既有依赖边界，避免将版本实现倒灌到通用模块。
- 原生对象、映射名称和 Mixin 修改应在版本层处理；Paper API 的表现应沿现有适配与门面实现。发现架构规则与现有实现不一致时，说明具体差异，确认需要改变的边界，不能仅为通过检查放宽规则。
- 保持同步调度、世界修改、事件回调和 Fabric tick 的线程及顺序约束。插件异步任务与内部纯计算使用各自有界资源；修改并行逻辑时同时检查拒绝、回退、异常和关闭行为。
- 修改插件生命周期、类加载或重映射时，检查加载顺序、API 类身份、可见性、运行命名空间及资源释放，避免以重复打包 API 类或反射兜底掩盖链接问题。
- 保留上游版权和许可证声明；CraftBukkit 相关代码还需注意 [UPSTREAM-CraftBukkit-LICENSE.txt](versions/v1_20_1-common/bootstrap/UPSTREAM-CraftBukkit-LICENSE.txt)。

## 构建、依赖与验证

### 环境与依赖

- 使用仓库的 Gradle Wrapper。Gradle daemon 使用 Java 21，通用 Java 编译约定以 Java 17 为目标，CI 同时安装 17 和 21 工具链（构建 `1.20.1-forge` 时 ForgeGradle `minecraft-mavenizer` 另需 Java 25 工具链）；具体模块以自身配置为准，不能统一改写语言级别。
- 依赖版本、来源和校验信息见 [gradle/](gradle/)、[contracts/locks/](contracts/locks/) 和 [.github/build-dependencies.lock.json](.github/build-dependencies.lock.json)。项目缓存位于 `.gradle/meldrite/artifacts/`，部分依赖还使用用户 Gradle 缓存。
- 新环境通常需要先准备锁定缓存。依赖缺失时先诊断缓存、来源和工具链；只有任务涉及依赖调整时才更新相关锁和校验记录，不用跳过校验或随意升级依赖代替修复。
- `.github/scripts/prepare-build.py` 的 `--trust-loom-outputs` 会校验签名与离线密钥环配置并在缺失时为 `gradle/verification-metadata.xml` 写入 `<trusted-artifacts>`，是 CI 使用的选项；本地使用前应明确其作用，提交时按任务审阅该文件。
- Profile 的 API 锁和清单保留在 `contracts/locks/`、`contracts/profiles/`；实现绑定、能力、批次、行为证据及报告按 Target 放在 `contracts/targets/<target>/`。旧本地生成表显式迁移，仍保持 Git 忽略；不得用 `generateContracts` 覆盖已有绑定，也不得直接刷新旧 `PASS` 哈希来替代重新运行场景。

### 测试源码保持忽略

- 测试源码、fixture 和 probe 输入保持 Git 忽略，这是项目设计的一部分。不得擅自删除相关 `.gitignore` 规则、强制添加这些文件，或将测试移入生产目录来绕过忽略规则。
- 可按需创建和运行本地测试。测试应覆盖真实行为、失败分支和必要的回归场景；修复行为问题时，优先用能够复现问题的测试验证。
- 克隆后的仓库可能只有测试任务配置，没有本地测试源码或 fixture。`NO-SOURCE`、跳过、空测试集、缺少输入或未执行，都不能报告为测试通过。
- 如实记录实际执行的测试数量与结果。需要原生运行环境的行为，应按需在独立测试服验证，不能仅凭模块编译或发行打包声称兼容。

### 常用命令

以下命令均在仓库根目录运行。按改动选择需要的检查，执行前确认锁定缓存、对应工具链和本地测试输入已具备。

| 目的 | 命令或入口 |
| --- | --- |
| 准备锁定的构建依赖 | `python3 .github/scripts/prepare-build.py` |
| 仅检查已有依赖缓存 | `python3 .github/scripts/prepare-build.py --check-cache` |
| 编译单个模块，以 foundation 为例 | `./gradlew :foundation:compileJava --configure-on-demand` |
| 运行单个模块的本地测试，以 foundation 为例 | `./gradlew :foundation:test --configure-on-demand` |
| 运行共享测试和所选 Target 的测试 | `./gradlew :testTarget -Ptarget=1.20.1-fabric --configure-on-demand` |
| 构建 1.20.1 可执行服务端 | `./gradlew :mc1201-fabric:assemble -Ptarget=1.20.1-fabric --configure-on-demand` |
| 校验锁定的 Paper API 与工具依赖 | `./gradlew :verifyContractArtifacts -Pprofile=paper-1.20.1 --configure-on-demand` |
| 审计 Target 契约 | `./gradlew :verifyContracts -Ptarget=1.20.1-fabric --configure-on-demand` |
| 审计 Target 发行策略 | `./gradlew :verifyRelease -Ptarget=1.20.1-fabric --configure-on-demand` |
| 审计全仓模块架构 | `./gradlew verifyArchitecture --configure-on-demand` |
| 运行本地集成场景（需本地输入） | `./gradlew :integrationTest -Ptarget=1.20.1-fabric -Pmodset=fixture -Pscenario=all` |
| 差异格式检查 | `git diff --check`，提交前另查 `git diff --cached --check` |

- 单次发行构建使用对应模块任务与 `-Ptarget`（旧 `-Pmc` 已拒绝），避免无差别执行全仓发行任务。1.20.1 的短文件名产物是 `distributions/mc-1.20.1-fabric/build/server/meldrite-1.20.1-fabric.jar`；`assemble` 不能替代真实服务端验证。
- 发行版本号由日期、Git 提交数、Target 和 channel 组成；通过 `-Pmeldrite.channel` 选择 `dev`、`release` 或 `pre-release`，具体规则见构建约定与 CI。
- `verifyContracts`、`verifyRelease` 由 Target 派生 Profile，显式 `-Pprofile` 或发行审计的 `-Pdistribution` 必须匹配。静态审计按所选 Target 记录结果，Gradle 运行集成套件目前登记于 `1.20.1-fabric`。契约状态须继续满足现有 JUnit 证据要求，生产运行证据与实际源码及发行包对应。
- `verifyArchitecture` 会编译多套项目；先检查各自的锁定缓存和工具链。命令受环境或缺失输入阻塞时，报告具体原因，不得通过删任务、删断言或补空实现规避。

- 仅修改文档时，核对路径、描述、命令定义、忽略规则和差异格式即可；交付中准确说明实际验证范围。

## 提交范围：强制要求

以下规则适用于每次执行 Git 提交时；提交、推送的时机按用户任务要求执行。

1. **每次提交必须纳入整个工作区所有应纳入版本管理的生产源码修改，包括本轮对话之外、此前任务或其他来源产生的新增、修改和删除。不得仅提交本轮任务改动的生产源码。**
2. “生产源码”指正式功能的非测试源码，包含模块的生产源集，如 `src/main/java/`、`src/vector/java/`。构建脚本、配置、依赖锁和文档按当前任务纳入，不因上述规则自动全部提交。
3. 提交前同时审阅未暂存、已暂存和未跟踪文件，列出生产源码变更，再按清单暂存。测试源码和临时产物继续保持忽略，不使用强制添加绕过既有规则。
4. 不得为缩小提交范围或清理工作区而撤销、覆盖、隐藏其他来源的生产源码修改。纳入既有修改不代表这些修改由本轮完成，也不代表已验证，应明确其来源和实际验证范围。
5. 提交前检查 `git diff --cached` 和 `git diff --cached --check`，再次对照 `git status --short --untracked-files=all`，确保没有遗漏生产源码或误纳入无关文件。

## 项目文件索引

本索引按模块职责和关键入口组织，不逐个列出全部源码。Gradle 项目名与目录名不总相同，以 [gradle/targets.json](gradle/targets.json) 和 [settings.gradle.kts](settings.gradle.kts) 为准。

### 工程配置与工具

| 路径 | 用途 |
| --- | --- |
| [README.md](README.md) | 项目介绍、启动方式、运行参数和主要构建命令 |
| [docs/architecture/target-layout.md](docs/architecture/target-layout.md) | Target / Profile 职责、旧新目录和项目名、ABI 边界、本地契约迁移和扩展步骤 |
| [gradle/targets.json](gradle/targets.json) | 默认 Target、Minecraft/Loader、Java、Profile 与 Gradle 项目注册 |
| [settings.gradle.kts](settings.gradle.kts) | Gradle 项目与实际目录的映射、仓库配置 |
| [build.gradle.kts](build.gradle.kts) | 聚合测试、依赖锁定、契约和架构审计任务 |
| [build-logic/src/main/kotlin/meldrite.java.gradle.kts](build-logic/src/main/kotlin/meldrite.java.gradle.kts) | 公共 Java 编译、测试、依赖锁和版本生成约定 |
| [MeldriteNativeSources.kt](build-logic/src/main/kotlin/MeldriteNativeSources.kt)、[MeldriteNativeAccess.kt](build-logic/src/main/kotlin/MeldriteNativeAccess.kt) | 同版本 common sourceSets 与共享访问定义的 AW/AT 派生 |
| [MeldriteForge.kt](build-logic/src/main/kotlin/MeldriteForge.kt)、[MeldriteForgeArtifacts.kt](build-logic/src/main/kotlin/MeldriteForgeArtifacts.kt) | Forge 工具链、Target Mavenizer 仓库、本地生成 ZIP 规范化与摘要 |
| [MeldriteProperties.kt](build-logic/src/main/kotlin/MeldriteProperties.kt) | 双端发行 properties 的固定排序、转义及无时间戳写入 |
| `architectureProjectGraph`、`contractAuditClasspath`，见 [根构建配置](build.gradle.kts) | 所属项目分别解析架构依赖图，根任务汇总审计；根项目解析自身审计工具类路径 |
| `distributionLibraries`，见 [Fabric bootstrap 构建配置](versions/v1_20_1-fabric/bootstrap/build.gradle.kts) | 在依赖所属项目导出带 SHA-256 的运行库清单，发行模块读取核验，支持 Gradle 9 并行构建 |
| [gradle/](gradle/) | Wrapper、工具链约束、版本目录、依赖验证元数据与离线 PGP 密钥环（`verification-keyring.keys`，`<key-servers enabled="false"/>`）；各模块另有 `gradle.lockfile` |
| [contracts/architecture-rules.json](contracts/architecture-rules.json) | 模块依赖、外部依赖和符号引用边界 |
| [contracts/locks/](contracts/locks/) | Paper、工具和控制台依赖锁 |
| [contracts/profiles/paper-1.20.1/runtime-providers.json](contracts/profiles/paper-1.20.1/runtime-providers.json) | Paper 服务端提供给插件的运行库版本、来源和 SHA-256；由依赖准备脚本恢复，1.20.1 bootstrap 接入共享 authority，发行构建提供校验下载 |
| [contracts/profiles/](contracts/profiles/) | 各 API Profile 的上游清单、生命周期和 API 策略 |
| `contracts/targets/<target>/` | 本地生成的 Target 绑定、能力、批次、证据和报告，保持 Git 忽略 |
| [contracts/release-policy.json](contracts/release-policy.json) | 静态发行审计的 Target → Profile 映射与 EULA 策略 |
| [build-tools/contracts/](build-tools/contracts/)（`:testkit-contract`） | `ContractAudit`、`ArchitectureVerifier`、`LockVerifier`、`ReleaseVerifier` 等构建审计入口 |
| [.github/workflows/runtime.yml](.github/workflows/runtime.yml) | 1.20.1 构建、产物校验及手动发布流程 |
| [.github/scripts/prepare-build.py](.github/scripts/prepare-build.py) | 恢复并校验构建所需的锁定依赖 |
| [tools/](tools/) | API/Craft 源码审计、代码生成和可执行服务端验证工具；使用前阅读对应脚本的输入要求 |
| [外置 Rust 地图内核](docs/architecture/rust-map-colors.md) | `tools/build-rust-map.py` 构建 Windows/Linux/macOS 的外置 JNI 库；双端共用 Paper 1.20.1 的 `VectorMapColors` → `RustMapColors`，仅 `-rustperformance` 启用，失败回到 Java；启动器入口见 `NativeRuntimeOptions` |
| [MMTk 运行实验](docs/architecture/mmtk-experiment.md) | 外部 OpenJDK 21 / Rust GC 选用方式；[独立服务端验证入口](tools/verify-executable-server.py) 的 `--mmtk-gc-threads` 检查实际收集器、GC 阶段和 Fabric 存档重启，不改变默认运行时或契约状态 |
| [testkit/](testkit/) | 本地测试运行支持、集成任务和 fixture 构建配置；测试输入保持忽略 |

### 通用模块

这些模块的 Gradle 项目名与目录末级名称相同。

| 模块 | 职责与定位线索 |
| --- | --- |
| [modules/foundation/](modules/foundation/) | 通用值对象、句柄、能力集合和诊断，如 `BuildTarget`、`ResourceKey`、`CapabilitySet`、`Diagnostic` |
| [modules/bridge-spi/](modules/bridge-spi/) | 通用服务与原生服务端之间的端口契约，入口 `BridgeBundle`、`ExecutionPort` 等 |
| [modules/plugin-spi/](modules/plugin-spi/) | 插件描述、依赖、宿主、作用域、类变换和可见性契约 |
| [modules/plugin-runtime/](modules/plugin-runtime/) | 插件发现、依赖规划和生命周期，入口 `PluginDiscovery`、`DependencyPlanner`、`PluginController` |
| [modules/plugin-classloading/](modules/plugin-classloading/) | 插件和库的类加载域、API 类身份与可见性，入口 `PluginLoaderEngine`、`ApiAuthority` |
| [modules/api-services/](modules/api-services/) | 世界、实体、物品栏、配置、权限等通用服务，入口 `ServiceDirectory` 和各领域 Service |
| [modules/craft-common/](modules/craft-common/) | 共享门面委托与包装缓存，入口 `FacadeFactory`、`WrapperCache` |
| [modules/registry/](modules/registry/) | 注册表快照、投影与重载，入口 `RegistryCatalog`、`ReloadCoordinator` |
| [modules/adventure/](modules/adventure/) | 消息接收方、组件编解码和消息策略，入口 `AudienceService`、`ComponentCodec` |
| [modules/events/](modules/events/) | 事件动作协调、策略和监听器登记，入口 `EventCoordinator`、`ListenerRegistry` |
| [modules/scheduler/](modules/scheduler/) | tick 调度、插件异步池、纯计算与 worker 配置，入口 `TickScheduler`、`AsyncScheduler`、`ComputeService` |
| [modules/commands/](modules/commands/) | 命令登记、分发和权限策略，入口 `CommandRegistry`、`CommandDispatcher` |
| [modules/bootstrap-common/](modules/bootstrap-common/) | 通用启动阶段、发行校验和启动信息，入口 `BootstrapCoordinator`、`DistributionVerifier` |
| [modules/extension-api/](modules/extension-api/) | Mod 与插件互操作的通用扩展接口，如 `InteropServices` |
| [modules/remap-engine/](modules/remap-engine/) | 字节码重映射、命名空间规划、签名和缓存策略 |
| [modules/compatibility-spi/](modules/compatibility-spi/) | 兼容包上下文、阶段和接口 |
| [modules/compatibility-engine/](modules/compatibility-engine/) | 兼容包匹配、规划和审计 |

### 适配、版本与发行

| 路径 | Gradle 项目 / 职责 |
| --- | --- |
| [adapters/paper-1.20.1/](adapters/paper-1.20.1/) | `:paper-1201`；Paper/Bukkit 适配、插件宿主、API 门面与兼容变换 |
| [versions/v1_20_1-common/bridge/](versions/v1_20_1-common/bridge/) | 共享 Mojmap 原生端口、`ExecutionBridge`、`LifecycleBridge` 与 `HookGateway`，经 `sourceSets` 纳入两个 1.20.1 Target 的 bridge 项目 |
| [versions/v1_20_1-common/bootstrap/](versions/v1_20_1-common/bootstrap/) | 共享 Mojmap Craft 实现、原生兼容、Mixin、控制台与性能内核，经 `sourceSets` 纳入两个 1.20.1 Target 的 bootstrap 项目 |
| [versions/v1_20_1-common/mappings/](versions/v1_20_1-common/mappings/) | 同版本共享 legacy 插件映射、反射表、来源与生成工具，资源路径 `meldrite/mappings/1.20.1/` |
| [versions/v1_20_1-common/access/](versions/v1_20_1-common/access/) | 共享 Mojmap 访问规则，生成 Fabric AW 与 Forge AT |
| [versions/v1_20_1-fabric/bridge/](versions/v1_20_1-fabric/bridge/) | `:v1201-bridge-fabric`，编译共享 bridge 源码与 VersionBridgeBundle |
| [versions/v1_20_1-fabric/bootstrap/](versions/v1_20_1-fabric/bootstrap/) | `:v1201-bootstrap-fabric`，编译共享 bootstrap 源码，提供 Fabric 入口、版本装配与 Loader 专属实现 |
| [versions/v1_20_1-fabric/mappings/](versions/v1_20_1-fabric/mappings/) | Fabric 专属 namespace graph、mapping lock、Craft 别名和 Yarn probe 工具 |
| [distributions/mc-1.20.1-fabric/](distributions/mc-1.20.1-fabric/) | `:mc1201-fabric`；依赖安装、运行类路径、可执行服务端和发行描述 |
| [versions/v1_20_1-forge/bridge/](versions/v1_20_1-forge/bridge/) | `:v1201-bridge-forge`，编译共享 bridge 源码与 VersionBridgeBundle |
| [versions/v1_20_1-forge/bootstrap/](versions/v1_20_1-forge/bootstrap/) | `:v1201-bootstrap-forge`，编译共享 bootstrap，提供 Forge 生命周期、模块层、映射与原生 Patch 差异绑定 |
| [distributions/mc-1.20.1-forge/](distributions/mc-1.20.1-forge/) | `:mc1201-forge`，Forge Target 发行、官方安装器与原生启动入口 |
| [adapters/paper-1.21.1/](adapters/paper-1.21.1/) | `:paper-1211`；1.21.1 的 Paper 适配骨架 |
| [versions/v1_21_1-fabric/bridge/](versions/v1_21_1-fabric/bridge/) | `:v1211-bridge-fabric`；1.21.1 bridge 骨架，并非已接线的原生数据 codec |
| [versions/v1_21_1-fabric/bootstrap/](versions/v1_21_1-fabric/bootstrap/) | `:v1211-bootstrap-fabric`；1.21.1 Fabric 生命周期入口和声明资源 |
| [distributions/mc-1.21.1-fabric/](distributions/mc-1.21.1-fabric/) | `:mc1211-fabric`；1.21.1 remap Mod 与清单，无单 JAR 启动器 |

### 按功能查找关键入口

| 要修改的功能 | 先读的文件及后续位置 |
| --- | --- |
| 独立服务端启动、依赖安装 | [ServerLauncher.java](distributions/mc-1.20.1-fabric/src/main/java/dev/meldrite/distribution/mc1201/ServerLauncher.java)，同目录的 `RuntimeClasspath`、通用 [DependencyInstaller.java](modules/bootstrap-common/src/main/java/dev/meldrite/bootstrap/DependencyInstaller.java) 与 [NativeRuntimeOptions.java](modules/bootstrap-common/src/main/java/dev/meldrite/bootstrap/NativeRuntimeOptions.java)；`-rustperformance` 在 Loader 前准备本机库并预取 Mod/Plugin JAR，JAR 的最终类加载仍由 JVM 完成；Windows 原生类路径不支持的中文或长路径 JAR 按 SHA-256 缓存到 Java 临时目录，Fabric 类路径与真实加载位置保持一致 |
| Forge 安装与启动 | [ForgeInstallation.java](distributions/mc-1.20.1-forge/src/main/java/dev/meldrite/distribution/mc1201/forge/ForgeInstallation.java) 在内部暂存目录安装、校验并发布运行库。[ForgeInstallerPreparation.java](distributions/mc-1.20.1-forge/src/main/java/dev/meldrite/distribution/mc1201/forge/ForgeInstallerPreparation.java) 复用公共下载逻辑预准备官方依赖和 Mojang 映射，使用当前 JDK 执行预处理安装器。`ForgeJarContents` 按锁定的完整 ZIP 条目内容 SHA-256 校验生成产物，兼容 zlib 输出差异。构建期移除默认脚本提取，保留官方模块参数。初始下载详情位于 `logs/forge-bootstrap.log`，安装详情位于 `logs/forge-install-*/installer.log`，终端显示阶段提示 |
| Forge 同 JVM 模块启动 | [ForgeModuleLaunch.java](distributions/mc-1.20.1-forge/src/main/java/dev/meldrite/distribution/mc1201/forge/ForgeModuleLaunch.java) 解析官方模块参数，将父层模块注册到 JDK 应用加载器并通过 Instrumentation 设置模块访问。[ForgeBootstrap.java](versions/v1_20_1-forge/bootstrap/src/main/java/dev/meldrite/v1201/forge/launch/ForgeBootstrap.java) 注册父层的 NIO provider，为 BootstrapLauncher 1.1.2 绑定三处父层引用，接续官方 ModLauncher 调用链 |
| 运行时 Instrumentation 桥 | [RuntimeAgent.java](modules/bootstrap-common/src/main/java/dev/meldrite/bootstrap/RuntimeAgent.java) 统一发布 Instrumentation 和既有 MBean；Fabric 的 `RuntimeClasspath` 委托该入口，Forge 可执行 JAR 通过 `Launcher-Agent-Class` 安装，供同 JVM 模块启动、全局类可见性与原生 ABI 审计读取 |
| 区块票据与出生点准备 | common 的 `NativeChunkTickets` 按 loading 登记检查票据所有权和失败回滚，`ChunkTicketStateAccessMixin` 提供原生集合访问；`SpawnRegionPreparationMixin` 接入原生出生点准备，`NativeServerComposition.worldsReady()` 发布插件就绪，显式世界配置沿 `NativeWorldLifecycle` 执行 |
| 实体存储并发缓存 | common 的 [EntityStorageConcurrencyMixin.java](versions/v1_20_1-common/bootstrap/src/main/java/dev/meldrite/v1201/hook/EntityStorageConcurrencyMixin.java) 在构造时同步包装原生 `emptyChunks` 集合，协调异步实体反序列化与主线程查询、保存，两端配置共同接入 |
| Fabric 回调、启动阶段和服务装配 | [MeldriteInitializer.java](versions/v1_20_1-fabric/bootstrap/src/main/java/dev/meldrite/v1201/bootstrap/MeldriteInitializer.java) → [VersionComposition.java](versions/v1_20_1-fabric/bootstrap/src/main/java/dev/meldrite/v1201/bootstrap/VersionComposition.java) |
| 1.20.1 共享插件宿主装配 | [NativeServerComposition.java](versions/v1_20_1-common/bootstrap/src/main/java/dev/meldrite/v1201/bootstrap/NativeServerComposition.java) 复用 ProfileBootstrap、CraftServer、NativeCraftFacades、网关、调度及关闭；[VersionBridgeBundle.java](versions/v1_20_1-common/bridge/src/main/java/dev/meldrite/v1201/bridge/VersionBridgeBundle.java) 统一创建原生端口 |
| 双端 Mixin API 注入 | [NativeMixinPluginSupport.java](versions/v1_20_1-common/bootstrap/src/main/java/dev/meldrite/v1201/compat/NativeMixinPluginSupport.java) 为双端 `MeldriteMixinPlugin` 派发 `preApply`，按 Target 提供的 `RuntimeNamespace` 注入酿造和原生 ABI。两端按各自 Mixin JSON 登记 accessor，`ItemEntityStateAccessor` 提供真实合并判定 |
| 插件世界生命周期与生成 | common/bootstrap 的 `NativeWorldLifecycle`、`NativeWorldGeneration` 连接创建、独立存档、保存、卸载和 Bukkit generator；`CraftLimitedRegion` 处理生成中的方块、群系、树及 tile NBT，`ChunkStatusWorldGenerationMixin` 与 `NativeBlockPopulation` 接入 modern decoration，`LegacyBlockPopulation` 在 FULL 发布后的主线程执行旧入口，失败状态持久化并拒绝自动重放；Target 的 `NativeWorldPlatform` 保留 Loader 存档与注册表差异 |
| LimitedRegion 实体暂存与 FULL 交接 | common 的 `NativeLimitedRegionEntities`、`NativeLimitedRegionEntityNbt` 与 `NativeLimitedRegionStorage` 保留 ProtoChunk 原始实体及 passenger NBT；`NativeLimitedRegionLiveEntities` 经 ChunkMap 主线程 executor 捕获 live/Imposter 实体，并提交 detached 编辑、乘客关系及三方 NBT 合并。`NativeEntitySectionAccess` 连接包含 hidden entities 的原生 storage，提交及恢复失败时限制保存。两端 `NativeLimitedRegionEntityPlatform` 保留 Forge revive/Capability 差异。玩家、鱼钩、跨区域与回调外部副作用边界见开发记录 |
| LimitedRegion 挂饰放置 | common 的 `NativeLimitedRegionHangingPlacement` 在有界 `LevelReader` 上复用原生挂饰 `survives()`、碰撞与画作选择，嵌套 `BoundedLightEngine` 接入原生光照查询，`TerrainSnapshot` 与 `ChunkSnapshot` 隔离地形、biome、光照和 BE 数据，live 地形由主线程捕获并在提交前复核。`HangingLimitedRegionPlacementMixin` 和 `LeashKnotLimitedRegionPlacementMixin` 在生成会话内绑定查询。Forge 的 `HangingLimitedRegionSupportMixin` 对 patched 支撑判定保留严格注入检查 |
| 玩家死亡与经验恢复 | common 的 `NativePlayerDeathEvents`、`NativeDeathEvents` 和死亡相关 Mixin 协调原生 loot、可编辑掉落、库存、经验与重生；`NativePlayerDeathInventoryAccess` 接入真实 compartments，保留扩展槽来源和原栈身份；Forge 的 `ServerPlayerDeathExperienceEventsMixin` 在原生 clone 回调前绑定经验决定。新增行为的运行证据等待后续测试指令 |
| 钓鱼及桶交互 | common 的 `NativeFishingEvents` 协调抛竿、咬钩、收竿及暂存掉落，Forge 收竿绑定保留 ItemFishedEvent；`NativeBucketEvents`、`NativeBucketEntityEvents` 及对应 Mixin 在原生消费和方块提交前协调装桶、倒桶及生物装桶 |
| 原生掉落、抢夺与结构查询 | common 的 `NativeLootGenerateEvents` / `LootTableGenerateEventMixin` 在原生 fill 提交前协调掉落事件和库存变更；`NativeLooting` 连接显式 Bukkit 抢夺等级，Forge 仅补原生 getter；`NativeStructureLocateEvents` / `ChunkGeneratorStructureLocateMixin` 接入结构查找事件 |
| 必需原生 Hook 元数据 | common 的 `NativeHookHealth` 汇集原生类型与实例义务，bridge `HookHealthVerifier` 在 POSTWORLD 启用前核对接口，失败发布 `MISSING_REQUIRED_HOOK`；日志标识 `metadata-only`，运行行为按实际证据登记 |
| Forge 生命周期与加载域 | [MeldriteInitializer.java](versions/v1_20_1-forge/bootstrap/src/main/java/dev/meldrite/v1201/forge/bootstrap/MeldriteInitializer.java) 在 ServerAboutToStartEvent 创建宿主，ServerStartedEvent 通知世界就绪；[ForgeGlobalLibraryAccess.java](versions/v1_20_1-forge/bootstrap/src/main/java/dev/meldrite/v1201/forge/bootstrap/ForgeGlobalLibraryAccess.java) 接入 ModLauncher 模块加载器和全局库，关闭恢复此前 fallback |
| Forge 事件及物品数据差异 | [ForgePlayerInteractionEvents.java](versions/v1_20_1-forge/bootstrap/src/main/java/dev/meldrite/v1201/compat/ForgePlayerInteractionEvents.java) 协调 Forge/Bukkit 交互；[ItemStackCapabilitiesMixin.java](versions/v1_20_1-forge/bootstrap/src/main/java/dev/meldrite/v1201/forge/hook/ItemStackCapabilitiesMixin.java) 将 Forge Capability 接入共享物品复制、序列化、ItemMeta 与换型路径，保留 dispatcher 身份并传播恢复失败；CapabilityProviderAccessMixin 绑定原生 dispatcher 和 validity |
| 插件物品反序列化 | common `NativeItemBridge.readNativeStack` 校验原生输入，`NativeItemDeserialization` 与 `ItemStackDeserializationMixin` 保留 `ItemStack.of` 的 Mod hook，并将被原生 factory 转为空栈的构造异常传回插件；Target `NativeItemExtensions.validateSerialized` 校验平台扩展 |
| 服务端关闭状态与兜底清理 | [ServerLifecycleMixin.java](versions/v1_20_1-common/bootstrap/src/main/java/dev/meldrite/v1201/hook/ServerLifecycleMixin.java) 在原生关闭开始时发布 Paper `hasStopped()` 状态，在关闭完成后执行现有网关清理；该状态与原版运行循环结束后的 `isStopped()` 不同 |
| 插件发现、加载和启停 | [ProfileBootstrap.java](adapters/paper-1.20.1/src/main/java/dev/meldrite/paper/bootstrap/ProfileBootstrap.java) → [PluginController.java](modules/plugin-runtime/src/main/java/dev/meldrite/plugin/runtime/PluginController.java)，再查 `plugin-spi` 和 `plugin-classloading` |
| 插件 JAR 并行扫描与 reload 卡顿定位 | [PluginDiscovery.java](modules/plugin-runtime/src/main/java/dev/meldrite/plugin/runtime/PluginDiscovery.java) 使用临时有界线程池读取描述文件与计算完整 SHA-256，解析和发现顺序仍由调用线程保持，参数 `meldrite.discovery.threads`；1.20.1 的 `InternalAccessDetector` 只读遍历完整引用并在单个 class 内去重分类；`ProfileBootstrap.reloadStage` 记录 Bukkit 全服插件重载阶段开始、耗时和失败位置，插件回调保持主线程顺序；原生命令树保留原版裸 `reload`，完整插件重载入口为 `bukkit:reload` 或 `Bukkit.reload()` |
| Paper 插件类加载器反射与动态依赖 | [MeldriteConfiguredClassLoader.java](adapters/paper-1.20.1/src/main/java/dev/meldrite/paper/MeldriteConfiguredClassLoader.java) 的 `URLClassLoader` 字段指向真实私有依赖域；`LegacyNameTransform` 映射 Paper 实现类名，`InternalAccessDetector` 识别对应反射访问；[OwnedRealm.java](modules/plugin-classloading/src/main/java/dev/meldrite/plugin/classloading/OwnedRealm.java) 在动态 URL 用于类或资源查找前执行既有 JAR 校验 |
| Craft 服务端玩家管理器 | [CraftServer.java](versions/v1_20_1-common/bootstrap/src/main/java/org/bukkit/craftbukkit/v1_20_R1/CraftServer.java) 的 `playerList` 字段与在线查询共享原生管理器；Fabric 在创建门面后才初始化管理器，`ServerPlayerManagerBindingMixin` 随原生 setter 发布真实引用，启动期尚未安装时在线名单为空 |
| Bukkit/Paper 世界、实体和物品门面 | [paper/facade/](adapters/paper-1.20.1/src/main/java/dev/meldrite/paper/facade/)，关联 `api-services`、`craft-common`，以及版本 bootstrap 中的 `compat/` 和 `org/bukkit/craftbukkit/` |
| 事件、命令和调度 | 对应通用模块 → [paper/event/](adapters/paper-1.20.1/src/main/java/dev/meldrite/paper/event/)、[paper/command/](adapters/paper-1.20.1/src/main/java/dev/meldrite/paper/command/)、[paper/scheduler/](adapters/paper-1.20.1/src/main/java/dev/meldrite/paper/scheduler/) → 版本 bridge 和 [hook/](versions/v1_20_1-common/bootstrap/src/main/java/dev/meldrite/v1201/hook/) |
| Paper 插件管理器状态与并发查询 | [PaperPluginManagerImpl.java](adapters/paper-1.20.1/src/main/java/io/papermc/paper/plugin/manager/PaperPluginManagerImpl.java) 通过 `InstanceManager` 的同一把锁协调查询和状态发布，仅在插件对象名单变化时重建别名索引与依赖图；插件启停和清理回调在登记表锁外执行 |
| 玩家预登录与进服延迟 | common 的 `PlayerLoginEventsMixin` 在无预登录监听器时跳过 worker；`NativePlayerLoginEvents` 保持插件分派和关闭语义，`verify-executable-server.py --login-probe --prelogin-baseline` 可作对照 |
| 玩家插件消息通道 | [CraftPlayer.java](versions/v1_20_1-common/bootstrap/src/main/java/org/bukkit/craftbukkit/v1_20_R1/entity/CraftPlayer.java) 的 `addChannel`、`removeChannel` 维护真实监听通道并发布注册/注销事件，异步修改在状态变更前拒绝；[PlayerPluginChannelsMixin.java](versions/v1_20_1-common/bootstrap/src/main/java/dev/meldrite/v1201/hook/PlayerPluginChannelsMixin.java) 在 Loader 处理前复制入站数据，将 Bukkit 通道状态和消息回调交给主线程，双端各自验证原始 Mod 消息处理 |
| Adventure bound chat 与签名消息 | [SignedMessageContext.java](modules/adventure/src/main/java/dev/meldrite/adventure/SignedMessageContext.java) 为原生投影携带完整消息；[NativeSignedChat.java](versions/v1_20_1-common/bridge/src/main/java/dev/meldrite/v1201/bridge/NativeSignedChat.java) 使用原生 codec 保存签名、link、body、last-seen、unsignedContent 与 filterMask，`NativeAudienceTransport` 按真实 CHAT_TYPE 和 OutgoingChatMessage 发送，`AudienceService` 保持主线程队列、权限复查和受众身份检查 |
| 玩家命令树与补全结果事件 | [NativeCommandTreeEvents.java](versions/v1_20_1-common/bootstrap/src/main/java/dev/meldrite/v1201/compat/NativeCommandTreeEvents.java) 在每玩家权限过滤后的客户端树上同步派发 Paper Mojang API 树事件，再按原名称快照应用 `PlayerCommandSendEvent`；`CommandTreeEventsMixin` 在序列化前接入，保留真实服务端 dispatcher，遵循 `SpigotConfig` 补全及命名空间开关；[NativeCommandSuggestions.java](versions/v1_20_1-common/bootstrap/src/main/java/dev/meldrite/v1201/compat/NativeCommandSuggestions.java) 将每玩家树事件新增的建议提供器接入真实 Bukkit 补全请求，保持命令权限、别名身份与插件执行域，客户端占位提供器回退到原 TabCompleter；`CommandSuggestionsEventsMixin` 将 Future 完成结果交给主线程的建议事件，支持替换、取消和空结果恢复；公开 API 位于版本层 `com/destroystokyo/paper/event/brigadier/` |
| Brigadier 原生命令来源 | [CommandSourceBukkitMixin.java](versions/v1_20_1-common/bootstrap/src/main/java/dev/meldrite/v1201/hook/CommandSourceBukkitMixin.java) 实现 Paper `BukkitBrigadierCommandSource` 的真实实体、世界、位置与输出 owner；`CommandBlockOutputMixin` 保留原方块实体，Craft 命令 sender 的原生输出构造路径保留 `/execute` 上下文和真实响应通道；无请求连接地址的 RCON source 包装明确拒绝 `getAddress()` 查询 |
| Meldrite 管理、版本查询与 ABI 审计命令 | common 的 [MeldriteCommands.java](versions/v1_20_1-common/bootstrap/src/main/java/dev/meldrite/v1201/bootstrap/MeldriteCommands.java) 注册管理员 `/meldrite workers`、`/meldrite audit` 和公开的 `/meldrite version`；两个 Target 的 `MeldriteInitializer` 分别接入 Fabric 命令回调与 Forge `RegisterCommandsEvent`，`NativeRuntimePlatform` 提供 Loader 元数据和映射 |
| 运行时原生 ABI 结构审计 | common 的 [NativeRuntimeAbiAudit.java](versions/v1_20_1-common/bootstrap/src/main/java/dev/meldrite/v1201/compat/NativeRuntimeAbiAudit.java) 检查对应 Target 内置清单及已加载原生类的接口实现；[RuntimeAbiVerifier.java](versions/v1_20_1-common/bootstrap/src/main/java/dev/meldrite/v1201/compat/RuntimeAbiVerifier.java) 校验完整 JVM 描述符与接口派发义务；`NativeAbiAuditExecutor` 限制为单个后台元数据任务，报告记录结构、未检查项与行为执行状态 |
| 插件 ABI 静态清单 | [audit-native-extensions.sh](tools/audit-native-extensions.sh) 可导出 intermediary 命名空间的调用方清单，运行审计通过 JAR SHA-256 核对实际调用方；静态清单不代表已执行行为测试 |
| 玩家方块左右键与插件取消 | 1.20.1 的 [NativePlayerInteractionEvents.java](versions/v1_20_1-common/bootstrap/src/main/java/dev/meldrite/v1201/compat/NativePlayerInteractionEvents.java) 构造带手持物品、手、点击面和命中坐标的交互事件；[PlayerInteractionMixin.java](versions/v1_20_1-common/bootstrap/src/main/java/dev/meldrite/v1201/hook/PlayerInteractionMixin.java) 在原生破坏或使用前应用取消结果并同步客户端 |
| 插件实体生成回调 ABI | 1.20.1 的 [WorldSpawnAbiTransform.java](adapters/paper-1.20.1/src/main/java/dev/meldrite/paper/compat/WorldSpawnAbiTransform.java) 在插件类准备阶段将 Java Consumer 三参数生成调用接入锁定 Paper API 的 Bukkit Consumer；版本装配显式开放桥类的加载路由 |
| 自定义铁砧与 CMI 反射兼容 | 1.20.1 的 [CraftInventoryAnvil.java](versions/v1_20_1-common/bootstrap/src/main/java/org/bukkit/craftbukkit/v1_20_R1/inventory/CraftInventoryAnvil.java) 统一原生与插件铁砧包装；[CraftAnvilScreenHandler.java](versions/v1_20_1-common/bootstrap/src/main/java/org/bukkit/craftbukkit/v1_20_R1/inventory/CraftAnvilScreenHandler.java) 保留物品和界面身份；[NativeAnvilContext.java](versions/v1_20_1-common/bootstrap/src/main/java/dev/meldrite/v1201/compat/NativeAnvilContext.java) 在事件期间选择真实容器，原生重命名字段通过 access widener 开放 |
| 原生容器视图与无类型界面关闭 | [CraftInventoryView.java](versions/v1_20_1-common/bootstrap/src/main/java/org/bukkit/craftbukkit/v1_20_R1/inventory/CraftInventoryView.java) 保留真实物品栏与原生槽位读写，通过 `ScreenHandlerBukkitViewMixin` 读取可空原生类型；无类型或未知类型使用通用储物视图；[InventoryEventBridge.java](versions/v1_20_1-common/bootstrap/src/main/java/dev/meldrite/v1201/compat/InventoryEventBridge.java) 缓存视图并在原生关闭时派发事件、释放查看者 |
| 日志、控制台输入与补全 | [LauncherConsole.java](modules/bootstrap-common/src/main/java/dev/meldrite/bootstrap/LauncherConsole.java)、[InteractiveEula.java](modules/bootstrap-common/src/main/java/dev/meldrite/bootstrap/InteractiveEula.java) 与 [console/](versions/v1_20_1-common/bootstrap/src/main/java/dev/meldrite/v1201/console/)；双端 `ServerLauncher`、`DependencyInstaller` 与 `ForgeInstallation` 在启动器及早期 Log4j2 阶段输出新版格式与配色；双端共用 `ConsoleText`（由各自 `MeldriteMixinPlugin` 注入加载器与 Mixin/噪声前缀）、`ConsoleLogging`、`DedicatedConsole`、`ConsoleInputLoop`、`ConsoleEulaPrompt`（经 `MainEulaPromptMixin` 与 `EulaPathAccess` 提供交互式 EULA 同意）与启动横幅；Forge 发行模块按 console lock 嵌入 JLine，两端 Mixin plugin 均在 `onLoad` 提前安装共享日志 |
| 控制台清屏与聊天格式 | [MeldriteCommands.java](versions/v1_20_1-common/bootstrap/src/main/java/dev/meldrite/v1201/bootstrap/MeldriteCommands.java) 校验原生输出源和作用实体；`ConsoleLogging.clearScreen()` 检查终端能力并协调日志，`ConsoleLineReader` 在 JLine 编辑锁内刷新提示符。`ConsoleChatLoggingMixin` 和 `CommandSourceBukkitMixin` 标记原生聊天及命令私聊回显；`ServerAdapter` 的控制台代理保留 Adventure CHAT 类型，`CraftServer` 和 `CraftConsoleCommandSender` 经 `ForwardLogHandler` 标记日志，只有控制台格式读取标记 |
| 启动卡顿诊断 | [StartupWatchdog.java](modules/bootstrap-common/src/main/java/dev/meldrite/bootstrap/StartupWatchdog.java) 只读采样启动阶段、堆/操作系统内存、进程 CPU 和受限线程堆栈；由 1.20.1 `MeldriteInitializer` 在启动阶段启停，不修改世界或自动终止服务端 |
| 运行时全局依赖 | `plugin-spi` 的 [GlobalLibraryAccess.java](modules/plugin-spi/src/main/java/dev/meldrite/plugin/spi/GlobalLibraryAccess.java) 显式区分源 API 类路径和服务端运行域。[GlobalLibraryRegistry.java](modules/plugin-classloading/src/main/java/dev/meldrite/plugin/classloading/GlobalLibraryRegistry.java) 校验、准备、缓存新增 JAR，识别标准 JVM Agent 清单并保留其宿主加载身份。[JvmClassPath.java](modules/plugin-classloading/src/main/java/dev/meldrite/plugin/classloading/JvmClassPath.java) 只读枚举 JDK 类路径。[NativeGlobalLibraryAccess.java](versions/v1_20_1-fabric/bootstrap/src/main/java/dev/meldrite/v1201/bootstrap/NativeGlobalLibraryAccess.java) 和 [ForgeGlobalLibraryAccess.java](versions/v1_20_1-forge/bootstrap/src/main/java/dev/meldrite/v1201/forge/bootstrap/ForgeGlobalLibraryAccess.java) 分别发布到 Fabric 与 Forge 运行加载域 |
| Paper 反射映射资源 | [LegacyMappings.java](adapters/paper-1.20.1/src/main/java/dev/meldrite/paper/compat/LegacyMappings.java) 读取共享 intermediary 表；Fabric 的 [NativeRuntimeMappings.java](versions/v1_20_1-fabric/bootstrap/src/main/java/dev/meldrite/v1201/bootstrap/NativeRuntimeMappings.java) 与 [ForgeRuntimeMappings.java](versions/v1_20_1-forge/bootstrap/src/main/java/dev/meldrite/v1201/forge/bootstrap/ForgeRuntimeMappings.java) 供早期原生 ABI 转换和插件宿主复用同一运行符号绑定，辅助类位于普通加载包；共享 [NativeReflectionMappings.java](versions/v1_20_1-common/bootstrap/src/main/java/dev/meldrite/v1201/bootstrap/NativeReflectionMappings.java) 生成标准 `META-INF/mappings/reobf.tiny`，各 Target 发布到自己的加载域 |
| Craft 世界原生句柄和边界缓存 | [CraftWorld.java](versions/v1_20_1-common/bootstrap/src/main/java/org/bukkit/craftbukkit/v1_20_R1/CraftWorld.java) 的 `world` 字段对应该门面的 canonical 原生世界，`worldBorder` 是实际使用的可替换缓存；清空句柄后原生操作明确失效，拒绝跨世界重绑以保持包装身份 |
| 区块持久数据与原生 NBT | `ChunkPersistentDataMixin` 的 `persistentDataContainer` 与 Bukkit 访问器共用真实 Dirty 容器，修改接入原生待保存状态；`ChunkSerializerPersistentDataMixin` 沿用现有 `BukkitValues` 键，并将完整区块读回数据写入临时包装后的真实 LevelChunk；`WorldChunkPersistentDataMixin` 保留生成中区块转正时的拷贝 |
| 原生区块构造与世界句柄 | [CraftChunk.java](versions/v1_20_1-common/bootstrap/src/main/java/org/bukkit/craftbukkit/v1_20_R1/CraftChunk.java) 的原生 `LevelChunk` 构造器读取既有 canonical 世界门面和区块坐标，`worldServer` 字段接入实际原生查询；清空后失效，拒绝跨世界重绑 |
| 反射注解元数据 | [ReflectionMetadataRemapper.java](adapters/paper-1.20.1/src/main/java/dev/meldrite/paper/compat/ReflectionMetadataRemapper.java) 保留注解字符串供反射库自行解释，同时重映射真实 JVM 类型引用；`LegacyNameTransform` 保留 CraftBukkit 普通字符串，由 `LegacyClassLookup` 在 `Class.forName` 和公开类加载器查询边界解析，避免重复添加版本包名 |
| 原生方块状态缓存兼容 | [BlockStatePaperCacheMixin.java](versions/v1_20_1-common/bootstrap/src/main/java/dev/meldrite/v1201/hook/BlockStatePaperCacheMixin.java) 初始化 Paper 的不透明度和碰撞边界缓存，并将修改接入原生查询；[BlockStateLightCacheMixin.java](versions/v1_20_1-common/bootstrap/src/main/java/dev/meldrite/v1201/hook/BlockStateLightCacheMixin.java) 将条件遮光缓存接入原生光照判断 |
| 区块节碰撞元数据 | [ChunkSectionCollisionCacheMixin.java](versions/v1_20_1-common/bootstrap/src/main/java/dev/meldrite/v1201/hook/ChunkSectionCollisionCacheMixin.java) 随原生 palette 重算与方块替换维护特殊碰撞计数、两位碰撞分类和真实查询；`MeldriteMixinPlugin` 桥接 Paper 的双可写 palette 构造；Fabric 继续沿用原生逐状态碰撞检查 |
| Mod 枚举投影与 API 注册表 | common 的 [NativeRegistryEnumProjection.java](versions/v1_20_1-common/bootstrap/src/main/java/dev/meldrite/v1201/compat/NativeRegistryEnumProjection.java) 发布 Sound、Attribute、村民职业/类型、猫/青蛙、画作与群系，绑定完整 key、原生身份及翻译键；[NativeRegistryApiTransform.java](versions/v1_20_1-common/bootstrap/src/main/java/dev/meldrite/v1201/compat/NativeRegistryApiTransform.java) 接入 API Registry；[CraftRegistry.java](versions/v1_20_1-common/bootstrap/src/main/java/org/bukkit/craftbukkit/v1_20_R1/CraftRegistry.java) 与 NativeRegistryBinding 在重载后刷新原生身份和缓存 |
| Paper 可写方块材质转换表 | [NativeMaterialProjection.java](versions/v1_20_1-common/bootstrap/src/main/java/dev/meldrite/v1201/compat/NativeMaterialProjection.java) 独立保存 frozen 注册表身份快照和可写转换表，`CraftMagicNumbers.BLOCK_MATERIAL` 引用稳定门面；表修改直接影响方块和 BlockData 的 Material 查询，未绑定时明确诊断 |
| 原生带原因实体插入 | [NativeEntitySpawner.java](versions/v1_20_1-common/bootstrap/src/main/java/dev/meldrite/v1201/compat/NativeEntitySpawner.java) 的 `addNative` 执行生成原因、事件取消和单实体原生插入；`ModifiableWorldSpawnReasonMixin` 提供 Paper 接口契约，`ServerWorldSpawnReasonMixin` 与 `ChunkRegionSpawnReasonMixin` 分别接入服务端与世界生成路径 |
| 配方材料精确匹配 | [IngredientExactMatchMixin.java](versions/v1_20_1-common/bootstrap/src/main/java/dev/meldrite/v1201/hook/IngredientExactMatchMixin.java) 提供 CraftBukkit 的 `exact` 字段，将物品及 NBT 比较接入原生材料判断，并通过 Fabric 专属 `FabricIngredientExactMatchMixin` 的 `requiresTesting()` 接入无序配方匹配，保留 Mod 自定义材料实现。共享 `NativeRecipeIngredients.Backend` 分别由 FabricRecipeIngredients、ForgeRecipeIngredients 绑定，Forge 材料与配方业务已接线，本轮集中生产场景已通过 |
| 配方与个人配方书同步 | [NativeRecipes.java](versions/v1_20_1-common/bootstrap/src/main/java/dev/meldrite/v1201/compat/NativeRecipes.java) 同步真实配方列表及每位玩家的 INIT 配方书；`PlayerManagerRecipeReloadMixin` 提供 Paper `reloadRecipeData()`，异步请求交由服务端主线程执行，不阻塞插件 worker |
| Mod 烹饪配方投影 | common 的 `CraftNativeCookingRecipe` 保留真实 Mod 配方句柄和烹饪属性，`NativeFurnaceEvents` 复用原生已计算结果协调事件；两个 Loader 的 `FurnaceSmeltEventsMixin` 分别绑定实际 getResultItem 和 assemble 调用 |
| 容器当前配方状态 | `InventoryRecipeMixin` 保留无配方状态容器的 Paper 默认契约；`CraftingInventoryRecipeMixin` 在工作台矩阵上保存真实配方；[RecipeManagerMixin.java](versions/v1_20_1-common/bootstrap/src/main/java/dev/meldrite/v1201/hook/RecipeManagerMixin.java) 将普通和缓存 ID 匹配结果写回矩阵，无匹配时清空 |
| 状态效果与原生颜色 | 1.20.1 的 [NativePotionProjection.java](versions/v1_20_1-common/bootstrap/src/main/java/dev/meldrite/v1201/compat/NativePotionProjection.java) 将原生效果接入 [PotionEffectProjection.java](adapters/paper-1.20.1/src/main/java/dev/meldrite/paper/registry/PotionEffectProjection.java)。[PackedRgb.java](adapters/paper-1.20.1/src/main/java/dev/meldrite/paper/compat/PackedRgb.java) 提取状态效果、实体和物品颜色的 RGB 通道，药水与炖菜的 NBT 使用完整整数效果 ID |
| 原生实体索引反射入口 | [ServerWorldPaperLookupMixin.java](versions/v1_20_1-common/bootstrap/src/main/java/dev/meldrite/v1201/hook/ServerWorldPaperLookupMixin.java) 将 Paper 的 `getEntityLookup()` 接入 `NativeEntityExtensions` 的真实原生索引，保持稳定包装身份和后端主线程约束 |
| Mod 菜单与混排槽位 | common/bootstrap 的 `NativeMenuInventory` 按真实 `AbstractContainerMenu.slots` 暴露槽位，`InventoryViewSlotsMixin` 接入锁定 API 的四个 final 槽位查询；Forge 的 `NetworkHooksMenuMixin` 保留 Forge 菜单打开协议并协调 Bukkit 事件 |
| Forge 维度传送与权限 | Forge/bootstrap 的 `ForgeEntityTeleport`、`EntityTeleportFacadeMixin`、`EntityTeleportInsertionMixin` 及 4 个移除一致性嵌套 Mixin 接入 `ITeleporter`、实体插入、移除状态与 canonical 门面迁移。`ForgePermissionBridge` 及 `PermissionApiMixin` 将已注册 Forge 权限节点接入 Bukkit 查询 |
| 原生 audience 数据包 | common/bridge 的 `NativeAudienceTransport` 将通用消息转换为真实系统消息、action bar、标题、tab 和 boss bar 数据包，沿服务器主线程与原生连接执行 |
| 玩家丢物品与取消恢复 | [NativePlayerDrop.java](versions/v1_20_1-common/bootstrap/src/main/java/dev/meldrite/v1201/compat/NativePlayerDrop.java) 实现 Paper 四参数丢物品、事件和取消后的背包恢复；`PlayerDropItemMixin` 将原生三参数路径接入事件，服务端玩家原有调用方继续负责实体插入与统计 |
| 原生反射构造器和静态 ABI | common 的 [NativeLegacyNmsApiTransform.java](versions/v1_20_1-common/bootstrap/src/main/java/dev/meldrite/v1201/compat/NativeLegacyNmsApiTransform.java) 在双端原生类定义前补齐区块节 Paper 构造器和 decoder 转发入口，游戏符号由 Target 注入的 `LegacyMappings.RuntimeNamespace` 解析；[NativeSectionBlockPacketConstructorTransform.java](versions/v1_20_1-common/bootstrap/src/main/java/dev/meldrite/v1201/compat/NativeSectionBlockPacketConstructorTransform.java) 提供分区方块更新包的状态数组构造，由 `NativeSectionBlockPacketMixin` 锚点接入；Target Mixin plugin 承担自身回调和专属 ABI |
| 插件重映射和旧版 ABI 兼容 | `plugin-classloading`、`remap-engine` → [paper/compat/](adapters/paper-1.20.1/src/main/java/dev/meldrite/paper/compat/) → [共享映射说明](versions/v1_20_1-common/mappings/README.md) 和版本原生实现 |
| 主线程性能与地图颜色计算 | [perf/](versions/v1_20_1-common/bootstrap/src/main/java/dev/meldrite/v1201/perf/)、对应 Mixin，以及 [paper/map/](adapters/paper-1.20.1/src/main/java/dev/meldrite/paper/map/) 和 `scheduler` 的计算服务；`DistanceBatch` 按查询成本选择连续快照扫描或网格裁剪，`SectionCollisionData` 在每次重建时分类本节 palette；可选 SIMD 实现分别位于版本 bootstrap 和 Paper 适配的 `src/vector/java/`，`MapPaletteImageTransform` 接入整图和逐色匹配并保留插件缓存 |
