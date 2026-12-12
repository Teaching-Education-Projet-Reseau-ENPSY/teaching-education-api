package com.yowyob.teachingeducation.catalogue.adapter.in.web;

import com.yowyob.teachingeducation.catalogue.application.port.in.GererCoursUseCase.CoursDetail;
import com.yowyob.teachingeducation.catalogue.domain.Contenu;
import com.yowyob.teachingeducation.catalogue.domain.Section;
import com.yowyob.teachingeducation.catalogue.domain.Unite;
import com.yowyob.teachingeducation.catalogue.domain.VersionCours;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Vue de l'AUTEUR : cours, version et plan complet avec les contenus qu'il a déposés. On n'expose
 * jamais le domaine directement. (La vue publique est {@link FichePubliqueReponse}.)
 */
public record CoursReponse(UUID id, String diffusion, UUID institutionId, VersionReponse version) {

    static CoursReponse de(CoursDetail d) {
        return new CoursReponse(d.cours().id(), d.cours().diffusion().name(), d.cours().institutionId(),
                VersionReponse.de(d.version()));
    }

    public record VersionReponse(UUID id, int numero, String etat, String titre, String description, String langue,
            String categorie, String niveau, String motifDecision, Instant soumiseLe, Instant publieeLe, long revision,
            List<SectionReponse> sections) {

        static VersionReponse de(VersionCours v) {
            return new VersionReponse(v.id(), v.numero(), v.etat().name(), v.titre(), v.description(), v.langue(),
                    v.categorie(), v.niveau() == null ? null : v.niveau().name(), v.motifDecision(), v.soumiseLe(),
                    v.publieeLe(), v.revision(), v.sections().stream().map(SectionReponse::de).toList());
        }
    }

    public record SectionReponse(UUID id, String titre, int ordre, List<UniteReponse> unites) {

        static SectionReponse de(Section s) {
            return new SectionReponse(s.id(), s.titre(), s.ordre(), s.unites().stream().map(UniteReponse::de).toList());
        }
    }

    public record UniteReponse(UUID id, String titre, int ordre, String type, boolean obligatoire,
            boolean telechargeable, boolean apercu, Integer nombreElements, ContenuReponse contenu) {

        static UniteReponse de(Unite u) {
            return new UniteReponse(u.id(), u.titre(), u.ordre(), u.type().name(), u.obligatoire(), u.telechargeable(),
                    u.apercu(), u.nombreElements(), u.contenu() == null ? null : ContenuReponse.de(u.contenu()));
        }
    }

    public record ContenuReponse(UUID fichierId, String texte, String url) {

        static ContenuReponse de(Contenu c) {
            return new ContenuReponse(c.fichierId(), c.texte(), c.url());
        }
    }
}
