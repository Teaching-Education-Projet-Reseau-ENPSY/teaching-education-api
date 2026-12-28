package com.yowyob.teachingeducation.plateforme.application.port.out;

import java.util.Map;

/**
 * Métadonnées renvoyées par {@code GET /api/files/{id}/metadata} (enveloppe déjà ouverte).
 *
 * <p>Le Kernel de développement expose le propriétaire dans {@code uploadedByUserId}, le type dans
 * {@code contentType}, et l'organisation dans {@code organizationId} (pas de {@code tenantId}).
 */
public record MetadonneesFichier(String id, String proprietaireId, String organizationId, String typeMime,
        long tailleOctets) {

    public static MetadonneesFichier de(Map<?, ?> brut) {
        String id = texte(brut, "id", "fileId", "uuid");
        String proprio = texte(brut, "uploadedByUserId", "ownerId", "owner", "userId", "createdBy", "proprietaireId");
        String organisation = texte(brut, "organizationId");
        String mime = texte(brut, "contentType", "mimeType", "typeMime", "mediaType");
        long taille = nombre(brut, "size", "sizeBytes", "tailleOctets", "contentLength");
        return new MetadonneesFichier(id, proprio, organisation, mime, taille);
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
