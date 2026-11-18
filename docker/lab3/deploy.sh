#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
./gradlew build
compose=(docker compose -f docker/lab3/compose.yaml)
"${compose[@]}" stop api-gateway worker-2 worker-1 discovery-service config-service
"${compose[@]}" cp hr-app/build/libs/hr.ear hr-1:/opt/payara6/glassfish/domains/domain1/autodeploy/hr.ear
"${compose[@]}" cp hr-app/build/libs/hr.ear hr-2:/opt/payara6/glassfish/domains/domain1/autodeploy/hr.ear
"${compose[@]}" up -d --build --wait --wait-timeout 300
