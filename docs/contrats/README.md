# Référentiel des contrats d'API

Un fichier OpenAPI 3 par module : `docs/contrats/<module>.yaml`. Il est la source de vérité
partagée entre le backend et le frontend.

## Cycle

1. Le membre backend rédige le contrat (routes, corps, codes d'erreur) **avant** de coder.
2. Le membre frontend concerné le relit : la PR du contrat doit être approuvée par lui.
3. Le backend implémente ; la documentation générée (`/v3/api-docs`, `/swagger-ui.html`) doit
   correspondre au contrat.
4. Toute modification incompatible (champ retiré ou renommé, statut changé) passe par une nouvelle
   PR du contrat, approuvée par le frontend.

## Éléments communs (à ne pas redéfinir)

- Sécurité : schéma `jeton-kernel` (HTTP bearer, JWT du Kernel).
- En-têtes : `X-Institution-Id` (routes d'un campus), `X-Correlation-Id` (facultatif).
- Erreurs : schéma `ErreurApi` (voir `exemple.yaml`).
- Listes : paramètres `page`, `taille` ; schéma `Page…` avec `elements`, `page`, `taille`, `total`,
  `pages`.

`exemple.yaml` sert de modèle à copier.

| Module | Fichier | Responsable | Statut |
|---|---|---|---|
| socle (`/api/moi`) | `socle.yaml` | M1 | implémenté |
| exemple | `exemple.yaml` | M1 | implémenté (modèle) |
| comptes | `comptes.yaml` | M2 | validé (contrat), à implémenter |
| institutions | `institutions.yaml` | M3 | implémenté (inscription, vérification, états) |
| campus | `campus.yaml` | M4 | à rédiger |
| evaluation | `evaluation.yaml` | M5 | implémenté |
| catalogue | `catalogue.yaml` | M6 | rédigé et implémenté (cours, modération, recherche, reconnaissance), à valider avec le frontend |
| certification | `certification.yaml` | M6 | rédigé et implémenté (règles, documents, vérification publique), à valider avec le frontend |
| vente | `vente.yaml` | M7 | rédigé et implémenté, à valider (M1, M2) |
| acces | `acces.yaml` | M8 | rédigé (à valider avec le frontend) | main
| plateforme | `plateforme.yaml` | M9 | rédigé (façades + admin) |
