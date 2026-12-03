/**
 * Política de gates por rama: el único lugar donde se decide.
 *
 *   main y PR       -> enforce: un gate que falla detiene el build (FAILURE)
 *   dev y las demás -> warn:    el gate marca UNSTABLE y el pipeline sigue (todos los gates corren)
 *
 * standardPipeline(gateMode: 'warn') reemplaza la política (legacy-billing la usa para juntar todos los hallazgos).
 */

String branch() {
    if (env.CHANGE_ID) {
        return "PR-${env.CHANGE_ID}"
    }
    return env.BRANCH_NAME ?: (env.GIT_BRANCH ?: 'desconocida').replaceFirst('^origin/', '')
}

/** 'pr', 'main' u 'other' (dev y cualquier otra rama). */
String kind() {
    if (env.CHANGE_ID) {
        return 'pr'
    }
    return branch() == 'main' ? 'main' : 'other'
}

String mode(String override = null) {
    if (override) {
        if (!(override in ['enforce', 'warn'])) {
            error("gateMode inválido: '${override}'. Usa 'enforce' o 'warn'.")
        }
        return override
    }
    return kind() == 'other' ? 'warn' : 'enforce'
}

/** SonarQube Community analiza una sola rama por proyecto: main, PR y las demás usan proyectos distintos. */
String sonarSuffix() {
    return [main: '', pr: '-pr', other: '-dev'][kind()]
}

/** Solo main publica imágenes (y solo si todos los gates pasaron). */
boolean publishes() {
    return kind() == 'main'
}

def call(String override = null) {
    return mode(override)
}
