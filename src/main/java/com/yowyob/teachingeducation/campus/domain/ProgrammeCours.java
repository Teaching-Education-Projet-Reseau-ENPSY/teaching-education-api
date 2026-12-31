package com.yowyob.teachingeducation.campus.domain;

import java.util.UUID;

public record ProgrammeCours(
        UUID id,
        UUID institutionId,
        UUID programmeId,
        UUID coursId) {

    public ProgrammeCours {
        if (id == null || institutionId == null || programmeId == null || coursId == null) {
            throw new IllegalArgumentException("Identifiant, institution, programme et cours sont obligatoires.");
        }
    }

    public static ProgrammeCours nouveau(UUID institutionId, UUID programmeId, UUID coursId) {
        return new ProgrammeCours(UUID.randomUUID(), institutionId, programmeId, coursId);
    }
}