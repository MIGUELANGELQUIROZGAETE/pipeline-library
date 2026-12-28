import lab.Component
import lab.Summary

/**
 * Pipeline estándar de los sistemas del lab. Uso en el Jenkinsfile:
 *
 *   @Library('platform@v1') _
 *   standardPipeline()                       // política por rama (ver gatePolicy)
 *   standardPipeline(gateMode: 'warn')       // fuerza 'warn' o 'enforce' en cualquier rama
 *
 * Orden: Checkout, Secrets, Build + tests, SAST (Opengrep), SonarQube, Trivy fs, Imagen, Publicar.
 * El stage que ejecuta cada gate se arma por componente según catalog-info.yaml.
 */
def call(Map cfg = [:]) {
    String mode = gatePolicy.mode(cfg.gateMode)
    Map ctx = [results: [], mode: mode, registry: 'host.docker.internal:5000']

    properties([
        buildDiscarder(logRotator(numToKeepStr: '20', artifactNumToKeepStr: '5')),
        disableConcurrentBuilds()
    ])
    timestamps {
        podTemplate(yaml: libraryResource('lab/pod.yaml')) {
            node(POD_LABEL) {
                try {
                    // Dentro del node: la espera del pod no debe gastar el tiempo del build.
                    timeout(time: 60, unit: 'MINUTES') {
                        runGates(ctx)
                    }
                } finally {
                    finish(ctx)
                }
            }
        }
    }
}

private void runGates(Map ctx) {
    stage('Checkout') {
        checkout scm
        sh 'mkdir -p ci-reports'
        ctx.sha = sh(returnStdout: true, script: 'git rev-parse --short=8 HEAD').trim()
        // Sin '@' (<workspace>@tmp): trivy image --input lo lee como ruta@digest y Opengrep lo quita del id de las reglas.
        ctx.tmp = pwd(tmp: true).replace('@', '_')
        ctx.lab = labResources(ctx.tmp)
        Map found = catalog()
        ctx.system = found.system
        ctx.components = found.components
        echo "Sistema ${ctx.system} (${gatePolicy.branch()}): política de gates '${ctx.mode}', " +
                "componentes: ${ctx.components.collect { it.name }.join(', ')}"
    }

    gateSecrets(ctx)
    for (Component c in ctx.components) { gateBuild(ctx, c) }
    for (Component c in ctx.components) { gateSast(ctx, c) }
    for (Component c in ctx.components) { gateSonar(ctx, c) }
    gateTrivyFs(ctx)
    for (Component c in ctx.components) { gateImage(ctx, c) }
    publishImages(ctx, ctx.components)
}

private void finish(Map ctx) {
    String expected = compareExpected()
    archiveArtifacts artifacts: 'ci-reports/**', allowEmptyArchive: true, fingerprint: true
    if (ctx.results) {
        echo "Resumen de gates (política ${ctx.mode}, rama ${gatePolicy.branch()})\n${Summary.table(ctx.results)}"
        currentBuild.description = Summary.oneLine(ctx.results, ctx.mode, gatePolicy.branch()) +
                (expected ? " | ${expected}" : '')
    }
}

// Un fallo de la comparación no debe tapar el resultado real del build.
private String compareExpected() {
    try {
        return expectedFindings()
    } catch (Exception e) {
        echo "No se pudo comparar expected-findings.yaml: ${e.message}"
        return null
    }
}
