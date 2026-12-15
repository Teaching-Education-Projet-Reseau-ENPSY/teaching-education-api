package com.yowyob.teachingeducation.vente.adapter.in.web;

import com.yowyob.teachingeducation.vente.application.port.in.GererOffreUseCase;
import com.yowyob.teachingeducation.vente.application.port.in.GererOffreUseCase.FixerOffreCommande;
import com.yowyob.teachingeducation.vente.application.port.in.GererOffreUseCase.OffrePublique;
import com.yowyob.teachingeducation.vente.domain.ModeVente;
import com.yowyob.teachingeducation.vente.domain.OffreVendeur;
import com.yowyob.teachingeducation.vente.domain.UniteTarifee;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

/** CU35 : prix d'un cours. Lecture publique (fiche du cours), modification par le seul vendeur. */
@RestController
@Tag(name = "Vente - offres", description = "Prix des unités et du cours complet (RF-VTE-01)")
public class OffreController {

    private final GererOffreUseCase offres;

    public OffreController(GererOffreUseCase offres) {
        this.offres = offres;
    }

    @GetMapping("/api/public/vente/cours/{coursId}/offre")
    @Operation(summary = "Offre en vigueur d'un cours (public)")
    public Mono<OffreReponse> consulter(@PathVariable UUID coursId) {
        return offres.consulter(coursId).map(OffreReponse::de);
    }

    @PutMapping("/api/vente/cours/{coursId}/offre")
    @Operation(summary = "Fixer les prix de son cours (vendeur) : crée une nouvelle version de l'offre")
    public Mono<OffreReponse> fixer(@PathVariable UUID coursId, @Valid @RequestBody FixerOffreRequete requete) {
        return offres.fixer(coursId, requete.commande())
                .flatMap(offre -> offres.consulter(coursId))
                .map(OffreReponse::de);
    }

    public record PrixUniteRequete(@NotNull(message = "L'unité est obligatoire.") UUID uniteId,
            @NotNull(message = "Le prix est obligatoire.") @PositiveOrZero(message = "Un prix est positif ou nul.")
            @Max(value = UniteTarifee.PRIX_MAX, message = "Un prix ne dépasse pas 1 000 000 000 FCFA.") Long prixBase) {
    }

    /**
     * @param modeVente facultatif : MIXTE par défaut
     * @param apercus   unités consultables gratuitement en aperçu public, facultatif
     */
    public record FixerOffreRequete(
            @NotNull(message = "Le prix du cours complet est obligatoire.")
            @PositiveOrZero(message = "Un prix est positif ou nul.")
            @Max(value = UniteTarifee.PRIX_MAX, message = "Un prix ne dépasse pas 1 000 000 000 FCFA.") Long prixComplet,
            @NotEmpty(message = "Fixez le prix de chaque unité.") @Size(max = 500) List<@Valid PrixUniteRequete> unites,
            ModeVente modeVente,
            @Size(max = 500) Set<UUID> apercus) {

        FixerOffreCommande commande() {
            return new FixerOffreCommande(prixComplet,
                    unites.stream().map(u -> new UniteTarifee(u.uniteId(), u.prixBase())).toList(),
                    modeVente == null ? ModeVente.MIXTE : modeVente, apercus == null ? Set.of() : apercus);
        }
    }

    public record PrixUniteReponse(UUID uniteId, long prixBase) {
    }

    /**
     * @param enVente faux si le cours est retiré ou si une unité publiée n'a pas encore de prix
     * @param version version de l'offre, nulle si aucun prix n'est fixé
     */
    public record OffreReponse(UUID coursId, String vendeurId, boolean enVente, Integer version, Long prixComplet,
            Long sommePrixBase, List<PrixUniteReponse> unites, String modeVente, Set<UUID> apercus, Instant majLe) {

        static OffreReponse de(OffrePublique o) {
            OffreVendeur offre = o.offre();
            if (offre == null) {
                return new OffreReponse(o.cours().coursId(), o.cours().vendeurId(), false, null, null, null, List.of(),
                        null, Set.of(), null);
            }
            return new OffreReponse(o.cours().coursId(), o.cours().vendeurId(), o.enVente(), offre.version(),
                    offre.prixComplet(), offre.offre().sommePrixBase(),
                    offre.unites().stream().map(u -> new PrixUniteReponse(u.uniteId(), u.prixBase())).toList(),
                    offre.modeVente().name(), offre.apercus(), offre.majLe());
        }
    }
}
