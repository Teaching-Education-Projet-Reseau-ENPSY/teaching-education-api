package com.yowyob.teachingeducation.catalogue.domain;

/** Section ou unité absente de la version : traduite en 404 par le service. */
public class ElementIntrouvable extends RuntimeException {

    public ElementIntrouvable(String message) {
        super(message);
    }
}
