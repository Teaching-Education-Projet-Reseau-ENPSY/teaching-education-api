package com.yowyob.teachingeducation.catalogue.application.port.out;

import com.yowyob.teachingeducation.catalogue.application.port.in.CertifierUseCase.FiltreDocuments;
import com.yowyob.teachingeducation.catalogue.domain.DocumentCertification;
import com.yowyob.teachingeducation.catalogue.domain.Emetteur;
import com.yowyob.teachingeducation.catalogue.domain.EtatEmetteur;
import com.yowyob.teachingeducation.catalogue.domain.RegleCertification;
import com.yowyob.teachingeducation.catalogue.domain.ResultatPublie;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import java.time.Instant;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Persistance de la certification. Règles et documents sont toujours lus DANS une institution,
 * sauf la vérification publique par code ({@link #parCode}) et les documents d'un titulaire.
 * Un enregistrement fondé sur une révision dépassée échoue ({@code OptimisticLockingFailureException}).
 */
public interface CertificationRepositoryPort {

    /** État connu de l'institution ; {@link Emetteur#inconnu} si aucun événement n'a été reçu. */
    Mono<Emetteur> emetteur(UUID institutionId);

    /** Applique l'état s'il n'est pas plus ancien que l'état connu et si l'institution n'est pas révoquée. */
    Mono<Void> enregistrerEmetteur(UUID institutionId, EtatEmetteur etat, Instant depuis);

    /** @return faux si un résultat de même clé d'événement existe déjà */
    Mono<Boolean> enregistrerResultat(String cleEvenement, ResultatPublie resultat);

    /**
     * Dernier résultat reçu de l'étudiant pour chaque semestre de la version de programme (ou du seul
     * semestre donné).
     */
    Flux<ResultatPublie> derniersResultats(UUID institutionId, String programmeVersionId, String semestreId,
            String etudiantId);

    /** Étudiants qui ont au moins un résultat publié pour cette version de programme. */
    Flux<String> etudiantsAvecResultats(UUID institutionId, String programmeVersionId);

    Mono<RegleCertification> regle(UUID coursId, UUID institutionId, int numero);

    /** Insère la règle (révision 0) ou la met à jour ; renvoie la règle avec sa nouvelle révision. */
    Mono<RegleCertification> enregistrerRegle(RegleCertification regle);

    Mono<DocumentCertification> insererDocument(DocumentCertification document);

    /** Révocation : met à jour l'état du document. */
    Mono<DocumentCertification> enregistrerEtatDocument(DocumentCertification document);

    Mono<DocumentCertification> document(UUID documentId, UUID institutionId);

    /** Sans filtre d'institution : vérification publique, code impossible à deviner. */
    Mono<DocumentCertification> parCode(String code);

    /** Sans filtre d'institution : le document est lu pour notifier son titulaire. */
    Mono<DocumentCertification> documentParId(UUID documentId);

    Flux<DocumentCertification> documents(UUID institutionId, FiltreDocuments filtre, PageDemandee page);

    Mono<Long> compterDocuments(UUID institutionId, FiltreDocuments filtre);

    Flux<DocumentCertification> documentsDuTitulaire(String titulaireId, PageDemandee page);

    Mono<Long> compterDocumentsDuTitulaire(String titulaireId);
}
