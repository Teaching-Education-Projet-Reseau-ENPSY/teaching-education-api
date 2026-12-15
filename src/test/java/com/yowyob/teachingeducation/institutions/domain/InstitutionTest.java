package com.yowyob.teachingeducation.institutions.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class InstitutionTest {

    private static Institution nouvelleSoumise() {
        return Institution.inscrire(
                "  Institut Supérieur du Littoral  ",
                " Cameroun ",
                " isl-dla ",
                TypeInstitution.ECOLE,
                " Pr Aminatou Hayatou ",
                " Contact@ISL-DLA.cm ",
                "cni-rep-01",
                List.of("arrete-ouverture.pdf", "statuts.pdf", "arrete-ouverture.pdf"),
                true,
                "admin-inst-1");
    }

    @Test
    void inscriptionNominaleCreeInstitutionEnAttenteAvecDossierComplet() {
        Institution inst = nouvelleSoumise();

        assertThat(inst.id()).isNotNull();
        assertThat(inst.nom()).isEqualTo("Institut Supérieur du Littoral");
        assertThat(inst.pays()).isEqualTo("Cameroun");
        assertThat(inst.code()).isEqualTo("ISL-DLA");
        assertThat(inst.emailInstitutionnel()).isEqualTo("contact@isl-dla.cm");
        assertThat(inst.etat()).isEqualTo(EtatInstitution.EN_ATTENTE);
        assertThat(inst.dossierComplet()).isTrue();
        assertThat(inst.soumisLe()).isNotNull();
        assertThat(inst.piecesReferences()).containsExactly("arrete-ouverture.pdf", "statuts.pdf");
        assertThat(inst.badgeVerifie()).isFalse();
    }

    @Test
    void dossierSansPieceEstEnregistreIncompletPuisPeutEtreComplete() {
        Institution incomplet = Institution.inscrire(
                "École Test", "Cameroun", "ecole-1", TypeInstitution.ECOLE,
                "M. Mbida", "dir@ecole1.cm", null, List.of(), true, "u1");

        assertThat(incomplet.etat()).isEqualTo(EtatInstitution.EN_ATTENTE);
        assertThat(incomplet.dossierComplet()).isFalse();
        assertThat(incomplet.soumisLe()).isNull();

        assertThatThrownBy(() -> incomplet.accepter("plat-1"))
                .isInstanceOf(RegleInstitutionException.class)
                .extracting("code").isEqualTo("DOSSIER_INCOMPLET");

        assertThatThrownBy(() -> incomplet.completerDossier(null, List.of(), true))
                .isInstanceOf(RegleInstitutionException.class)
                .extracting("code").isEqualTo("PIECES_MANQUANTES");

        Institution complet = incomplet.completerDossier("cni-1", List.of("arrete.pdf"), true);
        assertThat(complet.dossierComplet()).isTrue();
        assertThat(complet.soumisLe()).isNotNull();
        assertThat(complet.piecesReferences()).containsExactly("arrete.pdf");
    }

    @Test
    void verificationAccepteePasseAVerifieeEtAfficheBadge() {
        Institution verifiee = nouvelleSoumise().accepter("plat-admin-1");

        assertThat(verifiee.etat()).isEqualTo(EtatInstitution.VERIFIEE);
        assertThat(verifiee.badgeVerifie()).isTrue();
        assertThat(verifiee.verifieeLe()).isNotNull();
        assertThat(verifiee.decisionPar()).isEqualTo("plat-admin-1");
        assertThat(verifiee.motifDecision()).isNull();
    }

    @Test
    void verificationRefuseePeutEtreCorrigeeEtResoumise() {
        Institution enAttente = nouvelleSoumise();

        assertThatThrownBy(() -> enAttente.refuser("plat-admin-1", "   "))
                .isInstanceOf(RegleInstitutionException.class)
                .extracting("code").isEqualTo("MOTIF_OBLIGATOIRE");

        Institution refusee = enAttente.refuser("plat-admin-1", "Arrêté d'ouverture illisible");
        assertThat(refusee.etat()).isEqualTo(EtatInstitution.REFUSEE);
        assertThat(refusee.motifDecision()).isEqualTo("Arrêté d'ouverture illisible");
        assertThat(refusee.badgeVerifie()).isFalse();

        assertThatThrownBy(() -> refusee.accepter("plat-admin-1"))
                .isInstanceOf(RegleInstitutionException.class)
                .extracting("code").isEqualTo("TRANSITION_ETAT_INVALIDE");
        assertThatThrownBy(() -> refusee.completerDossier("cni", List.of("a.pdf"), false))
                .isInstanceOf(RegleInstitutionException.class)
                .extracting("code").isEqualTo("RESOUMISSION_REQUISE");

        Institution resoumise = refusee.completerDossier("cni-corrigee", List.of("a-corrige.pdf"), true);
        assertThat(resoumise.etat()).isEqualTo(EtatInstitution.EN_ATTENTE);
        assertThat(resoumise.dossierComplet()).isTrue();
        assertThat(resoumise.motifDecision()).isNull();
        assertThat(resoumise.decisionPar()).isNull();
        assertThat(resoumise.pieceIdentiteRepresentantRef()).isEqualTo("cni-corrigee");
        assertThat(resoumise.piecesReferences()).containsExactly("a-corrige.pdf");
    }

    @Test
    void suspensionPuisRetablissementRespectentLeCycleDeVie() {
        Institution enAttente = nouvelleSoumise();
        assertThatThrownBy(() -> enAttente.suspendre("plat-1", "Motif"))
                .isInstanceOf(RegleInstitutionException.class)
                .extracting("code").isEqualTo("TRANSITION_ETAT_INVALIDE");

        Institution verifiee = enAttente.accepter("plat-1");
        assertThatThrownBy(() -> verifiee.suspendre("plat-1", ""))
                .isInstanceOf(RegleInstitutionException.class)
                .extracting("code").isEqualTo("MOTIF_OBLIGATOIRE");

        Institution suspendue = verifiee.suspendre("plat-1", "Impayé prolongé");
        assertThat(suspendue.etat()).isEqualTo(EtatInstitution.SUSPENDUE);
        assertThat(suspendue.badgeVerifie()).isFalse();
        assertThat(suspendue.motifDecision()).isEqualTo("Impayé prolongé");

        assertThatThrownBy(() -> verifiee.retablir("plat-1"))
                .isInstanceOf(RegleInstitutionException.class)
                .extracting("code").isEqualTo("TRANSITION_ETAT_INVALIDE");

        Institution retablie = suspendue.retablir("plat-2");
        assertThat(retablie.etat()).isEqualTo(EtatInstitution.VERIFIEE);
        assertThat(retablie.badgeVerifie()).isTrue();
        assertThat(retablie.motifDecision()).isNull();
    }

    @Test
    void revocationExigeUnMotifEtUnSecondAdministrateur() {
        Institution suspendue = nouvelleSoumise().accepter("plat-1").suspendre("plat-1", "Fraude");

        assertThatThrownBy(() -> suspendue.demanderRevocation("plat-1", " "))
                .isInstanceOf(RegleInstitutionException.class)
                .extracting("code").isEqualTo("MOTIF_OBLIGATOIRE");

        Institution avecDemande = suspendue.demanderRevocation("plat-1", "Faux documents avérés");
        assertThat(avecDemande.etat()).isEqualTo(EtatInstitution.SUSPENDUE);
        assertThat(avecDemande.revocationDemandeePar()).isEqualTo("plat-1");

        // Le même administrateur ne peut pas confirmer sa propre demande.
        assertThatThrownBy(() -> avecDemande.confirmerRevocation("plat-1", true))
                .isInstanceOf(RegleInstitutionException.class)
                .extracting("code").isEqualTo("SECOND_ADMINISTRATEUR_REQUIS");

        // Un second administrateur refuse la révocation : l'institution reste SUSPENDUE.
        Institution annulee = avecDemande.confirmerRevocation("plat-2", false);
        assertThat(annulee.etat()).isEqualTo(EtatInstitution.SUSPENDUE);
        assertThat(annulee.revocationDemandeePar()).isNull();

        // Nouvelle demande confirmée par un second administrateur : état terminal REVOQUEE.
        Institution revoquee = annulee.demanderRevocation("plat-1", "Faux documents avérés")
                .confirmerRevocation("plat-2", true);
        assertThat(revoquee.etat()).isEqualTo(EtatInstitution.REVOQUEE);
        assertThat(revoquee.motifDecision()).isEqualTo("Faux documents avérés");

        assertThatThrownBy(() -> revoquee.retablir("plat-2"))
                .isInstanceOf(RegleInstitutionException.class)
                .extracting("code").isEqualTo("TRANSITION_ETAT_INVALIDE");
        assertThatThrownBy(() -> revoquee.suspendre("plat-2", "test"))
                .isInstanceOf(RegleInstitutionException.class)
                .extracting("code").isEqualTo("TRANSITION_ETAT_INVALIDE");
    }

    @Test
    void suspensionEtRetablissementPreserventUneDemandeDeRevocationEnAttente() {
        Institution demande = nouvelleSoumise().accepter("plat-1")
                .demanderRevocation("plat-1", "Dossier frauduleux");

        Institution suspendue = demande.suspendre("plat-2", "Contrôle en cours");
        assertThat(suspendue.revocationDemandeePar()).isEqualTo("plat-1");
        assertThat(suspendue.revocationMotif()).isEqualTo("Dossier frauduleux");
        assertThat(suspendue.revocationDemandeeLe()).isEqualTo(demande.revocationDemandeeLe());

        Institution retablie = suspendue.retablir("plat-2");
        assertThat(retablie.revocationDemandeePar()).isEqualTo("plat-1");
        assertThat(retablie.revocationMotif()).isEqualTo("Dossier frauduleux");
        assertThat(retablie.revocationDemandeeLe()).isEqualTo(demande.revocationDemandeeLe());
    }

    @Test
    void champsInvalidesSontRejetes() {
        assertThatThrownBy(() -> Institution.inscrire(
                "", "Cameroun", "CODE", TypeInstitution.UNIVERSITE,
                "Recteur", "recteur@univ.cm", "cni", List.of(), true, "u1"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Institution.inscrire(
                "Univ", "Cameroun", "CODE", TypeInstitution.UNIVERSITE,
                "Recteur", "email-sans-arobase", "cni", List.of(), true, "u1"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> TransitionInstitution.de(
                UUID.randomUUID(), null, EtatInstitution.EN_ATTENTE, "", null, "u1"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
