<h1 align="center">Meldrite</h1>

<p align="center">
  <a href="https://github.com/VasilyZa/Meldrite/actions/workflows/runtime.yml">
    <img src="https://github.com/VasilyZa/Meldrite/actions/workflows/runtime.yml/badge.svg?branch=1.20.1" alt="Build">
  </a>
  <img src="https://img.shields.io/badge/Minecraft-1.20.1-3c8527" alt="Minecraft">
  <img src="https://img.shields.io/badge/Java-17%E2%80%9321-blue" alt="Java">
  <a href="LICENSE">
    <img src="https://img.shields.io/github/license/VasilyZa/Meldrite" alt="License">
  </a>
</p>

Meldrite 是 Minecraft 混合服务端，将 Fabric 或 Forge 的 Mod 加载环境与 Bukkit、Spigot、Paper 插件运行环境接入同一服务端

## 版本与运行环境

| Minecraft | Target | Loader | API Profile | 运行环境 |
| --- | --- | --- | --- | --- |
| 1.20.1 | `1.20.1-fabric` | Fabric Loader | `paper-1.20.1` | Java 17–21 |
| 1.20.1 | `1.20.1-forge` | Forge 47.4.29 | `paper-1.20.1` | Java 17–21 |

仓库另有 `1.21.1-fabric` 的入口、适配和发行骨架，使用 Java 21

## 下载与启动

在 Releases 中选择对应 Target 的服务端 JAR，将其放入服务端目录并重命名为 `meldrite.jar`

[下载发行包](https://github.com/VasilyZa/Meldrite/releases)

在该目录执行启动命令，示例分配 2 GiB 初始堆和 4 GiB 最大堆

```bash
java -Xms2G -Xmx4G -jar meldrite.jar nogui
```

首次启动会准备运行依赖并生成 `eula.txt`，阅读文件中的协议链接，接受协议后将 `eula=false` 改为 `eula=true`，再次执行启动命令

Fabric 和 Forge 的依赖准备均由 Meldrite 启动器执行，下载的依赖保存在 `libraries/`，后续启动复用本地缓存

Forge 的游戏服务端与启动器在同一 JVM 中运行，堆配置、GC、JDWP 与 JVM 日志参数直接作用于该进程，首次准备运行库时启动器单独运行官方安装器并等待安装完成
使用 `user_jvm_args.txt` 时，将它作为 Java 参数文件传入

```bash
java @user_jvm_args.txt -jar meldrite.jar nogui
```

### 添加 Mod 与插件

- 将对应 Minecraft 版本和 Loader 的服务端 Mod 放入 `mods/`
- 将 Mod 所需的前置依赖放入 `mods/`
- 将 Bukkit、Spigot 或 Paper 插件 JAR 放入 `plugins/`
- 启动服务端，插件配置和数据由各插件写入 `plugins/` 下的目录

### 配置与目录

| 路径 | 用途 |
| --- | --- |
| `server.properties` | Minecraft 服务端配置 |
| `eula.txt` | Minecraft EULA 接受状态 |
| `mods/` | Mod JAR |
| `plugins/` | 插件 JAR、配置和数据 |
| `config/` | Mod 配置 |
| `libraries/` | 运行依赖和启动缓存 |
| `logs/` | 服务端日志 |

世界目录由 `server.properties` 中的 `level-name` 设置决定，默认值为 `world`

Forge 依赖准备日志保存在 `logs/forge-bootstrap.log`，安装详情保存在 `logs/forge-install-*/installer.log`

### 控制台

两端共用 Meldrite 的日志格式和 JLine 3 控制台，提供命令补全和输入高亮

| 参数 | 用途 |
| --- | --- |
| `nogui` | 使用命令行启动 |
| `--nojline` | 使用普通终端输入 |
| `--noconsole` | 关闭控制台输入 |

可在 `-jar` 前使用 `-Dmeldrite.console.color=auto|truecolor|ansi16|plain` 指定控制台配色模式（默认 `auto`，亦遵守 `NO_COLOR` 环境变量）

参数放在 JAR 文件名之后

```bash
java -Xms2G -Xmx4G -jar meldrite.jar nogui --nojline
```

| 命令 | 用途 |
| --- | --- |
| `meldrite version` | 查看 Meldrite、Minecraft、Loader 和 Java 版本 |
| `meldrite workers` | 查看后台任务与计算线程状态 |
| `meldrite audit` | 检查原生 ABI 结构并写入 `reports/meldrite/native-abi.json` |
| `meldrite clear` | 清除终端屏幕和回滚记录，仅服务端控制台可用 |

游戏内执行命令时加上 `/`，`meldrite workers` 和 `meldrite audit` 需要原生命令权限等级 2

控制台可输入 `meldrite clear` 或 `/meldrite clear`，JLine 会重绘当前提示符和编辑内容，清屏成功后无回执

清屏需要支持清屏控制序列的终端，输出重定向或 `dumb` 终端会提示无法清屏；支持回滚缓冲的终端会一并清除回滚记录，其他支持清屏的终端仅清除可见屏幕

`NO_COLOR` 和 `-Dmeldrite.console.color=plain` 只关闭配色，`-Dterminal.ansi=false` 保留 JLine 编辑并关闭配色与清屏

`-Dmeldrite.console.color=ansi16` / `truecolor` 或 `-Dterminal.ansi=true` 可在面板等无交互终端环境下强制开启日志上色

聊天消息在控制台显示时间、等级和正文，磁盘日志沿用标准格式

### 优化参数与 worker 配置

以下 JVM 参数适用于 1.20.1 的 Fabric 和 Forge，放在 `-jar` 之前

| 参数 | 用途 | 默认行为 |
| --- | --- | --- |
| `-Dmeldrite.async.threads=N` | 插件异步线程数 | 按 CPU 数的一半计算，最多 8，受最大堆预算限制 |
| `-Dmeldrite.compute.threads=N` | 内部纯计算并发数，包含调用线程 | 按 CPU 数的一半计算，最多 16，受最大堆预算限制 |
| `-Dmeldrite.async.queue-capacity=N` | 插件异步任务队列容量 | `max(32, 异步线程数 × 8)` |
| `-Dmeldrite.compute.minimum-batch=N` | 内部计算的并行批次阈值 | `4096` |
| `--add-modules=jdk.incubator.vector` | 加载 Vector API 模块，供地图颜色转换和共享原生 SIMD 内核使用 | 显式启用 |
| `-Dmeldrite.vector.disabled=true` | 关闭 Meldrite 的 Vector 内核，使用标量实现 | `false` |

异步线程数和计算并发数的范围均为 1–64，异步队列容量范围为 1–65536，并行批次阈值至少为 1

示例使用 4 个插件异步线程、4 路内部计算并发，并加载 Vector API 模块

```bash
java -Xms2G -Xmx4G \
  --add-modules=jdk.incubator.vector \
  -Dmeldrite.async.threads=4 \
  -Dmeldrite.compute.threads=4 \
  -jar meldrite.jar nogui
```

Vector 内核根据模块与内核可用性选择，使用 `meldrite workers` 查看线程池状态和地图颜色转换的 Vector 位宽

### 原生优化

以下五项原生优化在 Fabric 默认启用，在 Forge 均为实验性功能且默认关闭

| 优化 | 单独关闭参数 |
| --- | --- |
| 流体 | `-Dmeldrite.performance.fluid.disabled=true` |
| 实体追踪 | `-Dmeldrite.performance.tracking.disabled=true` |
| 寻路索引 | `-Dmeldrite.performance.path-index.disabled=true` |
| 快照复制 | `-Dmeldrite.performance.snapshot-copy.disabled=true` |
| 碰撞缓存 | `-Dmeldrite.performance.collision-cache.disabled=true` |

Forge 使用 `-Dmeldrite.performance.experimental=true` 显式开启上述实验性原生优化

两端均可使用 `-Dmeldrite.performance.disabled=true` 关闭上述全部原生优化，此开关优先于实验性启用开关，各项开关均放在 `-jar` 之前

## 从源码构建

构建环境包含 Java 21、Java 17 工具链（构建 `1.20.1-forge` 另需 Java 25 工具链供 ForgeGradle Mavenizer 使用）、Python 3 和 Git，Gradle 9.8.0 由仓库的 Wrapper 提供

获取源码后，在仓库根目录准备锁定的构建依赖

```bash
python3 .github/scripts/prepare-build.py
```

构建 Fabric 发行包

```bash
./gradlew :mc1201-fabric:assemble -Ptarget=1.20.1-fabric --configure-on-demand
```

构建 Forge 发行包

```bash
./gradlew :mc1201-forge:assemble -Ptarget=1.20.1-forge --configure-on-demand
```

| Target | 可执行 JAR |
| --- | --- |
| `1.20.1-fabric` | `distributions/mc-1.20.1-fabric/build/server/meldrite-1.20.1-fabric.jar` |
| `1.20.1-forge` | `distributions/mc-1.20.1-forge/build/server/meldrite-1.20.1-forge.jar` |

同一输出目录还会生成带完整版本号的 JAR，版本号由构建日期、Git 提交数、Target 和 channel 组成

构建默认使用 `dev` channel，通过 `-Pmeldrite.channel=release` 或 `-Pmeldrite.channel=pre-release` 选择发行类型

## 源码结构

| 路径 | 职责 |
| --- | --- |
| `modules/` | 通用服务、插件运行时、类加载、事件、调度和映射引擎 |
| `adapters/` | Bukkit/Paper API 适配与插件宿主 |
| `versions/v1_20_1-common/` | 1.20.1 共享 Mojmap 原生实现、CraftBukkit、Bridge 和业务 Mixin |
| `versions/v1_20_1-fabric/` | Fabric 入口、映射绑定和平台实现 |
| `versions/v1_20_1-forge/` | Forge 入口、模块层、SRG 映射和平台实现 |
| `distributions/` | 各 Target 的发行构建、依赖安装和启动器 |
| `gradle/targets.json` | Target、API Profile、Java 版本和 Gradle 项目注册 |
| `contracts/` | API 清单、依赖锁与架构规则 |

Target 由 Minecraft 版本和 Loader 组成，API Profile 定义对应的 API 适配层，1.20.1 的 Fabric 与 Forge 共用 `paper-1.20.1`

1.20.1 的公共原生源码使用 Mojmap，由两个 Target 分别编译和生产重映射

[Target 布局说明](docs/architecture/target-layout.md)

## 许可证

项目许可证见 [LICENSE](LICENSE)

CraftBukkit 相关源码保留[上游许可证](versions/v1_20_1-common/bootstrap/UPSTREAM-CraftBukkit-LICENSE.txt)
