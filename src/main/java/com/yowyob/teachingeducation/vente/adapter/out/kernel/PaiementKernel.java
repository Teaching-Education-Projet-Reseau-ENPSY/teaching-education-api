package com.yowyob.teachingeducation.vente.adapter.out.kernel;

import com.yowyob.teachingeducation.kernel.KernelApiException;
import com.yowyob.teachingeducation.kernel.KernelAppel;
import com.yowyob.teachingeducation.kernel.PaymentKernelClient;
import com.yowyob.teachingeducation.vente.VenteProperties;
import com.yowyob.teachingeducation.vente.application.port.out.PrestatairePaiementPort;
import com.yowyob.teachingeducation.vente.domain.DefiPaiement;
import com.yowyob.teachingeducation.vente.domain.Paiement;
import com.yowyob.teachingeducation.vente.domain.Sequestre;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * Séquestre du core PAYMENT du Kernel ({@code teaching.vente.mode-paiement=KERNEL}) :
 * docs/kernel/sequestre.md, matrice K27 à K32. Corps et chemins repris de la spécification OpenAPI du
 * Kernel et de l'usage de TiiBnTick ({@code KernelSettlementAdapter}).
 *
 * <ul>
 *   <li>avec le jeton de l'ACHETEUR : {@code GET /wallets/mine}, {@code POST /escrows/challenge},
 *       {@code POST /escrows} ;</li>
 *   <li>avec le COMPTE DE SERVICE ({@code teaching.vente.jeton-compte-service}) : lecture, libération,
 *       remboursement et gel des séquestres, portefeuille d'une organisation.</li>
 * </ul>
 * Le socle ouvre l'enveloppe {@code {success, data}} et ne rejoue jamais un POST.
 *
 * <p>Les noms d'état d'un séquestre et les {@code errorCode} ne sont pas dans la spécification
 * (question 4 posée à Yowyob) : ils se configurent ({@code VENTE_STATUTS_*}, {@code VENTE_ERREURS_*}).
 * Rien n'est supposé : un état non reconnu donne {@link Sequestre.Statut#INCONNU}, une erreur non
 * reconnue un échec générique. Une création, une libération ou un remboursement acceptés (2xx) valent
 * par eux-mêmes : la réponse n'a pas besoin d'un état reconnu.
 */
@Component
@ConditionalOnProperty(prefix = "teaching.vente", name = "mode-paiement", havingValue = "KERNEL")
class PaiementKernel implements PrestatairePaiementPort {

    private static final Logger JOURNAL = LoggerFactory.getLogger(PaiementKernel.class);
    private static final String ESCROWS = "/escrows";

    private final PaymentKernelClient paiements;
    private final CompteServiceKernel compteService;
    private final VenteProperties proprietes;

    PaiementKernel(PaymentKernelClient paiements, CompteServiceKernel compteService, VenteProperties proprietes) {
        this.paiements = paiements;
        this.compteService = compteService;
        this.proprietes = proprietes;
    }

    // ------------------------------------------------------------------ portefeuilles

    @Override
    public Mono<String> portefeuilleAcheteur(String jetonAcheteur) {
        return lecture(paiements.get("/wallets/mine", Map.class, KernelAppel.utilisateur(jetonAcheteur, null)))
                .flatMap(w -> Mono.justOrEmpty(texte(w, "id", "walletId")));
    }

    @Override
    public Mono<String> portefeuilleOrganisation(String organisationId) {
        return compteService.appel()
                .flatMap(appel -> lecture(paiements.get("/wallets/owner/" + organisationId, Map.class, appel)))
                .flatMap(w -> Mono.justOrEmpty(texte(w, "id", "walletId")));
    }

    // ------------------------------------------------------------------ mise en séquestre (jeton de l'acheteur)

    /**
     * Le {@code codePreview} éventuel n'est JAMAIS transmis : en mode KERNEL, le code n'arrive à
     * l'acheteur que par Yowyob (SMS, application). Il n'existe que pour les tests du Kernel.
     */
    @Override
    public Mono<DefiPaiement> demanderCode(Paiement paiement, String jetonAcheteur) {
        return paiements.post(ESCROWS + "/challenge", corps(paiement, null, null), Map.class,
                        KernelAppel.utilisateur(jetonAcheteur, null))
                .map(r -> new DefiPaiement(texte(r, "challengeToken"), entier(r, "expiresInSeconds"), null))
                .onErrorMap(KernelApiException.class, this::echec);
    }

    /** Jamais rejoué (le socle ne retente aucun POST) : l'appelant relit par {@link #sequestreDe(UUID)}. */
    @Override
    public Mono<Sequestre> creerSequestre(Paiement paiement, String jetonDefi, String code, String jetonAcheteur) {
        return paiements.post(ESCROWS, corps(paiement, jetonDefi, code), Map.class,
                        KernelAppel.utilisateur(jetonAcheteur, null))
                // Création acceptée : l'argent est tenu, quel que soit le nom d'état renvoyé.
                .map(r -> sequestre(r, Sequestre.Statut.TENU))
                .switchIfEmpty(Mono.error(() -> new EchecPrestataire(false, null,
                        "Le Kernel n'a pas décrit le séquestre créé.", null)))
                .onErrorMap(KernelApiException.class, this::echec);
    }

    /** {@code EscrowHoldRequest} : sans code pour la demande de code, avec pour la mise en séquestre. */
    static Map<String, Object> corps(Paiement p, String jetonDefi, String code) {
        Map<String, Object> corps = new LinkedHashMap<>();
        corps.put("subjectType", Paiement.SUJET);
        corps.put("subjectId", p.commandeId().toString());
        corps.put("orderId", p.commandeId().toString());
        corps.put("payerWalletId", p.portefeuilles().acheteur());
        corps.put("currency", Paiement.DEVISE);
        corps.put("shares", List.of(
                Map.of("role", "MERCHANT", "walletId", p.portefeuilles().vendeur(), "amount",
                        p.parts().partVendeur()),
                Map.of("role", "PLATFORM", "walletId", p.portefeuilles().plateforme(), "amount",
                        p.parts().partPlateforme())));
        if (jetonDefi != null) {
            corps.put("challengeToken", jetonDefi);
            corps.put("code", code);
        }
        return corps;
    }

    // ------------------------------------------------------------------ suite (compte de service)

    @Override
    public Mono<Sequestre> sequestreDe(UUID commandeId) {
        return compteService.appel()
                .flatMap(appel -> lecture(paiements.get(ESCROWS + "?subjectType=" + Paiement.SUJET + "&subjectId="
                        + commandeId, Map.class, appel)))
                .map(r -> sequestre(r, null));
    }

    @Override
    public Mono<Sequestre> sequestre(String sequestreId) {
        return compteService.appel()
                .flatMap(appel -> lecture(paiements.get(ESCROWS + "/" + sequestreId, Map.class, appel)))
                .map(r -> sequestre(r, null))
                .switchIfEmpty(Mono.error(() -> new IllegalStateException("Séquestre " + sequestreId + " introuvable.")));
    }

    @Override
    public Mono<Sequestre> liberer(String sequestreId) {
        return action(sequestreId, "/release", Map.of(), Sequestre.Statut.LIBERE);
    }

    @Override
    public Mono<Sequestre> rembourser(String sequestreId, String motif) {
        return action(sequestreId, "/refund", Map.of("reason", motif == null ? "remboursement" : motif),
                Sequestre.Statut.REMBOURSE);
    }

    @Override
    public Mono<Sequestre> geler(String sequestreId, String motif) {
        return action(sequestreId, "/freeze", Map.of("reason", motif == null ? "vente contestée" : motif),
                Sequestre.Statut.GELE);
    }

    /** Action acceptée (2xx) : elle a eu lieu, le séquestre est dans l'état visé. */
    private Mono<Sequestre> action(String sequestreId, String suffixe, Map<String, Object> corps,
            Sequestre.Statut vise) {
        return compteService.appel()
                .flatMap(appel -> paiements.post(ESCROWS + "/" + sequestreId + suffixe, corps, Map.class, appel)
                        .map(r -> sequestre(r, vise))
                        .defaultIfEmpty(new Sequestre(sequestreId, vise, vise.name(), null, null, null)))
                .onErrorMap(KernelApiException.class, this::echec);
    }

    // ------------------------------------------------------------------ traductions

    /** Une lecture introuvable (404) est un résultat vide, pas une erreur. */
    @SuppressWarnings("rawtypes")
    private static Mono<Map> lecture(Mono<Map> appel) {
        return appel.onErrorResume(KernelApiException.class,
                e -> e.status() == 404 ? Mono.empty() : Mono.error(e));
    }

    /**
     * @param force état connu par l'appel lui-même (création, libération acceptées), ou nul pour une
     *              lecture : l'état est alors traduit d'après les noms configurés
     */
    Sequestre sequestre(Map<?, ?> r, Sequestre.Statut force) {
        String brut = texte(r, "status");
        Sequestre.Statut statut = force != null ? force : traduire(brut);
        if (statut == Sequestre.Statut.INCONNU) {
            JOURNAL.warn("Séquestre {} : état « {} » non reconnu (VENTE_STATUTS_*) ; aucune décision, il sera relu.",
                    texte(r, "id", "escrowId"), brut);
        }
        return new Sequestre(texte(r, "id", "escrowId"), statut, brut == null ? "" : brut, entier(r, "amount"),
                part(r, "MERCHANT"), part(r, "PLATFORM"));
    }

    /** Montant de la part d'un rôle dans {@code shares}, ou nul si la réponse ne le donne pas. */
    private static Long part(Map<?, ?> r, String role) {
        if (!(r.get("shares") instanceof List<?> parts)) {
            return null;
        }
        Long total = null;
        for (Object element : parts) {
            if (element instanceof Map<?, ?> p && role.equalsIgnoreCase(String.valueOf(p.get("role")))) {
                Long montant = entier(p, "amount");
                if (montant == null) {
                    return null;
                }
                total = (total == null ? 0 : total) + montant;
            }
        }
        return total;
    }

    Sequestre.Statut traduire(String brut) {
        if (brut == null) {
            return Sequestre.Statut.INCONNU;
        }
        String nom = brut.trim().toUpperCase(Locale.ROOT);
        if (proprietes.statutsTenu().contains(nom)) {
            return Sequestre.Statut.TENU;
        }
        if (proprietes.statutsGele().contains(nom)) {
            return Sequestre.Statut.GELE;
        }
        if (proprietes.statutsLibere().contains(nom)) {
            return Sequestre.Statut.LIBERE;
        }
        if (proprietes.statutsRembourse().contains(nom)) {
            return Sequestre.Statut.REMBOURSE;
        }
        return Sequestre.Statut.INCONNU;
    }

    /**
     * D'après le statut HTTP et l'{@code errorCode}, sans rien supposer d'autre. Un refus (4xx sauf 408,
     * 409 et 429) est CERTAIN : rien n'a été fait. Délai, coupure, 5xx, ou 409 (conflit : un séquestre
     * existe peut-être déjà pour la commande) : incertain, le séquestre sera relu.
     * {@code errorCode} reconnu (configuré) : code refusé ou solde insuffisant ; sinon échec générique.
     */
    EchecPrestataire echec(KernelApiException e) {
        int statut = e.status();
        boolean certain = statut >= 400 && statut < 500 && statut != 408 && statut != 409 && statut != 429;
        String code = e.code() == null ? "" : e.code().trim().toUpperCase(Locale.ROOT);
        String raison = null;
        if (certain) {
            if (proprietes.erreursSoldeInsuffisant().contains(code)) {
                raison = Paiement.SOLDE_INSUFFISANT;
            } else if (proprietes.erreursCodeRefuse().contains(code)) {
                raison = Paiement.CODE_REFUSE;
            } else {
                raison = Paiement.REFUSE;
            }
        }
        JOURNAL.info("Séquestre : le Kernel a répondu {} (errorCode {}) ; certain={}, raison={}.", statut, e.code(),
                certain, raison);
        return new EchecPrestataire(certain, raison, e.getMessage(), e);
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

    private static Long entier(Map<?, ?> corps, String champ) {
        String v = texte(corps, champ);
        if (v == null) {
            return null;
        }
        try {
            return new BigDecimal(v).longValueExact();
        } catch (ArithmeticException | NumberFormatException e) {
            return null;
        }
    }
}
