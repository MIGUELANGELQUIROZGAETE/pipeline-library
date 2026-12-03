package lab

/** Texto del resumen de gates (tabla del log y descripción del build). */
class Summary implements Serializable {

    @NonCPS
    static boolean anyFailed(List<GateResult> results) {
        results.any { it.status == GateResult.FAILED }
    }

    @NonCPS
    static String table(List<GateResult> results) {
        String line = '%-16s %-22s %-8s %s'
        List<String> rows = [String.format(line, 'Gate', 'Objetivo', 'Estado', 'Detalle')]
        results.each { r ->
            rows << String.format(line, r.gate, r.target, r.status, r.reason ?: '')
        }
        rows.join('\n')
    }

    /** Una línea para currentBuild.description: política, conteos y los gates que fallaron. */
    @NonCPS
    static String oneLine(List<GateResult> results, String mode, String branch) {
        int passed = results.count { it.status == GateResult.PASSED }
        List<GateResult> failed = results.findAll { it.status == GateResult.FAILED }
        String text = "${branch} | política ${mode} | ${passed} OK, ${failed.size()} con fallas"
        if (failed) {
            text += ': ' + failed.collect { "${it.gate} ${it.target}" }.join(', ')
        }
        text.toString()
    }
}
