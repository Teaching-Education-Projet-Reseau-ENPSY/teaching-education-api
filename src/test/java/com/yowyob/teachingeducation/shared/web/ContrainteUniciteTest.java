package com.yowyob.teachingeducation.shared.web;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

class ContrainteUniciteTest {

    @Test
    void leCodeEstEnMajusculesSoulignees() {
        assertThatThrownBy(() -> new ContrainteUnicite("uk_x", "deja-pris", "Déjà pris."))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void deuxDeclarationsPourLaMemeContrainteSontRefuseesAuDemarrage() {
        StaticListableBeanFactory beans = new StaticListableBeanFactory();
        beans.addBean("m3", new ContrainteUnicite("uk_x", "CODE_A", "A."));
        beans.addBean("m4", new ContrainteUnicite("uk_x", "CODE_B", "B."));

        assertThatThrownBy(() -> new ApiExceptionHandler(beans.getBeanProvider(ContrainteUnicite.class)))
                .isInstanceOf(IllegalStateException.class);
    }
}
