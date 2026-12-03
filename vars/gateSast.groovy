import lab.Component

/**
 * Gate 3, SAST (Opengrep): SAST base del lab. Reglas de GitLab sast-rules fijadas por commit (java, javascript y
 * python, MIT) más las reglas propias de resources/lab/opengrep/rules.
 * Deja un SARIF por componente (ci-reports/opengrep-<componente>.sarif) para SonarQube y para warnings-ng.
 * Detalle de reglas, severidades y versiones: resources/lab/opengrep/scan.sh y README.
 */
def call(Map ctx, Component c) {
    if (!c.supported()) {
        runGate.skip(ctx, 'SAST (Opengrep)', c.name, "tipo '${c.type}' sin soporte en la librería todavía")
        return
    }
    runGate(ctx, 'SAST (Opengrep)', c.name) {
        String report = "${env.WORKSPACE}/ci-reports/opengrep-${c.name}.sarif"
        int rc = 0
        container('opengrep') {
            rc = sh(returnStatus: true,
                    script: "sh ${ctx.lab}/opengrep/scan.sh scan '${env.WORKSPACE}/${c.path}' '${report}' ${ctx.lab}/opengrep/rules")
        }
        recordIssues(enabledForFailure: true, skipPublishingChecks: true, sourceDirectories: [[path: c.path]],
                tool: sarif(id: "opengrep-${c.name}", name: "Opengrep ${c.name}",
                        pattern: "ci-reports/opengrep-${c.name}.sarif"))
        if (rc == 0) {
            return null
        }
        return rc == 1 ? "Opengrep encontró hallazgos de severidad ERROR (ci-reports/opengrep-${c.name}.sarif)"
                       : "Opengrep falló (código ${rc}); revisa el log de este stage"
    }
}
