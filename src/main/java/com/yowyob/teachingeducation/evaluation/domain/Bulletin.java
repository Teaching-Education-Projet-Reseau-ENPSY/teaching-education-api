package com.yowyob.teachingeducation.evaluation.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * Relevé ou bulletin PDF versionné d'un étudiant sur un semestre clôturé (RF-EVA-02, CU25).
 */
public record Bulletin(
        UUID id,
        UUID institutionId,
        String etudiantId,
        UUID programmeVersionId,
        UUID semestreId,
        int version,
        StatutBulletin statut,
        UUID remplaceParId,
        UUID calculId,
        String fichierId,
        String empreinteSha256,
        byte[] contenuPdf,
        String generePar,
        Instant genereLe) {

    public Bulletin {
        if (id == null || institutionId == null || etudiantId == null || programmeVersionId == null
                || semestreId == null || statut == null || calculId == null || empreinteSha256 == null
                || contenuPdf == null || generePar == null || genereLe == null) {
            throw new IllegalArgumentException("Les champs obligatoires du bulletin doivent être renseignés.");
        }
        if (version < 1) {
            throw new IllegalArgumentException("La version du bulletin doit être positive.");
        }
    }

    public static Bulletin nouveau(
            UUID institutionId,
            String etudiantId,
            UUID programmeVersionId,
            UUID semestreId,
            int version,
            UUID calculId,
            String fichierId,
            String empreinteSha256,
            byte[] contenuPdf,
            String generePar,
            Instant genereLe) {
        return new Bulletin(UUID.randomUUID(), institutionId, etudiantId, programmeVersionId, semestreId,
                version, StatutBulletin.ACTIF, null, calculId, fichierId, empreinteSha256, contenuPdf,
                generePar, genereLe);
    }

    public Bulletin marquerRemplace(UUID nouveauBulletinId) {
        return new Bulletin(id, institutionId, etudiantId, programmeVersionId, semestreId, version,
                StatutBulletin.REMPLACE, nouveauBulletinId, calculId, fichierId, empreinteSha256,
                contenuPdf, generePar, genereLe);
    }

    public enum StatutBulletin {
        ACTIF,
        REMPLACE
    }
}
