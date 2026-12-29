package com.yowyob.teachingeducation.vente.domain;

/**
 * Séquestre tel que le Kernel le décrit ({@code EscrowResponse}).
 *
 * @param id      identifiant du séquestre chez le Kernel
 * @param statut  état traduit ; {@link Statut#INCONNU} quand le Kernel renvoie un état que nous ne
 *                savons pas lire
 * @param brut    état tel que le Kernel l'a écrit, pour le journal
 * @param montant montant bloqué, en XAF
 */
public record Sequestre(String id, Statut statut, String brut, long montant) {

    public Sequestre {
        if (id == null || id.isBlank() || statut == null) {
            throw new IllegalArgumentException("Séquestre incomplet.");
        }
    }

    public Sequestre(String id, Statut statut, long montant) {
        this(id, statut, statut.name(), montant);
    }

    /** L'argent a quitté le portefeuille de l'acheteur et n'y est pas revenu. */
    public boolean argentPreleve() {
        return statut == Statut.TENU || statut == Statut.GELE || statut == Statut.LIBERE;
    }

    public boolean inconnu() {
        return statut == Statut.INCONNU;
    }

    /**
     * États d'un séquestre. La spécification du Kernel ne donne pas leurs noms (question 4 posée à
     * Yowyob) : les noms reconnus se configurent ({@code teaching.vente.statuts-*}). Un état non
     * reconnu donne INCONNU : ni libération, ni remboursement, ni abandon ; on journalise et la
     * tâche de rattrapage le relit plus tard.
     */
    public enum Statut { TENU, GELE, LIBERE, REMBOURSE, INCONNU }
}
