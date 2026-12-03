/**
 * TC-LB-01: compara expected-findings.yaml (si existe en la raíz del repo) con lo que encontraron los gates.
 * Una entrada cuenta como encontrada si su regla o CVE aparece (entre comillas) en los reportes de su herramienta:
 * trivy (fs si el objetivo es una ruta, imagen si lleva ':tag'), gitleaks u opengrep. Las entradas de herramientas
 * que el pipeline aún no corre (hadolint, banned-versions, zap) no se evalúan y solo se cuentan.
 * Escribe ci-reports/expected-vs-found.txt (se archiva con los demás reportes) y devuelve una frase para la
 * descripción del build, o null si el repo no trae el archivo. No cambia el resultado del build.
 */
def call() {
    String file = 'expected-findings.yaml'
    if (!fileExists(file)) {
        return null
    }
    Map reports = [
        'trivy-fs'   : readReports('ci-reports/trivy-fs.json'),
        'trivy-image': readReports('ci-reports/trivy-image-*.json'),
        'gitleaks'   : readReports('ci-reports/gitleaks.json'),
        'opengrep'   : readReports('ci-reports/opengrep-*.sarif')
    ]
    int total = 0
    int found = 0
    List<String> missing = []
    Map<String, Integer> notEvaluated = [:]
    for (item in readYaml(file: file).findings) {
        String key = reportKey(item)
        if (key == null) {
            notEvaluated[item.tool] = (notEvaluated[item.tool] ?: 0) + 1
            continue
        }
        total++
        // Trivy no da un id al "SO sin soporte" (os-eosl): lo marca en los metadatos de la imagen.
        String needle = item.rule_or_cve == 'os-eosl' ? '"EOSL": true' : "\"${item.rule_or_cve}\""
        if (reports[key].contains(needle)) {
            found++
        } else {
            missing << "  ${item.id}  ${item.tool}  ${item.rule_or_cve}  (${item.target})".toString()
        }
    }
    String text = "Hallazgos esperados (${file}): encontrados ${found}/${total}"
    if (missing) {
        text += "\nFaltan ${missing.size()}:\n" + missing.join('\n')
    }
    if (notEvaluated) {
        List<String> parts = []
        for (tool in notEvaluated.keySet()) {
            parts << "${tool} x${notEvaluated[tool]}".toString()
        }
        text += "\nSin evaluar (la herramienta aún no tiene gate): " + parts.join(', ')
    }
    echo text
    writeFile file: 'ci-reports/expected-vs-found.txt', text: text + '\n'
    return "esperados ${found}/${total}".toString()
}

private String reportKey(item) {
    if (item.tool == 'trivy') {
        return item.target.contains(':') ? 'trivy-image' : 'trivy-fs'
    }
    return item.tool in ['gitleaks', 'opengrep'] ? item.tool : null
}

private String readReports(String glob) {
    String text = ''
    for (report in findFiles(glob: glob)) {
        text += readFile(file: report.path)
    }
    return text
}
