package com.yowyob.teachingeducation.acces.domain;

/** L'avoir de l'apprenant ne couvre pas le montant utilisé : M7 et M8 ne sont pas d'accord. */
public class AvoirInsuffisantException extends RuntimeException {

    public AvoirInsuffisantException(String apprenantId, long demande, long disponible) {
        super("Avoir insuffisant pour " + apprenantId + " : " + demande + " XAF demandés, " + disponible
                + " disponibles");
    }
}
