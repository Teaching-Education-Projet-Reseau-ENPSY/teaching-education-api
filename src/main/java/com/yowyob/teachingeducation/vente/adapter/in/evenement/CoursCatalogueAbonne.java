package com.yowyob.teachingeducation.vente.adapter.in.evenement;

import com.yowyob.teachingeducation.shared.evenement.AbonneEvenement;
import com.yowyob.teachingeducation.shared.evenement.EvenementRecu;
import com.yowyob.teachingeducation.vente.application.port.in.SuivreCatalogueUseCase;
import com.yowyob.teachingeducation.vente.domain.CoursVendable;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * Tient à jour la liste des cours vendables à partir des événements du catalogue (M6) :
 * {@code catalogue.cours.publie} (coursId, version, vendeurId, unites[]) et
 * {@code catalogue.cours.retire} (coursId, version, motif).
 */
@Component
class CoursCatalogueAbonne implements AbonneEvenement {

    static final String PUBLIE = "catalogue.cours.publie";
    static final String RETIRE = "catalogue.cours.retire";

    private final SuivreCatalogueUseCase catalogue;

    CoursCatalogueAbonne(SuivreCatalogueUseCase catalogue) {
        this.catalogue = catalogue;
    }

    @Override
    public String nom() {
        return "vente.cours-du-catalogue";
    }

    @Override
    public Set<String> types() {
        return Set.of(PUBLIE, RETIRE);
    }

    @Override
    public Mono<Void> traiter(EvenementRecu evenement) {
        if (RETIRE.equals(evenement.type())) {
            CoursRetire r = evenement.charge(CoursRetire.class);
            return catalogue.coursRetire(r.coursId(), r.version() == null ? Integer.MAX_VALUE : r.version());
        }
        CoursPublie p = evenement.charge(CoursPublie.class);
        return catalogue.coursPublie(new CoursVendable(p.coursId(), p.vendeurId(),
                p.version() == null ? 1 : p.version(), true, unites(p.unites()), p.institutionId()));
    }

    /**
     * Les unités peuvent être transmises comme identifiants ou comme objets ({@code uniteId} ou
     * {@code id}) : les deux formes sont acceptées.
     */
    static Set<UUID> unites(List<Object> brutes) {
        Set<UUID> ids = new HashSet<>();
        if (brutes == null) {
            return ids;
        }
        for (Object u : brutes) {
            Object id = u instanceof Map<?, ?> m ? (m.get("uniteId") != null ? m.get("uniteId") : m.get("id")) : u;
            if (id != null) {
                ids.add(UUID.fromString(String.valueOf(id)));
            }
        }
        return ids;
    }

    /** Lecture de la charge de M6 : seuls les champs utiles, les autres sont ignorés. */
    record CoursPublie(UUID coursId, Integer version, String vendeurId, List<Object> unites, UUID institutionId) {
    }

    record CoursRetire(UUID coursId, Integer version, String motif) {
    }
}
