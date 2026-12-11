package com.yowyob.teachingeducation.acces.domain;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

/**
 * Règle unique « peut lire ? » (RF-APP-01). Fonction pure, sans accès aux données :
 * le service lui fournit tout ce dont elle a besoin.
 *
 * <p>Ordre des contrôles : compte actif, droit actif dans sa période, puis pour un droit campus :
 * même institution (isolation, RNF-06) et phase d'abonnement ouvrant la lecture (RF-ABO-02).
 */
public final class PolitiqueLecture {

    private PolitiqueLecture() {
    }

    /**
     * @param phaseCampus phase de l'institution de l'utilisateur ; nulle pour un compte public.
     */
    public static DecisionLecture evaluer(
            boolean compteActif,
            ContexteUtilisateur contexte,
            UniteRef unite,
            Collection<DroitAcces> droits,
            PhaseCampus phaseCampus,
            Instant maintenant) {

        if (!compteActif) {
            return DecisionLecture.refuser(MotifRefus.COMPTE_NON_ACTIF);
        }

        // Aperçu public (RF-VTE-01) : aucun droit nécessaire.
        if (unite.apercu() && !unite.estCampus()) {
            return DecisionLecture.autoriser();
        }

        // L'auteur lit son cours ; dans un campus, l'isolation et la phase s'appliquent aussi à lui.
        if (contexte.utilisateurId().equals(unite.auteurId())
                && (!unite.estCampus() || (unite.institutionId().equals(contexte.institutionId())
                        && phaseCampus != null && phaseCampus.lectureOuverteAuxMembres()))) {
            return DecisionLecture.autoriser();
        }

        List<DroitAcces> valides = droits.stream()
                .filter(d -> d.utilisateurId().equals(contexte.utilisateurId()))
                .filter(d -> d.actifA(maintenant))
                .filter(d -> d.couvre(unite))
                .toList();

        if (valides.isEmpty()) {
            return DecisionLecture.refuser(MotifRefus.AUCUN_DROIT_ACTIF);
        }

        boolean refusIsolation = false;
        boolean refusPhase = false;

        for (DroitAcces droit : valides) {
            if (!droit.estCampus()) {
                // Un droit public ne doit jamais ouvrir un contenu privé d'institution.
                if (unite.estCampus()) {
                    refusIsolation = true;
                    continue;
                }
                return DecisionLecture.autoriser();
            }

            boolean memeInstitution = droit.institutionId().equals(contexte.institutionId())
                    && droit.institutionId().equals(unite.institutionId());
            if (!memeInstitution) {
                refusIsolation = true;
                continue;
            }
            if (phaseCampus != null && phaseCampus.lectureOuverteAuxMembres()) {
                return DecisionLecture.autoriser();
            }
            refusPhase = true;
        }

        return DecisionLecture.refuser(refusPhase ? MotifRefus.CAMPUS_NON_LISIBLE : MotifRefus.ISOLATION_INSTITUTION);
    }
}
