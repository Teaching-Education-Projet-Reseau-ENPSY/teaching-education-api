package com.yowyob.teachingeducation.campus;

import com.yowyob.teachingeducation.shared.web.ContrainteUnicite;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class CampusConfiguration {

    @Bean
    ContrainteUnicite inscriptionActiveUnique() {
        return new ContrainteUnicite(
                "uq_campus_inscription_active",
                "ETUDIANT_DEJA_INSCRIT",
                "Cet étudiant est déjà inscrit à ce programme.");
    }
}
