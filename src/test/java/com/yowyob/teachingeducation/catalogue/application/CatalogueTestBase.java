package com.yowyob.teachingeducation.catalogue.application;

import com.yowyob.teachingeducation.catalogue.application.port.in.GererCoursUseCase.ContenuCommande;
import com.yowyob.teachingeducation.catalogue.application.port.in.GererCoursUseCase.CoursDetail;
import com.yowyob.teachingeducation.catalogue.application.port.in.GererCoursUseCase.CreerCoursCommande;
import com.yowyob.teachingeducation.catalogue.application.port.in.GererCoursUseCase.UniteCommande;
import com.yowyob.teachingeducation.catalogue.application.service.CatalogueService;
import com.yowyob.teachingeducation.catalogue.application.service.CoursService;
import com.yowyob.teachingeducation.catalogue.application.service.ModerationService;
import com.yowyob.teachingeducation.catalogue.domain.ModeDiffusion;
import com.yowyob.teachingeducation.catalogue.domain.Niveau;
import com.yowyob.teachingeducation.catalogue.domain.TypeUnite;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.isolation.InstitutionCouranteFilter;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import reactor.core.publisher.Mono;
import reactor.util.context.Context;

/**
 * Services câblés sur des faux ports en mémoire, contexte de requête simulé et fabrique de cours
 * aux différents stades du cycle de publication. Un exemplaire neuf par test (JUnit).
 */
abstract class CatalogueTestBase {

    final UUID institutionA = UUID.randomUUID();
    final UUID institutionB = UUID.randomUUID();
    final FauxDepot depot = new FauxDepot();
    final FausseAutorisation autorisations = new FausseAutorisation();
    final FauxEvenements evenements = new FauxEvenements();
    final FauxJournal journal = new FauxJournal();
    final FauxFichiers fichiers = new FauxFichiers();
    final ContexteRequete contexte = new ContexteRequete(autorisations);
    final FaussesAttributions attributions = new FaussesAttributions();
    final CoursService service = new CoursService(contexte, depot, fichiers, evenements, attributions);
    final ModerationService moderation = new ModerationService(contexte, depot, evenements, journal);
    final CatalogueService catalogue = new CatalogueService(depot, fichiers);

    CatalogueTestBase() {
        autorisations.donnerPlateforme("admin");
    }

    // ------------------------------------------------------------------ contexte de requête simulé

    /** Jeton authentifié : {@code new JwtAuthenticationToken(jeton, List.of())} (sans autorités, il resterait « non authentifié »). */
    static <T> Mono<T> connecte(Mono<T> mono, String utilisateur) {
        Jwt jeton = Jwt.withTokenValue("jeton").header("alg", "none").subject(utilisateur).build();
        return mono.contextWrite(
                ReactiveSecurityContextHolder.withAuthentication(new JwtAuthenticationToken(jeton, List.of())));
    }

    static <T> Mono<T> dans(Mono<T> mono, String utilisateur, UUID institution) {
        return connecte(mono, utilisateur)
                .contextWrite(Context.of(InstitutionCouranteFilter.CLE_CONTEXTE, institution.toString()));
    }

    // ------------------------------------------------------------------ commandes

    static CreerCoursCommande creation(ModeDiffusion diffusion) {
        return new CreerCoursCommande("Réseaux IP", "Intro", "fr", diffusion, "Informatique", Niveau.DEBUTANT);
    }

    static UniteCommande video(boolean apercu) {
        return new UniteCommande("Introduction", TypeUnite.VIDEO, true, false, apercu, 20);
    }

    // ------------------------------------------------------------------ cours aux différents stades

    CoursDetail coursPublic(String auteur) {
        return connecte(service.creer(creation(ModeDiffusion.PUBLIC_PAYANT)), auteur).block();
    }

    CoursDetail coursCampus(String auteur) {
        autorisations.donner(auteur, institutionA, RoleCampus.FORMATEUR);
        return dans(service.creer(creation(ModeDiffusion.PRIVE_CAMPUS)), auteur, institutionA).block();
    }

    /** Public, complet (une section, une vidéo avec son fichier), jamais soumis. */
    UUID coursPublicComplet(String auteur) {
        UUID id = coursPublic(auteur).cours().id();
        UUID section = connecte(service.ajouterSection(id, "Bases"), auteur).block().version().sections().get(0).id();
        CoursDetail d = connecte(service.ajouterUnite(id, section, video(false)), auteur).block();
        UUID unite = d.version().sections().get(0).unites().get(0).id();
        connecte(service.definirContenu(id, unite, new ContenuCommande(fichiers.public_(auteur), null, null)), auteur)
                .block();
        return id;
    }

    /** Public, complet, soumis : en revue. */
    UUID coursPublicEnRevue(String auteur) {
        UUID id = coursPublicComplet(auteur);
        connecte(service.soumettre(id), auteur).block();
        return id;
    }

    /** Public, version 1 publiée par l'administrateur de la plateforme. */
    UUID coursPublicPublie(String auteur) {
        UUID id = coursPublicEnRevue(auteur);
        connecte(moderation.publier(id), "admin").block();
        return id;
    }

    /** Campus (institution A), complet, soumis à la validation de l'administrateur de l'institution. */
    UUID coursCampusEnRevue(String auteur) {
        UUID id = coursCampus(auteur).cours().id();
        UUID section = dans(service.ajouterSection(id, "Bases"), auteur, institutionA).block()
                .version().sections().get(0).id();
        CoursDetail d = dans(service.ajouterUnite(id, section, video(false)), auteur, institutionA).block();
        UUID unite = d.version().sections().get(0).unites().get(0).id();
        dans(service.definirContenu(id, unite,
                new ContenuCommande(fichiers.campus(auteur, institutionA), null, null)), auteur, institutionA).block();
        dans(service.soumettre(id), auteur, institutionA).block();
        return id;
    }
}
