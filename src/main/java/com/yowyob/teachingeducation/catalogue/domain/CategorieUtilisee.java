package com.yowyob.teachingeducation.catalogue.domain;

/** Catégorie utilisée par au moins une formation publique publiée, et le nombre de ces formations. */
public record CategorieUtilisee(String categorie, long formations) {
}
