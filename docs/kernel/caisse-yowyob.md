# Paiement par la caisse YowYob Payment — ce que cela change pour Teaching/Education

> **Remplacé le 25/12/2026 pour nos ventes de cours** : nous passons par le séquestre du Kernel
> (`docs/kernel/sequestre.md`), qui prélève la commission de la plateforme. La caisse ci-dessous reste le
> repli si le séquestre nous est refusé.

Résumé, pour notre projet, du guide Yowyob « Caisse Yowyob — intégration d'une plateforme » reçu le
17/12/2026. Matrice : K27 à K31. Module concerné : `vente` (M7), puis `acces` et le registre des
revenus (M8).

## Le parcours

1. **Notre API crée la session**, serveur à serveur, avec la clé de l'application. Le prix est fixé
   par notre API, jamais par le navigateur.
2. **Le web ouvre la caisse** (`checkoutUrl`) en popup ou en redirection.
3. **L'acheteur paie avec son portefeuille Yowyob** (personnel, ou celui de son organisation). Il
   confirme par un code de validation. Si son solde est insuffisant, il recharge son portefeuille par
   mobile money, puis revient payer.
4. **Le Kernel transfère le montant au portefeuille de l'organisation vendeuse.** L'argent ne passe
   jamais par la plateforme.
5. **Le Kernel nous prévient** (rappel `webhookUrl`), et le navigateur reçoit un message
   `yowyob-checkout`. Aucun des deux n'est signé : **notre API relit la session avant d'accorder le
   droit**.

Notre API ne demande donc plus de débit sur un numéro de téléphone.

## Créer la session

```http
POST {KERNEL_BASE_URL}/api/payments/checkout-sessions
X-Client-Id / X-Api-Key / X-Tenant-Id
Content-Type: application/json

{
  "merchantOrganizationId": "<organisation Kernel du vendeur>",
  "merchantAgencyId": "<facultatif>",
  "items": [ { "label": "Unité 3 — Réseaux", "description": "…", "quantity": 1, "unitAmount": 2500 } ],
  "currency": "XAF",
  "reference": "<clé d'idempotence du paiement>",
  "returnUrl": "https://<web>/commandes/<id>",
  "webhookUrl": "https://<api>/<route de rappel, à créer par M7>"
}
```

| Champ | Règle |
|---|---|
| `merchantOrganizationId` | **Obligatoire.** Organisation qui encaisse. Pour un cours d'institution, c'est l'organisation Kernel de l'institution (`organisation_kernel_id`, rempli par M3). Pour un formateur indépendant, à trancher (matrice, question 10). |
| `items` | 1 à 50 lignes ; `quantity` de 1 à 10 000 ; `unitAmount` > 0, deux décimales au plus. **Le Kernel calcule le total** : on n'envoie pas `amount`. |
| `currency` | `XAF` seulement. |
| `reference` | Idempotente : la même référence renvoie la même session. Une session annulée ou expirée le reste : pour réessayer, il faut **une nouvelle référence**. |
| `returnUrl`, `webhookUrl` | Facultatives, **https public** (pas d'IP, pas de réseau interne). En local, pas de rappel : on garde l'interrogation. |

Réponse `201` : `data.session.id`, `data.session.status` (`OPEN`), `data.session.amount`,
`data.session.expiresAt` (30 min) et `data.checkoutUrl`. **Notre API doit renvoyer `checkoutUrl` au
web.**

## Vérifier avant d'accorder le droit

```http
GET {KERNEL_BASE_URL}/api/payments/checkout-sessions/{id}
```

Accorder le droit seulement si `status` vaut `PAID` **et** si `amount`, `currency`, `reference` et
`merchantOrganizationId` sont ceux attendus. États de fin : `PAID`, `CANCELLED`, `EXPIRED`. Seule
l'application qui a créé la session peut la relire.

Rappel reçu sur `webhookUrl` (trois tentatives) :
`{ "event": "checkout.session.paid" | "checkout.session.cancelled", "sessionId", "status", "reference", "occurredAt" }`.
Le traiter comme un simple signal : relire la session, puis publier `vente.paiement.confirme` une seule
fois (`docs/evenements.md`).

## Erreurs

| Code | HTTP | Sens |
|---|---|---|
| — | 401 | Clé absente, invalide, ou **application pas encore validée** |
| `CHECKOUT_INVALID` | 400 | Articles, montants, devise, adresses ou agence invalides |
| `CHECKOUT_NOT_FOUND` | 404 | Session inconnue, d'un autre tenant ou d'une autre application |
| `CHECKOUT_CLOSED` | 409 | Session déjà réglée, annulée ou expirée |
| `PAYMENT_INSUFFICIENT_BALANCE` | 422 | Solde de l'acheteur insuffisant |

## Points ouverts

- L'acheteur doit être connecté à YowYob Payment **dans le tenant de la session**. Sinon l'achat lui
  apparaît introuvable (matrice, question 11).
- **Commission de la plateforme** : le vendeur reçoit tout le montant. La commission de RF-VTE-05 ne
  peut donc pas être retenue au paiement (matrice, question 10).
