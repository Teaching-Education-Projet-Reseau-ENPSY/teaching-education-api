package com.yowyob.teachingeducation.plateforme.application.port.out;

import java.util.Map;

/** Métadonnées renvoyées par GET /api/files/{id}/metadata. */
public record MetadonneesFichier(String id, String proprietaireId, String tenantId, String typeMime, long tailleOctets) {

    public static MetadonneesFichier de(Map<?, ?> brut) {
        String id = texte(brut, "id", "fileId", "uuid");
        String proprio = texte(brut, "ownerId", "owner", "userId", "createdBy", "proprietaireId");
        String tenant = texte(brut, "tenantId", "tenant", "workspaceId");
        String mime = texte(brut, "mimeType", "contentType", "typeMime", "mediaType");
        long taille = nombre(brut, "size", "sizeBytes", "tailleOctets", "contentLength");
        return new MetadonneesFichier(id, proprio, tenant, mime, taille);
    }

    private static String texte(Map<?, ?> m, String... cles) {
        for (String c : cles) {
            Object v = m.get(c);
            if (v != null && !String.valueOf(v).isBlank()) {
                return String.valueOf(v);
            }
        }
        return null;
    }

    private static long nombre(Map<?, ?> m, String... cles) {
        for (String c : cles) {
            Object v = m.get(c);
            if (v instanceof Number n) {
                return n.longValue();
            }
            if (v != null) {
                try {
                    return Long.parseLong(String.valueOf(v));
                } catch (NumberFormatException ignored) {
                    // essayer la clé suivante
                }
            }
        }
        return 0L;
    }
}
