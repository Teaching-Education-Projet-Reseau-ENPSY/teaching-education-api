package com.yowyob.teachingeducation.catalogue.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Règles de certification d'une version publiée d'un cours, pour UNE institution (CU41, TE-14-01).
 *
 * @param numero             version du cours couverte par la règle
 * @param seuil              moyenne minimale sur 20 (certificat de réussite)
 * @param programmeVersionId version de programme (M5) dont les résultats publiés comptent
 * @param semestreId         facultatif : seuls les résultats de ce semestre comptent
 * @param revision           verrou optimiste ; 0 pour une règle pas encore enregistrée
 */
public record RegleCertification(UUID id, UUID coursId, UUID institutionId, int numero, boolean attestation,
        boolean certificat, BigDecimal seuil, String programmeVersionId, String semestreId, String definiPar,
        Instant definiLe, long revision) {

    public static final BigDecimal NOTE_MAX = BigDecimal.valueOf(20);

    public RegleCertification {
        if (id == null || coursId == null || institutionId == null || definiPar == null || definiLe == null) {
            throw new IllegalArgumentException("Identifiants, auteur et date sont obligatoires.");
        }
        programmeVersionId = vide(programmeVersionId);
        semestreId = vide(semestreId);
        if (!attestation && !certificat) {
            throw new ViolationRegle("REGLE_INVALIDE", "La règle délivre une attestation de suivi, un certificat, ou les deux.");
        }
        if (certificat && (seuil == null || programmeVersionId == null)) {
            throw new ViolationRegle("REGLE_INVALIDE",
                    "Un certificat de réussite exige un seuil et la version de programme dont les résultats comptent.");
        }
        if (seuil != null && (seuil.signum() < 0 || seuil.compareTo(NOTE_MAX) > 0)) {
            throw new ViolationRegle("REGLE_INVALIDE", "Le seuil de réussite est compris entre 0 et 20.");
        }
        if (!certificat) {
            seuil = null;
            programmeVersionId = null;
            semestreId = null;
        }
        if ((programmeVersionId != null && programmeVersionId.length() > 64)
                || (semestreId != null && semestreId.length() > 64)) {
            throw new ViolationRegle("REGLE_INVALIDE", "Identifiant de programme ou de semestre trop long.");
        }
    }

    public boolean couvre(TypeDocument type) {
        return type == TypeDocument.ATTESTATION_SUIVI ? attestation : certificat;
    }

    /** Nouvelles conditions, même identité et même révision (contrôlée à l'enregistrement). */
    public RegleCertification redefinir(boolean attestation, boolean certificat, BigDecimal seuil,
            String programmeVersionId, String semestreId, String par, Instant le) {
        return new RegleCertification(id, coursId, institutionId, numero, attestation, certificat, seuil,
                programmeVersionId, semestreId, par, le, revision);
    }

    private static String vide(String valeur) {
        return valeur == null || valeur.isBlank() ? null : valeur.strip();
    }
}
