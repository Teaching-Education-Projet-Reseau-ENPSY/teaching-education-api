package com.yowyob.teachingeducation.vente.domain;

/**
 * Séquestre tel que le Kernel le décrit ({@code EscrowResponse}).
 *
 * @param id             identifiant du séquestre chez le Kernel
 * @param statut         état traduit ; {@link Statut#INCONNU} quand le Kernel renvoie un état que nous
 *                       ne savons pas lire
 * @param brut           état tel que le Kernel l'a écrit, pour le journal
 * @param montant        montant bloqué en XAF, ou nul si la réponse ne le donne pas
 * @param partVendeur    part MERCHANT, ou nulle si la réponse ne la donne pas
 * @param partPlateforme part PLATFORM, ou nulle si la réponse ne la donne pas
 */
public record Sequestre(String id, Statut statut, String brut, Long montant, Long partVendeur,
        Long partPlateforme) {

    public Sequestre {
        if (id == null || id.isBlank() || statut == null) {
            throw new IllegalArgumentException("Séquestre incomplet.");
        }
    }

    public Sequestre(String id, Statut statut, long montant) {
        this(id, statut, statut.name(), montant, null, null);
    }

    /** L'argent a quitté le portefeuille de l'acheteur et n'y est pas revenu. */
    public boolean argentPreleve() {
        return statut == Statut.TENU || statut == Statut.GELE || statut == Statut.LIBERE;
    }

    public boolean inconnu() {
        return statut == Statut.INCONNU;
    }

    /**
     * Le séquestre porte-t-il le montant et les parts du paiement ? Ce que la réponse ne donne pas
     * n'est pas comparé. Un séquestre créé avec d'autres parts (nouvel essai après un changement de
     * commission) ne doit pas être enregistré : M8 inscrirait des parts différentes de celles versées.
     */
    public boolean concorde(Paiement paiement) {
        return (montant == null || montant == paiement.montant())
                && (partVendeur == null || partVendeur == paiement.parts().partVendeur())
                && (partPlateforme == null || partPlateforme == paiement.parts().partPlateforme());
    }

    /**
     * États d'un séquestre. La spécification du Kernel ne donne pas leurs noms (question 4 posée à
     * Yowyob) : les noms reconnus se configurent ({@code teaching.vente.statuts-*}). Un état non
     * reconnu donne INCONNU : ni libération, ni remboursement, ni abandon ; on journalise et un
     * administrateur est alerté.
     */
    public enum Statut { TENU, GELE, LIBERE, REMBOURSE, INCONNU }
}
