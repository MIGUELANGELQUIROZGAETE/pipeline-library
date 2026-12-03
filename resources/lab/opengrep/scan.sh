#!/bin/sh
# SAST base del lab con Opengrep: reglas de GitLab sast-rules fijadas por commit + reglas propias del lab.
#   scan.sh scan <dir-a-escanear> <salida.sarif> <dir-reglas-lab>
#   scan.sh test <dir-reglas-lab>          corre las pruebas de las reglas (ruleid: / ok:)
# Salida de scan: 0 sin hallazgos, 1 con hallazgos, otro valor = falló la herramienta.
set -eu

# Todo lo que se descarga está fijado: cambiar una versión o un SHA es un cambio de este archivo.
OG_VERSION=2.1.0
OG_SHA256=d6a68a84c01a3d8ee933f60847decf1b4d0fd7791a26833b32b95922baf28974
RULES_REPO=https://gitlab.com/gitlab-org/security-products/sast-rules.git
RULES_SHA=c2968c5442acb50587b79c1c510f8fc3d5929a5f
CACHE=${OPENGREP_CACHE:-/cache/tools}
# Severidades que cuentan: solo ERROR (las WARNING/INFO de las reglas comunitarias son de auditoría y dan ruido).
# Para ampliar: SEVERITY="--severity ERROR --severity WARNING".
SEVERITY="--severity ERROR"

mkdir -p "$CACHE"

bin="$CACHE/opengrep-$OG_VERSION"
if [ ! -x "$bin" ]; then
  echo "Descargando Opengrep $OG_VERSION a la caché"
  curl -fsSL "https://github.com/opengrep/opengrep/releases/download/v$OG_VERSION/opengrep_linux_x86" -o "$bin.part"
  echo "$OG_SHA256  $bin.part" | sha256sum -c -
  chmod +x "$bin.part"
  mv "$bin.part" "$bin"
fi

# Solo java, javascript y python de la raíz del repo (licencia MIT, cabecera de cada regla). rules/ trae otras
# licencias (EE de GitLab, LGPL, Commons Clause) y no se baja. Checkout parcial y superficial a ese commit.
base="$CACHE/sast-rules-$RULES_SHA"

fetch_rules() {
  [ -d "$base" ] && return 0
  echo "Descargando reglas base $RULES_SHA a la caché"
  rm -rf "$base.part"
  mkdir -p "$base.part"
  git -C "$base.part" init -q
  git -C "$base.part" remote add origin "$RULES_REPO"
  git -C "$base.part" sparse-checkout set java javascript python
  git -C "$base.part" fetch -q --depth 1 --filter=blob:none origin "$RULES_SHA"
  git -C "$base.part" checkout -q FETCH_HEAD
  rm -rf "$base.part/.git"
  mv "$base.part" "$base"
}

case "${1:-}" in
  scan)
    fetch_rules
    target=$2 sarif=$3 lab_rules=${4%/}
    cd "$target"
    rc=0
    "$bin" scan --quiet --error $SEVERITY \
      --config "$base/java" --config "$base/javascript" --config "$base/python" --config "$lab_rules" \
      --exclude node_modules --exclude target --exclude dist --exclude ci-reports \
      --sarif-output "$sarif" . || rc=$?
    # Opengrep antepone al id la ruta de la carpeta de la regla (cache.tools.sast-rules-<sha>.java.inject.<id>,
    # home.jenkins...rules.lab.sql-concat). Se quita para que el id sea el propio (java_inject_rule-X, lab.sql-concat).
    if [ -f "$sarif" ]; then
      prefix=$(echo "${base#/}" | tr / .)
      sed -i "s/$prefix\.[A-Za-z0-9_-]*\.[A-Za-z0-9_-]*\.//g; s/$(echo "${lab_rules#/}" | tr / .)\.//g" "$sarif"
    fi
    exit $rc
    ;;
  test)
    exec "$bin" test "$2"
    ;;
  *)
    echo "uso: scan.sh scan <dir> <salida.sarif> <dir-reglas-lab> | scan.sh test <dir-reglas-lab>" >&2
    exit 64
    ;;
esac
