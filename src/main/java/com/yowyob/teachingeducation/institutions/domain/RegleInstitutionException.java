package com.yowyob.teachingeducation.institutions.domain;

/**
 * Violation d'une règle métier du domaine {@code institutions}, traduite par la couche application.
 */
public class RegleInstitutionException extends RuntimeException {

    private final String code;

    public RegleInstitutionException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String code() {
        return code;
    }
}
