package com.yowyob.teachingeducation.catalogue.adapter.in.web;

import com.yowyob.teachingeducation.catalogue.application.port.in.ConsulterCatalogueUseCase.ApercuUnite;
import com.yowyob.teachingeducation.catalogue.application.port.in.ConsulterCatalogueUseCase.FichePublique;
import com.yowyob.teachingeducation.catalogue.domain.Section;
import com.yowyob.teachingeducation.catalogue.domain.Unite;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Vue PUBLIQUE d'une formation : descriptif et plan, sans aucun contenu ni identifiant de fichier,
 * et sans identité de l'auteur. Le prix est fourni par le module vente.
 */
public record FichePubliqueReponse(UUID id, String diffusion, int version, String titre, String description,
        String langue, String categorie, String niveau, boolean reconnue, boolean certifiante, Instant publieeLe,
        List<SectionPublique> sections) {

    static FichePubliqueReponse de(FichePublique f) {
        return new FichePubliqueReponse(f.cours().id(), f.cours().diffusion().name(), f.version().numero(),
                f.version().titre(), f.version().description(), f.version().langue(), f.version().categorie(),
                f.version().niveau() == null ? null : f.version().niveau().name(), f.badges().reconnue(),
                f.badges().certifiante(), f.version().publieeLe(),
                f.version().sections().stream().map(SectionPublique::de).toList());
    }

    public record SectionPublique(UUID id, String titre, int ordre, List<UnitePublique> unites) {

        static SectionPublique de(Section s) {
            return new SectionPublique(s.id(), s.titre(), s.ordre(), s.unites().stream().map(UnitePublique::de).toList());
        }
    }

    public record UnitePublique(UUID id, String titre, int ordre, String type, boolean obligatoire, boolean apercu,
            Integer nombreElements) {

        static UnitePublique de(Unite u) {
            return new UnitePublique(u.id(), u.titre(), u.ordre(), u.type().name(), u.obligatoire(), u.apercu(),
                    u.nombreElements());
        }
    }

    public record ApercuReponse(UUID uniteId, String titre, String type, String texte, String url, String lienLecture) {

        static ApercuReponse de(ApercuUnite a) {
            return new ApercuReponse(a.uniteId(), a.titre(), a.type().name(), a.texte(), a.url(), a.lienLecture());
        }
    }
}
