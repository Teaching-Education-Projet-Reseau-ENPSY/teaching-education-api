package com.yowyob.teachingeducation.catalogue.adapter.in.web;

import com.yowyob.teachingeducation.catalogue.domain.ResumeCours;
import java.time.Instant;
import java.util.UUID;

/** Ligne de liste : cours et version, sans sections ni contenus. */
public final class ResumeReponse {

    private ResumeReponse() {
    }

    /** Catalogue public : ni auteur, ni institution. Le prix vient du module vente. */
    public record Publique(UUID id, String diffusion, int version, String titre, String description, String langue,
            String categorie, String niveau, boolean reconnue, boolean certifiante, Instant publieeLe) {

        static Publique de(ResumeCours r) {
            return new Publique(r.coursId(), r.diffusion().name(), r.numero(), r.titre(), r.description(), r.langue(),
                    r.categorie(), nom(r.niveau()), r.reconnue(), r.certifiante(), r.publieeLe());
        }
    }

    /** « Mes cours » et cours du campus : la dernière version de chaque cours et son état. */
    public record Edition(UUID id, String diffusion, UUID institutionId, int version, String etat, String titre,
            String langue, String categorie, String niveau, Instant creeLe, Instant soumiseLe, Instant publieeLe) {

        static Edition de(ResumeCours r) {
            return new Edition(r.coursId(), r.diffusion().name(), r.institutionId(), r.numero(), r.etat().name(),
                    r.titre(), r.langue(), r.categorie(), nom(r.niveau()), r.creeLe(), r.soumiseLe(), r.publieeLe());
        }
    }

    /** File de modération ou de validation : réservée aux administrateurs. */
    public record Moderation(UUID id, String auteurId, UUID institutionId, String diffusion, int version, String etat,
            String titre, String langue, String categorie, String niveau, Instant creeLe, Instant soumiseLe) {

        static Moderation de(ResumeCours r) {
            return new Moderation(r.coursId(), r.auteurId(), r.institutionId(), r.diffusion().name(), r.numero(),
                    r.etat().name(), r.titre(), r.langue(), r.categorie(), nom(r.niveau()), r.creeLe(), r.soumiseLe());
        }
    }

    private static String nom(Enum<?> valeur) {
        return valeur == null ? null : valeur.name();
    }
}
