package com.yowyob.teachingeducation.catalogue.application.port.in;

import com.yowyob.teachingeducation.catalogue.domain.DocumentCertification;
import com.yowyob.teachingeducation.catalogue.domain.Emetteur;
import java.util.UUID;
import reactor.core.publisher.Mono;

/**
 * Vérification PUBLIQUE d'un document, sans compte (CU40, RF-CRT-02). Ne lit que les données de
 * M6 : elle marche quel que soit l'abonnement ou le blocage du campus (TE-14-09). Un code inconnu
 * répond 404 ; un document révoqué ne livre que des données minimales (TE-14-53), au soin de
 * l'adaptateur web qui le met en forme.
 */
public interface VerifierDocumentUseCase {

    Mono<Verification> verifier(String code);

    /** PDF d'un document VALIDE ; 404 sinon. */
    Mono<byte[]> pdf(String code);

    /** L'empreinte SHA-256 donnée est-elle celle du document (TE-14-13) ? */
    Mono<Boolean> comparerEmpreinte(String code, String empreinte);

    /** État actuel d'une institution émettrice (TE-14-06). */
    Mono<Emetteur> emetteur(UUID institutionId);

    /**
     * @param emetteurActuel état actuel de l'émetteur (l'état à l'émission est dans le document)
     * @param integre        le PDF régénéré a l'empreinte enregistrée
     */
    record Verification(DocumentCertification document, Emetteur emetteurActuel, boolean integre) {
    }
}
