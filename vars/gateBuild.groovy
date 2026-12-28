import lab.Component

/**
 * Gate 2, Build + pruebas unitarias de un componente.
 *   springboot: mvn verify en el contenedor maven (o maven8 si el componente es java8).
 *     Las pruebas *IntegrationTest / *IT usan Testcontainers y necesitan un daemon Docker, que el pod no tiene:
 *     se excluyen aquí (ver README).
 *   angular: npm ci + build + pruebas del proyecto (si el package.json las define), con cobertura
 *   lcov (el componente necesita @vitest/coverage-v8).
 */
def call(Map ctx, Component c) {
    if (!c.supported()) {
        runGate.skip(ctx, 'Build + tests', c.name, "tipo '${c.type}' sin soporte en la librería todavía")
        return
    }
    runGate(ctx, 'Build + tests', c.name) {
        int rc = 0
        container(c.buildContainer()) {
            dir(c.path) {
                rc = sh(returnStatus: true, script: buildCommand(c))
            }
        }
        if (c.usesMaven()) {
            junit(allowEmptyResults: true, skipMarkingBuildUnstable: true,
                    testResults: "${c.path}/target/surefire-reports/*.xml")
        }
        return rc == 0 ? null : "el build o las pruebas fallaron en ${c.name} (ver el log de este stage)"
    }
}

private String buildCommand(Component c) {
    if (c.usesMaven()) {
        return "mvn verify -Dtest='!*IntegrationTest,!*IT' -Dsurefire.failIfNoSpecifiedTests=false"
    }
    // El lcov queda en coverage/<proyecto>/lcov.info y lo lee gateSonar.
    return 'npm ci && npm run --if-present build && ' +
            'npm run --if-present test -- --no-watch --coverage --coverage-reporters=lcovonly'
}
