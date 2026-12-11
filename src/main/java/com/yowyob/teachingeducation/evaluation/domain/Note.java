package com.yowyob.teachingeducation.evaluation.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Note d'un étudiant pour une évaluation. Une note publiée ne s'efface jamais : toute correction
 * exige un motif et produit une nouvelle version liée à la précédente (RF-EVA-02, CU22).
 */
public record Note(
        UUID id,
        UUID institutionId,
        UUID evaluationId,
        String etudiantId,
        BigDecimal valeurBrute,
        StatutPresence statutPresence,
        StatutNote statut,
        int versionCourante,
        String motifDerniereCorrection,
        String auteurId,
        Instant creeLe,
        Instant publieLe,
        Instant modifieLe) {

    public Note {
        if (id == null || institutionId == null || evaluationId == null || etudiantId == null
                || statutPresence == null || statut == null || auteurId == null
                || creeLe == null || modifieLe == null) {
            throw new IllegalArgumentException("Les champs obligatoires de la note doivent être renseignés.");
        }
        if (versionCourante < 1) {
            throw new IllegalArgumentException("La version de la note doit être positive.");
        }
        if (statutPresence == StatutPresence.PRESENT && valeurBrute == null) {
            throw new IllegalArgumentException("Une note de présence doit avoir une valeur numérique.");
        }
        if (statutPresence != StatutPresence.PRESENT && valeurBrute != null) {
            throw new IllegalArgumentException("Une absence ne doit pas porter de valeur numérique saisie.");
        }
        if (valeurBrute != null && valeurBrute.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Une note ne peut pas être négative.");
        }
    }

    public static Note brouillon(UUID institutionId, Evaluation evaluation, String etudiantId,
            BigDecimal valeurBrute, StatutPresence statutPresence, String auteurId, Instant maintenant) {
        validerBorne(valeurBrute, statutPresence, evaluation.bareme());
        return new Note(UUID.randomUUID(), institutionId, evaluation.id(), etudiantId, valeurBrute,
                statutPresence, StatutNote.BROUILLON, 1, null, auteurId, maintenant, null, maintenant);
    }

    public Note mettreAJourBrouillon(BigDecimal nouvelleValeur, StatutPresence nouveauStatutPresence,
            BigDecimal bareme, String auteur, Instant maintenant) {
        if (statut != StatutNote.BROUILLON) {
            throw new EvaluationRegleException("NOTE_DEJA_PUBLIEE",
                    "Une note déjà publiée ne peut être modifiée que par correction motivée.");
        }
        validerBorne(nouvelleValeur, nouveauStatutPresence, bareme);
        return new Note(id, institutionId, evaluationId, etudiantId, nouvelleValeur, nouveauStatutPresence,
                StatutNote.BROUILLON, versionCourante, null, auteur, creeLe, null, maintenant);
    }

    public PublicationNote publier(Instant maintenant) {
        if (statut != StatutNote.BROUILLON) {
            return new PublicationNote(this, null);
        }
        Note publiee = new Note(id, institutionId, evaluationId, etudiantId, valeurBrute, statutPresence,
                StatutNote.PUBLIEE, versionCourante, null, auteurId, creeLe, maintenant, maintenant);
        NoteVersion v1 = new NoteVersion(UUID.randomUUID(), institutionId, id, versionCourante, null,
                valeurBrute, statutPresence, null, auteurId, maintenant);
        return new PublicationNote(publiee, v1);
    }

    public CorrectionNote corriger(BigDecimal nouvelleValeur, StatutPresence nouveauStatutPresence,
            BigDecimal bareme, String motif, UUID versionPrecedenteId, String auteurCorrection, Instant maintenant) {
        if (statut == StatutNote.BROUILLON) {
            throw new EvaluationRegleException("NOTE_NON_PUBLIEE",
                    "Une note en brouillon doit être modifiée directement avant sa publication.");
        }
        if (motif == null || motif.isBlank()) {
            throw new EvaluationRegleException("MOTIF_CORRECTION_OBLIGATOIRE",
                    "La correction d'une note publiée exige un motif obligatoire.");
        }
        validerBorne(nouvelleValeur, nouveauStatutPresence, bareme);
        int nouvelleVersion = versionCourante + 1;
        String motifNettoye = motif.trim();
        Note corrigee = new Note(id, institutionId, evaluationId, etudiantId, nouvelleValeur, nouveauStatutPresence,
                StatutNote.CORRIGEE, nouvelleVersion, motifNettoye, auteurCorrection, creeLe, publieLe, maintenant);
        NoteVersion entreeVersion = new NoteVersion(UUID.randomUUID(), institutionId, id, nouvelleVersion,
                versionPrecedenteId, nouvelleValeur, nouveauStatutPresence, motifNettoye, auteurCorrection, maintenant);
        return new CorrectionNote(corrigee, entreeVersion);
    }

    public boolean estPubliee() {
        return statut == StatutNote.PUBLIEE || statut == StatutNote.CORRIGEE;
    }

    private static void validerBorne(BigDecimal valeur, StatutPresence presence, BigDecimal bareme) {
        if (presence == StatutPresence.PRESENT) {
            if (valeur == null) {
                throw new IllegalArgumentException("La valeur de la note est obligatoire lorsque l'étudiant est présent.");
            }
            if (valeur.compareTo(BigDecimal.ZERO) < 0 || valeur.compareTo(bareme) > 0) {
                throw new EvaluationRegleException("NOTE_HORS_BAREME",
                        "La note doit être comprise entre 0 et le barème (" + bareme + ").");
            }
        }
    }

    public enum StatutPresence {
        PRESENT,
        ABSENT_NON_JUSTIFIE,
        ABSENT_JUSTIFIE
    }

    public enum StatutNote {
        BROUILLON,
        PUBLIEE,
        CORRIGEE
    }

    public record NoteVersion(
            UUID id,
            UUID institutionId,
            UUID noteId,
            int version,
            UUID versionPrecedenteId,
            BigDecimal valeurBrute,
            StatutPresence statutPresence,
            String motifCorrection,
            String auteurId,
            Instant creeLe) {
    }

    public record PublicationNote(Note note, NoteVersion versionInitiale) {
    }

    public record CorrectionNote(Note note, NoteVersion nouvelleVersion) {
    }
}
