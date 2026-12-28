package com.yowyob.teachingeducation.catalogue.application.service;

import com.yowyob.teachingeducation.catalogue.application.port.in.SuivreCertificationUseCase;
import com.yowyob.teachingeducation.catalogue.application.port.out.CertificationRepositoryPort;
import com.yowyob.teachingeducation.catalogue.application.port.out.NotificationsPort;
import com.yowyob.teachingeducation.catalogue.application.port.out.NotificationsPort.Sujet;
import com.yowyob.teachingeducation.catalogue.application.port.out.ReconnaissanceRepositoryPort;
import com.yowyob.teachingeducation.catalogue.domain.CodeDocument;
import com.yowyob.teachingeducation.catalogue.domain.DocumentPdf;
import com.yowyob.teachingeducation.catalogue.domain.EtatEmetteur;
import com.yowyob.teachingeducation.catalogue.domain.Reconnaissance;
import com.yowyob.teachingeducation.catalogue.domain.ResultatPublie;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Mono;

/** Abonnements de la certification : état des institutions (M3), résultats (M5) et notifications (M9). */
@Service
public class SuiviCertificationService implements SuivreCertificationUseCase {

    private final CertificationRepositoryPort certification;
    private final ReconnaissanceRepositoryPort reconnaissances;
    private final NotificationsPort notifications;

    public SuiviCertificationService(CertificationRepositoryPort certification,
            ReconnaissanceRepositoryPort reconnaissances, NotificationsPort notifications) {
        this.certification = certification;
        this.reconnaissances = reconnaissances;
        this.notifications = notifications;
    }

    @Override
    @Transactional
    public Mono<Void> etatInstitution(UUID institutionId, EtatEmetteur etat, Instant depuis) {
        if (etat == EtatEmetteur.INCONNUE) {
            return Mono.empty();
        }
        return certification.enregistrerEmetteur(institutionId, etat, depuis);
    }

    @Override
    @Transactional
    public Mono<Void> resultatPublie(String cleEvenement, ResultatPublie resultat) {
        return certification.enregistrerResultat(cleEvenement, resultat).then();
    }

    @Override
    public Mono<Void> documentEmis(UUID documentId) {
        return certification.documentParId(documentId).filter(d -> d.estValide())
                .flatMap(d -> notifications.notifier(d.titulaireId(), d.institutionId(), Sujet.DOCUMENT_DELIVRE,
                        d.type().libelle() + " : " + d.formationTitre(),
                        "Votre " + d.type().libelle().toLowerCase(java.util.Locale.FRENCH) + " pour la formation « "
                                + d.formationTitre() + " » vous a été délivré. Code de vérification : "
                                + CodeDocument.lisible(d.code()) + " (" + DocumentPdf.CHEMIN_VERIFICATION + d.code()
                                + ")."));
    }

    @Override
    public Mono<Void> reconnaissanceDecidee(UUID demandeId) {
        return reconnaissances.trouver(demandeId).filter(r -> r.etat() != Reconnaissance.Etat.EN_ATTENTE)
                .flatMap(r -> notifications.notifier(r.auteurId(), null, Sujet.RECONNAISSANCE_DECIDEE,
                        "Reconnaissance de votre formation",
                        r.etat() == Reconnaissance.Etat.ACCEPTEE
                                ? "Vos justificatifs ont été acceptés : la formation porte le badge « reconnue »."
                                : "Vos justificatifs ont été refusés. Motif : " + r.motif()));
    }
}
