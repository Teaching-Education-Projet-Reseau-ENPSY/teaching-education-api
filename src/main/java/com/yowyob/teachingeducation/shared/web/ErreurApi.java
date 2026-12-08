package com.yowyob.teachingeducation.shared.web;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.HttpStatus;

/**
 * Corps unique de toutes les réponses d'erreur de l'API.
 *
 * <pre>
 * { "success": false, "status": 404, "error": "Not Found", "code": "RESSOURCE_INTROUVABLE",
 *   "message": "Mémo introuvable.", "details": {...}, "path": "/api/...",
 *   "correlationId": "…", "timestamp": "…" }
 * </pre>
 */
public record ErreurApi(boolean success, int status, String error, String code, String message,
        Map<String, String> details, String path, String correlationId, String timestamp) {

    public static ErreurApi de(HttpStatusCode statut, String code, String message, Map<String, String> details,
            String chemin, String correlationId) {
        HttpStatus connu = HttpStatus.resolve(statut.value());
        return new ErreurApi(false, statut.value(), connu == null ? "Error" : connu.getReasonPhrase(), code,
                message, details == null || details.isEmpty() ? null : details, chemin, correlationId,
                Instant.now().toString());
    }

    /**
     * Sérialisation JSON sans dépendre de la configuration Jackson, pour les rares endroits qui
     * écrivent la réponse eux-mêmes (refus de la couche de sécurité).
     */
    public String enJson() {
        Map<String, Object> champs = new LinkedHashMap<>();
        champs.put("success", false);
        champs.put("status", status);
        champs.put("error", error);
        champs.put("code", code);
        champs.put("message", message);
        champs.put("details", details);
        champs.put("path", path);
        champs.put("correlationId", correlationId);
        champs.put("timestamp", timestamp);
        StringBuilder json = new StringBuilder("{");
        champs.forEach((cle, valeur) -> {
            if (valeur == null) {
                return;
            }
            if (json.length() > 1) {
                json.append(',');
            }
            json.append(texte(cle)).append(':');
            if (valeur instanceof Map<?, ?> map) {
                json.append('{');
                boolean premier = true;
                for (Map.Entry<?, ?> e : map.entrySet()) {
                    if (!premier) {
                        json.append(',');
                    }
                    json.append(texte(String.valueOf(e.getKey()))).append(':').append(texte(String.valueOf(e.getValue())));
                    premier = false;
                }
                json.append('}');
            } else if (valeur instanceof Number || valeur instanceof Boolean) {
                json.append(valeur);
            } else {
                json.append(texte(valeur.toString()));
            }
        });
        return json.append('}').toString();
    }

    private static String texte(String valeur) {
        StringBuilder sortie = new StringBuilder("\"");
        for (char c : valeur.toCharArray()) {
            switch (c) {
                case '"' -> sortie.append("\\\"");
                case '\\' -> sortie.append("\\\\");
                case '\n' -> sortie.append("\\n");
                case '\r' -> sortie.append("\\r");
                case '\t' -> sortie.append("\\t");
                default -> {
                    if (c < 0x20) {
                        sortie.append(String.format("\\u%04x", (int) c));
                    } else {
                        sortie.append(c);
                    }
                }
            }
        }
        return sortie.append('"').toString();
    }
}
