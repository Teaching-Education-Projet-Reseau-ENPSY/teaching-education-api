package com.yowyob.teachingeducation.shared.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import reactor.netty.http.server.logging.AccessLogArgProvider;

class JournalisationConfigurationTest {

    @Test
    void exclutLesCheminsDePrevisualisationDesJournauxAcces() {
        AccessLogArgProvider previsualisation = mock(AccessLogArgProvider.class);
        when(previsualisation.uri()).thenReturn("/api/public/catalogue/previsualisations/jeton-secret-7j");

        AccessLogArgProvider previsualisationAvecPrefixe = mock(AccessLogArgProvider.class);
        when(previsualisationAvecPrefixe.uri())
                .thenReturn("/teaching-education-api/api/public/catalogue/previsualisations/jeton-secret-7j?vue=1");

        AccessLogArgProvider routePubliqueNormale = mock(AccessLogArgProvider.class);
        when(routePubliqueNormale.uri()).thenReturn("/api/public/catalogue/cours");

        assertThat(JournalisationConfiguration.doitJournaliserAcces(previsualisation)).isFalse();
        assertThat(JournalisationConfiguration.doitJournaliserAcces(previsualisationAvecPrefixe)).isFalse();
        assertThat(JournalisationConfiguration.doitJournaliserAcces(routePubliqueNormale)).isTrue();
    }
}
