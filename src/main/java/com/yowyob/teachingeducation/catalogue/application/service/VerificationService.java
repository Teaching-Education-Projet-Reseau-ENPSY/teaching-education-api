package com.yowyob.teachingeducation.catalogue.application.service;

import com.yowyob.teachingeducation.catalogue.application.port.in.VerifierDocumentUseCase;
import com.yowyob.teachingeducation.catalogue.application.port.out.CertificationRepositoryPort;
import com.yowyob.teachingeducation.catalogue.application.port.out.EtatInstitutionsPort;
import com.yowyob.teachingeducation.catalogue.domain.CodeDocument;
import com.yowyob.teachingeducation.catalogue.domain.DocumentCertification;
import com.yowyob.teachingeducation.catalogue.domain.DocumentPdf;
import com.yowyob.teachingeducation.catalogue.domain.Emetteur;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import java.util.Locale;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Mono;

/**
 * Vérification publique (CU40) : ne lit que les tables de M6, sans contexte d'utilisateur ni
 * d'institution, donc indépendante de l'abonnement et du blocage du campus (TE-14-09).
 */
@Service
public class VerificationService implements VerifierDocumentUseCase {

    private final CertificationRepositoryPort depot;
    private final EtatInstitutionsPort institutions;

    public VerificationService(CertificationRepositoryPort depot, EtatInstitutionsPort institutions) {
        this.depot = depot;
        this.institutions = institutions;
    }

    @Override
    @Transactional(readOnly = true)
    public Mono<Verification> verifier(String code) {
        return trouver(code).flatMap(d -> Emetteurs.courant(depot, institutions, d.institutionId())
                .map(emetteur -> new Verification(d, emetteur, integre(d))));
    }

    @Override
    @Transactional(readOnly = true)
    public Mono<byte[]> pdf(String code) {
        return trouver(code).filter(DocumentCertification::estValide)
                .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Document révoqué ou inconnu.")))
                .map(DocumentPdf::generer);
    }

    @Override
    @Transactional(readOnly = true)
    public Mono<Boolean> comparerEmpreinte(String code, String empreinte) {
        String saisie = empreinte == null ? "" : empreinte.strip().toLowerCase(Locale.ROOT);
        if (!saisie.matches("[0-9a-f]{64}")) {
            return Mono.error(new Erreurs.RequeteInvalide("EMPREINTE_INVALIDE",
                    "L'empreinte est un SHA-256 en hexadécimal (64 caractères)."));
        }
        return trouver(code).map(d -> d.empreinte().equals(saisie));
    }

    @Override
    @Transactional(readOnly = true)
    public Mono<Emetteur> emetteur(UUID institutionId) {
        return Emetteurs.courant(depot, institutions, institutionId);
    }

    private Mono<DocumentCertification> trouver(String saisi) {
        String code = CodeDocument.normaliser(saisi);
        Mono<DocumentCertification> document = code == null ? Mono.empty() : depot.parCode(code);
        return document.switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Code de document inconnu.")));
    }

    /** Le PDF régénéré à partir des données enregistrées a-t-il l'empreinte enregistrée ? */
    private static boolean integre(DocumentCertification d) {
        return DocumentPdf.empreinte(DocumentPdf.generer(d)).equals(d.empreinte());
    }
}
