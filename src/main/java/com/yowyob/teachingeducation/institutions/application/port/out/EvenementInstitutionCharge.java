package com.yowyob.teachingeducation.institutions.application.port.out;

import java.time.Instant;
import java.util.UUID;

public record EvenementInstitutionCharge(UUID institutionId, String motif, Instant depuis) {
}
