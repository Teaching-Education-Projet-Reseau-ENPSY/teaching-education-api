package com.yowyob.teachingeducation.acces.application.port.in;

import java.math.BigDecimal;
import reactor.core.publisher.Mono;

/**
 * Lecture du suivi d'un apprenant par un autre module, sans contrôle de l'appelant (aucune route
 * HTTP). Sert à M6 pour l'éligibilité aux attestations et certificats : l'administrateur qui délivre
 * n'a pas, lui, le droit de lire l'unité. Ne renvoie que des faits, jamais le contenu de l'unité.
 */
public interface LireSuiviInterneUseCase {

    /** Vide si l'unité est inconnue de M8. */
    Mono<SuiviUnite> suivi(String utilisateurId, String uniteId);

    /**
     * @param droitActif  l'apprenant a, maintenant, un droit actif sur l'unité ou sur son cours
     * @param progression progression de 0 à 1 (1 : unité terminée)
     */
    record SuiviUnite(String uniteId, boolean droitActif, BigDecimal progression) {

        public boolean terminee() {
            return progression != null && progression.compareTo(BigDecimal.ONE) >= 0;
        }

        public boolean commencee() {
            return progression != null && progression.signum() > 0;
        }
    }
}
