package com.yowyob.teachingeducation.catalogue.application.port.in;

import com.yowyob.teachingeducation.catalogue.domain.DocumentCertification;
import com.yowyob.teachingeducation.catalogue.domain.EtatDocument;
import com.yowyob.teachingeducation.catalogue.domain.RegleCertification;
import com.yowyob.teachingeducation.catalogue.domain.TypeDocument;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Certification par une institution (RF-CRT-01) : règles (CU41), éligibilité, délivrance (CU42) et
 * révocation (CU43). Réservé à l'administrateur de l'institution courante ({@code X-Institution-Id}),
 * sauf {@link #mesDocuments}. L'institution doit être VÉRIFIÉE (422 {@code EMETTEUR_NON_HABILITE}).
 *
 * <p>Cours certifiables : les cours de campus de l'institution, et les cours publics publiés pour
 * lesquels elle détient un mandat (TE-14-52). Tout autre cours est introuvable (404).
 */
public interface CertifierUseCase {

    /** Définit (ou remplace) la règle de la version publiée courante du cours. */
    Mono<RegleCertification> definirRegle(UUID coursId, RegleCommande commande);

    /** Règle de la version publiée courante ; 404 si le cours n'est pas certifié par l'institution. */
    Mono<RegleCertification> regle(UUID coursId);

    /** Apprenants éligibles au document (TE-14-02) pour la version publiée courante. */
    Flux<Eligible> eligibles(UUID coursId, TypeDocument type);

    /** Délivre le document au titulaire (TE-14-04, TE-14-51) : PDF, code public et empreinte. */
    Mono<DocumentCertification> emettre(UUID coursId, EmissionCommande commande);

    /** Révoque un document délivré par l'institution, avec motif (TE-14-08). */
    Mono<DocumentCertification> revoquer(UUID documentId, String motif);

    /** Un document délivré par l'institution. */
    Mono<DocumentCertification> document(UUID documentId);

    /** Documents délivrés par l'institution, les plus récents d'abord (TE-14-10). */
    Mono<PageReponse<DocumentCertification>> documents(FiltreDocuments filtre, PageDemandee page);

    /** Documents dont l'utilisateur connecté est titulaire, valides ou révoqués (sans en-tête d'institution). */
    Mono<PageReponse<DocumentCertification>> mesDocuments(PageDemandee page);

    /**
     * @param revision révision de la règle remplacée (verrou optimiste) ; {@code null} pour ne pas contrôler
     */
    record RegleCommande(boolean attestation, boolean certificat, BigDecimal seuil, String programmeVersionId,
            String semestreId, Long revision) {
    }

    /** @param nomTitulaire nom imprimé sur le document, saisi par l'administrateur (M2 n'expose pas de profils) */
    record EmissionCommande(TypeDocument type, String titulaireId, String nomTitulaire) {
    }

    /** @param moyenne moyenne retenue pour un certificat, {@code null} pour une attestation */
    record Eligible(String apprenantId, BigDecimal moyenne) {
    }

    /** Tous facultatifs ; {@code du} inclus, {@code au} exclu. */
    record FiltreDocuments(EtatDocument etat, TypeDocument type, Instant du, Instant au) {
    }
}
