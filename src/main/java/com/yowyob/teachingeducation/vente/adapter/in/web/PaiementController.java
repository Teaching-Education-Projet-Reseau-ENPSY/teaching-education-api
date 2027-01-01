package com.yowyob.teachingeducation.vente.adapter.in.web;

import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import com.yowyob.teachingeducation.vente.application.port.in.PayerUseCase;
import com.yowyob.teachingeducation.vente.application.port.in.PayerUseCase.CodeDemande;
import com.yowyob.teachingeducation.vente.application.port.in.PayerUseCase.PayerCommande;
import com.yowyob.teachingeducation.vente.application.port.in.PayerUseCase.SuiviPaiement;
import com.yowyob.teachingeducation.vente.domain.EtatPaiement;
import com.yowyob.teachingeducation.vente.domain.Paiement;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

/**
 * Paiement d'une commande par le séquestre du Kernel, depuis le portefeuille Yowyob de l'acheteur
 * (CU10 ; docs/kernel/sequestre.md). Deux appels : demande du code, puis paiement avec le code.
 */
@RestController
@RequestMapping("/api/vente")
@Tag(name = "Vente - paiements", description = "Paiement par séquestre depuis le portefeuille Yowyob (CU10)")
public class PaiementController {

    private final PayerUseCase paiements;

    public PaiementController(PayerUseCase paiements) {
        this.paiements = paiements;
    }

    @PostMapping("/commandes/{commandeId}/paiement/code")
    @Operation(summary = "Étape 1 : préparer le paiement et faire envoyer le code de confirmation à l'acheteur")
    public Mono<CodeReponse> demanderCode(@PathVariable UUID commandeId) {
        return paiements.demanderCode(commandeId).map(CodeReponse::de);
    }

    @PostMapping("/commandes/{commandeId}/paiement")
    @Operation(summary = "Étape 2 : payer avec le code reçu (une seule tentative à la fois, jamais rejouée)")
    public Mono<PaiementReponse> payer(@PathVariable UUID commandeId, @Valid @RequestBody PayerRequete requete) {
        return paiements.payer(commandeId, new PayerCommande(requete.challengeToken(), requete.code()))
                .map(PaiementReponse::de);
    }

    @GetMapping("/commandes/{commandeId}/paiement")
    @Operation(summary = "Paiement d'une commande et son état")
    public Mono<PaiementReponse> paiementDeCommande(@PathVariable UUID commandeId) {
        return paiements.paiementDeCommande(commandeId).map(PaiementReponse::de);
    }

    @GetMapping("/paiements/{paiementId}")
    @Operation(summary = "État d'un paiement et de sa commande")
    public Mono<PaiementReponse> consulter(@PathVariable UUID paiementId) {
        return paiements.consulter(paiementId).map(PaiementReponse::de);
    }

    @GetMapping("/admin/paiements")
    @Operation(summary = "Paiements dans un état donné, par ex. TENU ou LIBERATION bloqués (administrateur)")
    public Mono<PageReponse<PaiementReponse>> parEtat(@RequestParam EtatPaiement etat,
            @RequestParam(required = false) Integer page, @RequestParam(required = false) Integer taille) {
        return paiements.paiementsParEtat(etat, PageDemandee.de(page, taille))
                .map(p -> p.map(x -> PaiementReponse.de(x, null)));
    }

    @PostMapping("/admin/paiements/{paiementId}/rembourser")
    @Operation(summary = "Rembourser un séquestre bloqué, avant libération seulement, motif PANNE (administrateur)")
    public Mono<PaiementReponse> rembourser(@PathVariable UUID paiementId) {
        return paiements.rembourserParAdministrateur(paiementId).map(p -> PaiementReponse.de(p, null));
    }

    public record PayerRequete(
            @NotBlank(message = "Renvoyez le challengeToken reçu à la demande du code.") @Size(max = 500)
            String challengeToken,
            @NotBlank(message = "Saisissez le code reçu de Yowyob.") @Size(max = 20) String code) {
    }

    /**
     * @param challengeToken à renvoyer avec le code à l'étape 2
     * @param apercuCode     indice sur le code, si Yowyob en donne un
     */
    public record CodeReponse(UUID paiementId, UUID commandeId, long montant, long partVendeur, long partPlateforme,
            String devise, String challengeToken, Long expireDansSec, String apercuCode) {

        static CodeReponse de(CodeDemande d) {
            Paiement p = d.paiement();
            return new CodeReponse(p.id(), p.commandeId(), p.montant(), p.parts().partVendeur(),
                    p.parts().partPlateforme(), p.devise(), d.defi().jeton(), d.defi().expireDansSec(),
                    d.defi().apercuCode());
        }
    }

    /**
     * @param etat         état du paiement (PREPARE, EN_COURS, TENU, LIBERATION, LIBERE, REMBOURSEMENT,
     *                     REMBOURSE, ABANDONNE)
     * @param etatCommande état de la commande, ou nul quand il n'est pas relu
     */
    public record PaiementReponse(UUID id, UUID commandeId, String etat, long montant, long partVendeur,
            long partPlateforme, String devise, String sequestreId, String motif, Instant creeLe, Instant tenuLe,
            Instant libereLe, Instant rembourseLe, String etatCommande) {

        static PaiementReponse de(SuiviPaiement s) {
            return de(s.paiement(), s.commande() == null ? null : s.commande().etat().name());
        }

        static PaiementReponse de(Paiement p, String etatCommande) {
            return new PaiementReponse(p.id(), p.commandeId(), p.etat().name(), p.montant(), p.parts().partVendeur(),
                    p.parts().partPlateforme(), p.devise(), p.sequestreId(), p.motif(), p.creeLe(), p.tenuLe(),
                    p.libereLe(), p.rembourseLe(), etatCommande);
        }
    }
}
