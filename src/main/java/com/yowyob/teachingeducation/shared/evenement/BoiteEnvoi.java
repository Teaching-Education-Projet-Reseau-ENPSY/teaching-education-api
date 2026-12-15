package com.yowyob.teachingeducation.shared.evenement;

import java.time.Instant;
import java.util.UUID;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;
import tools.jackson.databind.json.JsonMapper;

/** Boîte d'envoi PostgreSQL : l'événement est une ligne écrite dans la transaction de l'appelant. */
@Component
class BoiteEnvoi implements PublicationEvenements {

    private static final String INSERTION = """
            INSERT INTO socle_evenement_sortant
                (id, type, cle_idempotence, institution_id, charge, etat, tentatives, prochaine_tentative, cree_le)
            VALUES (:id, :type, :cle, :institution, CAST(:charge AS jsonb), 'EN_ATTENTE', 0, :maintenant, :maintenant)
            ON CONFLICT (cle_idempotence) DO NOTHING
            """;

    private final DatabaseClient base;
    private final JsonMapper json;

    BoiteEnvoi(DatabaseClient base, JsonMapper json) {
        this.base = base;
        this.json = json;
    }

    @Override
    public Mono<Boolean> publier(EvenementAPublier evenement) {
        String charge;
        try {
            charge = json.writeValueAsString(evenement.charge());
        } catch (RuntimeException e) {
            return Mono.error(new IllegalArgumentException(
                    "Charge de l'événement " + evenement.type() + " non sérialisable en JSON.", e));
        }
        Instant maintenant = Instant.now();
        DatabaseClient.GenericExecuteSpec requete = base.sql(INSERTION)
                .bind("id", UUID.randomUUID())
                .bind("type", evenement.type())
                .bind("cle", evenement.cleIdempotence())
                .bind("charge", charge)
                .bind("maintenant", maintenant);
        requete = evenement.institutionId() == null
                ? requete.bindNull("institution", UUID.class)
                : requete.bind("institution", evenement.institutionId());
        return requete.fetch().rowsUpdated().map(n -> n > 0);
    }
}
