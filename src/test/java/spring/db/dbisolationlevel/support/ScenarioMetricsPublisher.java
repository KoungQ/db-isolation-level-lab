package spring.db.dbisolationlevel.support;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Locale;

public final class ScenarioMetricsPublisher {

    private static final Duration HTTP_TIMEOUT = Duration.ofSeconds(3);
    private static final HttpClient HTTP_CLIENT = HttpClient.newBuilder()
        .connectTimeout(HTTP_TIMEOUT)
        .build();

    private ScenarioMetricsPublisher() {
    }

    public static void publish(
        String scenario,
        String isolationLevel,
        String testName,
        Duration duration,
        boolean failureObserved,
        boolean silentAnomalyObserved
    ) {
        String database = resolveDatabaseLabel();
        String pushgatewayBaseUrl = System.getProperty("pushgateway.base-url", "http://localhost:9091");

        String body = """
                # TYPE isolation_lab_scenario_duration_seconds gauge
                isolation_lab_scenario_duration_seconds %s
                # TYPE isolation_lab_scenario_failure_observed gauge
                isolation_lab_scenario_failure_observed %d
                # TYPE isolation_lab_scenario_silent_anomaly_observed gauge
                isolation_lab_scenario_silent_anomaly_observed %d
                # TYPE isolation_lab_scenario_protection_observed gauge
                isolation_lab_scenario_protection_observed %d
                """.formatted(
            formatSeconds(duration),
            failureObserved ? 1 : 0,
            silentAnomalyObserved ? 1 : 0,
            silentAnomalyObserved ? 0 : 1
        );

        String endpoint = pushgatewayBaseUrl
            + "/metrics/job/isolation-lab"
            + "/database/" + encode(database)
            + "/scenario/" + encode(scenario)
            + "/isolation/" + encode(normalizeLabel(isolationLevel))
            + "/test_name/" + encode(testName);

        HttpRequest request = HttpRequest.newBuilder(URI.create(endpoint))
            .timeout(HTTP_TIMEOUT)
            .header("Content-Type", "text/plain; version=0.0.4; charset=utf-8")
            .PUT(HttpRequest.BodyPublishers.ofString(body))
            .build();

        try {
            HttpResponse<String> response = HTTP_CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() / 100 != 2) {
                System.err.println("failed to push scenario metrics: status=" + response.statusCode() + " body=" + response.body());
            }
        } catch (IOException | InterruptedException exception) {
            if (exception instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            System.err.println("failed to push scenario metrics: " + exception.getMessage());
        }
    }

    private static String resolveDatabaseLabel() {
        String profile = System.getProperty("it.profile", "");
        if (profile.contains("mysql")) {
            return "mysql";
        }
        return "postgres";
    }

    private static String normalizeLabel(String value) {
        return value.toLowerCase(Locale.ROOT).replace('_', '-');
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static String formatSeconds(Duration duration) {
        return "%.6f".formatted(duration.toNanos() / 1_000_000_000.0d);
    }
}
