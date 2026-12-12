package com.yowyob.teachingeducation.catalogue.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class CoursTest {

    @Test
    void unCoursPriveAppartientAUneInstitutionEtUnCoursPublicAucune() {
        UUID institution = UUID.randomUUID();
        assertThat(Cours.nouveau("u1", institution, ModeDiffusion.PRIVE_CAMPUS).estDuCampus()).isTrue();
        assertThat(Cours.nouveau("u1", null, ModeDiffusion.PUBLIC_PAYANT).estDuCampus()).isFalse();
        assertThatThrownBy(() -> Cours.nouveau("u1", null, ModeDiffusion.PRIVE_CAMPUS))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Cours.nouveau("u1", institution, ModeDiffusion.PUBLIC_GRATUIT))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void onPeutBasculerEntreGratuitEtPayant() {
        Cours cours = Cours.nouveau("u1", null, ModeDiffusion.PUBLIC_GRATUIT);
        assertThat(cours.changerDiffusion(ModeDiffusion.PUBLIC_PAYANT).diffusion()).isEqualTo(ModeDiffusion.PUBLIC_PAYANT);
    }

    @Test
    void unCoursPriveNeDevientJamaisPublicNiInversement() {
        Cours prive = Cours.nouveau("u1", UUID.randomUUID(), ModeDiffusion.PRIVE_CAMPUS);
        Cours public_ = Cours.nouveau("u1", null, ModeDiffusion.PUBLIC_PAYANT);
        assertThatThrownBy(() -> prive.changerDiffusion(ModeDiffusion.PUBLIC_GRATUIT))
                .isInstanceOfSatisfying(ViolationRegle.class, e -> assertThat(e.code()).isEqualTo("DIFFUSION_NON_MODIFIABLE"));
        assertThatThrownBy(() -> public_.changerDiffusion(ModeDiffusion.PRIVE_CAMPUS))
                .isInstanceOf(ViolationRegle.class);
    }
}
