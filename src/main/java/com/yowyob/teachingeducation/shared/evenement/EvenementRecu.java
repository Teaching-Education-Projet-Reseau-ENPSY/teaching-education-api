package com.yowyob.teachingeducation.shared.evenement;

import java.time.Instant;
import java.util.UUID;
import tools.jackson.databind.json.JsonMapper;

/** Un événement tel que le reçoit un abonné. */
public final class EvenementRecu {

    private final UUID id;
    private final String type;
    private final String cleIdempotence;
    private final UUID institutionId;
    private final String chargeJson;
    private final Instant creeLe;
    private final JsonMapper json;

    EvenementRecu(UUID id, String type, String cleIdempotence, UUID institutionId, String chargeJson,
            Instant creeLe, JsonMapper json) {
        this.id = id;
        this.type = type;
        this.cleIdempotence = cleIdempotence;
        this.institutionId = institutionId;
        this.chargeJson = chargeJson;
        this.creeLe = creeLe;
        this.json = json;
    }

    public UUID id() {
        return id;
    }

    public String type() {
        return type;
    }

    public String cleIdempotence() {
        return cleIdempotence;
    }

    /** Institution concernée, ou {@code null} pour un événement hors campus. */
    public UUID institutionId() {
        return institutionId;
    }

    public Instant creeLe() {
        return creeLe;
    }

    public String chargeJson() {
        return chargeJson;
    }

    /** Lit la charge dans le record de l'abonné (les champs inconnus sont ignorés). */
    public <T> T charge(Class<T> classe) {
        return json.readValue(chargeJson, classe);
    }
}
