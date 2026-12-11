package com.yowyob.teachingeducation.vente.adapter.out.kernel;

import com.yowyob.teachingeducation.kernel.KernelAppel;
import com.yowyob.teachingeducation.kernel.PaymentKernelClient;
import com.yowyob.teachingeducation.vente.application.port.out.PrestatairePaiementPort;
import com.yowyob.teachingeducation.vente.domain.EtatPrestataire;
import com.yowyob.teachingeducation.vente.domain.Operateur;
import com.yowyob.teachingeducation.vente.domain.Paiement;
import com.yowyob.teachingeducation.vente.domain.ResultatPrestataire;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * Paiement Mobile Money par le core PAYMENT du Kernel ({@code teaching.vente.mode-paiement=KERNEL}).
 *
 * <ol>
 *   <li>{@code POST /api/payments/checkout-sessions} : session de paiement du montant, avec notre clé
 *       d'idempotence comme référence (K27) ;</li>
 *   <li>{@code POST /api/payments/guest-checkout/{sessionId}/mobile-money} : demande de débit sur le
 *       téléphone de l'apprenant (K28) ;</li>
 *   <li>{@code GET /api/payments/checkout-sessions/{id}} : état, montant, devise et référence, au retour
 *       de l'apprenant puis toutes les 15 minutes (K29).</li>
 * </ol>
 *
 * <p><b>À confirmer avec la sonde du Kernel et le tenant de test</b> (docs/matrice-kernel.md) : les
 * noms exacts des champs. Les lectures acceptent donc plusieurs noms usuels ; les corps envoyés sont
 * regroupés ici, seul endroit à ajuster.
 */
@Component
@ConditionalOnProperty(prefix = "teaching.vente", name = "mode-paiement", havingValue = "KERNEL")
class PaiementKernel implements PrestatairePaiementPort {

    private static final Set<String> CONFIRMES = Set.of("CONFIRMED", "PAID", "SUCCEEDED", "SUCCESS", "SUCCESSFUL",
            "COMPLETED", "SETTLED");
    private static final Set<String> ECHOUES = Set.of("FAILED", "FAILURE", "CANCELLED", "CANCELED", "EXPIRED",
            "REJECTED", "DECLINED");

    private final PaymentKernelClient paiements;

    PaiementKernel(PaymentKernelClient paiements) {
        this.paiements = paiements;
    }

    @Override
    public Mono<String> demanderDebit(Paiement paiement, String libelle) {
        Map<String, Object> session = new LinkedHashMap<>();
        session.put("amount", paiement.montant());
        session.put("currency", paiement.devise());
        session.put("reference", paiement.cleIdempotence());
        session.put("idempotencyKey", paiement.cleIdempotence());
        session.put("description", libelle);
        session.put("metadata", Map.of("commandeId", paiement.commandeId().toString(),
                "paiementId", paiement.id().toString()));
        return paiements.post("/checkout-sessions", session, Map.class, KernelAppel.application())
                .map(reponse -> texte(reponse, "id", "sessionId", "checkoutSessionId"))
                .flatMap(sessionId -> {
                    if (sessionId == null) {
                        return Mono.error(new IllegalStateException("Le core PAYMENT n'a pas renvoyé d'identifiant de session."));
                    }
                    Map<String, Object> debit = new LinkedHashMap<>();
                    debit.put("provider", operateur(paiement.operateur()));
                    debit.put("phoneNumber", "237" + paiement.numero());
                    return paiements.post("/guest-checkout/" + sessionId + "/mobile-money", debit, Map.class,
                                    KernelAppel.application())
                            .thenReturn(sessionId);
                });
    }

    @Override
    public Mono<ResultatPrestataire> consulter(Paiement paiement) {
        return paiements.get("/checkout-sessions/" + paiement.sessionId(), Map.class, KernelAppel.application())
                .map(PaiementKernel::resultat);
    }

    static ResultatPrestataire resultat(Map<?, ?> corps) {
        String statut = texte(corps, "status", "state", "paymentStatus");
        String s = statut == null ? "" : statut.toUpperCase(Locale.ROOT);
        EtatPrestataire etat = CONFIRMES.contains(s) ? EtatPrestataire.CONFIRME
                : ECHOUES.contains(s) ? EtatPrestataire.ECHOUE
                : EtatPrestataire.EN_COURS;
        Long montant = entier(corps, "amount", "totalAmount", "paidAmount");
        String devise = texte(corps, "currency", "currencyCode");
        String reference = texte(corps, "reference", "externalReference", "idempotencyKey", "merchantReference");
        if (reference == null && corps.get("metadata") instanceof Map<?, ?> meta) {
            reference = texte(meta, "reference");
        }
        return new ResultatPrestataire(etat, montant, devise, reference);
    }

    private static String operateur(Operateur operateur) {
        return operateur == Operateur.MTN ? "MTN" : "ORANGE";
    }

    private static String texte(Map<?, ?> corps, String... champs) {
        for (String champ : champs) {
            Object v = corps.get(champ);
            if (v != null && !String.valueOf(v).isBlank()) {
                return String.valueOf(v);
            }
        }
        return null;
    }

    private static Long entier(Map<?, ?> corps, String... champs) {
        String v = texte(corps, champs);
        if (v == null) {
            return null;
        }
        try {
            return new java.math.BigDecimal(v).longValueExact();
        } catch (ArithmeticException | NumberFormatException e) {
            return null;
        }
    }
}
