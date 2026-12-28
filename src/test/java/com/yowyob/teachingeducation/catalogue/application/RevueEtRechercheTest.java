package com.yowyob.teachingeducation.catalogue.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.yowyob.teachingeducation.catalogue.application.evenement.RevueDecidee;
import com.yowyob.teachingeducation.catalogue.application.evenement.RevueDemandee;
import com.yowyob.teachingeducation.catalogue.application.port.in.GererCoursUseCase.DescriptifCommande;
import com.yowyob.teachingeducation.catalogue.application.port.out.NotificationsPort;
import com.yowyob.teachingeducation.catalogue.application.service.RevuesService;
import com.yowyob.teachingeducation.catalogue.domain.CategorieUtilisee;
import com.yowyob.teachingeducation.catalogue.domain.Decision;
import com.yowyob.teachingeducation.catalogue.domain.EtatVersion;
import com.yowyob.teachingeducation.catalogue.domain.FiltreEdition;
import com.yowyob.teachingeducation.catalogue.domain.ModeDiffusion;
import com.yowyob.teachingeducation.catalogue.domain.Niveau;
import com.yowyob.teachingeducation.catalogue.domain.RechercheCatalogue;
import com.yowyob.teachingeducation.catalogue.domain.ResumeCours;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

/** Cours, modération et recherche (deuxième partie de M6) : descriptif, révision, historique, événements, filtres. */
class RevueEtRechercheTest extends CatalogueTestBase {

    private static final PageDemandee PAGE = PageDemandee.de(null, null);

    // ------------------------------------------------------------------ descriptif exigé

    @Test
    void unCoursPublicSansCategorieNiNiveauNePeutPasEtreSoumis() {
        UUID id = coursPublicComplet("auteur1");
        connecte(service.decrire(id, new DescriptifCommande("Réseaux IP", "Intro", "fr")), "auteur1").block();

        assertThatThrownBy(() -> connecte(service.soumettre(id), "auteur1").block())
                .isInstanceOfSatisfying(Erreurs.RegleMetier.class, e -> {
                    assertThat(e.code()).isEqualTo("COURS_INCOMPLET");
                    assertThat(e.getMessage()).contains("catégorie").contains("niveau");
                });
        assertThat(evenements.tous()).isEmpty();
    }

    @Test
    void laCategorieEstNormaliseeEtLeNiveauConserve() {
        UUID id = coursPublic("auteur1").cours().id();
        var d = connecte(service.decrire(id, new DescriptifCommande("Réseaux IP", "Intro", "fr", "  Réseaux   et IP ",
                Niveau.AVANCE)), "auteur1").block();

        assertThat(d.version().categorie()).isEqualTo("Réseaux et IP");
        assertThat(d.version().niveau()).isEqualTo(Niveau.AVANCE);
    }

    // ------------------------------------------------------------------ soumission : date, historique, événement

    @Test
    void laSoumissionEstDateeTraceeEtAnnoncee() {
        UUID id = coursPublicEnRevue("auteur1");

        var v = depot.derniereVersion(id).block();
        assertThat(v.soumiseLe()).isNotNull();
        var demandes = evenements.de("catalogue.revue.demandee");
        assertThat(demandes).hasSize(1);
        RevueDemandee charge = (RevueDemandee) demandes.get(0).charge();
        assertThat(charge.auteurId()).isEqualTo("auteur1");
        assertThat(charge.institutionId()).isNull();
        assertThat(charge.soumiseLe()).isEqualTo(v.soumiseLe());

        var historique = connecte(service.decisions(id, PAGE), "auteur1").block();
        assertThat(demandes.get(0).cleIdempotence())
                .isEqualTo("revue-demandee:" + historique.elements().get(0).id());
        assertThat(historique.elements()).extracting(Decision::type).containsExactly(Decision.Type.SOUMISE);
        assertThat(historique.elements().get(0).acteurId()).isEqualTo("auteur1");
    }

    @Test
    void lHistoriqueSuitLeCycleDuPlusRecentAuPlusAncien() {
        UUID id = coursPublicEnRevue("auteur1");
        connecte(moderation.refuser(id, "Plan trop court"), "admin").block();
        assertThat(depot.derniereVersion(id).block().soumiseLe()).isNull();
        connecte(service.soumettre(id), "auteur1").block();
        connecte(moderation.publier(id), "admin").block();
        connecte(moderation.retirer(id, "Contenu obsolète"), "admin").block();

        var historique = connecte(service.decisions(id, PAGE), "auteur1").block();
        assertThat(historique.total()).isEqualTo(5);
        assertThat(historique.elements()).extracting(Decision::type).containsExactly(Decision.Type.RETIREE,
                Decision.Type.PUBLIEE, Decision.Type.SOUMISE, Decision.Type.REFUSEE, Decision.Type.SOUMISE);
        assertThat(historique.elements().get(3).motif()).isEqualTo("Plan trop court");
        assertThat(historique.elements().get(3).acteurId()).isEqualTo("admin");
        assertThat(evenements.de("catalogue.revue.decidee")).extracting(e -> ((RevueDecidee) e.charge()).decision())
                .containsExactly("REFUSEE", "PUBLIEE", "RETIREE");
        assertThat(evenements.de("catalogue.revue.demandee")).hasSize(2);
    }

    @Test
    void lHistoriqueEstIntrouvablePourUnTiers() {
        UUID id = coursPublicEnRevue("auteur1");

        assertThatThrownBy(() -> connecte(service.decisions(id, PAGE), "intrus").block())
                .isInstanceOf(Erreurs.RessourceIntrouvable.class);
    }

    @Test
    void unCoursDeCampusAnnonceSaRevueSansEvenementDeVente() {
        UUID id = coursCampusEnRevue("formateur1");
        autorisations.donner("admin-a", institutionA, RoleCampus.ADMINISTRATEUR);
        dans(moderation.publier(id), "admin-a", institutionA).block();

        assertThat(evenements.de("catalogue.revue.demandee")).hasSize(1);
        assertThat(evenements.de("catalogue.revue.decidee")).hasSize(1);
        assertThat(evenements.de("catalogue.revue.decidee").get(0).institutionId()).isEqualTo(institutionA);
        assertThat(evenements.duCatalogue()).isEmpty();
        assertThat(dans(service.decisions(id, PAGE), "admin-a", institutionA).block().total()).isEqualTo(2);
    }

    // ------------------------------------------------------------------ révision examinée

    @Test
    void uneDecisionSurUneRevisionDepasseeEstRefusee() {
        UUID id = coursPublicEnRevue("auteur1");
        long examinee = connecte(moderation.examiner(id), "admin").block().version().revision();

        assertThatThrownBy(() -> connecte(moderation.publier(id, examinee + 1), "admin").block())
                .isInstanceOfSatisfying(Erreurs.Conflit.class,
                        e -> assertThat(e.code()).isEqualTo("REVISION_DEPASSEE"));
        assertThatThrownBy(() -> connecte(moderation.refuser(id, "Non", examinee - 1), "admin").block())
                .isInstanceOf(Erreurs.Conflit.class);
        assertThat(depot.derniereVersion(id).block().etat()).isEqualTo(EtatVersion.EN_REVUE);
        assertThat(evenements.de("catalogue.revue.decidee")).isEmpty();

        assertThat(connecte(moderation.publier(id, examinee), "admin").block().version().etat())
                .isEqualTo(EtatVersion.PUBLIE);
    }

    // ------------------------------------------------------------------ files et listes

    @Test
    void laFileDeModerationSuitLOrdreDeSoumission() {
        UUID premier = coursPublicComplet("auteur1");
        UUID second = coursPublicComplet("auteur2");
        connecte(service.soumettre(second), "auteur2").block();
        connecte(service.soumettre(premier), "auteur1").block();

        assertThat(connecte(moderation.enRevue(PAGE), "admin").block().elements()).extracting(ResumeCours::coursId)
                .containsExactly(second, premier);
    }

    @Test
    void mesCoursSeFiltrentParEtatEtDiffusion() {
        UUID brouillon = coursPublic("auteur1").cours().id();
        UUID enRevue = coursPublicEnRevue("auteur1");

        assertThat(connecte(service.mesCours(new FiltreEdition(EtatVersion.EN_REVUE, null), PAGE), "auteur1").block()
                .elements()).extracting(ResumeCours::coursId).containsExactly(enRevue);
        assertThat(connecte(service.mesCours(new FiltreEdition(EtatVersion.BROUILLON, null), PAGE), "auteur1").block()
                .elements()).extracting(ResumeCours::coursId).containsExactly(brouillon);
        assertThat(connecte(service.mesCours(new FiltreEdition(null, ModeDiffusion.PUBLIC_GRATUIT), PAGE), "auteur1")
                .block().total()).isZero();
    }

    // ------------------------------------------------------------------ recherche

    @Test
    void laRechercheFiltreParCategorieNiveauEtAuteur() {
        UUID reseaux = coursPublicPublie("auteur1");
        UUID cloud = publie("auteur2", "Cloud", Niveau.AVANCE);

        assertThat(catalogue.publiees(new RechercheCatalogue(null, null, null, "informatique", null, null), PAGE)
                .block().elements()).extracting(ResumeCours::coursId).containsExactly(reseaux);
        assertThat(catalogue.publiees(new RechercheCatalogue(null, null, null, null, Niveau.AVANCE, null), PAGE)
                .block().elements()).extracting(ResumeCours::coursId).containsExactly(cloud);
        assertThat(catalogue.publiees(RechercheCatalogue.toutes().deAuteur("auteur2"), PAGE).block().elements())
                .extracting(ResumeCours::coursId).containsExactly(cloud);
        assertThat(catalogue.publiees(new RechercheCatalogue("cloud", null, null), PAGE).block().elements())
                .extracting(ResumeCours::coursId).containsExactly(cloud);
    }

    @Test
    void lesCategoriesNeComptentQueLesFormationsPubliquesPubliees() {
        coursPublicPublie("auteur1");
        coursPublicPublie("auteur2");
        publie("auteur3", "Cloud", Niveau.AVANCE);
        coursPublicEnRevue("auteur4");
        coursCampusEnRevue("formateur1");

        assertThat(catalogue.categories().collectList().block()).containsExactly(
                new CategorieUtilisee("Informatique", 2), new CategorieUtilisee("Cloud", 1));
    }

    @Test
    void uneRechercheTropLongueOuUnAuteurInvalideSontRefuses() {
        assertThatThrownBy(() -> new RechercheCatalogue(null, null, null, "x".repeat(61), null, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> RechercheCatalogue.toutes().deAuteur("a".repeat(65)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    // ------------------------------------------------------------------ notifications

    @Test
    void lesAdministrateursDuCampusSontPrevenusDUneSoumission() {
        FaussesNotifications notifications = new FaussesNotifications();
        RevuesService revues = new RevuesService(notifications, autorisations);
        autorisations.donner("admin-a", institutionA, RoleCampus.ADMINISTRATEUR);
        autorisations.donner("formateur1", institutionA, RoleCampus.ADMINISTRATEUR);
        autorisations.donner("admin-b", institutionB, RoleCampus.ADMINISTRATEUR);

        revues.revueDemandee(new RevueDemandee(UUID.randomUUID(), 1, "formateur1", institutionA, "PRIVE_CAMPUS",
                "Algèbre", Instant.now())).block();

        // l'auteur, même administrateur, n'est pas prévenu de sa propre soumission
        assertThat(notifications.envoyees).containsExactly("admin-a:COURS_SOUMIS");
    }

    @Test
    void uneSoumissionPubliqueNotifieLesAdministrateursDeLaPlateformeEtLAuteurApprendLaDecision() {
        FaussesNotifications notifications = new FaussesNotifications();
        RevuesService revues = new RevuesService(notifications, autorisations);
        autorisations.donnerPlateforme("admin-2");
        autorisations.donnerPlateforme("auteur1");

        revues.revueDemandee(new RevueDemandee(UUID.randomUUID(), 1, "auteur1", null, "PUBLIC_PAYANT", "Réseaux",
                Instant.now())).block();
        revues.revueDecidee(new RevueDecidee(UUID.randomUUID(), 1, "REFUSEE", "Plan trop court", "auteur1", null,
                "Réseaux", Instant.now())).block();

        // « admin » est administrateur de la plateforme dans toute la base de test ; l'auteur n'est pas prévenu
        assertThat(notifications.envoyees).containsExactly("admin:COURS_SOUMIS", "admin-2:COURS_SOUMIS",
                "auteur1:COURS_DECIDE");
        assertThat(notifications.corps.get(2)).contains("refusée").contains("Plan trop court");
    }

    // ------------------------------------------------------------------ aides

    private UUID publie(String auteur, String categorie, Niveau niveau) {
        UUID id = coursPublicComplet(auteur);
        connecte(service.decrire(id, new DescriptifCommande("Cloud et conteneurs", "Docker, Kubernetes", "fr",
                categorie, niveau)), auteur).block();
        connecte(service.soumettre(id), auteur).block();
        connecte(moderation.publier(id), "admin").block();
        return id;
    }

    private static final class FaussesNotifications implements NotificationsPort {

        final List<String> envoyees = new ArrayList<>();
        final List<String> corps = new ArrayList<>();

        @Override
        public Mono<Void> notifier(String destinataireId, UUID institutionId, Sujet sujet, String titre, String c) {
            envoyees.add(destinataireId + ":" + sujet);
            corps.add(c);
            return Mono.empty();
        }
    }
}
