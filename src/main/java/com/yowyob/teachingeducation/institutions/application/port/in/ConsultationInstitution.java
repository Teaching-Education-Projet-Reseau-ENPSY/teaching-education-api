package com.yowyob.teachingeducation.institutions.application.port.in;

import com.yowyob.teachingeducation.institutions.domain.Institution;

public sealed interface ConsultationInstitution
        permits ConsultationInstitution.Dossier, ConsultationInstitution.Resume {

    record Dossier(Institution institution) implements ConsultationInstitution {
    }

    record Resume(String nom, String code, boolean badgeVerifie, String organisationKernelId)
            implements ConsultationInstitution {
    }
}
