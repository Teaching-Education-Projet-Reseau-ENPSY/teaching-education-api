package com.yowyob.teachingeducation.acces.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Droit d'un utilisateur sur un cours ou une unité (glossaire du cahier des charges).
 * Objet immuable : toute transition renvoie une nouvelle instance.
 *
 * <p>{@code referenceOrigine} identifie ce qui a créé le droit (paiement, inscription, classe,
 * attribution). Avec l'utilisateur et la cible, elle garantit qu'un événement rejoué ne crée
 * jamais un second droit (RNF-03).
 */
public record DroitAcces(
        UUID id,
        String utilisateurId,
        TypeCible cibleType,
        String cibleId,
        UUID institutionId,
        OrigineDroit origine,
        String referenceOrigine,
        EtatDroit etat,
        Instant debut,
        Instant fin,
        String motifRevocation) {

    public DroitAcces {
        Objects.requireNonNull(id, "id");
        exigerTexte(utilisateurId, "utilisateurId");
        Objects.requireNonNull(cibleType, "cibleType");
        exigerTexte(cibleId, "cibleId");
        Objects.requireNonNull(origine, "origine");
        exigerTexte(referenceOrigine, "referenceOrigine");
        Objects.requireNonNull(etat, "etat");
        Objects.requireNonNull(debut, "debut");
        if (fin != null && fin.isBefore(debut)) {
            throw new IllegalArgumentException("La fin du droit précède son début");
        }
        if (etat == EtatDroit.REVOQUE && (motifRevocation == null || motifRevocation.isBlank())) {
            throw new IllegalArgumentException("Un droit révoqué porte un motif");
        }
        if ((origine == OrigineDroit.INSCRIPTION || origine == OrigineDroit.CLASSE) && institutionId == null) {
            throw new IllegalArgumentException("Un droit d'inscription ou de classe appartient à une institution");
        }
        if (origine == OrigineDroit.ACHAT && institutionId != null) {
            throw new IllegalArgumentException("Un achat n'ouvre jamais un contenu campus");
        }
    }

    public static DroitAcces accorder(
            String utilisateurId,
            TypeCible cibleType,
            String cibleId,
            UUID institutionId,
            OrigineDroit origine,
            String referenceOrigine,
            Instant debut,
            Instant fin) {
        return new DroitAcces(UUID.randomUUID(), utilisateurId, cibleType, cibleId, institutionId,
                origine, referenceOrigine, EtatDroit.ACTIF, debut, fin, null);
    }

    /** Révoque définitivement le droit avec un motif. Sans effet s'il est déjà révoqué. */
    public DroitAcces revoquer(String motif) {
        if (etat == EtatDroit.REVOQUE) {
            return this;
        }
        if (motif == null || motif.isBlank()) {
            throw new IllegalArgumentException("Une révocation exige un motif");
        }
        return avec(EtatDroit.REVOQUE, motif);
    }

    /** Gèle un droit actif. Sans effet sur un droit déjà suspendu ou révoqué. */
    public DroitAcces suspendre() {
        return etat == EtatDroit.ACTIF ? avec(EtatDroit.SUSPENDU, null) : this;
    }

    /** Rouvre un droit suspendu. Un droit révoqué ne revient jamais. */
    public DroitAcces reactiver() {
        return etat == EtatDroit.SUSPENDU ? avec(EtatDroit.ACTIF, null) : this;
    }

    private DroitAcces avec(EtatDroit nouvelEtat, String motif) {
        return new DroitAcces(id, utilisateurId, cibleType, cibleId, institutionId,
                origine, referenceOrigine, nouvelEtat, debut, fin, motif);
    }

    /** Un droit est actif à l'instant t s'il n'est pas révoqué et si t est dans sa période. */
    public boolean actifA(Instant t) {
        return etat == EtatDroit.ACTIF
                && !t.isBefore(debut)
                && (fin == null || !t.isAfter(fin));
    }

    /** Vrai pour un droit issu d'un campus (inscription, classe, co-formateur d'un cours campus). */
    public boolean estCampus() {
        return institutionId != null;
    }

    /** Le droit couvre l'unité s'il porte sur elle ou sur son cours. */
    public boolean couvre(UniteRef unite) {
        return (cibleType == TypeCible.UNITE && cibleId.equals(unite.uniteId()))
                || (cibleType == TypeCible.COURS && cibleId.equals(unite.coursId()));
    }

    private static void exigerTexte(String valeur, String nom) {
        if (valeur == null || valeur.isBlank()) {
            throw new IllegalArgumentException(nom + " est obligatoire");
        }
    }
}
