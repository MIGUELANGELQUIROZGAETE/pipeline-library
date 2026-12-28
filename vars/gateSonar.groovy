import lab.Component

/**
 * Gate 4, SonarQube: sonar-scanner espera el Quality Gate él mismo (sonar.qualitygate.wait), sin webhook.
 * Si sale con error, se consulta api/qualitygates/project_status para distinguir un gate en ERROR de una falla
 * del análisis. Proyecto: <sistema>-<componente> en main, con sufijo -pr / -dev en PR y demás ramas
 * (SonarQube Community solo analiza una rama por proyecto). Incluye el SARIF de Opengrep si existe.
 */
def call(Map ctx, Component c) {
    if (!c.supported()) {
        runGate.skip(ctx, 'SonarQube', c.name, "tipo '${c.type}' sin soporte en la librería todavía")
        return
    }
    String key = "${ctx.system}-${c.name}${gatePolicy.sonarSuffix()}"
    runGate(ctx, 'SonarQube', c.name) {
        int rc = 0
        String status = ''
        boolean timedOut = false
        withSonarQubeEnv('sonarqube') {
            container('sonar') {
                dir(c.path) {
                    // timeout del shell y no el step de Jenkins: así vencer es una falla del gate y respeta enforce/warn.
                    rc = sh(returnStatus: true, script: "timeout -k 30 900 sonar-scanner ${scannerArgs(ctx, c, key)}")
                }
            }
            timedOut = rc == 124
            if (rc != 0 && !timedOut) {
                status = gateStatus(key)
            }
        }
        if (rc == 0) {
            return null
        }
        if (timedOut) {
            return 'el análisis de SonarQube no terminó en 15 minutos'
        }
        return status == 'ERROR' ? "el Quality Gate de SonarQube quedó en ERROR (proyecto ${key})"
                                 : "el análisis de SonarQube falló (código ${rc}, estado del gate: ${status ?: 'desconocido'})"
    }
}

/** Estado del Quality Gate según el servidor: OK, ERROR o vacío si no se pudo consultar. Requiere withSonarQubeEnv. */
private String gateStatus(String key) {
    String url = '$SONAR_HOST_URL/api/qualitygates/project_status?projectKey=' + key
    return sh(returnStdout: true, script: '''curl -fsS -m 30 -u "$SONAR_AUTH_TOKEN:" "''' + url + '''" ''' +
            '''| grep -o '"status":"[A-Z_]*"' | head -1 | cut -d: -f2 | tr -d '"' || true''').trim()
}

private String scannerArgs(Map ctx, Component c, String key) {
    List args = [
        "-Dsonar.projectKey=${key}", "-Dsonar.projectName=${key}",
        '-Dsonar.host.url=$SONAR_HOST_URL', '-Dsonar.token=$SONAR_AUTH_TOKEN',
        '-Dsonar.qualitygate.wait=true', '-Dsonar.qualitygate.timeout=300',
        '-Dsonar.scm.disabled=true'
    ]
    if (c.usesMaven()) {
        args += ['-Dsonar.sources=src/main', '-Dsonar.tests=src/test',
                 '-Dsonar.java.binaries=target/classes', '-Dsonar.java.test.binaries=target/test-classes',
                 '-Dsonar.junit.reportPaths=target/surefire-reports',
                 '-Dsonar.coverage.jacoco.xmlReportPaths=target/site/jacoco/jacoco.xml']
        if (c.runtime == 'java8') {
            args << '-Dsonar.java.source=8'
        }
    } else {
        args += ['-Dsonar.sources=.', '-Dsonar.exclusions=node_modules/**,dist/**,coverage/**,**/*.spec.ts',
                 '-Dsonar.javascript.lcov.reportPaths=coverage/**/lcov.info']
    }
    // Ruta absoluta: esto corre dentro de dir(c.path) y ci-reports está en la raíz del workspace.
    String sarif = "${env.WORKSPACE}/ci-reports/opengrep-${c.name}.sarif"
    if (fileExists(sarif)) {
        args << "-Dsonar.sarifReportPaths=${sarif}".toString()
    }
    return args.join(' ')
}
