package com.yowyob.teachingeducation.catalogue.adapter.out.persistence;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.r2dbc.core.DatabaseClient;

/** Paramètres nommés d'une requête SQL, valeurs nulles comprises (liées avec leur type). */
final class Parametres {

    private final Map<String, Object> valeurs = new LinkedHashMap<>();
    private final Map<String, Class<?>> nuls = new LinkedHashMap<>();

    static Parametres de() {
        return new Parametres();
    }

    Parametres avec(String nom, Object valeur, Class<?> type) {
        if (valeur == null) {
            nuls.put(nom, type);
        } else {
            valeurs.put(nom, valeur);
        }
        return this;
    }

    Parametres avec(String nom, Object valeur) {
        return avec(nom, valeur, valeur == null ? String.class : valeur.getClass());
    }

    DatabaseClient.GenericExecuteSpec lier(DatabaseClient.GenericExecuteSpec requete) {
        DatabaseClient.GenericExecuteSpec r = requete;
        for (Map.Entry<String, Object> e : valeurs.entrySet()) {
            r = r.bind(e.getKey(), e.getValue());
        }
        for (Map.Entry<String, Class<?>> e : nuls.entrySet()) {
            r = r.bindNull(e.getKey(), e.getValue());
        }
        return r;
    }
}
