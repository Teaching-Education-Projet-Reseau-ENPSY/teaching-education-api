package com.yowyob.teachingeducation.catalogue.application.evenement;

import com.yowyob.teachingeducation.catalogue.domain.Cours;
import com.yowyob.teachingeducation.catalogue.domain.VersionCours;
import java.util.List;
import java.util.UUID;

/**
 * Charge de {@code catalogue.cours.publie} (clé : {@code cours-publie:<coursId>:v<version>}).
 * Abonnés : M7 (offre) et M8. Champs ajoutés au minimum du catalogue d'événements : titre,
 * diffusion et institution, pour que M7 ignore les cours privés campus ; on n'en retire jamais.
 */
public record CoursPublie(UUID coursId, int version, String vendeurId, String titre, String diffusion,
        UUID institutionId, List<UnitePubliee> unites) {

    public static CoursPublie de(Cours cours, VersionCours version) {
        return new CoursPublie(cours.id(), version.numero(), cours.auteurId(), version.titre(),
                cours.diffusion().name(), cours.institutionId(),
                version.sections().stream().flatMap(s -> s.unites().stream()).map(UnitePubliee::de).toList());
    }

    /** {@code id} est l'identifiant STABLE de l'unité, repris dans toutes les versions du cours. */
    public record UnitePubliee(UUID id, String titre, String type, boolean obligatoire, boolean telechargeable,
            boolean apercu, Integer nombreElements) {

        static UnitePubliee de(com.yowyob.teachingeducation.catalogue.domain.Unite u) {
            return new UnitePubliee(u.id(), u.titre(), u.type().name(), u.obligatoire(), u.telechargeable(),
                    u.apercu(), u.nombreElements());
        }
    }
}
