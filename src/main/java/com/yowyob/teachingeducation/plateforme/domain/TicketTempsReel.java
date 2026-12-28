package com.yowyob.teachingeducation.plateforme.domain;

import java.time.Instant;

/**
 * Ticket temps réel renvoyé par {@code POST /api/realtime/tickets}.
 *
 * <p>Le Kernel ne fournit pas de champ {@code ticket} : le client se connecte à {@code webSocketUrl}
 * jusqu'à {@code ticketExpiresAt}.
 */
public record TicketTempsReel(String webSocketUrl, Instant ticketExpiresAt) {

    public TicketTempsReel {
        if (webSocketUrl == null || webSocketUrl.isBlank() || ticketExpiresAt == null) {
            throw new IllegalArgumentException("L'URL WebSocket et l'expiration du ticket sont obligatoires.");
        }
    }
}
