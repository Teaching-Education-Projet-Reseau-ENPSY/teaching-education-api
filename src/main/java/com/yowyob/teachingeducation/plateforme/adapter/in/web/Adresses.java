package com.yowyob.teachingeducation.plateforme.adapter.in.web;

import java.net.InetSocketAddress;
import org.springframework.http.server.reactive.ServerHttpRequest;

final class Adresses {

    private Adresses() {
    }

    static String ip(ServerHttpRequest requete) {
        InetSocketAddress remote = requete.getRemoteAddress();
        return remote == null || remote.getAddress() == null ? null : remote.getAddress().getHostAddress();
    }
}
