package com.decode.orderemail;

import org.apache.qpid.server.SystemLauncher;

import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;

/**
 * DEMO ONLY: starts an AMQP 0-9-1 broker (the protocol RabbitMQ speaks) inside this process,
 * so the demo runs with just "mvn spring-boot:run".
 * In production you do not need this class: run RabbitMQ (e.g. docker run -p 5672:5672 rabbitmq:4)
 * and point spring.rabbitmq.host at it.
 */
public final class DemoBroker {

    private final SystemLauncher launcher = new SystemLauncher();

    public void start(int port) throws Exception {
        System.setProperty("qpid.amqp_port", String.valueOf(port));
        System.setProperty("qpid.work_dir", Files.createTempDirectory("demo-broker").toString());
        Map<String, Object> attrs = new HashMap<>();
        attrs.put("type", "Memory");
        attrs.put("initialConfigurationLocation", DemoBroker.class.getResource("/demo-broker.json").toExternalForm());
        attrs.put("startupLoggedToSystemOut", false);
        launcher.startup(attrs);
    }

    public void stop() {
        launcher.shutdown();
    }
}
