package lab.helios;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.loader.JarLauncher;
import org.springframework.boot.loader.archive.JarFileArchive;

/** Runs the original four Spring Boot archives with independent application class loaders. */
public final class CloudRunner extends JarLauncher {
    private final boolean first;

    private CloudRunner(Path archive, boolean first) throws Exception {
        super(new JarFileArchive(archive.toFile()));
        this.first = first;
    }

    @Override
    protected void launch(String[] args, String mainClass, ClassLoader loader) throws Exception {
        // Tomcat registers its URLStreamHandlerFactory once per JVM. Each later Tomcat has its own static state.
        if (!first) {
            loader.loadClass("org.apache.catalina.webresources.TomcatURLStreamHandlerFactory")
                .getMethod("disable").invoke(null);
        }
        super.launch(args, mainClass, loader);
    }

    private static void run(Path dist, String archiveName, String serviceName, int port,
                            int maxThreads, boolean first, String... overrides) throws Exception {
        List<String> args = new ArrayList<>(List.of(
            "--SERVER_PORT=" + port, "--server.port=" + port,
            "--server.tomcat.threads.max=" + maxThreads, "--server.tomcat.threads.min-spare=1",
            "--spring.jmx.enabled=false", "--health.config.enabled=false",
            "--spring.cloud.config.server.health.enabled=false",
            "--eureka.instance.instance-id=" + serviceName + ":" + port));
        args.addAll(List.of(overrides));
        // Never inherit the previous app's context loader or its bootstrap configuration.
        Thread.currentThread().setContextClassLoader(CloudRunner.class.getClassLoader());
        System.out.printf("Starting %s on port %d%n", serviceName, port);
        new CloudRunner(dist.resolve(archiveName + ".jar"), first).launch(args.toArray(String[]::new));
        System.out.printf("Started %s on port %d%n", serviceName, port);
    }

    private static int port(String key) {
        int value = Integer.parseInt(System.getenv(key));
        if (value < 1 || value > 65535) throw new IllegalArgumentException("Invalid port in " + key);
        return value;
    }

    public static void main(String[] args) {
        try {
            Path dist = Path.of(System.getenv("SOA_HOME"), "dist");
            System.setProperty("javax.net.ssl.trustStore", System.getenv("WORKER_TRUSTSTORE"));
            System.setProperty("javax.net.ssl.trustStorePassword", System.getenv("TLS_PASSWORD"));
            run(dist, "config-service", "config-service", port("CONFIG_PORT"), 2, true);
            run(dist, "discovery-service", "discovery-service", port("DISCOVERY_PORT"), 2, false);
            int workers = Integer.parseInt(System.getenv().getOrDefault("WORKER_INSTANCES", "1"));
            if (workers < 1 || workers > 2) throw new IllegalArgumentException("Expected one or two Workers");
            for (int index = 0; index < workers; index++) {
                run(dist, "worker", "worker-" + (index + 1), port("WORKER_PORT") + index, 3, false,
                    "--eureka.client.fetch-registry=false");
            }
            run(dist, "api-gateway", "api-gateway", port("GATEWAY_PORT"), 4, false,
                "--eureka.client.register-with-eureka=false");
        } catch (Throwable error) {
            error.printStackTrace(System.err);
            System.exit(1);
        }
    }
}
