package com.yowyob.teachingeducation.catalogue.domain;

/**
 * Règle métier du catalogue violée (transition interdite, version figée, cours incomplet…).
 * Le domaine ne connaît pas HTTP : le service la traduit en 422 avec le même {@code code}.
 */
public class ViolationRegle extends RuntimeException {

    private final String code;

    public ViolationRegle(String code, String message) {
        super(message);
        this.code = code;
    }

    /** Code stable, en MAJUSCULES_SOULIGNÉES, que le frontend peut tester. */
    public String code() {
        return code;
    }
}
