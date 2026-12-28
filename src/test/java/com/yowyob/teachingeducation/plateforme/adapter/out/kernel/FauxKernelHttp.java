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

    record Reponse(int statut, String corps) {
        static Reponse ok(String dataJson) {
            return new Reponse(200, enveloppe(dataJson));
        }

        static Reponse erreur(int statut, String errorCode) {
            return new Reponse(statut, "{\"success\":false,\"data\":null,\"message\":\"refuse\",\"errorCode\":\""
                    + errorCode + "\",\"timestamp\":\"2026-12-25T10:00:00Z\"}");
        }
    }

    private final HttpServer serveur;
    private final List<Appel> appels = new CopyOnWriteArrayList<>();
    private final Function<Appel, Reponse> reponses;

    FauxKernelHttp(Function<Appel, String> reponses) throws IOException {
        this(appel -> new Reponse(200, reponses.apply(appel)), true);
    }

    static FauxKernelHttp avecStatut(Function<Appel, Reponse> reponses) throws IOException {
        return new FauxKernelHttp(reponses, true);
    }

    private FauxKernelHttp(Function<Appel, Reponse> reponses, boolean ignored) throws IOException {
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
        Reponse reponse = reponses.apply(appel);
        byte[] octets = reponse.corps().getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(reponse.statut(), octets.length);
        exchange.getResponseBody().write(octets);
        exchange.close();
    }

    @Override
    public void close() {
        serveur.stop(0);
    }
}
