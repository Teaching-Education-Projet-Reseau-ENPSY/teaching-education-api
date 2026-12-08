package com.yowyob.teachingeducation.shared.web;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/**
 * Pagination commune : paramètres {@code page} (à partir de 0) et {@code taille} (1 à
 * {@link #TAILLE_MAX}, {@link #TAILLE_DEFAUT} par défaut). Une liste n'est jamais renvoyée sans
 * borne.
 *
 * <pre>
 *   &#64;GetMapping
 *   public Mono&lt;PageReponse&lt;MemoReponse&gt;&gt; lister(&#64;RequestParam(required = false) Integer page,
 *                                              &#64;RequestParam(required = false) Integer taille) {
 *       return useCase.lister(PageDemandee.de(page, taille));
 *   }
 * </pre>
 */
public record PageDemandee(int page, int taille) {

    public static final int TAILLE_DEFAUT = 20;
    public static final int TAILLE_MAX = 100;

    public PageDemandee {
        if (page < 0) {
            throw new IllegalArgumentException("Le numéro de page doit être positif ou nul.");
        }
        if (taille < 1 || taille > TAILLE_MAX) {
            throw new IllegalArgumentException("La taille de page doit être comprise entre 1 et " + TAILLE_MAX + ".");
        }
    }

    public static PageDemandee de(Integer page, Integer taille) {
        return new PageDemandee(page == null ? 0 : page, taille == null ? TAILLE_DEFAUT : taille);
    }

    public long decalage() {
        return (long) page * taille;
    }

    public Pageable versSpring(Sort tri) {
        return PageRequest.of(page, taille, tri);
    }
}
