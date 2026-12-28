package com.yowyob.teachingeducation.catalogue.adapter.in.evenement;

import com.yowyob.teachingeducation.catalogue.application.port.in.SuivreCertificationUseCase;
import com.yowyob.teachingeducation.shared.evenement.AbonneEvenement;
import com.yowyob.teachingeducation.shared.evenement.EvenementRecu;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/** Notifications après une délivrance ou une décision de reconnaissance (docs/evenements.md). */
@Component
class CertificationAbonne implements AbonneEvenement {

    static final String DOCUMENT_EMIS = "certification.document.emis";
    static final String RECONNAISSANCE_DECIDEE = "catalogue.reconnaissance.decidee";

    private final SuivreCertificationUseCase suivi;

    CertificationAbonne(SuivreCertificationUseCase suivi) {
        this.suivi = suivi;
    }

    @Override
    public String nom() {
        return "catalogue.notifications-certification";
    }

    @Override
    public Set<String> types() {
        return Set.of(DOCUMENT_EMIS, RECONNAISSANCE_DECIDEE);
    }

    @Override
    public Mono<Void> traiter(EvenementRecu evenement) {
        return DOCUMENT_EMIS.equals(evenement.type())
                ? suivi.documentEmis(evenement.charge(Document.class).documentId())
                : suivi.reconnaissanceDecidee(evenement.charge(Demande.class).demandeId());
    }

    record Document(UUID documentId) {
    }

    record Demande(UUID demandeId) {
    }
}
