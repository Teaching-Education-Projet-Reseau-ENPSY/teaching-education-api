package com.yowyob.teachingeducation.acces.domain;

import java.util.Objects;

public record DecisionLecture(boolean autorisee, MotifRefus motif) {
    public DecisionLecture {
        if (autorisee && motif != null) {
            throw new IllegalArgumentException("Une lecture autorisée n'a pas de motif de refus");
        }
        if (!autorisee) {
            Objects.requireNonNull(motif, "motif");
        }
    }

    public static DecisionLecture autoriser() {
        return new DecisionLecture(true, null);
    }

    public static DecisionLecture refuser(MotifRefus motif) {
        return new DecisionLecture(false, motif);
    }
}
