package com.yowyob.teachingeducation.kernel;

import java.time.Duration;
import java.util.concurrent.TimeoutException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Mono;
import reactor.util.retry.Retry;

/**
 * Base commune des clients du Kernel : un client par core, qui ne fait que fixer son préfixe.
 *
 * <p>Garanties offertes à tous les modules :
 * <ul>
 *   <li>X-Client-Id, X-Api-Key, X-Tenant-Id et X-Correlation-Id sont ajoutés automatiquement
 *       ({@link KernelWebClientConfiguration}) ;</li>
 *   <li>avec un {@link KernelAppel} « utilisateur », son jeton et son organisation sont transmis ;</li>
 *   <li>chaque appel est borné à {@link #DELAI_MAX} ;</li>
 *   <li>les requêtes idempotentes (GET, PUT, DELETE) sont retentées {@link #TENTATIVES} fois sur une
 *       erreur passagère (502, 503, 504, coupure réseau, délai dépassé). POST et PATCH ne le sont
 *       jamais : les rejouer pourrait créer un doublon (paiement, organisation…) ;</li>
 *   <li>toute erreur devient une {@link KernelApiException}, avec le statut d'origine.</li>
 * </ul>
 *
 * <p>Chemins : relatif au préfixe du core ({@code "/{id}/approve"}) ou complet, tel qu'il figure
 * dans API_USAGE.md ({@code "/api/employees/invite"}).
 */
public abstract class KernelServiceClient {

    static final Duration DELAI_MAX = Duration.ofSeconds(10);
    static final int TENTATIVES = 2;
    static final Duration PREMIERE_ATTENTE = Duration.ofMillis(200);

    private final WebClient kernelWebClient;
    private final String prefixe;
    private final String cible;

    protected KernelServiceClient(WebClient kernelWebClient, String prefixe) {
        this.kernelWebClient = kernelWebClient;
        this.prefixe = prefixe;
        this.cible = "Kernel " + prefixe;
    }

    // ---------------------------------------------------------------- GET

    public Mono<String> get(String chemin) {
        return get(chemin, String.class, KernelAppel.application());
    }

    public Mono<String> get(String chemin, KernelAppel appel) {
        return get(chemin, String.class, appel);
    }

    public <T> Mono<T> get(String chemin, Class<T> type, KernelAppel appel) {
        return echanger(HttpMethod.GET, chemin, null, type, appel);
    }

    // ---------------------------------------------------------------- POST

    public Mono<String> post(String chemin, Object corps) {
        return post(chemin, corps, String.class, KernelAppel.application());
    }

    public Mono<String> post(String chemin, Object corps, KernelAppel appel) {
        return post(chemin, corps, String.class, appel);
    }

    public <T> Mono<T> post(String chemin, Object corps, Class<T> type, KernelAppel appel) {
        return echanger(HttpMethod.POST, chemin, corps, type, appel);
    }

    // ---------------------------------------------------------------- PUT

    public Mono<String> put(String chemin, Object corps) {
        return put(chemin, corps, String.class, KernelAppel.application());
    }

    public Mono<String> put(String chemin, Object corps, KernelAppel appel) {
        return put(chemin, corps, String.class, appel);
    }

    public <T> Mono<T> put(String chemin, Object corps, Class<T> type, KernelAppel appel) {
        return echanger(HttpMethod.PUT, chemin, corps, type, appel);
    }

    // ---------------------------------------------------------------- PATCH

    public Mono<String> patch(String chemin, Object corps) {
        return patch(chemin, corps, String.class, KernelAppel.application());
    }

    public Mono<String> patch(String chemin, Object corps, KernelAppel appel) {
        return patch(chemin, corps, String.class, appel);
    }

    public <T> Mono<T> patch(String chemin, Object corps, Class<T> type, KernelAppel appel) {
        return echanger(HttpMethod.PATCH, chemin, corps, type, appel);
    }

    // ---------------------------------------------------------------- DELETE

    public Mono<Void> delete(String chemin) {
        return delete(chemin, KernelAppel.application());
    }

    public Mono<Void> delete(String chemin, KernelAppel appel) {
        return echanger(HttpMethod.DELETE, chemin, null, Void.class, appel);
    }

    // ---------------------------------------------------------------- mécanique commune

    private <T> Mono<T> echanger(HttpMethod methode, String chemin, Object corps, Class<T> type,
            KernelAppel appel) {
        String uri = resoudre(chemin);
        KernelAppel pourQui = appel == null ? KernelAppel.application() : appel;
        Mono<T> requete = Mono.defer(() -> {
            WebClient.RequestBodySpec spec = kernelWebClient.method(methode).uri(uri);
            if (pourQui.pourUtilisateur()) {
                spec = spec.header(HttpHeaders.AUTHORIZATION, "Bearer " + pourQui.jetonUtilisateur());
            }
            if (pourQui.organisationId() != null) {
                spec = spec.header("X-Organization-Id", pourQui.organisationId());
            }
            WebClient.RequestHeadersSpec<?> pret = corps == null ? spec : spec.bodyValue(corps);
            return pret.retrieve().bodyToMono(type);
        }).timeout(DELAI_MAX);

        if (estIdempotente(methode)) {
            requete = requete.retryWhen(Retry.backoff(TENTATIVES, PREMIERE_ATTENTE)
                    .filter(KernelServiceClient::estPassagere)
                    .onRetryExhaustedThrow((spec, signal) -> signal.failure()));
        }
        return requete.onErrorMap(erreur -> !(erreur instanceof KernelApiException),
                erreur -> traduire(methode, uri, erreur));
    }

    private KernelApiException traduire(HttpMethod methode, String uri, Throwable erreur) {
        String appel = methode.name() + " " + uri;
        if (erreur instanceof WebClientResponseException reponse) {
            int statut = reponse.getStatusCode().value();
            return new KernelApiException(statut, cible + " a répondu " + statut + " à " + appel, erreur);
        }
        if (erreur instanceof TimeoutException) {
            return new KernelApiException(504, cible + " n'a pas répondu dans les "
                    + DELAI_MAX.toSeconds() + " s (" + appel + ")", erreur);
        }
        if (erreur instanceof WebClientRequestException) {
            return new KernelApiException(503, cible + " est injoignable (" + appel + ")", erreur);
        }
        return new KernelApiException(502, cible + " : échec inattendu (" + appel + ")", erreur);
    }

    static boolean estIdempotente(HttpMethod methode) {
        return methode == HttpMethod.GET || methode == HttpMethod.PUT || methode == HttpMethod.DELETE;
    }

    static boolean estPassagere(Throwable erreur) {
        if (erreur instanceof WebClientResponseException reponse) {
            int statut = reponse.getStatusCode().value();
            return statut == 502 || statut == 503 || statut == 504;
        }
        return erreur instanceof WebClientRequestException || erreur instanceof TimeoutException;
    }

    String resoudre(String chemin) {
        if (chemin == null || chemin.isBlank() || "/".equals(chemin)) {
            return prefixe;
        }
        if (chemin.startsWith("/api/") || chemin.startsWith("/.well-known/") || chemin.startsWith("/oauth2/")) {
            return chemin;
        }
        return prefixe + (chemin.startsWith("/") ? chemin : "/" + chemin);
    }
}
