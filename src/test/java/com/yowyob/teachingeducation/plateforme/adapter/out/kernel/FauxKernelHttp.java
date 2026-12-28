package com.yowyob.teachingeducation.plateforme.adapter.out.kernel;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import org.springframework.web.reactive.function.client.WebClient;

/** Kernel simulé : un serveur HTTP local qui renvoie les enveloppes réelles du Kernel de développement. */
final class FauxKernelHttp implements AutoCloseable {

    record Appel(String methode, String chemin, String query, String corps) {
    }

    private final HttpServer serveur;
    private final List<Appel> appels = new CopyOnWriteArrayList<>();
    private final Function<Appel, String> reponses;

    FauxKernelHttp(Function<Appel, String> reponses) throws IOException {
        this.reponses = reponses;
        this.serveur = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        this.serveur.createContext("/", this::traiter);
        this.serveur.start();
    }

    WebClient webClient() {
        return WebClient.builder().baseUrl("http://127.0.0.1:" + serveur.getAddress().getPort()).build();
    }

    List<Appel> appels() {
        return new ArrayList<>(appels);
    }

    static String enveloppe(String dataJson) {
        return "{\"success\":true,\"data\":" + dataJson
                + ",\"message\":\"ok\",\"errorCode\":null,\"timestamp\":\"2026-12-25T10:00:00Z\"}";
    }

    private void traiter(HttpExchange exchange) throws IOException {
        String corps = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        Appel appel = new Appel(exchange.getRequestMethod(), exchange.getRequestURI().getPath(),
                exchange.getRequestURI().getQuery(), corps);
        appels.add(appel);
        byte[] octets = reponses.apply(appel).getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(200, octets.length);
        exchange.getResponseBody().write(octets);
        exchange.close();
    }

    @Override
    public void close() {
        serveur.stop(0);
    }
}
