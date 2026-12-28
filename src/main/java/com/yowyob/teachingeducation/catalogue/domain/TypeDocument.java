package com.yowyob.teachingeducation.catalogue.domain;

/** Les deux documents délivrés (RF-CRT-01, D4) : distincts, chacun unique par titulaire et version. */
public enum TypeDocument {
    ATTESTATION_SUIVI("Attestation de suivi"),
    CERTIFICAT_REUSSITE("Certificat de réussite");

    private final String libelle;

    TypeDocument(String libelle) {
        this.libelle = libelle;
    }

    public String libelle() {
        return libelle;
    }
}
