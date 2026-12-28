# Façades M9 — fichiers et notifications

Les modules **ne doivent jamais** injecter `FileKernelClient` ni `NotificationKernelClient`.
Ils injectent les ports d'entrée du module `plateforme`.

## Fichiers — `GererFichiersUseCase`

1. Le navigateur téléverse via le BFF (`POST /api/kernel/api/files`).
2. L'API vérifie les métadonnées FILE (`GET /api/files/{id}/metadata`) puis rattache.
3. Lecture REST : **propriétaire ou administrateur d'institution**. Les autres accès passent par
   `ouvrirApresControle` (M4, M5, M8) après contrôle du droit.
4. Contrôle avant usage par un autre module : `trouverApresControle(fichierId, institutionId)` renvoie
   le fichier rattaché (public si `institutionId` est nul) sans délivrer de lien. M6 s'en sert au dépôt
   du contenu d'une unité : propriétaire = celui qui dépose, usage `CONTENU` (ou `RESSOURCE_CAMPUS`
   dans un cours de campus). L'aperçu public passe par `ouvrirPublicApresControle`.

Durée max des liens : 15 minutes.

Usages campus : `JUSTIFICATIF`, `RESSOURCE_CAMPUS`, `CONTENU`, `AVATAR`.
Fichiers publics (hors campus) : `CONTENU`, `AVATAR` et `JUSTIFICATIF` (pièces d'une demande de
reconnaissance M6, lues par les administrateurs de la plateforme via `ouvrirPublicApresControle`, après contrôle par M6).

Si le Kernel ne renvoie pas le propriétaire dans les métadonnées, le rattachement **accepte** le
fichier sans contrôle d'appartenance (seul le tenant est vérifié s'il est présent). À revalider
quand le core FILE sera testable.

## Notifications — `NotifierUseCase`

Modèles par module (à compléter avec eux) :

| Module | Modèles |
|---|---|
| M3 | `INVITATION_MEMBRE`, `INSTITUTION_VERIFIEE`, `ABONNEMENT_ECHEANCE` |
| M4 | `RESSOURCE_DISPONIBLE` |
| M5 | `NOTE_PUBLIEE` |
| M6 | `COURS_SOUMIS` (administrateurs du campus), `COURS_DECIDE` (auteur), `DOCUMENT_DELIVRE` (titulaire), `RECONNAISSANCE_DECIDEE` (auteur) |
| M7 | `PAIEMENT_CONFIRME` |
| M9 | `FICHIER_REFUSE`, `SUPPORT_PLATEFORME` |

États d'envoi : `EN_ATTENTE`, `ENVOYEE`, `ECHEC`. Relance automatique. Échecs visibles sous
`GET /api/plateforme/admin/notifications-echec`.

Ticket temps réel : exige `X-Institution-Id`.

Préférences : `PUT /api/plateforme/notifications/preferences/{modele}` pour couper l'e-mail.

## Paramètres (M7 / M8)

`LireParametresCommerciauxUseCase` : commission (%) et seuil de versement (FCFA) **en vigueur** à un instant.
Une date d'effet antérieure à maintenant est refusée. Les valeurs par défaut sont dans
`application.yml` (`teaching.plateforme.*`), à valider avec le métier.

## Journal

`JournaliserUseCase` pour les actions sensibles des autres modules.

## Accès support (CU45 / CU46)

`POST /api/plateforme/support` (admin plateforme) notifie les administrateurs de l'institution.
Acceptation / refus par l'admin d'institution. Fermeture anticipée :
`POST /api/plateforme/support/{id}/fermeture` (demandeur ou admin d'institution). Durée 24 h,
expiration journalisée (`SUPPORT_EXPIRE`).

Liste institution : `GET /api/plateforme/support`.
Liste des demandes de l'admin plateforme : `GET /api/plateforme/support/demandes`.

Les modules injectent **`AccesSupportActifPort.actif(institutionId)`**. S'il y a un accès
`ACCEPTE` non expiré, ils peuvent laisser l'administrateur de la plateforme consulter les données
de l'institution. Ils **refusent les notes** si `notesAutorisees` est false, et **les copies** si
`copiesAutorisees` est false.
