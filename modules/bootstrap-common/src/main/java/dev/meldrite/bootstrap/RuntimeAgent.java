package dev.meldrite.bootstrap;

import java.lang.instrument.Instrumentation;
import java.lang.management.ManagementFactory;
import javax.management.JMException;
import javax.management.ObjectName;
import javax.management.StandardMBean;

/** Publishes the launcher instrumentation across Loader class and module boundaries. */
public final class RuntimeAgent {
    private static volatile Instrumentation instrumentation;

    private RuntimeAgent() { }

    public static void premain(String arguments, Instrumentation value) {
        agentmain(arguments, value);
    }

    public static synchronized void agentmain(String arguments, Instrumentation value) {
        instrumentation = value;
        try {
            var server = ManagementFactory.getPlatformMBeanServer();
            var name = new ObjectName("dev.meldrite:type=RuntimeAgent");
            if (!server.isRegistered(name)) {
                server.registerMBean(new StandardMBean(new AgentBridge(), AgentBridgeMBean.class), name);
            }
        } catch (JMException failure) {
            throw new IllegalStateException("Cannot publish the local runtime instrumentation bridge", failure);
        }
    }

    public static Instrumentation require() {
        Instrumentation value = instrumentation;
        if (value == null) {
            throw new IllegalStateException("Start the Meldrite executable server launcher to initialize runtime instrumentation");
        }
        return value;
    }

    public interface AgentBridgeMBean {
        Instrumentation getInstrumentation();
    }

    public static final class AgentBridge implements AgentBridgeMBean {
        @Override
        public Instrumentation getInstrumentation() {
            return require();
        }
    }
}
