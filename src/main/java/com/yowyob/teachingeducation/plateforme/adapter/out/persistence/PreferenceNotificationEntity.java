package com.yowyob.teachingeducation.plateforme.adapter.out.persistence;

import com.yowyob.teachingeducation.shared.isolation.PorteeGlobale;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

@Table("plateforme_preference_notification")
@PorteeGlobale(raison = "Préférences de notification d'un compte, hors institution.")
record PreferenceNotificationEntity(@Id String id, String utilisateurId, String modele, boolean emailActif) {
}
