import lab.Component
import lab.GateResult
import lab.Summary

/**
 * Gate 7, Publicar: sube las imágenes al registry del lab solo en main y solo si todos los gates pasaron.
 * BuildKit reconstruye desde su caché (instantáneo) y publica <registry>/<sistema>/<componente>:<sha corto>.
 * Nunca publica en dev ni en PR; una falla al publicar siempre detiene el build.
 */
def call(Map ctx, List<Component> components) {
    if (!gatePolicy.publishes()) {
        runGate.skip(ctx, 'Publicar', 'imágenes', "solo main publica (rama ${gatePolicy.branch()})")
        return
    }
    if (Summary.anyFailed(ctx.results)) {
        runGate.skip(ctx, 'Publicar', 'imágenes', 'algún gate falló: no se publica nada')
        return
    }
    for (c in components) {
        if (!fileExists("${c.path}/Dockerfile")) {
            continue
        }
        stage("Publicar: ${c.name}") {
            String image = c.image(ctx.registry, ctx.system, ctx.sha)
            container('buildkit') {
                sh "sh ${ctx.lab}/buildkit/build.sh push '${c.path}' '${image}'"
            }
            ctx.results << new GateResult(gate: 'Publicar', target: c.name, status: GateResult.PASSED, reason: image)
        }
    }
}
