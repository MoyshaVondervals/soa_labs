#!/usr/bin/env bash
set -euo pipefail
# The Boot loader comes from the same config-service.jar that ships beside cloud-runner.jar.
root="$(cd "$(dirname "$0")/../.." && pwd)"
boot="${1:-$root/config-service/build/libs/config-service.jar}"
out="${2:-$root/build/cloud-runner/cloud-runner.jar}"
stage="$(mktemp -d)"
trap 'rm -rf "$stage"' EXIT
mkdir -p "$stage/classes" "$(dirname "$out")"
javac --release 17 -cp "$boot" -d "$stage/classes" "$root/deploy/cloud-runner/CloudRunner.java"
printf 'Manifest-Version: 1.0\nMain-Class: lab.helios.CloudRunner\nClass-Path: config-service.jar\n\n' > "$stage/manifest"
jar --create --date=2025-01-01T00:00:00Z --file "$stage/cloud-runner.jar" --manifest "$stage/manifest" -C "$stage/classes" .
cp "$stage/cloud-runner.jar" "$out"
