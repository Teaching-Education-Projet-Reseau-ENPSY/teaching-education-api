package com.yowyob.teachingeducation.vente.adapter.out.kernel;

import com.yowyob.teachingeducation.kernel.KernelAppel;
import com.yowyob.teachingeducation.vente.VenteProperties;
import com.yowyob.teachingeducation.vente.application.service.VenteDesactivee;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

/**
 * Appels au Kernel au nom du COMPTE DE SERVICE de Teaching/Education (libérer, rembourser, geler,
 * relire un séquestre, lire le portefeuille d'une organisation).
 *
 * <p>Les jetons du Kernel expirent : le compte de service échange ses identifiants
 * ({@code VENTE_COMPTE_SERVICE_*}) contre un jeton ({@code grant_type=client_credentials}), le garde
 * et le renouvelle une minute avant son expiration. La forme exacte de cet échange est à confirmer
 * avec Yowyob (question 1 de docs/kernel/sequestre.md). {@code VENTE_JETON_COMPTE_SERVICE} (jeton fixe)
 * ne sert qu'au dépannage en développement. Sans l'un ni l'autre : {@link VenteDesactivee}.
 */
@Component
@ConditionalOnProperty(prefix = "teaching.vente", name = "mode-paiement", havingValue = "KERNEL")
class CompteServiceKernel {

    private static final Logger JOURNAL = LoggerFactory.getLogger(CompteServiceKernel.class);
    static final Duration MARGE = Duration.ofMinutes(1);
    static final Duration DUREE_PAR_DEFAUT = Duration.ofMinutes(5);

    private final VenteProperties proprietes;
    private final WebClient web;
    private final Clock horloge;
    private Jeton actuel;
    private Mono<Jeton> enCours;

    CompteServiceKernel(VenteProperties proprietes) {
        this(proprietes, WebClient.create(), Clock.systemUTC());
    }

    CompteServiceKernel(VenteProperties proprietes, WebClient web, Clock horloge) {
        this.proprietes = proprietes;
        this.web = web;
        this.horloge = horloge;
        if (!proprietes.venteActive()) {
            JOURNAL.warn("Module vente DÉSACTIVÉ en mode KERNEL : {}. Aucun séquestre ne sera créé.",
                    proprietes.raisonInactivite());
        } else if (!proprietes.compteService().configure()) {
            JOURNAL.warn("Module vente : jeton fixe du compte de service (dépannage). Il expirera.");
        }
    }

    /** L'appel au nom du compte de service, avec un jeton valide. */
    Mono<KernelAppel> appel() {
        VenteProperties.CompteService compte = proprietes.compteService();
        if (compte.configure()) {
            return jeton().map(j -> KernelAppel.utilisateur(j.valeur(), null));
        }
        if (proprietes.jetonCompteService() != null) {
            return Mono.just(KernelAppel.utilisateur(proprietes.jetonCompteService(), null));
        }
        return Mono.error(() -> new VenteDesactivee("compte de service absent"));
    }

    /** Un jeton valide, renouvelé avant son expiration ; un seul renouvellement à la fois. */
    private synchronized Mono<Jeton> jeton() {
        Instant maintenant = horloge.instant();
        if (actuel != null && maintenant.plus(MARGE).isBefore(actuel.expireLe())) {
            return Mono.just(actuel);
        }
        if (enCours == null) {
            enCours = obtenir()
                    .doOnNext(this::retenir)
                    .doFinally(s -> oublierRenouvellement())
                    .cache();
        }
        return enCours;
    }

    private synchronized void retenir(Jeton jeton) {
        actuel = jeton;
    }

    private synchronized void oublierRenouvellement() {
        enCours = null;
    }

    @SuppressWarnings("rawtypes")
    private Mono<Jeton> obtenir() {
        VenteProperties.CompteService compte = proprietes.compteService();
        return web.post().uri(compte.urlJeton())
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(BodyInserters.fromFormData("grant_type", "client_credentials")
                        .with("client_id", compte.identifiant())
                        .with("client_secret", compte.secret()))
                .retrieve()
                .bodyToMono(Map.class)
                .timeout(Duration.ofSeconds(10))
                .map(this::lire)
                .onErrorMap(e -> !(e instanceof IllegalStateException),
                        e -> new IllegalStateException("Connexion du compte de service impossible : " + e, e));
    }

    private Jeton lire(Map<?, ?> reponse) {
        Object valeur = reponse.get("access_token");
        if (valeur == null) {
            throw new IllegalStateException("Réponse de connexion du compte de service sans access_token.");
        }
        Duration duree = DUREE_PAR_DEFAUT;
        Object expire = reponse.get("expires_in");
        if (expire != null) {
            try {
                duree = Duration.ofSeconds(Long.parseLong(String.valueOf(expire)));
            } catch (NumberFormatException e) {
                JOURNAL.warn("expires_in illisible ({}), durée par défaut.", expire);
            }
        }
        return new Jeton(String.valueOf(valeur), horloge.instant().plus(duree));
    }

    record Jeton(String valeur, Instant expireLe) {
        @Override
        public String toString() {
            return "Jeton[expireLe=" + expireLe + "]";
        }
    }
}
