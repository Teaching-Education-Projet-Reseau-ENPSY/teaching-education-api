package com.yowyob.teachingeducation.plateforme.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class NotificationMetierTest {

    @Test
    void canalLivreConserveLesCanauxDejaLivres() {
        NotificationMetier n = NotificationMetier.nouvelle("u1", UUID.randomUUID(),
                ModeleNotification.NOTE_PUBLIEE, "Note", "Corps");

        NotificationMetier apresInApp = n.canalLivre(CanalNotification.IN_APP, "in-app-1");
        assertThat(apresInApp.inAppLivre()).isTrue();
        assertThat(apresInApp.emailLivre()).isFalse();
        assertThat(apresInApp.canalDejaLivre(CanalNotification.IN_APP)).isTrue();
        assertThat(apresInApp.livraisonsCompletes(true)).isFalse();

        NotificationMetier complete = apresInApp.canalLivre(CanalNotification.EMAIL, "email-1");
        assertThat(complete.inAppLivre()).isTrue();
        assertThat(complete.emailLivre()).isTrue();
        assertThat(complete.livraisonsCompletes(true)).isTrue();
        assertThat(complete.kernelDeliveryId()).isEqualTo("in-app-1");
    }
}
