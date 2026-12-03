package lab

/** Componente de un sistema, tal como lo declara catalog-info.yaml. */
class Component implements Serializable {
    String name
    String type
    String path
    /** 'java8' si el contrato lo pide (o el pom usa Java 8); null usa el JDK y el Node por defecto del pod. */
    String runtime

    boolean usesMaven() { type == 'springboot' }

    boolean usesNpm() { type == 'angular' }

    /** Los gates de build, SAST y Sonar solo conocen estos tipos; los demás se omiten con un mensaje. */
    boolean supported() { usesMaven() || usesNpm() }

    /** Contenedor del pod donde se compila y prueba. */
    String buildContainer() {
        usesNpm() ? 'node' : (runtime == 'java8' ? 'maven8' : 'maven')
    }

    String image(String registry, String system, String tag) {
        "${registry}/${system}/${name}:${tag}".toString()
    }
}
