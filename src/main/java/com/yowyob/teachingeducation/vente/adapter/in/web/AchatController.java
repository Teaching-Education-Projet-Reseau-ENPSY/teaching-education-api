package com.yowyob.teachingeducation.vente.adapter.in.web;

import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import com.yowyob.teachingeducation.vente.application.port.in.AcheterUseCase;
import com.yowyob.teachingeducation.vente.application.port.in.AcheterUseCase.Article;
import com.yowyob.teachingeducation.vente.application.port.in.AcheterUseCase.EtablirDevisCommande;
import com.yowyob.teachingeducation.vente.application.port.in.AcheterUseCase.MaSituation;
import com.yowyob.teachingeducation.vente.domain.Commande;
import com.yowyob.teachingeducation.vente.domain.DevisAchat;
import com.yowyob.teachingeducation.vente.domain.Facture;
import com.yowyob.teachingeducation.vente.domain.LigneCommande;
import com.yowyob.teachingeducation.vente.domain.LigneDevis;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

/** CU28, CU29, CU30 : devis, commandes, factures et avoir de l'apprenant connecté. */
@RestController
@RequestMapping("/api/vente")
@Tag(name = "Vente - achats", description = "Devis dégressif, commandes, factures (RF-VTE-02 à 04)")
public class AchatController {

    private final AcheterUseCase achats;

    public AchatController(AcheterUseCase achats) {
        this.achats = achats;
    }

    @PostMapping("/devis")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Calculer le prix dégressif d'un panier, garanti 15 minutes")
    public Mono<DevisReponse> devis(@Valid @RequestBody DevisRequete requete) {
        return achats.etablirDevis(requete.commande()).map(DevisReponse::de);
    }

    @GetMapping("/devis/{devisId}")
    @Operation(summary = "Consulter un devis")
    public Mono<DevisReponse> consulterDevis(@PathVariable UUID devisId) {
        return achats.consulterDevis(devisId).map(DevisReponse::de);
    }

    @PostMapping("/commandes")
    @Operation(summary = "Valider un devis : 201 à la création, 200 si ce devis a déjà sa commande")
    public Mono<ResponseEntity<CommandeReponse>> commander(@Valid @RequestBody CommandeRequete requete) {
        return achats.passerCommande(requete.devisId())
                .map(p -> ResponseEntity.status(p.creee() ? HttpStatus.CREATED : HttpStatus.OK)
                        .body(CommandeReponse.de(p.commande())));
    }

    @GetMapping("/commandes")
    @Operation(summary = "Mes commandes, les plus récentes d'abord")
    public Mono<PageReponse<CommandeReponse>> mesCommandes(@RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer taille) {
        return achats.mesCommandes(PageDemandee.de(page, taille)).map(p -> p.map(CommandeReponse::de));
    }

    @GetMapping("/commandes/{commandeId}")
    @Operation(summary = "Consulter une commande")
    public Mono<CommandeReponse> commande(@PathVariable UUID commandeId) {
        return achats.consulterCommande(commandeId).map(CommandeReponse::de);
    }

    @GetMapping("/commandes/{commandeId}/facture")
    @Operation(summary = "Facture d'une commande payée")
    public Mono<FactureReponse> facture(@PathVariable UUID commandeId) {
        return achats.facture(commandeId).map(FactureReponse::de);
    }

    @GetMapping("/cours/{coursId}/ma-situation")
    @Operation(summary = "Unités détenues, montant payé et prix du passage au cours complet")
    public Mono<SituationReponse> situation(@PathVariable UUID coursId) {
        return achats.situation(coursId).map(SituationReponse::de);
    }

    @GetMapping("/avoir")
    @Operation(summary = "Solde de mon avoir, déductible de mes prochaines commandes")
    public Mono<AvoirReponse> avoir() {
        return achats.soldeAvoir().map(AvoirReponse::new);
    }

    // ------------------------------------------------------------------ requêtes

    /** @param coursComplet facultatif : absent ou faux pour acheter les unités choisies */
    public record ArticleRequete(@NotNull(message = "Le cours est obligatoire.") UUID coursId,
            @Size(max = 500) Set<UUID> uniteIds, Boolean coursComplet) {
    }

    public record DevisRequete(@NotEmpty(message = "Le panier est vide.") @Size(max = 20) List<@Valid ArticleRequete> articles) {

        EtablirDevisCommande commande() {
            return new EtablirDevisCommande(articles.stream()
                    .map(a -> new Article(a.coursId(), a.uniteIds() == null ? Set.of() : a.uniteIds(),
                            Boolean.TRUE.equals(a.coursComplet())))
                    .toList());
        }
    }

    public record CommandeRequete(@NotNull(message = "Le devis est obligatoire.") UUID devisId) {
    }

    // ------------------------------------------------------------------ réponses

    public record LigneDevisReponse(UUID coursId, String vendeurId, int versionOffre, Set<UUID> uniteIds,
            boolean coursComplet, long prix, long sommePrixBase, long economie, long complement,
            boolean proposerCoursComplet) {

        static LigneDevisReponse de(LigneDevis l) {
            return new LigneDevisReponse(l.coursId(), l.vendeurId(), l.versionOffre(), l.uniteIds(), l.coursComplet(),
                    l.prix(), l.sommePrixBase(), Math.max(0, l.sommePrixBase() - l.prix()), l.complement(),
                    l.proposerCoursComplet());
        }
    }

    public record DevisReponse(UUID id, List<LigneDevisReponse> lignes, long total, String devise, Instant creeLe,
            Instant prixGarantiJusqua) {

        static DevisReponse de(DevisAchat d) {
            return new DevisReponse(d.id(), d.lignes().stream().map(LigneDevisReponse::de).toList(), d.total(), "XAF",
                    d.creeLe(), d.expireLe());
        }
    }

    public record LigneCommandeReponse(UUID coursId, String vendeurId, Set<UUID> uniteIds, boolean coursComplet,
            long montant) {

        static LigneCommandeReponse de(LigneCommande l) {
            return new LigneCommandeReponse(l.coursId(), l.vendeurId(), l.uniteIds(), l.coursComplet(), l.montant());
        }
    }

    public record SousCommandeReponse(String vendeurId, long montant, List<LigneCommandeReponse> lignes) {
    }

    public record CommandeReponse(UUID id, UUID devisId, String etat, long montantTotal, long avoirUtilise,
            long montantAPayer, String devise, List<SousCommandeReponse> sousCommandes, Instant creeLe,
            Instant expireLe, Instant regleLe) {

        static CommandeReponse de(Commande c) {
            List<SousCommandeReponse> sous = c.sousCommandes().stream()
                    .map(s -> new SousCommandeReponse(s.vendeurId(), s.montant(),
                            s.lignes().stream().map(LigneCommandeReponse::de).toList()))
                    .toList();
            return new CommandeReponse(c.id(), c.devisId(), c.etat().name(), c.montantTotal(), c.avoirUtilise(),
                    c.montantAPayer(), "XAF", sous, c.creeLe(), c.expireLe(), c.regleLe());
        }
    }

    public record FactureReponse(UUID id, String numero, UUID commandeId, List<LigneCommandeReponse> lignes,
            long montantTotal, long avoirUtilise, long montantPaye, String devise, String operateur, Instant emiseLe) {

        static FactureReponse de(Facture f) {
            return new FactureReponse(f.id(), f.numero(), f.commandeId(),
                    f.lignes().stream().map(LigneCommandeReponse::de).toList(), f.montantTotal(), f.avoirUtilise(),
                    f.montantPaye(), "XAF", f.operateur().name(), f.emiseLe());
        }
    }

    /** @param complement prix du passage au cours complet ; nul si le cours n'a pas d'offre complète */
    public record SituationReponse(UUID coursId, Set<UUID> unitesDetenues, long dejaPaye, Long complement,
            boolean coursCompletDetenu) {

        static SituationReponse de(MaSituation s) {
            return new SituationReponse(s.situation().coursId(), s.situation().detenues(), s.situation().dejaPaye(),
                    s.complement(), s.coursCompletDetenu());
        }
    }

    public record AvoirReponse(long solde) {
    }
}
