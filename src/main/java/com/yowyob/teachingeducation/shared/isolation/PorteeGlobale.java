package com.yowyob.teachingeducation.shared.isolation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marque une entité persistée qui n'appartient à AUCUNE institution (catalogue public, rôles de la
 * plateforme, paramètres globaux…).
 *
 * <p>Règle d'isolation (RNF-06) : toute classe annotée {@code @Table} doit, soit porter un champ
 * {@code institutionId}, soit être annotée {@code @PorteeGlobale} avec la raison. Le test
 * {@code IsolationDesEntitesTest} fait échouer la compilation continue sinon : on ne peut pas
 * « oublier » l'institution d'une table.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface PorteeGlobale {

    /** Pourquoi cette donnée n'appartient à aucune institution. */
    String raison();
}
