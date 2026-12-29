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

    @Bean
    ContrainteUnicite programmeCoursUnique() {
        return new ContrainteUnicite(
                "uq_campus_programme_cours",
                "COURS_DEJA_LIE",
                "Ce cours est déjà lié à cette version du programme.");
    }
}