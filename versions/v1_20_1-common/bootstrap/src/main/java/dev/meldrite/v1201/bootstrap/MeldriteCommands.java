package dev.meldrite.v1201.bootstrap;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.mojang.brigadier.tree.LiteralCommandNode;
import dev.meldrite.v1201.compat.NativeRuntimeAbiAudit;
import dev.meldrite.v1201.compat.NativeAbiAuditExecutor;
import dev.meldrite.v1201.console.ConsoleLogging;
import dev.meldrite.v1201.console.NativeCommandOutput;
import java.io.IOException;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.dedicated.DedicatedServer;

import static net.minecraft.commands.Commands.literal;

/** Native server commands; diagnostics require administrator access. */
public final class MeldriteCommands {
    private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger("Meldrite.NativeAbi");
    private MeldriteCommands() { }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher, Supplier<String> workerStatus,
                         Supplier<NativeAbiAuditExecutor> audits) {
        var root = literal("meldrite")
                .executes(context -> {
                    var source = context.getSource();
                    String usage = "用法：/meldrite version"
                            + (source.hasPermission(2) ? " | /meldrite workers | /meldrite audit" : "")
                            + (isConsole(source) ? " | /meldrite clear" : "");
                    source.sendSuccess(() -> Component.literal(usage), false);
                    return 1;
                })
                .then(literal("version").executes(context -> {
                    String version = "Meldrite: " + NativeRuntimePlatform.meldriteVersion()
                            + "\nMinecraft: " + NativeRuntimePlatform.minecraftVersion()
                            + "\n" + NativeRuntimePlatform.LOADER_NAME + ": " + NativeRuntimePlatform.loaderVersion()
                            + "\nJava: " + Runtime.version();
                    context.getSource().sendSuccess(() -> Component.literal(version), false);
                    return 1;
                }))
                .then(literal("workers")
                        .requires(source -> source.hasPermission(2))
                        .executes(context -> {
                            String status = workerStatus.get();
                            context.getSource().sendSuccess(() -> Component.literal(status == null
                                    ? "Meldrite workers are not initialized" : status), false);
                            return status == null ? 0 : 1;
                        }))
                .then(literal("audit")
                        .requires(source -> source.hasPermission(2))
                        .executes(context -> audit(context.getSource(), audits.get()))).build();
        root.addChild(new LiteralCommandNode<>("clear", context -> clear(context.getSource()),
                MeldriteCommands::isConsole, null, null, false) {
            @Override public CompletableFuture<Suggestions> listSuggestions(CommandContext<CommandSourceStack> context,
                    SuggestionsBuilder builder) {
                // Brigadier's raw completion skips requirements and keeps the original source through redirects.
                if (context.getChild() != null || !canUse(context.getSource())) return Suggestions.empty();
                return super.listSuggestions(context, builder);
            }
        });
        dispatcher.getRoot().addChild(root);
    }

    private static boolean isConsole(CommandSourceStack source) {
        return source.getServer() instanceof DedicatedServer && source.getEntity() == null
                && source instanceof NativeCommandOutput output && output.meldrite$commandOutput() == source.getServer();
    }

    private static int clear(CommandSourceStack source) {
        // Redirects can replace the entity after Brigadier checked the node's requirement.
        if (!isConsole(source)) return 0;
        if (ConsoleLogging.clearScreen()) return 1;
        source.sendFailure(Component.literal("无法清屏：当前控制台不支持终端清屏控制"));
        return 0;
    }

    private static int audit(CommandSourceStack source, NativeAbiAuditExecutor executor) {
        if (executor == null || executor.isClosed()) {
            source.sendFailure(Component.literal("ABI 审计服务尚未启动或已关闭"));
            return 0;
        }
        var submission = executor.submit(() -> {
            try {
                var report = NativeRuntimeAbiAudit.inspect();
                var output = source.getServer().getServerDirectory().toPath().resolve("reports/meldrite/native-abi.json");
                NativeRuntimeAbiAudit.write(report, output);
                var data = report.document();
                String result = "ABI 结构审计：" + data.get("builtinRequestsChecked") + " 项内置契约，"
                        + data.get("interfaceMethodsChecked") + " 项接口义务，" + data.get("structuralGaps") + " 项结构缺口"
                        + "\n外部请求：已检查 " + data.get("externalRequestsChecked") + "，未检查 " + data.get("externalRequestsSkipped")
                        + "\n状态：" + data.get("status") + "\n行为验证：本次未执行\n报告：" + output.toAbsolutePath();
                if (!executor.isClosed()) source.getServer().execute(() -> {
                    if (executor.isClosed()) return;
                    source.sendSuccess(() -> Component.literal(result), false);
                    if (!report.completeWithoutGaps()) source.sendFailure(Component.literal("审计存在缺口或未完成项目，详见报告中的 status 和 findings"));
                });
            } catch (IOException failure) { throw new java.io.UncheckedIOException(failure); }
        }, failure -> {
            if (executor.isClosed()) return;
            LOGGER.error("Native ABI audit failed", failure);
            source.getServer().execute(() -> {
                if (!executor.isClosed()) source.sendFailure(Component.literal("ABI 审计失败：" + failure.getMessage()));
            });
        });
        if (submission == NativeAbiAuditExecutor.Submission.STARTED) {
            source.sendSuccess(() -> Component.literal("已开始 ABI 结构审计，结果将写入 reports/meldrite/native-abi.json"), false);
            return 1;
        }
        source.sendFailure(Component.literal(submission == NativeAbiAuditExecutor.Submission.BUSY
                ? "已有 ABI 审计正在执行，请等待完成" : "ABI 审计服务已关闭"));
        return 0;
    }
}
