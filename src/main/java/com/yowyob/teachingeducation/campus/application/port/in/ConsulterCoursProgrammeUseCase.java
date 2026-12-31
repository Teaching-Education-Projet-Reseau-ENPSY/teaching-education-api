package com.yowyob.teachingeducation.campus.application.port.in;

import java.util.List;
import java.util.UUID;
import reactor.core.publisher.Mono;

/**
 * Port d'entrée destiné à M8 (droits d'accès) pour récupérer les identifiants
 * des cours associés à une version de programme.
 */
public interface ConsulterCoursProgrammeUseCase {

    Mono<List<String>> coursDe(UUID institutionId, UUID programmeVersionId);
}