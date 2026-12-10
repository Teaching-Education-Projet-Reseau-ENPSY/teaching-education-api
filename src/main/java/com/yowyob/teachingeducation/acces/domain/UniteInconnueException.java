package com.yowyob.teachingeducation.acces.domain;

public class UniteInconnueException extends RuntimeException {
    public UniteInconnueException(String uniteId) {
        super("Unité inconnue : " + uniteId);
    }
}
