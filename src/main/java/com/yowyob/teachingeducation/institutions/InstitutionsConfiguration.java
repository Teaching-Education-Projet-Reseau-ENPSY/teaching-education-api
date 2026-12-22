package com.yowyob.teachingeducation.institutions;

import com.yowyob.teachingeducation.shared.web.ContrainteUnicite;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Configuration du module institutions : traduction des contraintes d'unicité SQL en erreurs 409.
 */
@Configuration
class InstitutionsConfiguration {

    @Bean
    ContrainteUnicite codeInstitutionUnique() {
        return new ContrainteUnicite(
                "uk_institutions_institution_code",
                "CODE_INSTITUTION_DEJA_UTILISE",
                "Ce code d'institution est déjà utilisé.");
    }

    @Bean
    ContrainteUnicite emailInstitutionnelUnique() {
        return new ContrainteUnicite(
                "uk_institutions_institution_email",
                "EMAIL_INSTITUTIONNEL_DEJA_UTILISE",
                "Cet e-mail institutionnel est déjà rattaché à une institution.");
    }
}
