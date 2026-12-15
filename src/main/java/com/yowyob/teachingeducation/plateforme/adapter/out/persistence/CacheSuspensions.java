package com.yowyob.teachingeducation.plateforme.adapter.out.persistence;

import com.yowyob.teachingeducation.plateforme.application.port.out.SuspensionRepositoryPort;
import com.yowyob.teachingeducation.shared.securite.ConsultationSuspensionsPort;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

@Component
public class CacheSuspensions implements ConsultationSuspensionsPort {

    private static final Duration TTL = Duration.ofSeconds(30);

    private final SuspensionRepositoryPort suspensions;
    private final ConcurrentHashMap<String, Entree> cache = new ConcurrentHashMap<>();

    public CacheSuspensions(SuspensionRepositoryPort suspensions) {
        this.suspensions = suspensions;
    }

    @Override
    public Mono<Boolean> estActivementSuspendu(String utilisateurId) {
        Entree enCache = cache.get(utilisateurId);
        if (enCache != null && Instant.now().isBefore(enCache.expireLe)) {
            return Mono.just(enCache.suspendu);
        }
        return suspensions.activeDe(utilisateurId)
                .map(s -> true)
                .defaultIfEmpty(false)
                .doOnNext(v -> cache.put(utilisateurId, new Entree(v, Instant.now().plus(TTL))));
    }

    @Override
    public void invalider(String utilisateurId) {
        cache.remove(utilisateurId);
    }

    private record Entree(boolean suspendu, Instant expireLe) {
    }
}
