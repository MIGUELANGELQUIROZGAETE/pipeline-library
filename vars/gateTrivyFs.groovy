/**
 * Gate 5, Trivy fs: vulnerabilidades, secretos y misconfiguración del repo (HIGH y CRITICAL con parche).
 * Un solo escaneo deja JSON; de ahí salen la tabla del log y la vista de warnings-ng.
 * Si el repo trae .trivyignore.yaml (excepciones con fecha de vencimiento), se respeta.
 * --offline-scan: los pom se resuelven con el repo Maven que dejó el build (montado en el contenedor trivy),
 * no contra Maven Central, que responde 429.
 */
def call(Map ctx) {
    runGate(ctx, 'Trivy fs', 'repo') {
        String ignore = fileExists('.trivyignore.yaml') ? '--ignorefile .trivyignore.yaml' : ''
        int rc = 0
        container('trivy') {
            rc = sh(returnStatus: true, script: 'trivy fs --scanners vuln,secret,misconfig --severity HIGH,CRITICAL ' +
                    "--ignore-unfixed --exit-code 1 --skip-version-check --offline-scan ${ignore} " +
                    "--skip-dirs 'ci-reports,**/node_modules,**/target' --format json --output ci-reports/trivy-fs.json .")
            sh 'trivy convert --format table ci-reports/trivy-fs.json'
        }
        recordIssues(enabledForFailure: true, skipPublishingChecks: true,
                tool: trivy(id: 'trivy-fs', name: 'Trivy fs', pattern: 'ci-reports/trivy-fs.json'))
        if (rc == 0) {
            return null
        }
        return rc == 1 ? 'Trivy encontró hallazgos HIGH/CRITICAL (tabla arriba y ci-reports/trivy-fs.json)'
                       : "Trivy falló (código ${rc}); revisa el log de este stage"
    }
}
