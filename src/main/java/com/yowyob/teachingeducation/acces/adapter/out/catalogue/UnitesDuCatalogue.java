package com.yowyob.teachingeducation.acces.adapter.out.catalogue;

import com.yowyob.teachingeducation.acces.application.port.out.CatalogueUnitesPort;
import com.yowyob.teachingeducation.acces.application.port.out.StructureUnitesPort;
import com.yowyob.teachingeducation.acces.domain.UniteRef;
import com.yowyob.teachingeducation.catalogue.application.port.in.ConsulterUnitesUseCase;
import com.yowyob.teachingeducation.catalogue.application.port.in.ConsulterUnitesUseCase.UniteCatalogue;
import java.util.UUID;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Unités et découpage lus dans le catalogue (M6) par son port d'entrée ; remplace
 * {@code CatalogueUnitesProvisoire} et {@code StructureUnitesProvisoire}. Seules les versions publiées
 * une fois comptent ; un identifiant qui n'est pas un UUID désigne une unité inconnue.
 */
@Component
class UnitesDuCatalogue implements CatalogueUnitesPort, StructureUnitesPort {

    private final ConsulterUnitesUseCase catalogue;

    UnitesDuCatalogue(ConsulterUnitesUseCase catalogue) {
        this.catalogue = catalogue;
    }

    @Override
    public Mono<UniteRef> trouverUnite(String uniteId) {
        return uuid(uniteId).flatMap(catalogue::trouverUnite)
                .map(u -> new UniteRef(u.uniteId().toString(), u.coursId().toString(), u.institutionId(), u.apercu(),
                        u.auteurId()));
    }

    @Override
    public Mono<StructureUnite> unite(String uniteId) {
        return uuid(uniteId).flatMap(catalogue::trouverUnite).map(UnitesDuCatalogue::structure);
    }

    @Override
    public Flux<StructureUnite> unitesDuCours(String coursId) {
        return uuid(coursId).flatMapMany(catalogue::unitesDuCours).map(UnitesDuCatalogue::structure);
    }

    /** Un lien, un fichier ou une unité sans taille déclarée compte pour un élément. */
    private static StructureUnite structure(UniteCatalogue u) {
        int elements = u.nombreElements() == null || u.nombreElements() < 1 ? 1 : u.nombreElements();
        return new StructureUnite(u.uniteId().toString(), u.coursId().toString(), elements, u.obligatoire(),
                u.telechargeable());
    }

    private static Mono<UUID> uuid(String valeur) {
        try {
            return valeur == null ? Mono.empty() : Mono.just(UUID.fromString(valeur));
        } catch (IllegalArgumentException e) {
            return Mono.empty();
        }
    }
}
