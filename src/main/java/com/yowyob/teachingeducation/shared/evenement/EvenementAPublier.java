package com.yowyob.teachingeducation.shared.evenement;

import java.util.Objects;
import java.util.UUID;

/**
 * Un événement qu'un module publie après un changement d'état.
 *
 * @param type identifiant stable, {@code <module>.<objet>.<fait>} au passé (ex. {@code vente.paiement.confirme})
 * @param cleIdempotence clé déterministe du fait métier (ex. {@code paiement-confirme:<paiementId>}) : une
 *        seconde publication avec la même clé est ignorée, ce qui neutralise une confirmation rejouée
 * @param institutionId institution concernée, ou {@code null} pour un événement hors campus
 * @param charge données de l'événement (un record), sérialisées en JSON
 */
public record EvenementAPublier(String type, String cleIdempotence, UUID institutionId, Object charge) {

    public static final int TYPE_MAX = 100;
    public static final int CLE_MAX = 200;

    public EvenementAPublier {
        if (type == null || !type.matches("[a-z0-9_]+(\\.[a-z0-9_]+){2,}") || type.length() > TYPE_MAX) {
            throw new IllegalArgumentException(
                    "Type d'événement invalide : « <module>.<objet>.<fait> » en minuscules, au plus " + TYPE_MAX
                            + " caractères.");
        }
        if (cleIdempotence == null || cleIdempotence.isBlank() || cleIdempotence.length() > CLE_MAX) {
            throw new IllegalArgumentException(
                    "La clé d'idempotence est obligatoire (au plus " + CLE_MAX + " caractères).");
        }
        Objects.requireNonNull(charge, "La charge de l'événement est obligatoire.");
    }

    public static EvenementAPublier de(String type, String cleIdempotence, UUID institutionId, Object charge) {
        return new EvenementAPublier(type, cleIdempotence, institutionId, charge);
    }
}
