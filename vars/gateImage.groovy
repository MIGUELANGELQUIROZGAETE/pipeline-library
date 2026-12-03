import lab.Component

/**
 * Gate 6, Imagen de un componente: BuildKit rootless construye su Dockerfile a un layout OCI (sin publicar),
 * se genera el SBOM CycloneDX y trivy image escanea ese layout (HIGH y CRITICAL con parche).
 * Cualquier componente con Dockerfile pasa por aquí, sea cual sea su tipo.
 */
def call(Map ctx, Component c) {
    if (!fileExists("${c.path}/Dockerfile")) {
        runGate.skip(ctx, 'Imagen', c.name, 'el componente no tiene Dockerfile')
        return
    }
    String image = c.image(ctx.registry, ctx.system, ctx.sha)
    String oci = "${ctx.tmp}/images/${c.name}"
    runGate(ctx, 'Imagen', c.name) {
        int rc = 0
        container('buildkit') {
            rc = sh(returnStatus: true, script: "sh ${ctx.lab}/buildkit/build.sh tar '${c.path}' '${image}' '${oci}'")
        }
        if (rc != 0) {
            return "BuildKit no pudo construir ${c.path}/Dockerfile (ver el log de este stage)"
        }
        String ignore = fileExists('.trivyignore.yaml') ? '--ignorefile .trivyignore.yaml' : ''
        container('trivy') {
            sh "trivy image --input '${oci}' --format cyclonedx --skip-version-check --output ci-reports/sbom-${c.name}.cdx.json"
            rc = sh(returnStatus: true, script: "trivy image --input '${oci}' --scanners vuln,secret " +
                    "--severity HIGH,CRITICAL --ignore-unfixed --exit-code 1 --skip-version-check ${ignore} " +
                    "--format json --output ci-reports/trivy-image-${c.name}.json")
            sh "trivy convert --format table ci-reports/trivy-image-${c.name}.json"
        }
        recordIssues(enabledForFailure: true, skipPublishingChecks: true,
                tool: trivy(id: "trivy-image-${c.name}", name: "Trivy imagen ${c.name}",
                        pattern: "ci-reports/trivy-image-${c.name}.json"))
        if (rc == 0) {
            return null
        }
        return rc == 1 ? "Trivy encontró hallazgos HIGH/CRITICAL en la imagen de ${c.name} (tabla arriba)"
                       : "Trivy image falló (código ${rc}); revisa el log de este stage"
    }
}
