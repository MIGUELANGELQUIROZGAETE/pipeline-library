/**
 * Copia los scripts y reglas de la librería a un directorio temporal junto al workspace (fuera del código que
 * escanean gitleaks, Trivy y Opengrep) y devuelve su ruta. Los contenedores del pod los ejecutan desde ahí.
 */

// Una regla nueva = su .yaml + su archivo de pruebas en resources/lab/opengrep/rules/ y su nombre aquí.
def labRules() {
    return ['admin-permitall', 'sql-concat']
}

def call() {
    String dir = "${pwd(tmp: true)}/lab"
    writeFile file: "${dir}/opengrep/scan.sh", text: libraryResource('lab/opengrep/scan.sh')
    for (rule in labRules()) {
        writeFile file: "${dir}/opengrep/rules/${rule}.yaml", text: libraryResource("lab/opengrep/rules/${rule}.yaml")
    }
    writeFile file: "${dir}/buildkit/build.sh", text: libraryResource('lab/buildkit/build.sh')
    return dir
}
