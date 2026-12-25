package com.yowyob.teachingeducation.catalogue.domain;

/**
 * Filtres de « mes cours » et des cours du campus (TE-08-15), tous deux facultatifs.
 *
 * @param etat      état de la DERNIÈRE version du cours
 * @param diffusion mode de diffusion du cours
 */
public record FiltreEdition(EtatVersion etat, ModeDiffusion diffusion) {

    public static FiltreEdition aucun() {
        return new FiltreEdition(null, null);
    }
}
