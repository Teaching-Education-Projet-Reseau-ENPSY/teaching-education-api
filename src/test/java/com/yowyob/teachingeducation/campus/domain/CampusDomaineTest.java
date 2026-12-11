package com.yowyob.teachingeducation.campus.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CampusDomaineTest {

    @Test
    void programmeSeCreeEnBrouillonPuisSePublie() {
        UUID inst = UUID.randomUUID();
        Programme prog = Programme.nouveau(inst, "  Licence Informatique  ", "2026-2027");

        assertThat(prog.intitule()).isEqualTo("Licence Informatique");
        assertThat(prog.version()).isEqualTo(1);
        assertThat(prog.etat()).isEqualTo(EtatProgramme.BROUILLON);

        Programme publie = prog.publier();
        assertThat(publie.etat()).isEqualTo(EtatProgramme.PUBLIE);

        Programme v2 = publie.nouvelleVersion("Licence Informatique Révisée", "2027-2028");
        assertThat(v2.version()).isEqualTo(2);
        assertThat(v2.etat()).isEqualTo(EtatProgramme.BROUILLON);
    }

    @Test
    void ueEtMatiereValidentLeursContraintes() {
        UUID inst = UUID.randomUUID();
        UUID progId = UUID.randomUUID();

        UniteEnseignement ue = UniteEnseignement.nouvelle(inst, progId, "inf301", "Algorithmique", 6);
        assertThat(ue.code()).isEqualTo("INF301");

        assertThatThrownBy(() -> UniteEnseignement.nouvelle(inst, progId, "INF302", "Test", 0))
                .isInstanceOf(IllegalArgumentException.class);

        Matiere matiere = Matiere.nouvelle(inst, ue.id(), "formateur-1", "Graphes", new BigDecimal("2.50"));
        assertThat(matiere.coefficient()).isEqualByComparingTo("2.50");

        assertThatThrownBy(() -> Matiere.nouvelle(inst, ue.id(), null, "Graphes", BigDecimal.ZERO))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void inscriptionClasseEtRessourceRespectentLeCycleDeVie() {
        UUID inst = UUID.randomUUID();
        UUID progId = UUID.randomUUID();

        Inscription ins = Inscription.nouvelle(inst, "etudiant-1", progId);
        assertThat(ins.etat()).isEqualTo(EtatInscription.ACTIVE);
        assertThat(ins.changerEtat(EtatInscription.SUSPENDUE).etat()).isEqualTo(EtatInscription.SUSPENDUE);

        ClasseVirtuelle classe = ClasseVirtuelle.nouvelle(inst, "L3 Info Groupe A", "2026-2027", progId, null);
        assertThat(classe.archivee()).isFalse();
        assertThat(classe.archiver().archivee()).isTrue();

        RessourceClasse res = RessourceClasse.nouvelle(inst, classe.id(), "TD 1", TypeRessource.TD, LocalDate.now().plusDays(7), "file-123");
        assertThat(res.etat()).isEqualTo(EtatRessource.BROUILLON);
        assertThat(res.publier().etat()).isEqualTo(EtatRessource.PUBLIEE);
    }
}