package com.yowyob.teachingeducation.shared.config;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.LoggingEvent;
import org.junit.jupiter.api.Test;

/** La signature des liens d'export n'apparaît jamais dans un message de journal. */
class MessageMasqueTest {

    @Test
    void masqueLaSignatureEtGardeLeReste() {
        assertThat(MessageMasque.masquer(
                "500 Server Error for HTTP GET \"/api/public/comptes/exports/abc/archive?expire=1767000000&signature=Zm9v_-Yg\""))
                .isEqualTo("500 Server Error for HTTP GET \"/api/public/comptes/exports/abc/archive?expire=1767000000&signature=***\"");
        assertThat(MessageMasque.masquer("a?signature=abc&b=1 puis SIGNATURE=def"))
                .isEqualTo("a?signature=***&b=1 puis SIGNATURE=***");
    }

    @Test
    void laisseIntactUnMessageSansSignature() {
        assertThat(MessageMasque.masquer("Export prêt")).isEqualTo("Export prêt");
        assertThat(MessageMasque.masquer("")).isEmpty();
        assertThat(MessageMasque.masquer(null)).isNull();
    }

    @Test
    void sAppliqueAuxParametresDuMessage() {
        Logger journal = new LoggerContext().getLogger("test");
        LoggingEvent evenement = new LoggingEvent("test", journal, Level.WARN, "Lien {}", null,
                new Object[] {"/archive?expire=1&signature=secret"});
        MessageMasque convertisseur = new MessageMasque();
        assertThat(convertisseur.convert(evenement)).isEqualTo("Lien /archive?expire=1&signature=***");
    }
}
