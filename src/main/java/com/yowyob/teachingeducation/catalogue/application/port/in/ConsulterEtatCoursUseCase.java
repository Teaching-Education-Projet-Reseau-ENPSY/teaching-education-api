package com.yowyob.teachingeducation.catalogue.application.port.in;

import java.util.UUID;
import reactor.core.publisher.Mono;

/**
 * Pour les autres modules (M4 : cours d'un programme) : à qui appartient un cours et s'il est en
 * ligne. {@link ConsulterUnitesUseCase} sert aussi les cours retirés, pour ceux qui les ont déjà
 * acquis, sans le dire : c'est ce port qu'il faut appeler avant de rattacher un cours.
 *
 * <p>Appel interne, sans contrôle de droits : l'appelant compare {@code institutionId} à son
 * institution avant de montrer quoi que ce soit à l'utilisateur.
 */
public interface ConsulterEtatCoursUseCase {

    /**
     * Vide si le cours n'existe pas ou n'a jamais été publié : un brouillon n'est connu de personne
     * d'autre que son auteur et ses relecteurs.
     */
    Mono<EtatCours> etatDuCours(UUID coursId);

    /**
     * PUBLIE : une version est en ligne, même si une suivante est en préparation. RETIRE : aucune
     * version n'est en ligne, jusqu'à la publication d'une version corrigée.
     */
    enum Etat { PUBLIE, RETIRE }

    /**
     * @param institutionId nul pour un cours public
     * @param numero        version en ligne, ou dernière version publiée si le cours est retiré
     */
    record EtatCours(UUID coursId, UUID institutionId, Etat etat, int numero) {

        public boolean publie() {
            return etat == Etat.PUBLIE;
        }
    }
}
