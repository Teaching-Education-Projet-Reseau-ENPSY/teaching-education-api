package com.yowyob.teachingeducation.catalogue.adapter.in.web;

import com.yowyob.teachingeducation.catalogue.domain.Decision;
import java.time.Instant;

/** Ligne de l'historique de revue : version, décision, motif, acteur et date. */
public record DecisionReponse(int version, String decision, String motif, String acteurId, Instant decideLe) {

    static DecisionReponse de(Decision d) {
        return new DecisionReponse(d.numero(), d.type().name(), d.motif(), d.acteurId(), d.decideLe());
    }
}
