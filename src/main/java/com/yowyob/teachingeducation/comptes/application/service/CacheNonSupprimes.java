package com.yowyob.teachingeducation.comptes.application.service;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Comptes vérifiés « non supprimés » récemment, pour ne pas interroger la base à chaque requête
 * (CompteSupprimeFilter). Chaque entrée expire après {@code duree} ; le cache est borné :
 * <ul>
 *   <li>une entrée expirée est retirée dès qu'on la relit ;</li>
 *   <li>plein, il retire d'abord toutes les entrées expirées, puis se vide s'il est encore plein.</li>
 * </ul>
 * Le vider ne coûte que des lectures en base : une entrée absente signifie seulement « à vérifier ».
 */
final class CacheNonSupprimes {

    static final int LIMITE = 10_000;

    private final Duration duree;
    private final int limite;
    private final Supplier<Instant> horloge;
    private final Map<String, Instant> jusqua = new ConcurrentHashMap<>();

    CacheNonSupprimes(Duration duree) {
        this(duree, LIMITE, Instant::now);
    }

    CacheNonSupprimes(Duration duree, int limite, Supplier<Instant> horloge) {
        this.duree = duree;
        this.limite = limite;
        this.horloge = horloge;
    }

    /** Vrai si le compte a été vérifié non supprimé il y a moins de {@code duree}. */
    boolean contient(String utilisateurId) {
        Instant fin = jusqua.get(utilisateurId);
        if (fin == null) {
            return false;
        }
        if (horloge.get().isBefore(fin)) {
            return true;
        }
        jusqua.remove(utilisateurId, fin);
        return false;
    }

    void retenir(String utilisateurId) {
        if (jusqua.size() >= limite) {
            purger();
        }
        jusqua.put(utilisateurId, horloge.get().plus(duree));
    }

    void oublier(String utilisateurId) {
        jusqua.remove(utilisateurId);
    }

    int taille() {
        return jusqua.size();
    }

    private void purger() {
        Instant maintenant = horloge.get();
        jusqua.values().removeIf(fin -> !maintenant.isBefore(fin));
        if (jusqua.size() >= limite) {
            jusqua.clear();
        }
    }
}
