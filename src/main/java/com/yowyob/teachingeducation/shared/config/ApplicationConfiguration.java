package com.yowyob.teachingeducation.shared.config;

import com.yowyob.teachingeducation.kernel.KernelClientProperties;
import com.yowyob.teachingeducation.plateforme.PlateformeProperties;
import com.yowyob.teachingeducation.shared.evenement.EvenementsProperties;
import com.yowyob.teachingeducation.shared.securite.SecuriteProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties({KernelClientProperties.class, SecuriteProperties.class, PlateformeProperties.class,
        EvenementsProperties.class})
public class ApplicationConfiguration {
}
