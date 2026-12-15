package com.yowyob.teachingeducation.plateforme.application.port.out;

import com.yowyob.teachingeducation.kernel.KernelAppel;
import java.time.Duration;
import reactor.core.publisher.Mono;

public interface StockageFichiersPort {

    Mono<String> lienSigne(String kernelFileId, Duration duree, KernelAppel appel);

    Mono<MetadonneesFichier> metadonnees(String kernelFileId, KernelAppel appel);
}
