package com.yowyob.teachingeducation.exemple.adapter.out.persistence;

import java.time.Instant;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

/** Ligne de la table {@code exemple_memo} ; le préfixe de table est le nom du module. */
@Table("exemple_memo")
record MemoEntity(@Id UUID id, UUID institutionId, String titre, String contenu, String auteurId, Instant creeLe) {
}
