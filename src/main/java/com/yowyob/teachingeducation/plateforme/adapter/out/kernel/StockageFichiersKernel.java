package com.yowyob.teachingeducation.plateforme.adapter.out.kernel;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yowyob.teachingeducation.kernel.FileKernelClient;
import com.yowyob.teachingeducation.kernel.KernelAppel;
import com.yowyob.teachingeducation.plateforme.application.port.out.StockageFichiersPort;
import java.time.Duration;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

@Component
class StockageFichiersKernel implements StockageFichiersPort {

    private final FileKernelClient fichiers;
    private final ObjectMapper json;

    StockageFichiersKernel(FileKernelClient fichiers, ObjectMapper json) {
        this.fichiers = fichiers;
        this.json = json;
    }

    @Override
    public Mono<String> lienSigne(String kernelFileId, Duration duree, KernelAppel appel) {
        long secondes = Math.max(1, Math.min(duree.toSeconds(), 15 * 60));
        String chemin = "/" + kernelFileId + "/signed-url?ttlSeconds=" + secondes;
        return fichiers.get(chemin, appel).map(this::extraireUrl);
    }

    private String extraireUrl(String corps) {
        if (corps == null || corps.isBlank()) {
            throw new IllegalStateException("Le core FILE n'a pas renvoyé d'URL signée.");
        }
        String trim = corps.trim();
        if (trim.startsWith("http://") || trim.startsWith("https://")) {
            return trim.replace("\"", "");
        }
        try {
            JsonNode n = json.readTree(trim);
            for (String champ : new String[] {"url", "signedUrl", "href", "link"}) {
                if (n.hasNonNull(champ)) {
                    return n.get(champ).asText();
                }
            }
        } catch (Exception ignored) {
            // corps opaque : on le renvoie tel quel si ce n'est pas du JSON
        }
        return trim;
    }
}
