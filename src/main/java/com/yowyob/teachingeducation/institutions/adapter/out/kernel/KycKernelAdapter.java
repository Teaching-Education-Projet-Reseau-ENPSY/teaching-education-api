package com.yowyob.teachingeducation.institutions.adapter.out.kernel;

import com.yowyob.teachingeducation.institutions.application.port.out.KycKernelPort;
import com.yowyob.teachingeducation.kernel.KernelAppel;
import com.yowyob.teachingeducation.kernel.KernelClientProperties;
import com.yowyob.teachingeducation.kernel.KycKernelClient;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * Adaptateur du core KYC du Kernel Yowyob pour vérifier la pièce d'identité du représentant légal.
 */
@Component
class KycKernelAdapter implements KycKernelPort {

    private static final Logger LOGGER = LoggerFactory.getLogger(KycKernelAdapter.class);

    private final KycKernelClient kyc;
    private final KernelClientProperties proprietes;

    KycKernelAdapter(KycKernelClient kyc, KernelClientProperties proprietes) {
        this.kyc = kyc;
        this.proprietes = proprietes;
    }

    @Override
    public Mono<Boolean> verifierIdentite(String representantLegal, String pieceIdentiteRef, KernelAppel appel) {
        if (!proprietes.cleConfiguree() || pieceIdentiteRef == null || pieceIdentiteRef.isBlank()) {
            return Mono.just(false);
        }
        Map<String, Object> corps = Map.of(
                "fullName", representantLegal,
                "documentReference", pieceIdentiteRef);
        return kyc.post("/verify", corps, Map.class, appel)
                .map(KycKernelAdapter::estVerifie)
                .onErrorResume(erreur -> {
                    LOGGER.warn("Vérification KYC Kernel indisponible pour {} : {}", representantLegal, erreur.getMessage());
                    return Mono.just(false);
                });
    }

    private static boolean estVerifie(Map<?, ?> reponse) {
        if (reponse == null) {
            return false;
        }
        Object verified = reponse.get("verified");
        if (verified instanceof Boolean b) {
            return b;
        }
        Object status = reponse.get("status");
        return status != null && ("VERIFIED".equalsIgnoreCase(status.toString())
                || "APPROVED".equalsIgnoreCase(status.toString()));
    }
}
