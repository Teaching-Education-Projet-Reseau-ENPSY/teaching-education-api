package com.yowyob.teachingeducation.vente;

import java.time.Duration;
import java.util.List;
import java.util.Locale;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Paramètres du module vente ({@code teaching.vente.*}). Le taux de commission n'est pas ici : il
 * vient des paramètres commerciaux de la plateforme ({@code LireParametresCommerciauxUseCase}).
 * Aucun secret ne se met dans un fichier versionné : identifiants du compte de service et
 * portefeuille de la plateforme viennent de variables d'environnement.
 *
 * @param prixGaranti            durée de garantie du prix d'un devis (D3 : 15 minutes)
 * @param expirationCommande     délai de paiement d'une commande avant expiration (RNF-03 : 24 heures)
 * @param rattrapage             intervalle entre deux passages de la tâche de rattrapage (5 minutes)
 * @param delaiRattrapage        âge à partir duquel un paiement soumis sans issue est considéré comme
 *                               inconnu et relu au Kernel par la tâche (2 minutes)
 * @param modePaiement           {@code SIMULE} (Kernel simulé) ou {@code KERNEL}. OBLIGATOIRE
 * @param portefeuillePlateforme portefeuille Yowyob de la plateforme (part PLATFORM), fourni par Yowyob
 * @param compteService          connexion du compte de service (libération, remboursement, gel)
 * @param jetonCompteService     DÉPANNAGE EN DÉVELOPPEMENT seulement : jeton fixe du compte de service,
 *                               qui expire ; en production, {@code compteService}
 * @param statutsTenu            noms d'état du Kernel lus comme « tenu » ; en mode KERNEL, la vente reste
 *                               désactivée tant que les noms tenu, libéré et remboursé ne sont pas donnés
 * @param statutsGele            noms d'état lus comme « gelé »
 * @param statutsLibere          noms d'état lus comme « libéré »
 * @param statutsRembourse       noms d'état lus comme « remboursé »
 * @param erreursCodeRefuse      {@code errorCode} du Kernel pour un code de confirmation refusé
 * @param erreursSoldeInsuffisant {@code errorCode} du Kernel pour un solde insuffisant
 * @param tachesActives          active les tâches planifiées (rattrapage, expiration)
 */
@ConfigurationProperties(prefix = "teaching.vente")
public record VenteProperties(
        @DefaultValue("PT15M") Duration prixGaranti,
        @DefaultValue("PT24H") Duration expirationCommande,
        @DefaultValue("PT5M") Duration rattrapage,
        @DefaultValue("PT2M") Duration delaiRattrapage,
        ModePaiement modePaiement,
        String portefeuillePlateforme,
        CompteService compteService,
        String jetonCompteService,
        List<String> statutsTenu,
        List<String> statutsGele,
        List<String> statutsLibere,
        List<String> statutsRembourse,
        List<String> erreursCodeRefuse,
        List<String> erreursSoldeInsuffisant,
        @DefaultValue("true") boolean tachesActives) {

    /** Portefeuille de plateforme du Kernel simulé. */
    public static final String PORTEFEUILLE_PLATEFORME_SIMULE = "portefeuille-plateforme-simule";

    public VenteProperties {
        if (modePaiement == null) {
            throw new IllegalStateException("teaching.vente.mode-paiement (variable VENTE_MODE_PAIEMENT) est "
                    + "obligatoire : SIMULE en développement, KERNEL en production.");
        }
        portefeuillePlateforme = vide(portefeuillePlateforme) ? null : portefeuillePlateforme.trim();
        if (portefeuillePlateforme == null && modePaiement == ModePaiement.SIMULE) {
            portefeuillePlateforme = PORTEFEUILLE_PLATEFORME_SIMULE;
        }
        jetonCompteService = vide(jetonCompteService) ? null : jetonCompteService.trim();
        compteService = compteService == null ? new CompteService(null, null, null) : compteService;
        statutsTenu = noms(statutsTenu);
        statutsGele = noms(statutsGele);
        statutsLibere = noms(statutsLibere);
        statutsRembourse = noms(statutsRembourse);
        erreursCodeRefuse = noms(erreursCodeRefuse);
        erreursSoldeInsuffisant = noms(erreursSoldeInsuffisant);
    }

    /**
     * La vente peut-elle créer des séquestres ? En mode KERNEL, il faut le portefeuille de la
     * plateforme, un compte de service et les noms d'état tenu, libéré et remboursé : on ne crée jamais
     * un séquestre qu'on ne pourrait pas relire, libérer ou rembourser.
     */
    public boolean venteActive() {
        return modePaiement == ModePaiement.SIMULE || raisonInactivite() == null;
    }

    /** Ce qui manque pour vendre en mode KERNEL, ou nul. */
    public String raisonInactivite() {
        if (modePaiement == ModePaiement.SIMULE) {
            return null;
        }
        if (portefeuillePlateforme == null) {
            return "portefeuille de la plateforme absent (VENTE_PORTEFEUILLE_PLATEFORME)";
        }
        if (!compteService.configure() && jetonCompteService == null) {
            return "compte de service absent (VENTE_COMPTE_SERVICE_URL_JETON, _IDENTIFIANT, _SECRET)";
        }
        if (statutsTenu.isEmpty() || statutsLibere.isEmpty() || statutsRembourse.isEmpty()) {
            return "noms d'état des séquestres absents (VENTE_STATUTS_TENU, VENTE_STATUTS_LIBERE, "
                    + "VENTE_STATUTS_REMBOURSE)";
        }
        return null;
    }

    /** Sans le jeton du compte de service, qui ne doit jamais apparaître dans un journal. */
    @Override
    public String toString() {
        return "VenteProperties[prixGaranti=" + prixGaranti + ", expirationCommande=" + expirationCommande
                + ", rattrapage=" + rattrapage + ", delaiRattrapage=" + delaiRattrapage + ", modePaiement="
                + modePaiement + ", portefeuillePlateforme=" + portefeuillePlateforme + ", compteService="
                + compteService + ", jetonCompteService=" + (jetonCompteService == null ? null : "***")
                + ", statutsTenu=" + statutsTenu + ", statutsGele=" + statutsGele + ", statutsLibere="
                + statutsLibere + ", statutsRembourse=" + statutsRembourse + ", erreursCodeRefuse="
                + erreursCodeRefuse + ", erreursSoldeInsuffisant=" + erreursSoldeInsuffisant + ", tachesActives="
                + tachesActives + "]";
    }

    /**
     * Connexion du compte de service de Teaching/Education auprès de Yowyob (forme exacte à confirmer
     * avec Yowyob, question 1 de docs/kernel/sequestre.md) : identifiants client échangés contre un
     * jeton, gardé puis renouvelé avant son expiration.
     *
     * @param urlJeton    adresse d'obtention du jeton (par exemple {@code <YowAuth>/oauth2/token})
     * @param identifiant identifiant client du compte de service
     * @param secret      secret du compte de service
     */
    public record CompteService(String urlJeton, String identifiant, String secret) {

        public boolean configure() {
            return !vide(urlJeton) && !vide(identifiant) && !vide(secret);
        }

        @Override
        public String toString() {
            return "CompteService[urlJeton=" + urlJeton + ", identifiant=" + identifiant + ", secret=***]";
        }
    }

    public enum ModePaiement { SIMULE, KERNEL }

    private static boolean vide(String texte) {
        return texte == null || texte.isBlank();
    }

    private static List<String> noms(List<String> noms) {
        return noms == null ? List.of()
                : noms.stream().filter(n -> !vide(n)).map(n -> n.trim().toUpperCase(Locale.ROOT)).toList();
    }
}
