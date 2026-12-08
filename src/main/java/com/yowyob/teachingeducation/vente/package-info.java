/**
 * MODULE VENTE — responsable : M7.
 *
 * <p>Commerce : tarification dégressive, panier, commandes, paiement (core PAYMENT).
 *
 * <p>Un paiement confirmé est définitif : la plateforme ne gère aucun remboursement. La
 * tarification dégressive déduit ce que l'apprenant détient déjà, il ne paie donc jamais plus
 * que le prix du cours complet. Ne pas appeler les opérations {@code refund} du Kernel.
 *
 * <p>Avant de coder : docs/CONVENTIONS.md, et le module {@code exemple} comme modèle.
 * Migrations : {@code db/changelog/vente/changelog.yaml} ; contrat d'API :
 * {@code docs/contrats/vente.yaml}.
 */
package com.yowyob.teachingeducation.vente;
