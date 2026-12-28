package com.yowyob.teachingeducation.catalogue.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Attestation de suivi ou certificat de réussite délivré (classe « Document » du cahier). Tout ce
 * qui figure sur le PDF est figé à l'émission, y compris l'état de l'émetteur (TE-14-07) : le PDF se
 * régénère donc à l'identique, et son empreinte SHA-256 ({@code empreinte}) sert au contrôle
 * d'intégrité (RF-CRT-02, D13 : pas de signature qualifiée). {@code gabarit} : version de la mise en
 * page du PDF ({@link DocumentPdf}), figée elle aussi.
 *
 * <p>{@code titulaireNom} est déclaré par l'institution qui délivre : la plateforme ne contrôle que
 * l'identifiant du compte du titulaire ({@code titulaireId}).
 */
public record DocumentCertification(UUID id, String code, TypeDocument type, UUID coursId, int numero,
        String formationTitre, UUID institutionId, String titulaireId, String titulaireNom, BigDecimal moyenne,
        BigDecimal seuil, EtatEmetteur etatEmetteur, Instant emisLe, String emisPar, EtatDocument etat,
        Instant revoqueLe, String revoquePar, String motifRevocation, String empreinte, long revision, int gabarit) {

    public static final int NOM_MAX = 150;
    public static final int MOTIF_MAX = 1000;

    public DocumentCertification {
        if (id == null || code == null || type == null || coursId == null || institutionId == null
                || titulaireId == null || emisLe == null || emisPar == null || etat == null || etatEmetteur == null) {
            throw new IllegalArgumentException("Champs obligatoires du document manquants.");
        }
        titulaireNom = titulaireNom == null ? "" : titulaireNom.strip().replaceAll("\\s+", " ");
        if (titulaireNom.isEmpty() || titulaireNom.length() > NOM_MAX) {
            throw new ViolationRegle("NOM_TITULAIRE_INVALIDE",
                    "Le nom du titulaire est obligatoire (" + NOM_MAX + " caractères au plus).");
        }
    }

    /** Document à émettre, sans empreinte : {@link #avecEmpreinte} la pose une fois le PDF produit. */
    public static DocumentCertification nouveau(TypeDocument type, RegleCertification regle, String formationTitre,
            String titulaireId, String titulaireNom, BigDecimal moyenne, EtatEmetteur etatEmetteur, String emisPar,
            Instant maintenant) {
        return new DocumentCertification(UUID.randomUUID(), CodeDocument.nouveau(), type, regle.coursId(),
                regle.numero(), formationTitre, regle.institutionId(), titulaireId, titulaireNom,
                type == TypeDocument.CERTIFICAT_REUSSITE ? moyenne : null,
                type == TypeDocument.CERTIFICAT_REUSSITE ? regle.seuil() : null, etatEmetteur,
                maintenant.truncatedTo(java.time.temporal.ChronoUnit.MICROS), emisPar, EtatDocument.VALIDE, null, null,
                null, "", 0L, DocumentPdf.GABARIT_ACTUEL);
    }

    public DocumentCertification avecEmpreinte(String valeur) {
        return new DocumentCertification(id, code, type, coursId, numero, formationTitre, institutionId, titulaireId,
                titulaireNom, moyenne, seuil, etatEmetteur, emisLe, emisPar, etat, revoqueLe, revoquePar,
                motifRevocation, valeur, revision, gabarit);
    }

    public boolean estValide() {
        return etat == EtatDocument.VALIDE;
    }

    /** CU43 : motif obligatoire, une seule fois. */
    public DocumentCertification revoquer(String motif, String par, Instant maintenant) {
        if (motif == null || motif.isBlank()) {
            throw new ViolationRegle("MOTIF_OBLIGATOIRE", "Une révocation porte un motif.");
        }
        if (motif.strip().length() > MOTIF_MAX) {
            throw new ViolationRegle("MOTIF_OBLIGATOIRE", "Le motif fait au plus " + MOTIF_MAX + " caractères.");
        }
        if (!estValide()) {
            throw new ViolationRegle("DOCUMENT_DEJA_REVOQUE", "Ce document est déjà révoqué.");
        }
        return new DocumentCertification(id, code, type, coursId, numero, formationTitre, institutionId, titulaireId,
                titulaireNom, moyenne, seuil, etatEmetteur, emisLe, emisPar, EtatDocument.REVOQUE, maintenant, par,
                motif.strip(), empreinte, revision, gabarit);
    }
}
