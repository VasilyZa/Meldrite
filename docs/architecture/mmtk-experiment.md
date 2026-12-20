# 1.20.1 Fabric 的 MMTk 运行实验

MMTk 是用 Rust 实现的垃圾回收工具包。这里用带 MMTk binding 的 OpenJDK 21 替换**启动服务端的 JVM**，不是在 Meldrite JAR 内用 JNI 启用收集器。指定 `-XX:+UseThirdPartyHeap` 后，MMTk 管理 Java 对象堆并调度 GC 工作；HotSpot 仍负责 Java 线程、JIT、安全点、根扫描的 VM 接入和 GC 工作线程的创建。`threads=N` 配置的是 Rust 收集器的 GC 工作线程数，不是 Meldrite 的异步插件池或纯计算池。

实验只面向 `1.20.1-fabric`。现有 Minecraft tick、事件回调、插件调度和 Java 内部计算池保持原样。Immix 是并行的停顿式收集器；不承诺更低的停顿或更高的吞吐。没有将 MMTk 纳入默认构建、发行包或兼容性声明。

## 准备外部运行时

使用 [MMTk OpenJDK 21 v0.33.0](https://github.com/mmtk/mmtk-openjdk/releases/tag/v0.33.0-jdk-21) 的 `jdk-21.0.9-internal_linux-x64_bin.tar.gz`。此实验基线是 **Linux x86-64**；Windows 上需要可运行该 Linux 发行包的环境（例如已配置的 WSL2）。不能把这个归档里的 `java` 或 MMTk 库放进普通 Windows JDK 使用。Gradle 仍用仓库要求的常规 JDK 工具链。

在 Linux 环境校验并解压归档，将 `MMTK_JDK` 指向解压后包含 `bin/java` 的目录：

```bash
printf '%s  %s\n' \
  'ca26fa4cf55a7688c3a534e2d493b20cb790a57b67382031e27e1ef38d5e0d80' \
  'jdk-21.0.9-internal_linux-x64_bin.tar.gz' | sha256sum -c - &&
  tar -xzf jdk-21.0.9-internal_linux-x64_bin.tar.gz
```

先检查 JVM 是否真的选择了 MMTk。仅有 Java 21 版本号，或仅传入 JVM 参数，都不能证明已经切换收集器。此命令应输出 `Using MMTk`；普通 OpenJDK 不识别 `UseThirdPartyHeap`，且不会静默回退。

```bash
"$MMTK_JDK/bin/java" -XX:+UseThirdPartyHeap \
  -XX:ThirdPartyHeapOptions=plan=Immix,threads=4 -Xlog:gc -version
```

在独立测试服目录内，用现有 Fabric 可执行 JAR 手动启动：

```bash
"$MMTK_JDK/bin/java" -Xms2G -Xmx4G -XX:+UseThirdPartyHeap \
  -XX:ThirdPartyHeapOptions=plan=Immix,threads=4 -Xlog:gc=debug \
  -jar /path/to/meldrite-1.20.1-fabric.jar nogui
```

切回常规 JVM 时，使用原 Java 可执行文件并去掉 `UseThirdPartyHeap` 和 `ThirdPartyHeapOptions`。不要直接用实验运行时打开生产世界。

## 独立服务端验收

在仓库根目录运行。需要实际构建的 Fabric 发行包和你已经接受协议的 `eula.txt`；工具不会代为接受 EULA。它复制 JAR 和 EULA 到独立目录，使用回环地址，验证网络状态、保存和重启：

```bash
python3 tools/verify-executable-server.py \
  --java "$MMTK_JDK/bin/java" \
  --jar distributions/mc-1.20.1-fabric/build/server/meldrite-1.20.1-fabric.jar \
  --eula /path/to/accepted/eula.txt \
  --mmtk-gc-threads 2
```

实验模式在两个进程中都要求看到 JVM 的 `Using MMTk`、Fabric `1.20.1` 及 Java 21 的实际运行日志。验收启用较早触发回收的 `stress_factor`，并要求两次启动合计至少有一轮 MMTk GC 达到恢复 mutator 的阶段；这个压力参数不用于上面的手动启动。它会清除继承的 `MMTK_*` 与 JVM 参数注入环境变量，避免覆盖试验配置。报告中的 `requestedGcThreads` 是传给 MMTk 的配置值，不是对活跃线程的实测；实际日志与两阶段报告保存在 `build/reports/meldrite/executable-server/`。

此验证不测 GC 性能，不证明 Mod 或插件普遍兼容，也不能替代长时间存档、分配压力及真实插件组合的回归。若进一步把服务端计算多线程移到 Rust，应先挑选只操作快照的计算内核；不能把任意 Java 插件回调和主线程世界修改直接交给 Rust worker。
