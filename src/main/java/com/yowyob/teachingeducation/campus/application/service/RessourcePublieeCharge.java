package com.yowyob.teachingeducation.campus.application.service;

import java.time.Instant;
import java.util.UUID;

public record RessourcePublieeCharge(
        UUID ressourceId,
        UUID classeId,
        UUID institutionId,
        String titre,
        Instant publieeLe) {
}