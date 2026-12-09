package com.yowyob.teachingeducation.plateforme.domain;

import java.time.Instant;
import java.util.UUID;

public record IndicateursCampus(UUID institutionId, Instant debut, Instant fin, long inscrits, long comptesActives,
        long etudiantsActifs) {
}
