package com.yowyob.teachingeducation.institutions.domain;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Institution d'enseignement supérieur (CU03, CU04, CU05).
 *
 * <p>Toutes les transitions d'état et règles de validité vivent ici, indépendamment de Spring et de
 * la base de données.
 */
public record Institution(
        UUID id,
        String nom,
        String pays,
        String code,
        TypeInstitution type,
        String representantLegal,
        String emailInstitutionnel,
        EtatInstitution etat,
        boolean dossierComplet,
        String pieceIdentiteRepresentantRef,
        List<String> piecesReferences,
        boolean kycVerifie,
        String organisationKernelId,
        String motifDecision,
        String decisionPar,
        String revocationDemandeePar,
        String revocationMotif,
        Instant revocationDemandeeLe,
        String creePar,
        Instant creeLe,
        Instant soumisLe,
        Instant verifieeLe,
        Instant modifieeLe) {

    public static final int NOM_MAX = 200;
    public static final int PAYS_MAX = 100;
    public static final int CODE_MAX = 30;
    public static final int REPRESENTANT_MAX = 150;
    public static final int EMAIL_MAX = 180;
    public static final int MOTIF_MAX = 1000;

    public Institution {
        if (id == null || type == null || etat == null || creePar == null || creePar.isBlank()
                || creeLe == null || modifieeLe == null) {
            throw new IllegalArgumentException("Identifiant, type, état, créateur et dates sont obligatoires.");
        }
        nom = exigerTexte(nom, "nom", NOM_MAX);
        pays = exigerTexte(pays, "pays", PAYS_MAX);
        code = exigerTexte(code, "code", CODE_MAX).toUpperCase(Locale.ROOT);
        representantLegal = exigerTexte(representantLegal, "représentant légal", REPRESENTANT_MAX);
        emailInstitutionnel = exigerTexte(emailInstitutionnel, "e-mail institutionnel", EMAIL_MAX).toLowerCase(Locale.ROOT);
        if (!emailInstitutionnel.contains("@")) {
            throw new IllegalArgumentException("L'e-mail institutionnel est invalide.");
        }
        pieceIdentiteRepresentantRef = nettoyerOptionnel(pieceIdentiteRepresentantRef);
        piecesReferences = piecesReferences == null ? List.of() : piecesReferences.stream()
                .filter(p -> p != null && !p.isBlank())
                .map(String::trim)
                .distinct()
                .toList();
        motifDecision = nettoyerOptionnel(motifDecision);
    }

    /**
     * Inscrit une nouvelle institution (CU03).
     *
     * <p>Si {@code soumettre} est faux ou si aucune pièce n'est encore fournie (CU03, enchaînement
     * alternatif 3a), le dossier est enregistré incomplet sans entrer dans la file de vérification.
     */
    public static Institution inscrire(
            String nom,
            String pays,
            String code,
            TypeInstitution type,
            String representantLegal,
            String emailInstitutionnel,
            String pieceIdentiteRepresentantRef,
            List<String> piecesReferences,
            boolean soumettre,
            String demandeurId) {
        Instant maintenant = Instant.now();
        List<String> piecesNettoyees = piecesReferences == null ? List.of() : piecesReferences.stream()
                .filter(p -> p != null && !p.isBlank())
                .map(String::trim)
                .distinct()
                .toList();
        String refKyc = nettoyerOptionnel(pieceIdentiteRepresentantRef);
        boolean aDesPieces = refKyc != null || !piecesNettoyees.isEmpty();
        boolean complet = soumettre && aDesPieces;

        return new Institution(
                UUID.randomUUID(),
                nom,
                pays,
                code,
                type,
                representantLegal,
                emailInstitutionnel,
                EtatInstitution.EN_ATTENTE,
                complet,
                refKyc,
                piecesNettoyees,
                false,
                null,
                null,
                null,
                null,
                null,
                null,
                demandeurId,
                maintenant,
                complet ? maintenant : null,
                null,
                maintenant);
    }

    /**
     * Complète les pièces d'un dossier incomplet et le soumet si complet (CU03, 3a).
     */
    public Institution completerDossier(
            String nouvellePieceIdentiteRef,
            List<String> nouvellesPieces,
            boolean soumettre) {
        boolean resoumission = etat == EtatInstitution.REFUSEE;
        if (etat != EtatInstitution.EN_ATTENTE && !resoumission) {
            throw new RegleInstitutionException(
                    "TRANSITION_ETAT_INVALIDE",
                    "Seul un dossier en attente ou refusé peut être complété.");
        }
        if (resoumission && !soumettre) {
            throw new RegleInstitutionException(
                    "RESOUMISSION_REQUISE",
                    "Après correction, le dossier refusé doit être soumis de nouveau.");
        }
        String refKyc = nouvellePieceIdentiteRef != null
                ? nettoyerOptionnel(nouvellePieceIdentiteRef)
                : pieceIdentiteRepresentantRef;
        List<String> pieces = nouvellesPieces != null ? nouvellesPieces : piecesReferences;
        boolean aDesPieces = refKyc != null || (pieces != null && !pieces.isEmpty());
        if (soumettre && !aDesPieces) {
            throw new RegleInstitutionException(
                    "PIECES_MANQUANTES",
                    "Déposez au moins une pièce de vérification avant de soumettre le dossier.");
        }
        Instant maintenant = Instant.now();
        boolean complet = soumettre && aDesPieces;
        Instant dateSoumission = complet ? (resoumission || soumisLe == null ? maintenant : soumisLe) : soumisLe;
        EtatInstitution nouvelEtat = resoumission && complet ? EtatInstitution.EN_ATTENTE : etat;

        return new Institution(
                id, nom, pays, code, type, representantLegal, emailInstitutionnel,
                nouvelEtat, complet, refKyc, pieces, kycVerifie, organisationKernelId,
                resoumission && complet ? null : motifDecision,
                resoumission && complet ? null : decisionPar,
                revocationDemandeePar, revocationMotif, revocationDemandeeLe,
                creePar, creeLe, dateSoumission, verifieeLe, maintenant);
    }

    public Institution avecOrganisationKernel(String kernelId) {
        if (kernelId == null || kernelId.isBlank()) {
            return this;
        }
        return new Institution(
                id, nom, pays, code, type, representantLegal, emailInstitutionnel,
                etat, dossierComplet, pieceIdentiteRepresentantRef, piecesReferences,
                kycVerifie, kernelId.trim(), motifDecision, decisionPar,
                revocationDemandeePar, revocationMotif, revocationDemandeeLe,
                creePar, creeLe, soumisLe, verifieeLe, Instant.now());
    }

    public Institution avecPiecesValidees(String pieceIdentiteRef, List<String> pieces) {
        return new Institution(
                id, nom, pays, code, type, representantLegal, emailInstitutionnel,
                etat, dossierComplet, pieceIdentiteRef, pieces, kycVerifie, organisationKernelId,
                motifDecision, decisionPar, revocationDemandeePar, revocationMotif, revocationDemandeeLe,
                creePar, creeLe, soumisLe, verifieeLe, modifieeLe);
    }

    public Institution marquerKycVerifie() {
        return new Institution(
                id, nom, pays, code, type, representantLegal, emailInstitutionnel,
                etat, dossierComplet, pieceIdentiteRepresentantRef, piecesReferences,
                true, organisationKernelId, motifDecision, decisionPar,
                revocationDemandeePar, revocationMotif, revocationDemandeeLe,
                creePar, creeLe, soumisLe, verifieeLe, Instant.now());
    }

    /**
     * Accepte le dossier en attente : EN_ATTENTE -> VERIFIEE (CU04).
     */
    public Institution accepter(String administrateurId) {
        exigerDossierSoumisEnAttente();
        Instant maintenant = Instant.now();
        return new Institution(
                id, nom, pays, code, type, representantLegal, emailInstitutionnel,
                EtatInstitution.VERIFIEE, dossierComplet, pieceIdentiteRepresentantRef, piecesReferences,
                kycVerifie, organisationKernelId, null, exigerAuteur(administrateurId),
                null, null, null,
                creePar, creeLe, soumisLe, maintenant, maintenant);
    }

    /**
     * Refuse le dossier en attente avec motif obligatoire : EN_ATTENTE -> REFUSEE (CU04, 3a/3b).
     */
    public Institution refuser(String administrateurId, String motif) {
        exigerDossierSoumisEnAttente();
        String motifValide = exigerMotif(motif);
        Instant maintenant = Instant.now();
        return new Institution(
                id, nom, pays, code, type, representantLegal, emailInstitutionnel,
                EtatInstitution.REFUSEE, dossierComplet, pieceIdentiteRepresentantRef, piecesReferences,
                kycVerifie, organisationKernelId, motifValide, exigerAuteur(administrateurId),
                null, null, null,
                creePar, creeLe, soumisLe, verifieeLe, maintenant);
    }

    /**
     * Suspend une institution vérifiée avec motif obligatoire : VERIFIEE -> SUSPENDUE (CU05).
     */
    public Institution suspendre(String administrateurId, String motif) {
        if (etat != EtatInstitution.VERIFIEE) {
            throw new RegleInstitutionException(
                    "TRANSITION_ETAT_INVALIDE",
                    "Seule une institution vérifiée peut être suspendue.");
        }
        String motifValide = exigerMotif(motif);
        Instant maintenant = Instant.now();
        return new Institution(
                id, nom, pays, code, type, representantLegal, emailInstitutionnel,
                EtatInstitution.SUSPENDUE, dossierComplet, pieceIdentiteRepresentantRef, piecesReferences,
                kycVerifie, organisationKernelId, motifValide, exigerAuteur(administrateurId),
                revocationDemandeePar, revocationMotif, revocationDemandeeLe,
                creePar, creeLe, soumisLe, verifieeLe, maintenant);
    }

    /**
     * Rétablit une institution suspendue : SUSPENDUE -> VERIFIEE (CU05, 1a).
     */
    public Institution retablir(String administrateurId) {
        if (etat != EtatInstitution.SUSPENDUE) {
            throw new RegleInstitutionException(
                    "TRANSITION_ETAT_INVALIDE",
                    "Seule une institution suspendue peut être rétablie.");
        }
        Instant maintenant = Instant.now();
        return new Institution(
                id, nom, pays, code, type, representantLegal, emailInstitutionnel,
                EtatInstitution.VERIFIEE, dossierComplet, pieceIdentiteRepresentantRef, piecesReferences,
                kycVerifie, organisationKernelId, null, exigerAuteur(administrateurId),
                revocationDemandeePar, revocationMotif, revocationDemandeeLe,
                creePar, creeLe, soumisLe, verifieeLe, maintenant);
    }

    /**
     * Initie la révocation définitive avec motif obligatoire (CU05, 1b).
     * L'état effectif ne passe à REVOQUEE qu'après confirmation d'un second administrateur.
     */
    public Institution demanderRevocation(String premierAdministrateurId, String motif) {
        if (etat != EtatInstitution.VERIFIEE && etat != EtatInstitution.SUSPENDUE) {
            throw new RegleInstitutionException(
                    "TRANSITION_ETAT_INVALIDE",
                    "Seule une institution vérifiée ou suspendue peut être révoquée.");
        }
        if (revocationDemandeePar != null) {
            throw new RegleInstitutionException(
                    "REVOCATION_DEJA_EN_ATTENTE",
                    "Une demande de révocation attend déjà la confirmation d'un second administrateur.");
        }
        String motifValide = exigerMotif(motif);
        Instant maintenant = Instant.now();
        return new Institution(
                id, nom, pays, code, type, representantLegal, emailInstitutionnel,
                etat, dossierComplet, pieceIdentiteRepresentantRef, piecesReferences,
                kycVerifie, organisationKernelId, motifDecision, decisionPar,
                exigerAuteur(premierAdministrateurId), motifValide, maintenant,
                creePar, creeLe, soumisLe, verifieeLe, maintenant);
    }

    /**
     * Confirme ou rejette la demande de révocation par un second administrateur (CU05, 1b/1b1).
     */
    public Institution confirmerRevocation(String secondAdministrateurId, boolean confirme) {
        if (etat != EtatInstitution.VERIFIEE && etat != EtatInstitution.SUSPENDUE) {
            throw new RegleInstitutionException(
                    "TRANSITION_ETAT_INVALIDE",
                    "L'institution n'est plus dans un état révocable.");
        }
        if (revocationDemandeePar == null) {
            throw new RegleInstitutionException(
                    "AUCUNE_REVOCATION_EN_ATTENTE",
                    "Aucune demande de révocation n'est en attente de confirmation.");
        }
        String secondAdmin = exigerAuteur(secondAdministrateurId);
        if (revocationDemandeePar.equals(secondAdmin)) {
            throw new RegleInstitutionException(
                    "SECOND_ADMINISTRATEUR_REQUIS",
                    "La révocation doit être confirmée ou refusée par un second administrateur.");
        }
        Instant maintenant = Instant.now();
        if (!confirme) {
            return new Institution(
                    id, nom, pays, code, type, representantLegal, emailInstitutionnel,
                    etat, dossierComplet, pieceIdentiteRepresentantRef, piecesReferences,
                    kycVerifie, organisationKernelId, motifDecision, decisionPar,
                    null, null, null,
                    creePar, creeLe, soumisLe, verifieeLe, maintenant);
        }
        return new Institution(
                id, nom, pays, code, type, representantLegal, emailInstitutionnel,
                EtatInstitution.REVOQUEE, dossierComplet, pieceIdentiteRepresentantRef, piecesReferences,
                kycVerifie, organisationKernelId, revocationMotif, secondAdmin,
                null, null, null,
                creePar, creeLe, soumisLe, verifieeLe, maintenant);
    }

    public boolean badgeVerifie() {
        return etat == EtatInstitution.VERIFIEE;
    }

    private void exigerDossierSoumisEnAttente() {
        if (etat != EtatInstitution.EN_ATTENTE) {
            throw new RegleInstitutionException(
                    "TRANSITION_ETAT_INVALIDE",
                    "Seule une institution en attente peut être vérifiée.");
        }
        if (!dossierComplet) {
            throw new RegleInstitutionException(
                    "DOSSIER_INCOMPLET",
                    "Le dossier de l'institution est encore incomplet et n'a pas été soumis.");
        }
    }

    private static String exigerMotif(String motif) {
        if (motif == null || motif.isBlank()) {
            throw new RegleInstitutionException("MOTIF_OBLIGATOIRE", "Un motif est obligatoire pour cette décision.");
        }
        String nettoye = motif.trim();
        if (nettoye.length() > MOTIF_MAX) {
            throw new IllegalArgumentException("Le motif fait au plus " + MOTIF_MAX + " caractères.");
        }
        return nettoye;
    }

    private static String exigerAuteur(String auteurId) {
        if (auteurId == null || auteurId.isBlank()) {
            throw new IllegalArgumentException("L'identifiant de l'administrateur est obligatoire.");
        }
        return auteurId;
    }

    private static String exigerTexte(String valeur, String champ, int max) {
        if (valeur == null || valeur.isBlank() || valeur.trim().length() > max) {
            throw new IllegalArgumentException(
                    "Le champ " + champ + " est obligatoire et fait au plus " + max + " caractères.");
        }
        return valeur.trim();
    }

    private static String nettoyerOptionnel(String valeur) {
        return valeur == null || valeur.isBlank() ? null : valeur.trim();
    }
}
