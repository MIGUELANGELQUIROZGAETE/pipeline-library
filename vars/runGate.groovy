import hudson.AbortException
import lab.GateResult

/**
 * Corre un gate como stage bajo la política de la rama (ver gatePolicy).
 * El cuerpo devuelve null si el gate pasa, o el motivo en una línea si falla.
 *
 *   runGate(ctx, 'Trivy fs', 'repo') { ... }
 *
 * enforce: el gate que falla detiene el build (FAILURE). warn: marca el stage y el build UNSTABLE y sigue.
 * Un abort del usuario o un timeout no pasan por aquí: solo se convierte en falla el AbortException de sh/error.
 */
def call(Map ctx, String gate, String target, Closure body) {
    stage("${gate}: ${target}") {
        String reason = null
        try {
            reason = body()
        } catch (AbortException e) {
            reason = e.message
        }
        ctx.results << new GateResult(gate: gate, target: target,
                status: reason ? GateResult.FAILED : GateResult.PASSED, reason: reason)
        if (reason) {
            String message = "Gate '${gate}' (${target}) falló: ${reason}"
            if (ctx.mode == 'enforce') {
                error(message)
            }
            unstable(message)
        }
    }
}

/** Registra un gate que no aplica (tipo de componente no soportado, sin Dockerfile, rama sin publicación). */
def skip(Map ctx, String gate, String target, String why) {
    echo "Gate '${gate}' (${target}) omitido: ${why}"
    ctx.results << new GateResult(gate: gate, target: target, status: GateResult.SKIPPED, reason: why)
}
