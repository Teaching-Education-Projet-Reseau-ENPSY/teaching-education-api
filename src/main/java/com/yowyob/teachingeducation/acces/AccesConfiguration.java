package com.yowyob.teachingeducation.acces;

import com.yowyob.teachingeducation.shared.web.ContrainteUnicite;
import java.time.Clock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class AccesConfiguration {

    /** Horloge injectée dans les services, pour pouvoir simuler des dates dans les tests. */
    @Bean
    @ConditionalOnMissingBean
    Clock horloge() {
        return Clock.systemUTC();
    }

    @Bean
    ContrainteUnicite droitAccesUnique() {
        return new ContrainteUnicite("uk_acces_droit_origine",
                "DROIT_DEJA_ACCORDE", "Ce droit d'accès existe déjà.");
    }
}
