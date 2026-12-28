# Matrice des capacités du Kernel Yowyob — version 1

Livrable du jalon du 29 janvier 2027 (M1 et M10). Pour chaque besoin de Teaching/Education : le core
du Kernel et le point d'API qui y répondent, si le besoin est couvert, s'il est testé, et la solution
de repli.

- **Source** : `API_USAGE.md` (points d'API extraits des contrôleurs du Kernel, commit `51a08ae140ae`),
  cahier des charges v3, répartition du développement ; guides Yowyob reçus le 17/12/2026, résumés dans
  `docs/kernel/connexion-sso.md` (connexion) et `docs/kernel/caisse-yowyob.md` (paiement).
- **Version 1 (9 décembre 2026)** : établie sur la documentation. La colonne « Testé » se remplit en
  lançant la sonde `SondeCapacitesKernelTest` (lecture seule, voir § 3), puis par les tests de chaque
  membre sur son parcours.
- **Version 1.2 (25 décembre 2026)** : nos applications sont sur le **Kernel de développement**
  (`https://kernel-core-dev.yowyob.com`) et y sont acceptées ; appels de notre API vérifiés contre la
  spécification OpenAPI publique (`{KERNEL_BASE_URL}/v3/api-docs`), voir § 4 ; décisions sur le vendeur et
  la commission : ventes par séquestre (question 10), libération immédiate et sans avoir (27/12) ; plans Yowyob (K16b).
- **Version 1.1 (17 décembre 2026)** : connexion par SSO YowAuth (K01, K04, K01b, K01c) et paiement par
  la caisse YowYob Payment (K27 à K31), d'après les guides Yowyob. Questions 1 et 2 du § 2 tranchées,
  questions 8 à 11 ajoutées.

**Couvert** : **Oui** — le point d'API existe et répond au besoin ; **Partiel** — il existe mais une
partie du besoin reste chez nous ou est à confirmer ; **Non** — aucun point d'API ; **Chez nous** —
choix de conception de le faire dans notre API.

**Testé** : **Code** — appelé par notre code et vérifié avec un Kernel simulé ; **Sonde** — à confirmer
par la sonde (identifiant `Kxx`) ; **Parcours** — à vérifier en conditions réelles par le membre
responsable.

## 1. Matrice

### AUTH — identités et jetons

| Id | Besoin (exigence) | Membre | Point d'API | Couvert | Testé | Repli |
|---|---|---|---|---|---|---|
| K01 | Connexion publique et campus, renouvellement, déconnexion (RF-CPT-01) | M2 | **SSO YowAuth** : `GET {YOWAUTH_URL}/authorize` (code d'autorisation + PKCE), `POST /oauth2/token`, puis `/api/auth/refresh`, `/api/auth/logout` et `GET {YOWAUTH_URL}/logout`. Yowyob interdit désormais aux fronts de gérer eux-mêmes la connexion : `POST /api/auth/login` n'est plus à utiliser par le web | Oui | Parcours | — |
| K01b | Adresse de retour du web | M1, M2 | déclarée **par nous** sur DevStarter, pour l'application `teaching-education-web-…` (comparaison exacte ; `http` toléré pour `localhost`) | Oui | Parcours | — (sans elle, pas de SSO) |
| K01c | Passer d'une application Yowyob à l'autre, changer d'organisation | M2 | `GET /api/auth/me/contexts`, `POST /api/auth/switch-context` ; lanceur d'applications | Oui (facultatif pour nous) | — | Lien `/api/auth/sso/start?prompt=select_account` |
| K02 | Validation des jetons par l'API à chaque requête (RF-CPT-02) | M1 | `GET /.well-known/jwks.json` (signature, émetteur, expiration, tenant) | Oui | Code (clé de test), Sonde | Introspection `POST /oauth2/introspect` |
| K03 | Profil de l'utilisateur connecté | M2 | `GET /api/users/me` | Oui | Sonde (jeton requis), Parcours | — |
| K04 | Création de compte, vérification de l'e-mail, MFA, mot de passe oublié (RF-CPT-01) | M2 | **faits par YowAuth** : bouton « Créer un compte » vers `/api/auth/sso/start?prompt=create` ; le web n'a plus d'écrans pour cela | Oui | Parcours | — |
| K05 | Création des comptes campus à l'import CSV (RF-INS-02) | M3 | `POST /api/auth/register` | **Partiel** : création au nom de l'application, en masse, et envoi de l'invitation à confirmer | Parcours | Invitation par ORGANIZATION (`/api/employees/invite`) ; sinon inscription de l'étudiant par lien d'invitation chez nous |
| K05b | Fermer les sessions d'un utilisateur suspendu (CU51) | M9 | aucun ; seul `POST /api/auth/logout` (session courante) | **Non** | — | **En place** : `SuspensionFilter` refuse toute requête (403 `COMPTE_SUSPENDU`), les jetons expirent d'eux-mêmes |
| K05c | Supprimer le compte d'un utilisateur (CU02, RGPD ; contrat `comptes.yaml`) | M2 | aucun : la spécification (vérifiée le 10/12/2026) n'expose pas de suppression de compte. `DELETE /api/auth/me/spaces/{tenantId}` (après `POST …/deletion-challenge`) supprime un *espace* possédé, pas un compte | **Non** | — | Suppression chez nous : droits clos, données anonymisées, événement `comptes.compte.supprime` ; demande consignée pour le Kernel ; le jeton reste valide jusqu'à son expiration, l'API doit donc refuser les jetons d'un compte supprimé (même mécanisme que K05b) |

### ROLES — rôles

| Id | Besoin | Membre | Point d'API | Couvert | Testé | Repli |
|---|---|---|---|---|---|---|
| K06 | Rôles campus (administrateur, formateur, étudiant) | M1, M3 | `GET/POST /api/roles` | **Chez nous** : les rôles campus sont dans notre base (`autorisation_role_campus`), contrôlés à chaque requête | Code | Miroir facultatif dans ROLES |
| K07 | Attribution des rôles | M3 | `GET/POST /api/roles/assignments` | Chez nous | Code, Sonde | — |

### ORGANIZATION — institutions

| Id | Besoin | Membre | Point d'API | Couvert | Testé | Repli |
|---|---|---|---|---|---|---|
| K08 | Inscription d'une institution = organisation Kernel (RF-INS-01) | M3 | `POST /api/organizations`, `GET /api/organizations/search` | Oui | Sonde, Parcours | — |
| K09 | Lecture d'une organisation | M3 | `GET /api/organizations/{organizationId}` | Oui | Sonde | — |
| K10 | Décisions de vérification : valider, refuser, suspendre, rouvrir (RF-INS-01) | M3 | `POST /api/organizations/{id}/approve`, `/reject`, `/suspend`, `/reopen`, `/close` | Oui | Parcours | États tenus aussi chez nous (source de vérité métier) |
| K11 | Invitation des formateurs (RF-INS-02) | M3 | `POST /api/employees/invite`, `/invitations/accept`, `/{membershipId}/resend-invitation` | Oui | Parcours | — |
| K12 | Membres d'une institution | M3 | `GET /api/employees` | Oui | Sonde | Liste tenue chez nous |

### KYC et gouvernance documentaire

| Id | Besoin | Membre | Point d'API | Couvert | Testé | Repli |
|---|---|---|---|---|---|---|
| K13 | Vérification d'identité du représentant légal (RF-INS-01) | M3 | `POST /api/kyc/verify` (droit `KYC` à demander) | **Partiel** : droit à obtenir | Parcours | Revue manuelle des pièces par l'administrateur de la plateforme |
| K14 | Revue des justificatifs (institution, reconnaissance) | M3, M6 | `POST /api/document-governance/documents/{id}/reviews` | **Partiel** : à vérifier | Parcours | États de revue tenus chez nous |

### PLAN — abonnements

| Id | Besoin | Membre | Point d'API | Couvert | Testé | Repli |
|---|---|---|---|---|---|---|
| K15 | Abonnement d'une institution, tranches (RF-ABO-01) | M3 | `GET /api/plans`, `POST /api/plans/{code}/purchase` | **Partiel** : tranches et supplément au prorata (modèle mathématique, chap. 5) calculés chez nous | Sonde, Parcours | Abonnement de test activé par paiement de test ou enregistrement manuel (exigé au jalon) |
| K16b | Plans et limites d'usage d'une institution (cahier « Plans et limites d'usage », déc. 2026) | M3, M1 | le Kernel donne le plan et ses limites (`GET /api/client-applications/me`) ; nous **comptons** nos objets, refusons en **402** `plan_limit_reached` et exposons `GET /api/<app>/usage` | Partiel : nos compteurs sont à déclarer sur DevStarter | — | Abonnement tenu chez nous (K15) tant que les plans ne sont pas créés |
| K16 | Souscriptions et renouvellement (RF-ABO-02) | M3 | `GET /api/plans/subscriptions`, `/api/plans/{planCode}/auto-renewal`, `/renewal-orders` | Partiel | Sonde | Échéances et fin d'abonnement calculées chez nous (tâche quotidienne) |

### FILE — fichiers (uniquement par la façade de M9)

| Id | Besoin | Membre | Point d'API | Couvert | Testé | Repli |
|---|---|---|---|---|---|---|
| K17 | Téléversement présigné, type et taille contrôlés (RF-STO-01) | M9 | `POST /api/files` | Oui | Parcours | — |
| K17b | Téléversement **avec reprise** (expérience réseau O7) | M9, M10 | non documenté | **Non** (à vérifier) | — | Découpage en morceaux côté client, assemblage côté API |
| K18 | Métadonnées réelles avant rattachement (type, taille, propriétaire) | M9 | `GET /api/files/{fileId}/metadata` | Oui | Code, Sonde | — |
| K19 | Liens signés de 15 min au plus (RNF-07) | M9, M8 | `GET /api/files/{fileId}/signed-url` | Oui (aucun paramètre de durée : le Kernel fixe la sienne) | Code, Sonde | **Non garanti** : nous ne pouvons plus plafonner la durée ; durée du Kernel à demander à Yowyob (§ 2, question 6) |
| K20 | Fichiers publics (aperçus, avatars) | M6 | `GET /api/public/files/{tenantId}/{fileId}` | Oui | Parcours | — |
| K21 | Lecture vidéo à qualité adaptative (expérience O7) | M8, M10 | `GET /api/files/{fileId}/content` ; découpage HLS non documenté | **Partiel** | Parcours | Plusieurs qualités préparées, requêtes `Range` |

### NOTIFICATION — notifications (uniquement par la façade de M9)

| Id | Besoin | Membre | Point d'API | Couvert | Testé | Repli |
|---|---|---|---|---|---|---|
| K22 | Modèles de messages (RF-NOT-01) | M9 | `GET/POST /api/notifications/templates` | Oui | Sonde | Titre et corps envoyés à chaque envoi |
| K23 | Envoi par e-mail : fournisseur configuré | M9 | `GET/POST /api/notifications/providers` | Oui (configuration à faire) | Sonde | — |
| K24 | Envoi e-mail et in-app (RF-NOT-01) | M9 | `POST /api/notifications/deliveries` | Oui | Code, Sonde | Copie locale + nouvel essai (déjà en place) |
| K25 | Boîte de réception in-app, lu / non lu | M9 | `GET /api/notifications/inbox`, `POST /inbox/{deliveryId}/read` | Oui | Parcours | Boîte tenue chez nous (déjà en place) |
| K26 | Temps réel, un canal par institution (RNF-11) | M9 | `POST /api/realtime/tickets` | **Partiel** : le canal est l'`organisationKernelId` de l'institution (M3) ; le Kernel doit refuser le canal d'une autre organisation. Reprise par curseur (O7) à vérifier | Code, Parcours | Rafraîchissement périodique de la boîte |
| K26b | Préférences de notification | M9 | `/api/notifications/preferences`, `/preferences/me` | Oui | Parcours | Tenues chez nous (déjà en place) |

### PAYMENT — paiements, portefeuilles, versements

| Id | Besoin | Membre | Point d'API | Couvert | Testé | Repli |
|---|---|---|---|---|---|---|
| K27 | Paiement d'une commande par **séquestre** (RF-VTE-03 ; décision du 25/12) | M7 | `POST /api/payments/escrows/challenge` puis `POST /api/payments/escrows`, **avec le jeton de l'acheteur** et le code qu'il reçoit : `payerWalletId` (`GET /api/payments/wallets/mine`), `currency` `XAF`, `subjectType` / `subjectId` (la commande), `shares` = `MERCHANT` (portefeuille de l'organisation du vendeur) + `PLATFORM` (portefeuille de la plateforme) | Oui | Parcours | Paiement simulé (`VENTE_MODE_PAIEMENT=SIMULE`) ; caisse YowYob Payment (`docs/kernel/caisse-yowyob.md`) si le séquestre nous est refusé |
| K28 | Règlement par l'acheteur (RF-VTE-03) | M7 | l'acheteur paie **avec son portefeuille Yowyob**, sur **notre** écran (saisie du code de confirmation) ; le mobile money (MyCoolPay) ne sert qu'à recharger ce portefeuille | Oui | Parcours | Solde insuffisant : renvoi vers la recharge du portefeuille |
| K29 | Confirmation du paiement et rapprochement (RNF-03) | M7 | réponse de `POST /escrows` (séquestre tenu) ; relecture `GET /api/payments/escrows/{id}` ou `GET /api/payments/escrows?subjectType=…&subjectId=…` | Oui | Parcours | Aucun double débit (`docs/kernel/sequestre.md`, « Double paiement ») : une tentative à la fois par commande, jamais de nouvel essai automatique d'un `POST` d'argent (relecture d'abord), rattrapage des commandes restées en cours ; un séquestre tenu publie `vente.paiement.confirme` une seule fois |
| K30 | Encaissement du vendeur et commission de la plateforme (RF-VTE-05) | M7, M8 | `POST /api/payments/escrows/{id}/release` par **notre compte de service** : chaque part va à son portefeuille, la commission (`PLATFORM`) est prélevée automatiquement | Oui (compte de service à obtenir, question 10) | Parcours | Le registre (K39) constate les parts libérées ; il ne facture rien au vendeur |
| K31 | Retrait par le vendeur (RF-VTE-05) | M8 | aucun appel chez nous : le vendeur retire sa part depuis son portefeuille Yowyob ; il ne reçoit jamais la commission | Oui | — | — |
| K32 | Remboursement d'un doublon ou d'une panne | M7, M8 | `POST /api/payments/escrows/{id}/refund` (remboursement **total** seulement, compte de service) ; parts **figées** après la mise en séquestre ; gel (`/freeze`, `/unfreeze`) non utilisé, la libération étant immédiate | Oui | Parcours | Un séquestre par vendeur, pour qu'un remboursement total ne touche qu'un vendeur |
| K33 | Tarification dégressive de nos cours | M7 | (`/api/admin/commerce/bundle-discounts` vise les services Yowyob, pas nos cours) | **Chez nous** | Code (tests de propriétés T1–T6) | — |
| K33b | Remboursement à la demande de l'acheteur | — | — | **Sans objet** : paiement définitif, libération immédiate (décision du 27/12) ; seul un doublon ou une panne est remboursé (K32) | — | Pas d'avoir : abandonné le 27/12 |

### ADMINISTRATION

| Id | Besoin | Membre | Point d'API | Couvert | Testé | Repli |
|---|---|---|---|---|---|---|
| K34 | Journal d'audit (RF-ADM-01, RNF-07 : utilisateur, date, IP) | M9 | `GET /api/administration/audit` | **Partiel** : lecture du journal Kernel | Sonde | **En place** : journal local avec IP et filtres |
| K35 | Utilisateurs et rôles plateforme | M9 | `GET /api/administration/users`, `/users/{userId}/roles` | Partiel | Sonde | Rôles plateforme tenus chez nous |
| K35b | Suspendre un utilisateur (CU51) | M9 | aucun point d'API de suspension | **Non** | — | **En place** : suspension locale (voir K05b) |

### Besoins traités entièrement chez nous

| Id | Besoin | Membre | Raison |
|---|---|---|---|
| K36 | Recherche plein texte du catalogue | M6 | le Kernel n'en fournit pas : PostgreSQL |
| K37 | Événements entre modules, une seule création de droit par paiement | M1 | boîte d'envoi et de réception (`shared/evenement`), testé |
| K38 | Moyennes, crédits, bulletins et certificats PDF | M5, M6 | règles métier du projet |
| K39 | Registre des revenus en partie double, commissions, partenariats | M8 | règles métier du projet |
| K40 | Isolation des institutions (RNF-06) | M1 | contrôle à chaque requête, testé |

## 2. Points à faire trancher (titulaire du compte Yowyob ou équipe du Kernel)

1. ~~**Mobile Money (K28)**~~ **Tranché (17/12)** : l'acheteur paie avec son portefeuille Yowyob sur
   la page de caisse ; le mobile money sert à recharger ce portefeuille (`docs/kernel/caisse-yowyob.md`).
2. ~~**Confirmation des paiements (K29)**~~ **Tranché (17/12)** : oui, par `webhookUrl` (non signé), à
   doubler d'une relecture de la session ; l'interrogation reste le filet de sécurité.
3. **Comptes campus en masse (K05)** : une application peut-elle créer des comptes et envoyer
   l'invitation, sans mot de passe saisi par nous ?
4. **Droits à demander** : `KYC`, `ORGANIZATION`, `NOTIFICATION` pour la ClientApplication
   `teaching-education-api`.
5. **Temps réel (K26)** : cloisonnement d'un canal par organisation, et reprise après coupure.
   À vérifier : le Kernel refuse un ticket pour le canal d'une autre organisation.
6. **Fichiers (K17b, K19, K21)** : téléversement avec reprise, **durée de validité** du lien signé
   (aucun paramètre de durée n'est accepté : est-elle de 15 minutes au plus, comme l'exige RNF-07 ?),
   lecture partielle (`Range`) des vidéos.
7. **Suppression d'un compte (K05c)** : comment supprimer, ou au moins désactiver, le compte Kernel
   d'un utilisateur qui exerce son droit à l'effacement (RGPD) ? Faut-il le demander à l'équipe du
   Kernel au cas par cas ? Et peut-on révoquer toutes ses sessions ?
8. ~~**Validation des applications**~~ **Tranché (25/12)** : nos deux applications sont validées sur le
   **Kernel de développement** `https://kernel-core-dev.yowyob.com` (YowAuth : `https://auth-dev.yowyob.com`).
   Le Kernel de production refuse nos clés (401 sans corps). `GET /api/client-applications/me` répond 200 :
   `tenantId` nul ; services ouverts : ORGANIZATION, SETTINGS, NOTIFICATION (et KYC pour l'API). Une connexion
   par formulaire exige un tenant (`TENANT_REQUIRED`) : avec le SSO, il vient du jeton.
9. ~~**Adresses de retour (K01b)**~~ **Tranché** : nous les déclarons nous-mêmes sur DevStarter
   (`http://localhost:3000/auth/callback` en développement, puis l'adresse https de production).
10. **Vendeur et commission (K27 à K32)** — décisions du 25/12 :
    - **chaque formateur indépendant a sa propre organisation Yowyob** (`POST /api/organizations` avec
      `isIndividualBusiness: true`) ; son portefeuille reçoit la part `MERCHANT` ;
    - **chaque vente passe par le séquestre du Kernel**, avec une part `MERCHANT` (vendeur) et une part
      `PLATFORM` (nous) : la commission est prélevée automatiquement à la libération. C'est le mécanisme
      que TiiBnTick utilise depuis le 26/11/2026 (`yowyob/tiibntick-core`, décision D-094). L'option
      « commission facturée au vendeur » est abandonnée.
    - **À demander à Yowyob** : (a) un **compte de service** pour `teaching-education-api-…`, avec le droit
      de libérer, rembourser et geler nos séquestres, et son tenant ; (b) confirmer qu'un séquestre sans
      part `COURIER` est accepté ; (c) ouvrir le **portefeuille de la plateforme** (part `PLATFORM`).
11. **Tenant de l'acheteur (K28)** : l'acheteur doit être connecté dans le tenant de la session. Un
    apprenant inscrit par YowAuth est-il dans le même tenant que notre application ?

12. ~~**Retrait bloqué tant que la commission n'est pas payée**~~ **Sans objet (25/12)** : avec le séquestre,
    le vendeur ne reçoit que sa part ; aucune commission n'est à recouvrer. Une application ne peut de toute
    façon pas bloquer le retrait d'un portefeuille Yowyob.
13. ~~**Tenant des appels de l'application**~~ **Résolu (26/12)** : Yowyob confirme que le tenant de
    `KERNEL_TENANT_ID` (`11111111-1111-1111-1111-111111111111`, déjà dans les `.env.example`) est le bon. Il
    sert aux appels sans utilisateur (rattrapage des organisations, compte de service) et à la création des
    organisations des institutions et des formateurs. L'API refusant tout jeton d'un autre tenant
    (`SECURITE_VERIFIER_TENANT=true`), **à vérifier au premier essai SSO** : le `tenant_id` renvoyé par YowAuth
    doit être ce même tenant.

## 3. Remplir la colonne « Testé »

La sonde appelle **en lecture seule** (GET) un point d'API par capacité, au nom de l'application, et
écrit le résultat dans `target/sonde-kernel.md`. Elle ne crée, ne modifie ni ne supprime rien. Elle est
ignorée par défaut (et donc en CI) ; la clé n'est jamais écrite dans le rapport.

```bash
set -a; . ./.env; set +a          # vos variables KERNEL_*, jamais commitées
KERNEL_SONDE=true mvn -q test -Dtest=SondeCapacitesKernelTest
cat target/sonde-kernel.md
```

Lecture : **2xx** accessible ; **400/404** point atteint (objet de test inexistant — un 404 peut aussi
signifier que le chemin n'existe pas : à confirmer) ; **401/403** jeton utilisateur ou droit requis ;
**5xx** ou injoignable : indisponible. Reportez ensuite le résultat dans la colonne « Testé ».
Les capacités qui écrivent (paiement, envoi, création d'organisation) sont vérifiées par chaque
membre sur son parcours, dans le tenant de test.

## 4. Appels de notre API vérifiés contre la spécification (25/12/2026)

Source : `https://kernel-core-dev.yowyob.com/v3/api-docs`. Toutes les réponses du Kernel sont enveloppées
(`{ success, data, message, errorCode }`) : `KernelServiceClient` rend désormais `data` seul et garde
`errorCode` dans `KernelApiException.code()`.

| Appel | Module | Écart avec la spécification | À faire |
|---|---|---|---|
| `GET /api/files/{id}/metadata` (K18) | M9 | propriétaire dans `uploadedByUserId` ; pas de `tenantId` mais `organizationId` ; type dans `contentType` | **fait** : `MetadonneesFichier` lit ces champs |
| `GET /api/files/{id}/signed-url` (K19) | M9 | aucun paramètre de durée (`ttlSeconds` ignoré) ; réponse `{ url }` | **fait** : appel sans paramètre, lecture de `url` |
| `POST /api/notifications/deliveries` (K24) | M9 | attend **un** `channel` (`EMAIL`, `IN_APP`…), `body` obligatoire, `subject`, `templateCode` | **fait** : une requête par canal, champs Kernel |
| `POST /api/realtime/tickets` (K26) | M9 | corps `{ channels: [...] }` ; réponse `webSocketUrl`, `ticketExpiresAt` ; pas de champ `ticket` | **fait** : corps et lecture alignés |
| `POST /api/auth/users/{id}/revoke-sessions` (K05b) | M9 | **n'existe pas** | **fait** : appel retiré ; `SuspensionFilter` suffit (K05b) |
| `POST /api/organizations` (K08) | M3 | obligatoires : `businessActorId`, `code`, `shortName`, `longName`, `service` ; nous envoyons `name`, `country`, `type` | corriger le corps |
| `POST /api/kyc/verify` (K13) | M3 | attend un **fichier** (`multipart`, champ `file`) ; réponse `isValid`, `holderName`, `documentNumber` ; nous envoyons du JSON et lisons `verified` | envoyer la pièce, lire `isValid` et comparer `holderName` |
| `POST /api/payments/checkout-sessions`, `guest-checkout/{id}/mobile-money` (`PaiementKernel`) | M7 | remplacés par le séquestre (K27) | à réécrire par M7 (`docs/kernel/sequestre.md`) |
| `approve`, `reject`, `suspend`, `reopen`, `close` (K10), `POST /api/files` | M3, M5 | conformes | — |

