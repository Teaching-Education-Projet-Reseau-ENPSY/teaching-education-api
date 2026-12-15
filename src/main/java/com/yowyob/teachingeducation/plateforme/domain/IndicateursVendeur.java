package com.yowyob.teachingeducation.plateforme.domain;

import java.math.BigDecimal;
import java.time.Instant;

public record IndicateursVendeur(String vendeurId, Instant debut, Instant fin, long ventes, BigDecimal revenus) {
}
