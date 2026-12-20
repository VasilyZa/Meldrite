<h1 align="center">Meldrite</h1>

<p align="center">
  <a href="https://github.com/VasilyZa/Meldrite/actions/workflows/runtime.yml">
    <img src="https://github.com/VasilyZa/Meldrite/actions/workflows/runtime.yml/badge.svg?branch=1.20.1" alt="Build">
  </a>
  <img src="https://img.shields.io/badge/Minecraft-1.20.1-3c8527" alt="Minecraft">
  <img src="https://img.shields.io/badge/Java-21%2B-blue" alt="Java">
  <a href="LICENSE">
    <img src="https://img.shields.io/github/license/VasilyZa/Meldrite" alt="License">
  </a>
</p>

Meldrite 是面向 Minecraft 1.20.1 的混合服务端：在同一个服务端进程中接入 Fabric 或 Forge 的 Mod 加载环境，以及 Bukkit、Spigot、Paper 插件运行环境。

## 项目重点

本次更新后的 Meldrite 重点不是另起一套 Mod 或插件格式，而是在保留 Java 生态兼容性的前提下优化启动和部分计算路径：

1. **Fabric 与 Forge 双端发行**：1.20.1 同时提供 Fabric 和 Forge 47.4.29 服务端包，共享 Paper 1.20.1 插件宿主与业务实现。
2. **Java 21+**：服务端运行时以 Java 21 或更高版本为最低要求，JVM 参数、日志和垃圾回收器仍按标准 Java 方式配置。
3. **原版 JAR 兼容**：Mod 仍放入 `mods/`，Bukkit/Spigot/Paper 插件仍放入 `plugins/`；继续使用原版 `.jar`，不需要转换成 Rust 专用格式。
4. **Rust 性能路径可选**：只有显式追加唯一开关 `-rustperformance` 才启用 Rust；默认关闭，不改变原有 Java/JVM 路径。
5. **启动和进服优化**：可选路径会在 Loader 启动前预取 Mod/Plugin JAR 的字节，并保留无预登录监听器时的快速登录路径，减少冷启动和空回调带来的等待。
6. **Rust 只加速明确边界内的工作**：Rust 负责地图颜色像素转换、JAR 磁盘预取和原生库准备，不接管 Java 类加载、插件回调、游戏主线程或 JVM 垃圾回收。
7. **失败自动回退**：未提供匹配平台库、平台不支持或 JNI 加载失败时，地图计算回到 Java Vector/标量路径；Mod、Plugin 的加载语义不因 Rust 开关改变。

> **重要边界**：`-rustperformance` 不是 Rust GC，也不是把整个 Minecraft 启动器、地图渲染器或 JVM 搬到 Rust。Rust 不持有 Java 堆对象，不替换 G1、ZGC、Serial GC 等 JVM 收集器。

## 版本与运行环境

| Minecraft | Target | Loader | API Profile | 运行环境 |
| --- | --- | --- | --- | --- |
| 1.20.1 | `1.20.1-fabric` | Fabric Loader | `paper-1.20.1` | Java 21 或更新版本 |
| 1.20.1 | `1.20.1-forge` | Forge 47.4.29 | `paper-1.20.1` | Java 21 或更新版本 |

仓库另有 `1.21.1-fabric` 的入口、适配和发行骨架，使用 Java 21；当前主要开发和完整发行目标仍是 1.20.1 的 Fabric 与 Forge。

## 下载与启动

在 [Releases](https://github.com/VasilyZa/Meldrite/releases) 中选择对应 Target 的服务端 JAR，将其放入服务端目录并重命名为 `meldrite.jar`。

### 默认稳定模式

不追加任何 Rust 参数时，Meldrite 使用原有 Java/JVM 路径。即使 `libraries/meldrite/native/` 中已经有缓存的原生库，也不会加载 Rust：

```bash
java -Xms2G -Xmx4G -jar meldrite.jar nogui
```

### 可选 Rust 性能模式

只在 JAR 文件名之后追加唯一开关 `-rustperformance`：

```bash
java -Xms2G -Xmx4G -jar meldrite.jar nogui -rustperformance
```

启动器会在启用该开关后：

- 从发行 JAR 中提取与当前系统和 CPU 架构匹配的 Rust 原生库；
- 将原生库缓存到 `libraries/meldrite/native/`，后续启动复用缓存；
- 在 Loader 启动前有界预取 `mods/` 和 `plugins/` 中的 JAR 字节，减少冷启动时的磁盘等待；
- 启用 Rust 地图颜色像素转换（如果当前发行包提供匹配库）。

这不是从互联网单独下载 Rust 运行库：优先使用发行 JAR 内已打包的库。当前发行包没有匹配平台库时，会记录诊断并回到 Java 路径，不影响服务端正常启动。除 `-rustperformance` 外，没有 `-g1gc`、`-zgc`、`-sgc` 等 Meldrite 自定义 GC 开关。

### 使用 `user_jvm_args.txt`

`user_jvm_args.txt` 只存放 Java/JVM 参数，并放在 `-jar` 之前。Rust 模式仍然需要显式追加开关：

```bash
# 默认 Java/JVM 路径
java @user_jvm_args.txt -jar meldrite.jar nogui

# 显式启用 Rust 性能路径
java @user_jvm_args.txt -jar meldrite.jar nogui -rustperformance
```

首次启动会准备运行依赖并生成 `eula.txt`。阅读文件中的协议链接，接受协议后将 `eula=false` 改为 `eula=true`，再执行启动命令。

Fabric 和 Forge 的依赖准备均由 Meldrite 启动器执行，Java 运行依赖保存在 `libraries/`，后续启动复用本地缓存。Forge 的游戏服务端与启动器在同一 JVM 中运行，堆配置、GC、JDWP 与 JVM 日志参数直接作用于该进程；首次准备运行库时，启动器会单独运行官方安装器并等待安装完成。

### 添加 Mod 与插件

- 将对应 Minecraft 版本和 Loader 的服务端 Mod 放入 `mods/`；
- 将 Mod 所需的前置依赖放入 `mods/`；
- 将 Bukkit、Spigot 或 Paper 插件 JAR 放入 `plugins/`；
- 启动服务端，插件配置和数据由各插件写入 `plugins/` 下的目录。

Rust 性能路径不会解析、重写或替代这些 JAR。ZIP 读取、字节码定义、类加载器、Mod/Plugin 生命周期和回调仍由 Fabric/Forge 与 JVM/Java 负责，因此原版 `.jar` 兼容路径保持不变。

### 配置与目录

| 路径 | 用途 |
| --- | --- |
| `server.properties` | Minecraft 服务端配置 |
| `eula.txt` | Minecraft EULA 接受状态 |
| `mods/` | Mod JAR |
| `plugins/` | 插件 JAR、配置和数据 |
| `config/` | Mod 配置 |
| `libraries/` | Java 运行依赖和 Rust/启动缓存 |
| `libraries/meldrite/native/` | 已提取的 Meldrite 原生库缓存 |
| `logs/` | 服务端日志 |

世界目录由 `server.properties` 中的 `level-name` 设置决定，默认值为 `world`。

Forge 依赖准备日志保存在 `logs/forge-bootstrap.log`，安装详情保存在 `logs/forge-install-*/installer.log`。

### 控制台

两端共用 Meldrite 的日志格式和 JLine 3 控制台，提供命令补全和输入高亮。

| 参数 | 用途 |
| --- | --- |
| `nogui` | 使用命令行启动 |
| `--nojline` | 使用普通终端输入 |
| `--noconsole` | 关闭控制台输入 |

可在 `-jar` 前使用 `-Dmeldrite.console.color=auto|truecolor|ansi16|plain` 指定控制台配色模式（默认 `auto`，亦遵守 `NO_COLOR` 环境变量）。参数放在 JAR 文件名之后的示例：

```bash
java -Xms2G -Xmx4G -jar meldrite.jar nogui --nojline
```

| 命令 | 用途 |
| --- | --- |
| `meldrite version` | 查看 Meldrite、Minecraft、Loader 和 Java 版本 |
| `meldrite workers` | 查看后台任务与计算线程状态 |
| `meldrite audit` | 检查原生 ABI 结构并写入 `reports/meldrite/native-abi.json` |
| `meldrite clear` | 清除终端屏幕和回滚记录，仅服务端控制台可用 |

游戏内执行命令时加上 `/`，`meldrite workers` 和 `meldrite audit` 需要原生命令权限等级 2。

控制台可输入 `meldrite clear` 或 `/meldrite clear`，JLine 会重绘当前提示符和编辑内容，清屏成功后无回执。清屏需要支持清屏控制序列的终端，输出重定向或 `dumb` 终端会提示无法清屏；支持回滚缓冲的终端会一并清除回滚记录，其他支持清屏的终端仅清除可见屏幕。

`NO_COLOR` 和 `-Dmeldrite.console.color=plain` 只关闭配色，`-Dterminal.ansi=false` 保留 JLine 编辑并关闭配色与清屏。`-Dmeldrite.console.color=ansi16`、`truecolor` 或 `-Dterminal.ansi=true` 可在面板等无交互终端环境下强制开启日志上色。聊天消息在控制台显示时间、等级和正文，磁盘日志沿用标准格式。

## 优化参数与 worker 配置

以下 JVM 参数适用于 1.20.1 的 Fabric 和 Forge，均放在 `-jar` 之前：

| 参数 | 用途 | 默认行为 |
| --- | --- | --- |
| `-Dmeldrite.async.threads=N` | 插件异步线程数 | 按 CPU 数的一半计算，最多 8，受最大堆预算限制 |
| `-Dmeldrite.compute.threads=N` | 内部纯计算并发数，包含调用线程 | 按 CPU 数的一半计算，最多 16，受最大堆预算限制 |
| `-Dmeldrite.async.queue-capacity=N` | 插件异步任务队列容量 | `max(32, 异步线程数 × 8)` |
| `-Dmeldrite.compute.minimum-batch=N` | 内部计算的并行批次阈值 | `4096` |
| `--add-modules=jdk.incubator.vector` | 加载 Vector API 模块，供地图颜色转换和共享 SIMD 内核使用 | 显式启用 |
| `-Dmeldrite.vector.disabled=true` | 关闭 Meldrite 的 Vector 内核，使用标量实现 | `false` |

异步线程数和计算并发数的范围均为 1–64，异步队列容量范围为 1–65536，并行批次阈值至少为 1。

示例使用 4 个插件异步线程、4 路内部计算并发，并加载 Vector API 模块：

```bash
java -Xms2G -Xmx4G \
  --add-modules=jdk.incubator.vector \
  -Dmeldrite.async.threads=4 \
  -Dmeldrite.compute.threads=4 \
  -jar meldrite.jar nogui
```

Vector 内核根据模块与 CPU 可用性选择，使用 `meldrite workers` 查看线程池状态和地图颜色转换的 Vector 位宽。上述 Java 线程池配置与 `-rustperformance` 是相互独立的；Rust 不会替换插件异步任务或 Minecraft 主线程调度。

## 启动和进服速度优化

### 启动阶段 JAR 预取

启用 `-rustperformance` 后，启动器会在 Fabric/Forge Loader 真正加载之前，对 `mods/` 和 `plugins/` 中的 JAR 做有界、只读的磁盘预取，让操作系统提前建立页缓存。它不会提前定义类、执行插件代码或改变 Loader 的发现顺序，因此优化的是冷启动磁盘等待，而不是替换 Java 类加载流程。

### 进服延迟

两端在没有异步和同步预登录监听器时，直接继续原生登录流程，不再排队执行空的预登录回调。认证、Forge 握手、插件登录事件和世界加载不变。可用 `-Dmeldrite.login.prelogin-fast-path.disabled=true` 恢复旧路径；独立 Fabric 测试服可用 `--login-probe` 和 `--prelogin-baseline` 对照 `login.loginSuccessMs`（收到 Login Success）和 `login.totalMs`（收到 Game Join）。

## Rust 性能路径

`-rustperformance` 是一个**显式启用的可选加速层**，只做以下三类工作：

| Rust 工作 | 实际范围 | 明确不负责 |
| --- | --- | --- |
| 地图颜色像素转换 | 处理 Java 传入的不可变像素快照；x86-64 在 CPU 支持时优先使用 AVX2，并使用有界并行 | 不接管完整地图渲染、世界修改、游戏主线程或插件调度 |
| 启动阶段 JAR 预取 | 有界读取 Mod/Plugin JAR，帮助建立操作系统页缓存 | 不解析 ZIP、不定义字节码、不替换 Fabric/Forge Loader 或 ClassLoader |
| 原生库准备 | 从发行 JAR 提取匹配平台的库并缓存，校验后供 JNI 加载 | 不从互联网下载 Rust 依赖，不运行任意插件代码 |

平台和回退规则：

- 启动器和构建布局支持 Windows、Linux、macOS 的 x86-64 与 arm64 目标；具体发行 JAR 只会包含构建时实际提供并嵌入的对应平台库。
- x86-64 优先使用 AVX2；CPU 不支持 AVX2 时使用 Rust 标量路径。arm64 使用对应架构的兼容实现，不依赖 AVX2。
- 当前平台没有内置匹配库、原生库校验失败、JNI 加载失败或 Rust 运行时不可用时，自动回到 Java Vector/标量地图路径；JAR 兼容和服务端启动不会被 Rust 失败阻断。
- 不带 `-rustperformance` 时不加载 Rust，即使本地已经存在缓存库。

更多实现和本地构建说明见 [外置 Rust 地图内核](docs/architecture/rust-map-colors.md)。

## JVM 垃圾回收说明

Meldrite 不替换 JVM 垃圾回收器，也没有自定义 Rust GC。Java 对象、Java 堆、线程安全点和 GC 周期仍由用户启动的 Java 21 JVM 管理。需要选择收集器时，继续使用 JVM 原生参数并放在 `-jar` 之前，例如由用户自行配置 Serial GC、G1 或 ZGC；`-rustperformance` 不会覆盖这些设置。

因此，Rust 性能路径可以与 Java 21 支持的 GC 配置共存，但二者职责完全分离：Rust 只处理上表中的原生加速任务，GC 仍按 JVM 的标准实现运行。

## 其他原生优化

以下五项优化与 `-rustperformance` 独立。在 Fabric 默认启用，在 Forge 默认关闭，需要显式打开 Forge 的实验性原生优化：

| 优化 | 单独关闭参数 |
| --- | --- |
| 流体 | `-Dmeldrite.performance.fluid.disabled=true` |
| 实体追踪 | `-Dmeldrite.performance.tracking.disabled=true` |
| 寻路索引 | `-Dmeldrite.performance.path-index.disabled=true` |
| 快照复制 | `-Dmeldrite.performance.snapshot-copy.disabled=true` |
| 碰撞缓存 | `-Dmeldrite.performance.collision-cache.disabled=true` |

Forge 使用 `-Dmeldrite.performance.experimental=true` 显式开启上述实验性原生优化。两端均可使用 `-Dmeldrite.performance.disabled=true` 关闭上述全部原生优化；此开关优先于实验性启用开关，各项开关均放在 `-jar` 之前。

## 从源码构建

构建环境包含 Java 21、Java 17 工具链（构建 `1.20.1-forge` 另需 Java 25 工具链供 ForgeGradle Mavenizer 使用）、Rust 工具链、Python 3 和 Git，Gradle 9.8.0 由仓库的 Wrapper 提供。

获取源码后，在仓库根目录准备锁定的构建依赖：

```bash
python3 .github/scripts/prepare-build.py
```

构建本机的可选 Rust 地图库（需要本机安装 Rust 和 Java 21）：

```bash
python3 tools/build-rust-map.py
```

构建 Fabric 发行包：

```bash
./gradlew :mc1201-fabric:assemble -Ptarget=1.20.1-fabric --configure-on-demand
```

构建 Forge 发行包：

```bash
./gradlew :mc1201-forge:assemble -Ptarget=1.20.1-forge --configure-on-demand
```

| Target | 可执行 JAR |
| --- | --- |
| `1.20.1-fabric` | `distributions/mc-1.20.1-fabric/build/server/meldrite-1.20.1-fabric.jar` |
| `1.20.1-forge` | `distributions/mc-1.20.1-forge/build/server/meldrite-1.20.1-forge.jar` |

同一输出目录还会生成带完整版本号的 JAR，版本号由构建日期、Git 提交数、Target 和 channel 组成。构建默认使用 `dev` channel，通过 `-Pmeldrite.channel=release` 或 `-Pmeldrite.channel=pre-release` 选择发行类型。

## 源码结构

| 路径 | 职责 |
| --- | --- |
| `modules/` | 通用服务、插件运行时、类加载、事件、调度和映射引擎 |
| `adapters/` | Bukkit/Paper API 适配与插件宿主 |
| `versions/v1_20_1-common/` | 1.20.1 共享 Mojmap 原生实现、CraftBukkit、Bridge 和业务 Mixin |
| `versions/v1_20_1-fabric/` | Fabric 入口、映射绑定和平台实现 |
| `versions/v1_20_1-forge/` | Forge 入口、模块层、SRG 映射和平台实现 |
| `adapters/paper-1.20.1/native/map-colors/` | Rust 地图颜色 JNI 库源码 |
| `tools/build-rust-map.py` | 按当前平台构建并准备 Rust 原生库 |
| `distributions/` | 各 Target 的发行构建、依赖安装和启动器 |
| `gradle/targets.json` | Target、API Profile、Java 版本和 Gradle 项目注册 |
| `contracts/` | API 清单、依赖锁与架构规则 |

Target 由 Minecraft 版本和 Loader 组成，API Profile 定义对应的 API 适配层，1.20.1 的 Fabric 与 Forge 共用 `paper-1.20.1`。

1.20.1 的公共原生源码使用 Mojmap，由两个 Target 分别编译和生产重映射。

[Target 布局说明](docs/architecture/target-layout.md)

## 许可证

项目许可证见 [LICENSE](LICENSE)。

CraftBukkit 相关源码保留[上游许可证](versions/v1_20_1-common/bootstrap/UPSTREAM-CraftBukkit-LICENSE.txt)。
