# Façades M9 — fichiers et notifications

Les modules **ne doivent jamais** injecter `FileKernelClient` ni `NotificationKernelClient`.
Ils injectent les ports d'entrée du module `plateforme`.

## Fichiers — `GererFichiersUseCase`

1. Le navigateur téléverse via le BFF (`POST /api/kernel/api/files`).
2. L'API vérifie les métadonnées FILE (`GET /api/files/{id}/metadata`) puis rattache.
3. Lecture REST : **propriétaire ou administrateur d'institution**. Les autres accès passent par
   `ouvrirApresControle` (M4, M5, M8) après contrôle du droit.

Durée max des liens : 15 minutes.

Usages campus : `JUSTIFICATIF`, `RESSOURCE_CAMPUS`, `CONTENU`, `AVATAR`.
Fichiers publics : seulement `CONTENU` et `AVATAR`.

## Notifications — `NotifierUseCase`

Modèles par module (à compléter avec eux) :

| Module | Modèles |
|---|---|
| M3 | `INVITATION_MEMBRE`, `INSTITUTION_VERIFIEE`, `ABONNEMENT_ECHEANCE` |
| M4 | `RESSOURCE_DISPONIBLE` |
| M5 | `NOTE_PUBLIEE` |
| M7 | `PAIEMENT_CONFIRME` |
| M9 | `FICHIER_REFUSE`, `SUPPORT_PLATEFORME` |

États d'envoi : `EN_ATTENTE`, `ENVOYEE`, `ECHEC`. Relance automatique. Échecs visibles sous
`GET /api/plateforme/admin/notifications-echec`.

Ticket temps réel : exige `X-Institution-Id`.

Préférences : `PUT /api/plateforme/notifications/preferences/{modele}` pour couper l'e-mail.

## Paramètres (M7 / M8)

`LireParametresCommerciauxUseCase` : commission (%) et seuil de versement (FCFA) **en vigueur** à un instant.

## Journal

`JournaliserUseCase` pour les actions sensibles des autres modules.

## Accès support (CU45 / CU46)

`POST /api/plateforme/support` (admin plateforme) puis acceptation/refus par l'admin d'institution.
Durée 24 h, journalisé.
