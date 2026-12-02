package kata5;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

public class Main {
    private static final List<String> ROUTES = List.of("/api/v1/fibonacci/", "/api/v2/fibonacci/");

    public static void main(String[] args) throws InterruptedException, IOException {
        String baseUrl = "http://localhost:8090";
        boolean loopMode = false;

        for (String arg : args) {
            if ("--loop".equals(arg)) {
                loopMode = true;
            } else if (arg.startsWith("http")) {
                baseUrl = arg;
            }
        }

        try (HttpClient client = client()) {
            if (loopMode) {
                runContinuous(client, baseUrl);
            } else {
                runBatch(client, baseUrl, 10);
            }
        }
    }

    private static void runBatch(HttpClient client, String baseUrl, int requestsPerRoute) throws IOException, InterruptedException {
        Map<String, Integer> hitsByNode = new LinkedHashMap<>();

        for (String route : ROUTES) {
            System.out.println("\n=== Probando ruta " + baseUrl + route + " ===");
            for (int i = 1; i <= requestsPerRoute; i++) {
                int terms = ThreadLocalRandom.current().nextInt(5, 12);
                HttpResponse<String> response = client.send(request(baseUrl, route, terms), HttpResponse.BodyHandlers.ofString());
                showResponse(route, response, hitsByNode);
                Thread.sleep(80);
            }
        }

        System.out.println("\n=== Resumen de reparto por réplica ===");
        hitsByNode.forEach((node, count) -> System.out.println("  " + node + " -> " + count + " peticiones"));
    }

    private static void runContinuous(HttpClient client, String baseUrl) throws InterruptedException {
        int index = 0;
        while (true) {
            String route = ROUTES.get(index % ROUTES.size());
            int terms = ThreadLocalRandom.current().nextInt(5, 12);
            try {
                HttpResponse<String> response = client.send(request(baseUrl, route, terms), HttpResponse.BodyHandlers.ofString());
                showResponse(route, response, null);
            } catch (IOException e) {
                System.out.println("Error en " + route + ": " + e.getMessage());
            }
            index++;
            Thread.sleep(500);
        }
    }

    private static void showResponse(String route, HttpResponse<String> response, Map<String, Integer> counter) {
        if (response.statusCode() / 100 != 2) {
            System.out.println("[" + route + "] NGINX response HTTP " + response.statusCode());
            return;
        }
        String node = response.headers().firstValue("X-Node").orElse("unknown");
        String service = response.headers().firstValue("X-Service").orElse("unknown");
        String backend = response.headers().firstValue("X-Backend").orElse("unknown");

        if (counter != null) {
            String key = service + " (" + node + ")";
            counter.put(key, counter.getOrDefault(key, 0) + 1);
        }
        System.out.printf("[%s] Node: %-10s | Service: %-20s | Backend: %-26s | Body: %s%n",
                route, node, service, backend, response.body());
    }

    private static HttpRequest request(String baseUrl, String route, int terms) {
        return HttpRequest.newBuilder(URI.create(baseUrl).resolve(route + "?n=" + terms))
                .timeout(Duration.ofSeconds(5))
                .GET()
                .build();
    }

    private static HttpClient client() {
        return HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3))
                .build();
    }
}