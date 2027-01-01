#!/usr/bin/env bash
set -Eeuo pipefail

# Vérification locale M10 (API) : contrat Compose de production, tests unitaires et sonde Kernel optionnelle.
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"
cd "$REPO_DIR"

echo "==> 1. Contrat docker-compose.prod.yml"
bash scripts/check-production-compose.sh . docker-compose.prod.yml app teaching-education-api

echo "==> 2. Vérification présence variables KERNEL_* (sans afficher les valeurs)"
if [[ -f .env ]]; then
  for var in KERNEL_BASE_URL KERNEL_CLIENT_ID KERNEL_TENANT_ID; do
    val="$(grep -E "^${var}=" .env | tail -n 1 | cut -d= -f2- || true)"
    if [[ -n "$val" ]]; then
      echo "  [OK] $var renseignée"
    else
      echo "  [WARN] $var vide ou absente dans .env"
    fi
  done
  key="$(grep -E "^KERNEL_API_KEY=" .env | tail -n 1 | cut -d= -f2- || true)"
  if [[ -n "$key" ]]; then
    echo "  [OK] KERNEL_API_KEY renseignée"
  else
    echo "  [WARN] KERNEL_API_KEY vide (sonde Kernel désactivée)"
  fi
else
  echo "  [WARN] fichier .env absent (copier .env.example)"
fi

echo "==> 3. Tests M10 ciblés (isolation, sécurité, journalisation)"
if command -v mvn >/dev/null 2>&1; then
  mvn -B -ntp test -Dtest="IsolationDesEntitesTest,InstitutionCouranteFilterTest,SuspensionFilterTest,JournalisationConfigurationTest"
else
  echo "  [WARN] mvn absent du PATH : étape ignorée"
fi

echo "==> 4. Sonde Kernel (optionnelle : KERNEL_SONDE=true)"
if [[ "${KERNEL_SONDE:-false}" == "true" ]]; then
  set -a; [[ -f .env ]] && . ./.env; set +a
  mvn -B -ntp test -Dtest="SondeCapacitesKernelTest"
  echo "  Rapport généré dans target/sonde-kernel.md"
else
  echo "  Ignorée (lancer avec KERNEL_SONDE=true une fois KERNEL_API_KEY renseignée)"
fi
