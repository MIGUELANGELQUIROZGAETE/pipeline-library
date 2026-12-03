/** Gate 1, Secrets: gitleaks sobre el workspace. Reporte JSON archivado; los valores salen ocultos (--redact). */
def call(Map ctx) {
    runGate(ctx, 'Secrets', 'repo') {
        int rc = 0
        container('gitleaks') {
            rc = sh(returnStatus: true, script: 'gitleaks dir . --no-banner --redact --exit-code 1 ' +
                    '--report-format json --report-path ci-reports/gitleaks.json')
        }
        recordIssues(enabledForFailure: true, skipPublishingChecks: true,
                tool: analysisParser(analysisModelId: 'gitleaks', id: 'gitleaks', name: 'Gitleaks',
                        pattern: 'ci-reports/gitleaks.json'))
        if (rc == 0) {
            return null
        }
        return rc == 1 ? 'gitleaks encontró secretos (detalle en ci-reports/gitleaks.json, valores ocultos)'
                       : "gitleaks falló (código ${rc})"
    }
}
