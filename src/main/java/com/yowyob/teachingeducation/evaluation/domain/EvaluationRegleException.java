package com.yowyob.teachingeducation.evaluation.domain;

/**
 * Exception métier pure du domaine évaluation, traduite en erreur HTTP 422 par la couche
 * application.
 */
public class EvaluationRegleException extends IllegalStateException {

    private final String code;

    public EvaluationRegleException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String code() {
        return code;
    }
}
