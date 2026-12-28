package com.yowyob.teachingeducation.plateforme.adapter.out.kernel;

import com.yowyob.teachingeducation.kernel.FileKernelClient;
import com.yowyob.teachingeducation.kernel.KernelAppel;
import com.yowyob.teachingeducation.plateforme.application.port.out.MetadonneesFichier;
import com.yowyob.teachingeducation.plateforme.application.port.out.StockageFichiersPort;
import java.time.Duration;
import java.util.Map;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

@Component
class StockageFichiersKernel implements StockageFichiersPort {

    private final FileKernelClient fichiers;

    StockageFichiersKernel(FileKernelClient fichiers) {
        this.fichiers = fichiers;
    }

    @Override
    public Mono<String> lienSigne(String kernelFileId, Duration duree, KernelAppel appel) {
        // Le Kernel n'accepte aucun paramètre de durée : ttlSeconds est ignoré, la durée est la sienne.
        return fichiers.get("/" + kernelFileId + "/signed-url", Map.class, appel).map(StockageFichiersKernel::urlDepuis);
    }

    @Override
    public Mono<MetadonneesFichier> metadonnees(String kernelFileId, KernelAppel appel) {
        return fichiers.get("/" + kernelFileId + "/metadata", Map.class, appel).map(MetadonneesFichier::de);
    }

    private static String urlDepuis(Map<?, ?> corps) {
        Object url = corps == null ? null : corps.get("url");
        if (url != null && !String.valueOf(url).isBlank()) {
            return String.valueOf(url);
        }
        throw new IllegalStateException("Le core FILE n'a pas renvoyé d'URL signée.");
    }
}
