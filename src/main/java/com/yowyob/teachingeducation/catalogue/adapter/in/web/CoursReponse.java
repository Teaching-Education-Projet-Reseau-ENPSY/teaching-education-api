package com.yowyob.teachingeducation.catalogue.adapter.in.web;

import com.yowyob.teachingeducation.catalogue.application.port.in.GererCoursUseCase.CoursDetail;
import com.yowyob.teachingeducation.catalogue.domain.Contenu;
import com.yowyob.teachingeducation.catalogue.domain.Section;
import com.yowyob.teachingeducation.catalogue.domain.Unite;
import com.yowyob.teachingeducation.catalogue.domain.VersionCours;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Vue de l'auteur, de l'administrateur du campus et du modérateur : cours, version et plan complet
 * avec les contenus déposés. On n'expose jamais le domaine directement. (La vue publique est
 * {@link FichePubliqueReponse}.)
 *
 * <p>{@code lienLecture} d'un contenu fichier n'est rempli qu'à la consultation
 * ({@code GET /api/catalogue/cours/{id}}) et à l'examen ({@code GET /api/catalogue/moderation/cours/{id}}) ;
 * il est nul dans les réponses aux modifications.
 */
public record CoursReponse(UUID id, String auteurId, String diffusion, UUID institutionId, Instant creeLe,
        VersionReponse version) {

    static CoursReponse de(CoursDetail d) {
        return de(d, Map.of());
    }

    /** @param liens lien de lecture signé par identifiant d'unité */
    static CoursReponse de(CoursDetail d, Map<UUID, String> liens) {
        return new CoursReponse(d.cours().id(), d.cours().auteurId(), d.cours().diffusion().name(),
                d.cours().institutionId(), d.cours().creeLe(), VersionReponse.de(d.version(), liens));
    }

    public record VersionReponse(UUID id, int numero, String etat, String titre, String description, String langue,
            String categorie, String niveau, String motifDecision, Instant creeLe, Instant soumiseLe,
            Instant publieeLe, long revision, List<SectionReponse> sections) {

        static VersionReponse de(VersionCours v, Map<UUID, String> liens) {
            return new VersionReponse(v.id(), v.numero(), v.etat().name(), v.titre(), v.description(), v.langue(),
                    v.categorie(), v.niveau() == null ? null : v.niveau().name(), v.motifDecision(), v.creeLe(),
                    v.soumiseLe(), v.publieeLe(), v.revision(),
                    v.sections().stream().map(s -> SectionReponse.de(s, liens)).toList());
        }
    }

    public record SectionReponse(UUID id, String titre, int ordre, List<UniteReponse> unites) {

        static SectionReponse de(Section s, Map<UUID, String> liens) {
            return new SectionReponse(s.id(), s.titre(), s.ordre(),
                    s.unites().stream().map(u -> UniteReponse.de(u, liens.get(u.id()))).toList());
        }
    }

    public record UniteReponse(UUID id, String titre, int ordre, String type, boolean obligatoire,
            boolean telechargeable, boolean apercu, Integer nombreElements, ContenuReponse contenu) {

        static UniteReponse de(Unite u, String lien) {
            return new UniteReponse(u.id(), u.titre(), u.ordre(), u.type().name(), u.obligatoire(), u.telechargeable(),
                    u.apercu(), u.nombreElements(), u.contenu() == null ? null : ContenuReponse.de(u.contenu(), lien));
        }
    }

    /** @param lienLecture lien signé (15 minutes au plus) d'un fichier, à la consultation et à l'examen seulement */
    public record ContenuReponse(UUID fichierId, String texte, String url, String lienLecture) {

        static ContenuReponse de(Contenu c, String lienLecture) {
            return new ContenuReponse(c.fichierId(), c.texte(), c.url(), c.fichierId() == null ? null : lienLecture);
        }
    }
}
