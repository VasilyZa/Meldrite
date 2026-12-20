# 1.20.1 外置 Rust 地图内核

Fabric 和 Forge 共用 Paper 1.20.1 适配器中的地图转换入口。可选 JNI 库只处理整图的 ARGB 像素快照和标准调色板，不接触游戏对象、插件回调或 Java 堆指针。动态检测 AVX2，结果保留透明度阈值和调色板同分时取先遇到的颜色。插件自定义颜色、插件颜色缓存、单次 `matchColor` 和不合适的批次都继续使用原来的 Java 路径。

## 构建与启用

运行和构建 JNI 需要 Java 21 JDK；Rust 1.90+。Windows 使用装有 C/C++ 工具的 Developer Command Prompt；Linux 和 macOS 使用系统 C 编译器。x86-64 与 arm64 均有对应构建目标。默认 Rust 性能路径关闭；发行构建会嵌入构建时已有的本机 Rust 库，启动时只有 `-rustperformance` 才会提取和加载它。Cargo 构建不需要联网或第三方 crate。

```bash
python tools/build-rust-map.py --java-home /path/to/jdk-21
```

脚本输出产物的绝对路径：Windows 为 `build/rust-map-colors/x86_64-pc-windows-msvc/meldrite_map_colors.dll`，Linux 为 `build/rust-map-colors/x86_64-unknown-linux-gnu/libmeldrite_map_colors.so`。

启动时只需在 JAR 后追加唯一开关，Fabric 和 Forge 相同：

```bash
java -Dmeldrite.compute.threads=4 -jar meldrite.jar nogui -rustperformance
```

启动器会把发行 JAR 内匹配当前平台的库提取到 `libraries/meldrite/native/` 并复用缓存；未带开关时即使缓存存在也不会加载 Rust。发行构建会嵌入构建时提供的 Windows/Linux/macOS 库；如果某个目标没有对应产物，启用开关会明确报错。启动器还会用 Rust 有界读取 Mod/Plugin JAR 到系统页缓存，以减少冷启动时的磁盘等待。

`meldrite workers` 的 `Rust map` 显示加载状态和并发上限。未配置时不加载；不支持 AVX2、ABI 不符或无法加载时使用 Java，配置错误会写日志。运行中最多允许一批进入 Rust，其余批次用 Java；Rust 使用最多 4 路（含调用线程），受 `meldrite.compute.threads` 限制，至少每路 4096 像素。每批最多 262144 像素，返回前会等待所有 native worker 结束。该设置与 JVM GC 和插件异步线程池无关。

## 进服对照

在已有接受 EULA 的独立 Fabric 测试环境，分别用 `tools/verify-executable-server.py --login-probe` 和额外加 `--prelogin-baseline` 的命令启动同一个发行包。每次还需传入 `--java`、`--jar` 和 `--eula`。报告用 `preloginBaselineRequested` 标记是否请求旧路径。比较 `login.loginSuccessMs`（连接到 Login Success）、`login.gameJoinAfterLoginMs`（之后到 Game Join）和 `login.totalMs`（连接到 Game Join）。对照时使用相同的客户端、模组和插件配置；分别比较初次启动和重启，重复多次以减小网络、tick 相位和世界冷启动波动。标记不证明命中快路径：如果有预登录监听器，仍使用旧路径。Forge 模组握手、在线认证和真实插件组合应使用对应客户端验证。地图内核的性能不等于进服延迟或服务器整体 TPS。

## JVM、Mod 和 Plugin 边界

Rust JNI 只接收完成复制的数值像素缓冲区，或复制后的 JAR 路径字符串；不持有 Java 堆引用，也不接管 JVM GC。G1、ZGC、Serial 等 GC 选择继续由 Java 21 启动参数决定。JAR 的最终 ZIP 读取、字节码定义、类加载器、事件回调和生命周期必须留在 JVM；Rust 只在类加载前做有界磁盘预取，这样可以保留原版 Mod/Plugin 格式及其 Java API 兼容性。`-rustperformance` 不会把任意插件代码放入 Rust 线程。
