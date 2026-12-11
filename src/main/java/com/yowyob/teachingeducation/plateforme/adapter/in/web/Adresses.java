package com.yowyob.teachingeducation.plateforme.adapter.in.web;

import java.net.InetSocketAddress;
import org.springframework.http.server.reactive.ServerHttpRequest;

final class Adresses {

    private Adresses() {
    }

    static String ip(ServerHttpRequest requete) {
        String forwarded = requete.getHeaders().getFirst("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            int virgule = forwarded.indexOf(',');
            String premiere = virgule < 0 ? forwarded : forwarded.substring(0, virgule);
            return premiere.trim();
        }
        InetSocketAddress remote = requete.getRemoteAddress();
        return remote == null || remote.getAddress() == null ? null : remote.getAddress().getHostAddress();
    }
}
