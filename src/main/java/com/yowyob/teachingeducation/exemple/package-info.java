/**
 * MODULE D'EXEMPLE : mémos internes d'une institution.
 *
 * <p>Ce module ne répond à aucune exigence du cahier des charges. Il montre, sur un cas simple et
 * complet, comment écrire un module : à copier pour démarrer le sien, puis à supprimer avant la
 * recette (dossier, migration {@code db/changelog/exemple/} et sa ligne dans le changelog maître).
 *
 * <p>Couches, de l'extérieur vers l'intérieur :
 * <ul>
 *   <li>{@code adapter.in.web} : contrôleur REST, objets de requête et de réponse ;</li>
 *   <li>{@code application.port.in} : ce que le module offre (cas d'utilisation) ;</li>
 *   <li>{@code application.service} : déroulé des cas d'utilisation, contrôle des droits ;</li>
 *   <li>{@code domain} : règles métier, sans Spring ni base de données ;</li>
 *   <li>{@code application.port.out} : ce dont le module a besoin (persistance, Kernel…) ;</li>
 *   <li>{@code adapter.out.persistence} : implémentation R2DBC de ce besoin.</li>
 * </ul>
 */
package com.yowyob.teachingeducation.exemple;
