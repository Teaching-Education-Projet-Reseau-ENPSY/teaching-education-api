package com.yowyob.teachingeducation.comptes.adapter.in.web;

import com.yowyob.teachingeducation.comptes.application.port.in.GererDonneesPersonnellesUseCase;
import com.yowyob.teachingeducation.comptes.application.port.in.GererDonneesPersonnellesUseCase.ConsentirCommande;
import com.yowyob.teachingeducation.comptes.application.port.in.GererDonneesPersonnellesUseCase.MonCompte;
import com.yowyob.teachingeducation.comptes.application.port.in.GererDonneesPersonnellesUseCase.SupprimerCommande;
import com.yowyob.teachingeducation.comptes.domain.Consentement;
import com.yowyob.teachingeducation.comptes.domain.DocumentConsentement;
import com.yowyob.teachingeducation.comptes.domain.PolitiqueConfidentialite;
import com.yowyob.teachingeducation.comptes.domain.SuppressionCompte;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

/**
 * Contrat docs/contrats/comptes.yaml. Toutes les routes exigent un jeton et agissent sur
 * l'utilisateur connecté ; aucune ne prend d'identifiant d'utilisateur ni d'X-Institution-Id.
 */
@RestController
@RequestMapping("/api/comptes/moi")
@Tag(name = "Comptes", description = "Données personnelles des comptes publics (CU02)")
public class CompteController {

    private final GererDonneesPersonnellesUseCase donnees;

    public CompteController(GererDonneesPersonnellesUseCase donnees) {
        this.donnees = donnees;
    }

    @GetMapping
    @Operation(summary = "Mes données et l'état de mes consentements (CU02, étape 2)")
    public Mono<CompteReponse> consulter() {
        return donnees.consulter().map(CompteReponse::de);
    }

    @PostMapping("/consentements")
    @Operation(summary = "Accepter la politique de confidentialité en vigueur (201, ou 200 si déjà acceptée)")
    public Mono<ResponseEntity<ConsentementReponse>> consentir(@Valid @RequestBody ConsentirRequete requete) {
        return donnees.consentir(new ConsentirCommande(requete.document(), requete.version()))
                .map(r -> ResponseEntity.status(r.cree() ? HttpStatus.CREATED : HttpStatus.OK)
                        .body(ConsentementReponse.de(r.consentement())));
    }

    @GetMapping("/consentements")
    @Operation(summary = "Historique de mes consentements (plus récents d'abord)")
    public Mono<PageReponse<ConsentementReponse>> consentements(@RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer taille) {
        return donnees.consentements(PageDemandee.de(page, taille)).map(p -> p.map(ConsentementReponse::de));
    }

    @PostMapping("/suppression")
    @Operation(summary = "Supprimer mon compte (200 si effectuée, 202 si différée par un versement en cours)")
    public Mono<ResponseEntity<SuppressionReponse>> supprimer(@RequestBody SupprimerCompteRequete requete) {
        return donnees.supprimer(new SupprimerCommande(requete.confirmation()))
                .map(s -> ResponseEntity.status(s.estEffectuee() ? HttpStatus.OK : HttpStatus.ACCEPTED)
                        .body(SuppressionReponse.de(s)));
    }

    @GetMapping("/suppression")
    @Operation(summary = "État de ma demande de suppression différée")
    public Mono<SuppressionReponse> suppression() {
        return donnees.suppression().map(SuppressionReponse::de);
    }

    /** Chaîne libre : une valeur autre que SUPPRIMER donne 400 CONFIRMATION_INVALIDE (contrat). */
    public record SupprimerCompteRequete(String confirmation) {
    }

    public record ConsentirRequete(
            @NotNull(message = "Le document est obligatoire.") DocumentConsentement document,
            @NotBlank(message = "La version est obligatoire.") @Size(max = Consentement.VERSION_MAX) String version) {
    }

    public record PolitiqueReponse(String version, LocalDate enVigueurDepuis) {
        static PolitiqueReponse de(PolitiqueConfidentialite p) {
            return new PolitiqueReponse(p.version(), p.enVigueurDepuis());
        }
    }

    public record ConsentementReponse(UUID id, DocumentConsentement document, String version, Instant accepteLe) {
        static ConsentementReponse de(Consentement c) {
            return c == null ? null : new ConsentementReponse(c.id(), c.document(), c.version(), c.accepteLe());
        }
    }

    /** Schéma SuppressionReponse du contrat. */
    public record SuppressionReponse(String etat, String motif, Instant demandeeLe, Instant effectueeLe) {
        static SuppressionReponse de(SuppressionCompte s) {
            return s == null ? null : new SuppressionReponse(s.etat().name(),
                    s.motif() == null ? null : s.motif().name(), s.demandeeLe(), s.effectueeLe());
        }
    }

    public record CompteReponse(String id, String email, String nomUtilisateur, boolean consentementRequis,
            PolitiqueReponse politiqueEnVigueur, ConsentementReponse dernierConsentement, SuppressionReponse suppression) {
        static CompteReponse de(MonCompte c) {
            return new CompteReponse(c.id(), c.email(), c.nomUtilisateur(), c.consentementRequis(),
                    PolitiqueReponse.de(c.politiqueEnVigueur()), ConsentementReponse.de(c.dernierConsentement()),
                    SuppressionReponse.de(c.suppression()));
        }
    }
}
