package com.yowyob.teachingeducation.shared.web;

import com.yowyob.teachingeducation.kernel.KernelApiException;
import io.r2dbc.postgresql.api.PostgresqlException;
import io.r2dbc.spi.R2dbcDataIntegrityViolationException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.bind.support.WebExchangeBindException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.ServerWebInputException;
import reactor.core.publisher.Mono;

/**
 * Traduction de toutes les exceptions en réponses {@link ErreurApi}.
 *
 * Deux règles : une erreur ATTENDUE est renvoyée avec son statut, son code et un message utile ;
 * une erreur INATTENDUE est journalisée en détail mais renvoyée sans détail interne. Dans tous les
 * cas, l'identifiant de corrélation permet de retrouver la trace côté serveur.
 */
@RestControllerAdvice
public class ApiExceptionHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(ApiExceptionHandler.class);

    /** SQLSTATE de PostgreSQL pour une violation d'unicité. */
    static final String VIOLATION_UNICITE = "23505";

    static final ContrainteUnicite PAR_DEFAUT =
            new ContrainteUnicite("*", "DEJA_EXISTANT", "Cette ressource existe déjà.");

    /** Codes propres déclarés par les modules, par nom de contrainte. */
    private final Map<String, ContrainteUnicite> contraintes;

    public ApiExceptionHandler(ObjectProvider<ContrainteUnicite> contraintes) {
        // Deux déclarations pour la même contrainte : erreur au démarrage plutôt qu'un code au hasard.
        this.contraintes = contraintes.orderedStream()
                .collect(Collectors.toUnmodifiableMap(ContrainteUnicite::contrainte, c -> c));
    }

    private static Mono<ResponseEntity<ErreurApi>> reponse(ServerWebExchange exchange, HttpStatusCode statut,
            String code, String message, Map<String, String> details) {
        String chemin = exchange == null ? null : exchange.getRequest().getPath().value();
        return Mono.just(ResponseEntity.status(statut)
                .body(ErreurApi.de(statut, code, message, details, chemin, CorrelationIdFilter.de(exchange))));
    }

    @ExceptionHandler(ErreurApplication.class)
    public Mono<ResponseEntity<ErreurApi>> attendue(ErreurApplication erreur, ServerWebExchange exchange) {
        return reponse(exchange, erreur.statut(), erreur.code(), erreur.getMessage(), null);
    }

    /** Validation d'un corps @Valid : les champs fautifs sont renvoyés. */
    @ExceptionHandler(WebExchangeBindException.class)
    public Mono<ResponseEntity<ErreurApi>> validation(WebExchangeBindException erreur, ServerWebExchange exchange) {
        Map<String, String> champs = new LinkedHashMap<>();
        erreur.getBindingResult().getFieldErrors()
                .forEach(e -> champs.putIfAbsent(e.getField(), e.getDefaultMessage()));
        return reponse(exchange, HttpStatus.BAD_REQUEST, "REQUETE_INVALIDE", "La requête est invalide.", champs);
    }

    /** Corps illisible, paramètre ou en-tête manquant ou mal typé. */
    @ExceptionHandler(ServerWebInputException.class)
    public Mono<ResponseEntity<ErreurApi>> entree(ServerWebInputException erreur, ServerWebExchange exchange) {
        String message = erreur.getReason() == null ? "Requête invalide." : erreur.getReason();
        return reponse(exchange, HttpStatus.BAD_REQUEST, "REQUETE_INVALIDE", message, null);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public Mono<ResponseEntity<ErreurApi>> argument(IllegalArgumentException erreur, ServerWebExchange exchange) {
        return reponse(exchange, HttpStatus.BAD_REQUEST, "REQUETE_INVALIDE", erreur.getMessage(), null);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public Mono<ResponseEntity<ErreurApi>> refus(AccessDeniedException erreur, ServerWebExchange exchange) {
        return reponse(exchange, HttpStatus.FORBIDDEN, "ACCES_REFUSE", "Vous n'avez pas accès à cette ressource.", null);
    }

    @ExceptionHandler(ResponseStatusException.class)
    public Mono<ResponseEntity<ErreurApi>> statut(ResponseStatusException erreur, ServerWebExchange exchange) {
        String message = erreur.getReason() == null ? "La requête n'a pas pu aboutir." : erreur.getReason();
        return reponse(exchange, erreur.getStatusCode(), "ERREUR_HTTP", message, null);
    }

    /**
     * Violation d'une contrainte d'unicité (doublon inséré par deux requêtes simultanées, ou
     * vérification oubliée) : 409 avec le code déclaré pour la contrainte, sinon DEJA_EXISTANT.
     */
    @ExceptionHandler(DuplicateKeyException.class)
    public Mono<ResponseEntity<ErreurApi>> doublon(DuplicateKeyException erreur, ServerWebExchange exchange) {
        return conflitUnicite(erreur, exchange);
    }

    /**
     * Même cas quand l'exception du pilote n'a pas été traduite par Spring (requête passée hors de
     * {@code DatabaseClient}). Les autres violations d'intégrité restent des erreurs inattendues.
     */
    @ExceptionHandler(R2dbcDataIntegrityViolationException.class)
    public Mono<ResponseEntity<ErreurApi>> integrite(R2dbcDataIntegrityViolationException erreur,
            ServerWebExchange exchange) {
        return VIOLATION_UNICITE.equals(erreur.getSqlState())
                ? conflitUnicite(erreur, exchange)
                : inattendue(erreur, exchange);
    }

    private Mono<ResponseEntity<ErreurApi>> conflitUnicite(Throwable erreur, ServerWebExchange exchange) {
        Optional<String> nom = contrainteViolee(erreur);
        ContrainteUnicite traduction = nom.map(contraintes::get).orElse(PAR_DEFAUT);
        if (traduction == PAR_DEFAUT) {
            LOGGER.info("Violation d'unicité sans code déclaré (contrainte {})", nom.orElse("inconnue"));
        }
        return reponse(exchange, HttpStatus.CONFLICT, traduction.code(), traduction.message(), null);
    }

    /** Nom de la contrainte violée, lu dans le détail de l'erreur PostgreSQL. */
    static Optional<String> contrainteViolee(Throwable erreur) {
        for (Throwable t = erreur; t != null; t = t.getCause() == t ? null : t.getCause()) {
            if (t instanceof PostgresqlException pg) {
                return pg.getErrorDetails().getConstraintName();
            }
        }
        return Optional.empty();
    }

    /**
     * Le Kernel a refusé ou n'a pas répondu. 4xx du Kernel : le statut est conservé (la requête de
     * l'utilisateur est en cause) ; 5xx ou absence de réponse : 502/503/504 (le Kernel est en cause).
     */
    @ExceptionHandler(KernelApiException.class)
    public Mono<ResponseEntity<ErreurApi>> kernel(KernelApiException erreur, ServerWebExchange exchange) {
        LOGGER.warn("Appel Kernel en échec ({}) : {}", erreur.status(), erreur.getMessage());
        int statut = erreur.status();
        HttpStatus traduit = statut == 401 ? HttpStatus.BAD_GATEWAY
                : statut >= 400 && statut < 500 ? HttpStatus.valueOf(statut)
                : statut == 503 || statut == 504 ? HttpStatus.valueOf(statut)
                : HttpStatus.BAD_GATEWAY;
        return reponse(exchange, traduit, "KERNEL_" + statut, "Le service Kernel a refusé ou n'a pas pu traiter la requête.", null);
    }

    /** Filet de sécurité : détail en journal, rien côté client. */
    @ExceptionHandler(Exception.class)
    public Mono<ResponseEntity<ErreurApi>> inattendue(Exception erreur, ServerWebExchange exchange) {
        LOGGER.error("Erreur inattendue", erreur);
        return reponse(exchange, HttpStatus.INTERNAL_SERVER_ERROR, "ERREUR_INTERNE", "Une erreur interne est survenue.", null);
    }
}
