package com.yowyob.teachingeducation.catalogue.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Résultat publié par M5 ({@code evaluation.resultats.publies}), tel que M6 le garde. */
public record ResultatPublie(UUID institutionId, String etudiantId, String programmeVersionId, String semestreId,
        BigDecimal moyenne, Integer creditsAcquis, boolean valide, Instant recuLe) {
}
