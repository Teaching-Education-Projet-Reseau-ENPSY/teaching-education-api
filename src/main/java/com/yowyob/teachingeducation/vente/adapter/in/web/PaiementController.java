package com.yowyob.teachingeducation.vente.adapter.in.web;

import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import com.yowyob.teachingeducation.vente.application.port.in.PayerUseCase;
import com.yowyob.teachingeducation.vente.application.port.in.PayerUseCase.PayerCommande;
import com.yowyob.teachingeducation.vente.application.port.in.PayerUseCase.SuiviPaiement;
import com.yowyob.teachingeducation.vente.domain.Operateur;
import com.yowyob.teachingeducation.vente.domain.Paiement;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

/** CU10 : paiement Mobile Money d'une commande et suivi de son état. */
@RestController
@RequestMapping("/api/vente")
@Tag(name = "Vente - paiements", description = "Paiement Mobile Money MTN et Orange (CU10)")
public class PaiementController {

    private final PayerUseCase paiements;

    public PaiementController(PayerUseCase paiements) {
        this.paiements = paiements;
    }

    @PostMapping("/commandes/{commandeId}/paiements")
    @Operation(summary = "Payer une commande : 201 à la création, 200 si un paiement est déjà en cours")
    public Mono<ResponseEntity<PaiementReponse>> payer(@PathVariable UUID commandeId,
            @Valid @RequestBody PayerRequete requete) {
        return paiements.payer(commandeId, new PayerCommande(requete.operateur(), requete.numero()))
                .map(d -> ResponseEntity.status(d.cree() ? HttpStatus.CREATED : HttpStatus.OK)
                        .body(PaiementReponse.de(d.paiement(), null)));
    }

    @GetMapping("/paiements/{paiementId}")
    @Operation(summary = "État d'un paiement et de sa commande")
    public Mono<PaiementReponse> consulter(@PathVariable UUID paiementId) {
        return paiements.consulter(paiementId).map(PaiementReponse::de);
    }

    @PostMapping("/paiements/{paiementId}/verification")
    @Operation(summary = "Au retour de l'apprenant : interroger le prestataire et appliquer le résultat")
    public Mono<PaiementReponse> verifier(@PathVariable UUID paiementId) {
        return paiements.verifier(paiementId).map(PaiementReponse::de);
    }

    @GetMapping("/admin/paiements-en-anomalie")
    @Operation(summary = "Paiements en anomalie, à examiner (administrateur de la plateforme)")
    public Mono<PageReponse<PaiementReponse>> anomalies(@RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer taille) {
        return paiements.paiementsEnAnomalie(PageDemandee.de(page, taille))
                .map(p -> p.map(x -> PaiementReponse.de(x, null)));
    }

    public record PayerRequete(@NotNull(message = "Choisissez MTN ou ORANGE.") Operateur operateur,
            @NotBlank(message = "Le numéro Mobile Money est obligatoire.") @Size(max = 20) String numero) {
    }

    /** @param etatCommande état de la commande, ou nul quand il n'est pas relu */
    public record PaiementReponse(UUID id, UUID commandeId, String etat, String operateur, String numeroMasque,
            long montant, String devise, Instant creeLe, Instant confirmeLe, String etatCommande) {

        static PaiementReponse de(SuiviPaiement s) {
            return de(s.paiement(), s.commande() == null ? null : s.commande().etat().name());
        }

        static PaiementReponse de(Paiement p, String etatCommande) {
            return new PaiementReponse(p.id(), p.commandeId(), p.etat().name(), p.operateur().name(), masquer(p.numero()),
                    p.montant(), p.devise(), p.creeLe(), p.confirmeLe(), etatCommande);
        }

        /** Le numéro n'est jamais renvoyé en clair : 6•••••456. */
        static String masquer(String numero) {
            if (numero == null || numero.length() < 4) {
                return null;
            }
            return numero.charAt(0) + "•".repeat(numero.length() - 4) + numero.substring(numero.length() - 3);
        }
    }
}
