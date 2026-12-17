package com.yowyob.teachingeducation.institutions.application.port.out;

import com.yowyob.teachingeducation.kernel.KernelAppel;
import reactor.core.publisher.Mono;

/**
 * Vérification de la pièce d'identité du représentant légal auprès du core KYC du Kernel Yowyob.
 */
public interface KycKernelPort {

    Mono<Boolean> verifierIdentite(String representantLegal, String pieceIdentiteRef, KernelAppel appel);
}
