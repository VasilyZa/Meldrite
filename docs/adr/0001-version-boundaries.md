# ADR 0001: Target 与 API Profile 边界

原生兼容边界按 **Target = Minecraft 版本 + Loader** 划分，不再只按 Minecraft 版本组织。每个真实组合有自己的 bridge、bootstrap 和发行模块；不为尚未实现的 Loader 预建空模块。共享服务和 SPI 保持独立，不为了增加一个 Target 复制它们。

API Profile 仍描述 Paper/Bukkit API 基线，同一基线可复用适配器、上游 API 清单和 API 依赖锁。原生映射、发行身份、实现绑定、能力和行为证据属于 Target，不能随 Profile 跨 Loader 复用。契约和发行审计按 Target 选取；静态审计不执行行为测试。

`1.20.1-fabric` 是默认的主要实现；`1.21.1-fabric` 是现有骨架，不是新增发行支持。目录和 Gradle 名称的变动不要求重命名 Java 包、Craft ABI、Fabric 入口或 Paper 反射资源。完整对照及扩展步骤见 [Target 布局与迁移参考](../architecture/target-layout.md)。
