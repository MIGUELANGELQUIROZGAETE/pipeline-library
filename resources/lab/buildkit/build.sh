#!/bin/sh
# Construye la imagen de un componente con BuildKit rootless (corre en el contenedor "buildkit" del pod).
#   build.sh tar  <contexto> <imagen> <dir-salida>   construye a un layout OCI en <dir-salida> (para trivy image --input)
#   build.sh push <contexto> <imagen>                reconstruye desde la caché de BuildKit y publica en el registry
# El registry del lab es HTTP sin auth: de ahí registry.insecure=true.
set -eu

mode=${1:?modo} context=${2:?contexto} image=${3:?imagen}
build() {
  buildctl-daemonless.sh build --frontend dockerfile.v0 --local "context=$context" --local "dockerfile=$context" "$@"
}

case "$mode" in
  tar)
    out=${4:?dir-salida}
    rm -rf "$out" "$out.tar"
    mkdir -p "$out"
    build --output "type=oci,dest=$out.tar,name=$image"
    tar -xf "$out.tar" -C "$out"
    rm -f "$out.tar"
    ;;
  push)
    build --output "type=image,name=$image,push=true,registry.insecure=true"
    ;;
  *)
    echo "uso: build.sh tar <contexto> <imagen> <dir-salida> | build.sh push <contexto> <imagen>" >&2
    exit 64
    ;;
esac
