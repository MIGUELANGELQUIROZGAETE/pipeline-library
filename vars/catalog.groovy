import lab.Component

/**
 * Lee catalog-info.yaml (contrato de sistemas) y devuelve [system: <nombre>, components: [Component]].
 * Un componente puede traer `runtime: java8`; si no lo trae, un pom con java.version 1.8 también usa el JDK 8.
 */
def call(String file = 'catalog-info.yaml') {
    if (!fileExists(file)) {
        error("Falta ${file} en la raíz del repo: es el contrato de los sistemas (docs/guides/convenciones-sistemas.md).")
    }
    def doc = readYaml(file: file)
    List<Component> components = []
    for (item in doc.spec.components) {
        components << new Component(name: item.name, type: item.type, path: item.path,
                runtime: item.runtime ?: detectRuntime(item))
    }
    return [system: doc.metadata.name, components: components]
}

private String detectRuntime(item) {
    if (item.type != 'springboot') {
        return null
    }
    int rc = sh(returnStatus: true,
            script: "grep -Eq '<java.version>(1\\.)?8</java.version>' '${item.path}/pom.xml'")
    return rc == 0 ? 'java8' : null
}
