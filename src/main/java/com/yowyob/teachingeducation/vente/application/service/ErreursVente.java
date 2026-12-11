package com.yowyob.teachingeducation.vente.application.service;

import com.yowyob.teachingeducation.shared.web.ErreurApplication;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import com.yowyob.teachingeducation.vente.domain.OffreInvalideException;
import com.yowyob.teachingeducation.vente.domain.PanierInvalideException;
import com.yowyob.teachingeducation.vente.domain.TransitionInterditeException;

/** Traduction des exceptions du domaine vente en erreurs de l'API (codes stables, docs/contrats/vente.yaml). */
final class ErreursVente {

    private ErreursVente() {
    }

    static Throwable traduire(Throwable erreur) {
        if (erreur instanceof ErreurApplication) {
            return erreur;
        }
        if (erreur instanceof OffreInvalideException e) {
            return new Erreurs.RegleMetier(e.codes().get(0), e.getMessage());
        }
        if (erreur instanceof PanierInvalideException e) {
            return PanierInvalideException.UNITE_DEJA_DETENUE.equals(e.code())
                    ? new Erreurs.RegleMetier("ARTICLE_DEJA_POSSEDE", e.getMessage())
                    : new Erreurs.RegleMetier(e.code(), e.getMessage());
        }
        if (erreur instanceof TransitionInterditeException e) {
            return new Erreurs.Conflit("ETAT_INCOMPATIBLE", e.getMessage());
        }
        return erreur;
    }

    static Erreurs.RessourceIntrouvable commandeIntrouvable() {
        return new Erreurs.RessourceIntrouvable("Commande introuvable.");
    }

    static Erreurs.RessourceIntrouvable coursIntrouvable() {
        return new Erreurs.RessourceIntrouvable("Ce cours n'est pas en vente.");
    }
}
