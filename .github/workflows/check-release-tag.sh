#!/usr/bin/env bash
set -euo pipefail

if [[ $# -ne 1 ]]; then
    printf 'Usage: %s <v-tag>\n' "$0" >&2
    exit 2
fi

cd -- "$(dirname -- "${BASH_SOURCE[0]}")/../.."
version_file=$(mktemp)
trap 'rm -f -- "$version_file"' EXIT
mvn -B -ntp -N -q -Prelease org.apache.maven.plugins:maven-help-plugin:3.5.1:evaluate \
    -Dexpression=project.version -Doutput="$version_file"
version=$(<"$version_file")
if [[ -z "$version" ]]; then
    printf 'Maven did not report a project version.\n' >&2
    exit 1
fi

expected_tag="v$version"
if [[ "$1" != "$expected_tag" ]]; then
    printf 'Release tag %s does not match Maven project.version %s (expected %s).\n' \
        "$1" "$version" "$expected_tag" >&2
    exit 1
fi

printf 'Release tag %s matches Maven project.version %s.\n' "$1" "$version"
