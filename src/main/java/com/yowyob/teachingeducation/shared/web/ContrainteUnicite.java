package com.yowyob.teachingeducation.shared.web;

import java.util.Objects;

/**
 * Traduction d'une contrainte d'unicité de la base en erreur 409 compréhensible.
 *
 * <p>Vérifier l'absence d'un doublon puis insérer ne suffit pas : deux requêtes simultanées passent
 * toutes deux la vérification, et la seconde insertion viole la contrainte. Le socle renvoie alors
 * 409 au lieu de 500. Par défaut le code est {@code DEJA_EXISTANT} ; un module déclare un bean pour
 * donner à SA contrainte un code et un message propres :
 *
 * <pre>{@code
 * @Bean
 * ContrainteUnicite codeInstitutionUnique() {
 *     return new ContrainteUnicite("uk_institutions_institution_code",
 *             "CODE_INSTITUTION_DEJA_UTILISE", "Ce code d'institution est déjà utilisé.");
 * }
 * }</pre>
 *
 * @param contrainte nom exact de la contrainte dans le changelog Liquibase
 * @param code       code stable renvoyé au client (MAJUSCULES_SOULIGNÉES)
 * @param message    message pour l'utilisateur, sans donnée d'une autre institution
 */
public record ContrainteUnicite(String contrainte, String code, String message) {

    public ContrainteUnicite {
        Objects.requireNonNull(contrainte, "contrainte");
        Objects.requireNonNull(code, "code");
        Objects.requireNonNull(message, "message");
        if (!code.matches("[A-Z0-9_]+")) {
            throw new IllegalArgumentException("Le code doit être en MAJUSCULES_SOULIGNÉES : " + code);
        }
    }
}
