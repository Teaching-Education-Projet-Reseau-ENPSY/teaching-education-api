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

Le Kernel n'accepte **aucun** paramètre de durée (`ttlSeconds` est ignoré) : `GET /api/files/{id}/signed-url`
renvoie `{ "url" }` et fixe lui-même la validité du lien. L'API n'envoie aucun paramètre de durée et
n'applique **aucun plafond** sur l'URL Kernel. RNF-07 (15 minutes au plus) n'est donc plus garanti
de notre côté : à confirmer auprès de Yowyob.

Usages campus : `JUSTIFICATIF`, `RESSOURCE_CAMPUS`, `CONTENU`, `AVATAR`.
Fichiers publics (hors campus) : `CONTENU`, `AVATAR` et `JUSTIFICATIF` (pièces d'une demande de
reconnaissance M6, lues par les administrateurs de la plateforme via `ouvrirPublicApresControle`, après contrôle par M6).

Métadonnées FILE (`GET /api/files/{id}/metadata`) : propriétaire dans `uploadedByUserId`, type dans
`contentType`, organisation dans `organizationId` (il n'y a pas de `tenantId`). Si le Kernel ne
renvoie pas le propriétaire, le rattachement **accepte** le fichier sans contrôle d'appartenance.
Si `organizationId` et l'organisation Kernel de la session sont tous deux connus, ils doivent
coïncider.

## Notifications — `NotifierUseCase`

Modèles par module (à compléter avec eux) :

| Module | Modèles |
|---|---|
| M2 | `EXPORT_PRET` (compte public : l'archive de ses données est prête) |
| M3 | `INVITATION_MEMBRE`, `INSTITUTION_VERIFIEE`, `ABONNEMENT_ECHEANCE` |
| M4 | `RESSOURCE_DISPONIBLE` |
| M5 | `NOTE_PUBLIEE` |
| M6 | `COURS_SOUMIS` (administrateurs du campus), `COURS_DECIDE` (auteur), `DOCUMENT_DELIVRE` (titulaire), `RECONNAISSANCE_DECIDEE` (auteur) |
| M7 | `PAIEMENT_CONFIRME` |
| M9 | `FICHIER_REFUSE`, `SUPPORT_PLATEFORME` |

États d'envoi : `EN_ATTENTE`, `ENVOYEE`, `ECHEC`. Relance automatique. Échecs visibles sous
`GET /api/plateforme/admin/notifications-echec`.

Envoi Kernel : une requête `POST /api/notifications/deliveries` **par canal** (`IN_APP`, puis
`EMAIL` si l'e-mail est actif), avec `channel`, `body` (obligatoire), `subject` et `templateCode`.
L'état de chaque canal est persisté (`in_app_livre`, `email_livre`) : une relance ne renvoie que
les canaux encore en échec.

Ticket temps réel : exige `X-Institution-Id`. Le canal est l'`organisationKernelId` de
l'institution, lu via le port M3 `LireOrganisationKernelInstitutionUseCase`. L'appel Kernel est
`POST /api/realtime/tickets` avec `{ "channels": ["<organisationKernelId>"] }`. Si l'organisation
de la session diffère de celle de l'institution, le ticket est refusé. La réponse expose
`webSocketUrl` et `ticketExpiresAt` (pas de champ `ticket`).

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
