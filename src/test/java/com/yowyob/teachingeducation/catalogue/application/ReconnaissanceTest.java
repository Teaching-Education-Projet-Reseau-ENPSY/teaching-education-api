package com.yowyob.teachingeducation.catalogue.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.yowyob.teachingeducation.catalogue.application.service.ReconnaissanceService;
import com.yowyob.teachingeducation.catalogue.application.service.SuiviCertificationService;
import com.yowyob.teachingeducation.catalogue.domain.Reconnaissance;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

/** Reconnaissance d'un cours public (CU49, CU50). */
class ReconnaissanceTest extends CatalogueTestBase {

    private final FaussesReconnaissances demandes = new FaussesReconnaissances();
    private final ReconnaissanceService reconnaissance = new ReconnaissanceService(new ContexteRequete(autorisations),
            depot, demandes, fichiers, evenements, journal);
    private final CertificationTest.FaussesNotifications notifications = new CertificationTest.FaussesNotifications();
    private final SuiviCertificationService suivi = new SuiviCertificationService(new FausseCertification(), demandes,
            notifications);

    @Test
    void lAuteurDeposeSesJustificatifsEtNePeutAvoirQuUneDemandeEnAttente() {
        UUID cours = coursPublic("auteur1").cours().id();
        UUID piece = fichiers.justificatif("auteur1");

        Reconnaissance r = connecte(reconnaissance.deposer(cours, List.of(piece)), "auteur1").block();

        assertThat(r.etat()).isEqualTo(Reconnaissance.Etat.EN_ATTENTE);
        assertThat(r.justificatifs()).containsExactly(piece);
        assertThatThrownBy(() -> connecte(reconnaissance.deposer(cours, List.of(fichiers.justificatif("auteur1"))),
                "auteur1").block()).isInstanceOf(DataIntegrityViolationException.class);
        assertThat(connecte(reconnaissance.demandes(cours, PageDemandee.de(null, null)), "auteur1").block().total())
                .isEqualTo(1);
    }

    @Test
    void lesJustificatifsSontLesPiecesDeLAuteurEtLeCoursEstPublic() {
        UUID cours = coursPublic("auteur1").cours().id();
        UUID campus = coursCampus("formateur1").cours().id();

        assertThatThrownBy(() -> connecte(reconnaissance.deposer(cours, List.of(fichiers.justificatif("autre"))),
                "auteur1").block()).isInstanceOfSatisfying(Erreurs.RegleMetier.class,
                        e -> assertThat(e.code()).isEqualTo("FICHIER_REFUSE"));
        assertThatThrownBy(() -> connecte(reconnaissance.deposer(cours, List.of(fichiers.public_("auteur1"))),
                "auteur1").block()).isInstanceOf(Erreurs.RegleMetier.class);
        assertThatThrownBy(() -> connecte(reconnaissance.deposer(cours, List.of()), "auteur1").block())
                .isInstanceOfSatisfying(Erreurs.RegleMetier.class,
                        e -> assertThat(e.code()).isEqualTo("JUSTIFICATIFS_INVALIDES"));
        assertThatThrownBy(() -> connecte(reconnaissance.deposer(cours, List.of(fichiers.justificatif("intrus"))),
                "intrus").block()).isInstanceOf(Erreurs.RessourceIntrouvable.class);
        assertThatThrownBy(() -> connecte(reconnaissance.deposer(campus, List.of(fichiers.justificatif("formateur1"))),
                "formateur1").block()).isInstanceOf(Erreurs.RessourceIntrouvable.class);
    }

    @Test
    void laPlateformeExamineAccepteOuRefuseEtLAuteurEstPrevenu() {
        UUID cours = coursPublic("auteur1").cours().id();
        UUID piece = fichiers.justificatif("auteur1");
        Reconnaissance r = connecte(reconnaissance.deposer(cours, List.of(piece)), "auteur1").block();

        assertThatThrownBy(() -> connecte(reconnaissance.file(null, PageDemandee.de(null, null)), "auteur1").block())
                .isInstanceOf(Erreurs.AccesRefuse.class);
        assertThat(connecte(reconnaissance.file(null, PageDemandee.de(null, null)), "admin").block().elements())
                .extracting(Reconnaissance::id).containsExactly(r.id());
        var examen = connecte(reconnaissance.examiner(r.id()), "admin").block();
        assertThat(examen.liens()).containsOnlyKeys(piece);
        assertThat(examen.titreCours()).isEqualTo("Réseaux IP");

        assertThatThrownBy(() -> connecte(reconnaissance.refuser(r.id(), ""), "admin").block())
                .isInstanceOfSatisfying(Erreurs.RegleMetier.class,
                        e -> assertThat(e.code()).isEqualTo("MOTIF_OBLIGATOIRE"));
        Reconnaissance refusee = connecte(reconnaissance.refuser(r.id(), "Pièce illisible"), "admin").block();
        assertThat(refusee.etat()).isEqualTo(Reconnaissance.Etat.REFUSEE);
        assertThatThrownBy(() -> connecte(reconnaissance.accepter(r.id()), "admin").block())
                .isInstanceOfSatisfying(Erreurs.RegleMetier.class,
                        e -> assertThat(e.code()).isEqualTo("TRANSITION_INTERDITE"));

        Reconnaissance seconde = connecte(reconnaissance.deposer(cours, List.of(fichiers.justificatif("auteur1"))),
                "auteur1").block();
        assertThat(connecte(reconnaissance.accepter(seconde.id()), "admin").block().etat())
                .isEqualTo(Reconnaissance.Etat.ACCEPTEE);

        var decisions = evenements.de("catalogue.reconnaissance.decidee");
        assertThat(decisions).hasSize(2);
        assertThat(decisions.get(1).cleIdempotence()).isEqualTo("reconnaissance-decidee:" + seconde.id());
        suivi.reconnaissanceDecidee(r.id()).block();
        suivi.reconnaissanceDecidee(seconde.id()).block();
        assertThat(notifications.envoyees).containsExactly("auteur1:RECONNAISSANCE_DECIDEE",
                "auteur1:RECONNAISSANCE_DECIDEE");
        assertThat(notifications.corps.get(0)).contains("Pièce illisible");
        assertThat(journal.lignes()).contains("admin:CATALOGUE_RECONNAISSANCE_ACCEPTEE:" + cours);
    }
}
