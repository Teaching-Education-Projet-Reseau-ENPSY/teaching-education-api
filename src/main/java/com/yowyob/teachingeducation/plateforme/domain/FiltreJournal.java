package com.yowyob.teachingeducation.plateforme.domain;

import java.time.Instant;

public record FiltreJournal(String acteurId, String action, String cibleId, Instant depuis, Instant jusqua) {
}
