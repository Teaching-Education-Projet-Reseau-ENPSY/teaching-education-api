# API Usage — teaching-education-api

Ce projet a été généré comme consommateur du Kernel Yowyob.

## Configuration requise

| Variable | Rôle |
| --- | --- |
| KERNEL_BASE_URL / NEXT_PUBLIC_API_URL / EXPO_PUBLIC_API_URL | URL publique du Kernel ou du backend proxy. |
| KERNEL_CLIENT_ID / NEXT_PUBLIC_KERNEL_CLIENT_ID / EXPO_PUBLIC_KERNEL_CLIENT_ID | Identifiant ClientApplication. |
| KERNEL_API_KEY | Secret serveur uniquement. Ne jamais exposer côté navigateur ou mobile. |
| KERNEL_TENANT_ID / NEXT_PUBLIC_KERNEL_TENANT_ID / EXPO_PUBLIC_KERNEL_TENANT_ID | Tenant cible. |

## Services consommés

| Service | Chemin conventionnel | Rôle |
| --- | --- | --- |
| auth | /api/auth | Authentification, tokens et sessions. |
| roles | /api/roles | Rôles, permissions et contrôles d’accès. |
| administration | /api/administration | Administration transversale de plateforme. |
| organization | /api/organizations | Organisations, tenants, membres et structures. |
| kyc | /api/kyc | Vérification d’identité et conformité. |
| file | /api/files | Fichiers, stockage et métadonnées. |
| notification | /api/notifications | Notifications email, SMS, push et événements. |
| payment | /api/payments | Paiements, wallets et transactions. |
| billing | /api/billing | Facturation, plans et cycles de paiement. |
| search | /api/search | Recherche globale cross-module (index Elasticsearch alimenté par les événements métier). |

## Endpoints de départ par service

### AUTH — Auth
- `POST /api/auth/sign-up`
- `POST /api/auth/discover-contexts`
- `POST /api/auth/login`
- `POST /api/auth/refresh-token`

### ROLES — Roles
- `GET /api/roles`
- `POST /api/roles`
- `POST /api/roles/{id}/assign`

### ADMINISTRATION — Administration
- `GET /api/administration/roles`
- `POST /api/administration/roles/defaults`
- `GET /api/administration/permissions`

### ORGANIZATION — Organization
- `GET /api/organizations/my`
- `POST /api/organizations`
- `POST /api/organizations/{id}/approve`

### KYC — KYC
- `POST /api/kyc/documents`
- `GET /api/kyc/verifications`

### FILE — File
- `POST /api/files`
- `GET /api/files/{id}`
- `POST /api/files/{id}/links`

### NOTIFICATION — Notification
- `GET /api/notifications`
- `POST /api/notifications`
- `PATCH /api/notifications/{id}/read`

### PAYMENT — Payment
- `POST /api/payment/orders`
- `POST /api/payments/wallets`
- `POST /api/payments/wallets/{walletId}/recharge`

### BILLING — Billing
- `GET /api/plans`
- `POST /api/billing/service-bundles/quote`
- `POST /api/billing/service-bundles/checkout`

### SEARCH — Search
- `GET /api/search`

## Fichiers générés

- `src/main/java/com/yowyob/teachingeducation/adapter/out/kernel/KernelWebClientConfiguration.java`
- `src/main/java/com/yowyob/teachingeducation/adapter/out/kernel/AuthKernelClient.java`
- `src/main/java/com/yowyob/teachingeducation/adapter/out/kernel/RolesKernelClient.java`
- `src/main/java/com/yowyob/teachingeducation/adapter/out/kernel/AdministrationKernelClient.java`
- `src/main/java/com/yowyob/teachingeducation/adapter/out/kernel/OrganizationKernelClient.java`
- `src/main/java/com/yowyob/teachingeducation/adapter/out/kernel/KycKernelClient.java`
- `src/main/java/com/yowyob/teachingeducation/adapter/out/kernel/FileKernelClient.java`
- `src/main/java/com/yowyob/teachingeducation/adapter/out/kernel/NotificationKernelClient.java`
- `src/main/java/com/yowyob/teachingeducation/adapter/out/kernel/PaymentKernelClient.java`
- `src/main/java/com/yowyob/teachingeducation/adapter/out/kernel/BillingKernelClient.java`
- `src/main/java/com/yowyob/teachingeducation/adapter/out/kernel/SearchKernelClient.java`

## Règle importante

Les chemins ci-dessus sont les conventions de départ. Si un module Kernel expose un préfixe différent, modifier le client généré correspondant sans changer la structure du projet.
