package com.yowyob.teachingeducation.evaluation.adapter.out.campus;

import com.yowyob.teachingeducation.evaluation.application.port.out.InscriptionsCampusPort;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Implémentation simulée du port d'inscriptions campus (M4) en attendant l'intégration du module
 * {@code campus}. Si aucune affectation explicite n'est enregistrée pour une institution, l'accès
 * est autorisé par défaut pour permettre les parcours de démonstration.
 */
@Component
public class InscriptionsCampusSimuleAdapter implements InscriptionsCampusPort {

    private final Map<String, Set<UUID>> enseignements = new ConcurrentHashMap<>();
    private final Map<String, Set<UUID>> inscriptions = new ConcurrentHashMap<>();
    private final Set<UUID> institutionsConfigurees = ConcurrentHashMap.newKeySet();

    public void enregistrerEnseignement(UUID institutionId, String formateurId, UUID matiereId) {
        institutionsConfigurees.add(institutionId);
        enseignements.computeIfAbsent(cle(institutionId, formateurId), ignored -> ConcurrentHashMap.newKeySet())
                .add(matiereId);
    }

    public void enregistrerInscription(UUID institutionId, String etudiantId, UUID matiereId) {
        institutionsConfigurees.add(institutionId);
        inscriptions.computeIfAbsent(cle(institutionId, etudiantId), ignored -> ConcurrentHashMap.newKeySet())
                .add(matiereId);
    }

    public void reinitialiser() {
        enseignements.clear();
        inscriptions.clear();
        institutionsConfigurees.clear();
    }

    @Override
    public Mono<Boolean> enseigne(UUID institutionId, String formateurId, UUID matiereId) {
        if (!institutionsConfigurees.contains(institutionId)) {
            return Mono.just(true);
        }
        Set<UUID> matieres = enseignements.get(cle(institutionId, formateurId));
        return Mono.just(matieres != null && matieres.contains(matiereId));
    }

    @Override
    public Mono<Boolean> estInscrit(UUID institutionId, String etudiantId, UUID matiereId) {
        if (!institutionsConfigurees.contains(institutionId)) {
            return Mono.just(true);
        }
        Set<UUID> matieres = inscriptions.get(cle(institutionId, etudiantId));
        return Mono.just(matieres != null && matieres.contains(matiereId));
    }

    @Override
    public Flux<String> etudiantsInscrits(UUID institutionId, UUID matiereId) {
        String prefixe = institutionId + ":";
        return Flux.fromStream(inscriptions.entrySet().stream()
                .filter(e -> e.getKey().startsWith(prefixe) && e.getValue().contains(matiereId))
                .map(e -> e.getKey().substring(prefixe.length())));
    }

    private static String cle(UUID institutionId, String utilisateurId) {
        return institutionId + ":" + utilisateurId;
    }
}
