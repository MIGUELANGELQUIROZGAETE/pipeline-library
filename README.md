# pipeline-library

Librería compartida de Jenkins del laboratorio CI/CD. Cada sistema la usa con dos líneas y obtiene la cadena completa de gates de calidad y seguridad. El repo es público: no lleva secretos, correos ni rutas locales.

```groovy
// Jenkinsfile de un sistema
@Library('platform@v1') _
standardPipeline()                        // la política de gates sale de la rama (ver abajo)
// standardPipeline(gateMode: 'warn')     // fuerza 'warn' o 'enforce' en cualquier rama
```

`v1` es una **rama**, no un tag. Solo avanza por fast-forward desde `main` cuando el cambio ya está probado (`git push origin main:v1`). Un cambio incompatible crea la rama `v2` y cada sistema migra cuando quiera.

## Qué hace

Cada build corre en un pod efímero del namespace `ci-agents` (`resources/lab/pod.yaml`) con un contenedor por herramienta. Los componentes salen de `catalog-info.yaml` del sistema.

| # | Gate (stage) | Herramienta | Falla si | Reportes |
|---|---|---|---|---|
| 1 | `Secrets` | gitleaks 8.30.1 sobre el workspace | hay un secreto | `gitleaks.json` |
| 2 | `Build + tests` | `mvn verify` (Java 25 o 8) / `npm ci` + build + pruebas | falla el build o una prueba | JUnit, `target/` |
| 3 | `SAST (Opengrep)` | Opengrep: reglas comunitarias + reglas del lab | hay un hallazgo de severidad ERROR | `opengrep-<comp>.sarif` |
| 4 | `SonarQube` | sonar-scanner con `sonar.qualitygate.wait` | el Quality Gate queda en ERROR o falla el análisis | proyecto en SonarQube |
| 5 | `Trivy fs` | `trivy fs` vuln + secret + misconfig, HIGH/CRITICAL con parche | hay hallazgos | `trivy-fs.json` |
| 6 | `Imagen` | BuildKit rootless a OCI, SBOM, `trivy image` | no construye o hay HIGH/CRITICAL con parche | `sbom-<comp>.cdx.json`, `trivy-image-<comp>.json` |
| 7 | `Publicar` | push a Zot (`host.docker.internal:5000/<sistema>/<componente>:<sha corto>`) | falla el push | — |

Todo se guarda en `ci-reports/` y se archiva con `fingerprint: true`. Trivy, Opengrep y gitleaks además se ven en Jenkins con warnings-ng (`recordIssues`).

## Política por rama

Se decide en un solo lugar: `vars/gatePolicy.groovy`.

| Rama | Modo | Gate que falla | Qué pasa después | Publica imagen |
|---|---|---|---|---|
| `main` | `enforce` | el build termina en **FAILURE** con el motivo en una línea | los gates siguientes no corren | sí, si todo pasó |
| Pull request | `enforce` | igual que `main` | igual que `main` | no |
| `dev` y cualquier otra | `warn` | el stage y el build quedan **UNSTABLE** (amarillo) | el pipeline **continúa**: corren todos los gates | no |

- Al final se imprime la tabla de todos los gates y se deja un resumen de una línea en la descripción del build.
- `standardPipeline(gateMode: 'warn')` reemplaza la política. `legacy-billing` lo usa para juntar todos los hallazgos también en `main`.
- Con `warn` en `main` nunca se publica: la publicación exige que ningún gate haya fallado.
- SonarQube Community solo analiza una rama por proyecto, así que la clave cambia: `<sistema>-<componente>` en `main`, `…-dev` en `dev` y demás ramas, `…-pr` en PR.

## Contrato con los sistemas

La librería asume `docs/guides/convenciones-sistemas.md`:

- `catalog-info.yaml` en la raíz. Soporta los tipos `springboot` y `angular`. Los demás se omiten con un mensaje claro y sus gates quedan como `SKIPPED` (la imagen se construye igual si hay `Dockerfile`).
- Los componentes `angular` con pruebas necesitan `@vitest/coverage-v8` en `devDependencies`: el build genera el lcov que lee SonarQube.
- Un `Dockerfile` por componente, en la carpeta indicada por `path`.
- `runtime: java8` opcional en un componente `springboot`: usa el contenedor Maven con JDK 8. Si no se declara, un `pom.xml` con `<java.version>1.8</java.version>` también lo activa.
- `.trivyignore.yaml` opcional en la raíz: Trivy lo respeta (cada excepción con `statement` y `expired_at`).
- Las pruebas `*IntegrationTest` y `*IT` se excluyen del build: usan Testcontainers y el pod no tiene daemon Docker. Hoy eso baja la cobertura que ve SonarQube.

## Esperado vs encontrado (TC-LB-01)

Si el repo trae `expected-findings.yaml`, al final del build `vars/expectedFindings.groovy` lo compara con los reportes de los gates. Una entrada cuenta como encontrada si su regla o CVE aparece en los reportes de su herramienta: `trivy` (fs si el objetivo es una ruta, imagen si lleva `:tag`), `gitleaks` u `opengrep`. El log muestra `encontrados X/Y` y las que faltan; el detalle queda en `ci-reports/expected-vs-found.txt` y la descripción del build recibe `esperados X/Y`. Las entradas de herramientas que aún no tienen gate (`hadolint`, `banned-versions`, `zap`) no se evalúan y solo se cuentan. La comparación informa: no cambia el resultado del build.

## Plugins de Jenkins necesarios

`kubernetes`, `workflow-aggregator`, `pipeline-utility-steps` (`readYaml`), `timestamper`, `sonar` (`withSonarQubeEnv`), `warnings-ng` (`recordIssues`) y `junit` (resultados de pruebas). Además, una instalación de SonarQube llamada `sonarqube` en la configuración de Jenkins.

## Imágenes del pod

Todas fijadas por versión y digest en `resources/lab/pod.yaml`. Para actualizar una, se cambia ahí y se prueba en un PR.

| Contenedor | Imagen |
|---|---|
| `jnlp` y base de `opengrep` | `jenkins/inbound-agent:3396.ve02b_5cde31b_2-5-jdk21` |
| `maven` | `maven:3.10.2-eclipse-temurin-25` |
| `maven8` | `maven:3.10.2-eclipse-temurin-8` |
| `node` | `node:24.23.0-alpine3.24` |
| `gitleaks` | `zricethezav/gitleaks:v8.30.1` |
| `sonar` | `sonarsource/sonar-scanner-cli:12.5.0.4351_8.5.0` |
| `trivy` | `aquasec/trivy:0.76.2` (nunca 0.69.4 a 0.69.6, comprometidas en mar-2026) |
| `buildkit` | `moby/buildkit:v0.35.1-rootless` |
| init `cache-perms` | `busybox:1.38.0` |
| Opengrep (binario) | v2.1.0, sha256 fijado en `resources/lab/opengrep/scan.sh` (firma cosign verificada al fijarlo) |

Cachés (PVC RWO en `ci-agents`, definidos en `repos/platform/k8s/ci-cache.yaml`): `ci-cache-trivy` (base de datos de Trivy), `ci-cache-maven` (repo Maven, también de solo lectura para `trivy fs`) y `ci-cache-tools` (binario y reglas de Opengrep). Para refrescar una: borrar el PVC y volver a aplicar el archivo.

## BuildKit rootless

Sin `docker.sock` y sin privilegios. Lo que funciona en Docker Desktop (probado en `ci-agents`):

- `runAsUser`/`runAsGroup` 1000 (a nivel de pod);
- `seccompProfile: Unconfined` en el contenedor `buildkit`: con `RuntimeDefault` rootlesskit no puede crear el namespace de usuario;
- `BUILDKITD_FLAGS=--oci-worker-no-process-sandbox`: sin él los `RUN` fallan;
- un `emptyDir` en `/home/user/.local/share/buildkit`: ahí vive la caché que reutiliza el push;
- no hace falta AppArmor, `privileged` ni capabilities.

Flujo (`resources/lab/buildkit/build.sh`): `tar` construye a un layout OCI que lee `trivy image --input`; `push` repite el build desde la caché y publica con `registry.insecure=true` (Zot es HTTP sin autenticación en el lab).

## SonarQube

`withSonarQubeEnv('sonarqube')` entrega la URL y el token. El scanner espera el Quality Gate él mismo (`-Dsonar.qualitygate.wait=true -Dsonar.qualitygate.timeout=300`), sin webhook: SonarQube rechaza los webhooks a direcciones privadas. Si el scanner sale con error, el gate consulta `api/qualitygates/project_status` para distinguir un Quality Gate en ERROR de una falla del análisis, y aplica la política. El SARIF de Opengrep se importa con `sonar.sarifReportPaths`.

## SAST (Opengrep)

Es el SAST base del laboratorio. Corre `resources/lab/opengrep/scan.sh` por componente, con dos conjuntos de reglas:

- **Reglas base**: [sast-rules de GitLab](https://gitlab.com/gitlab-org/security-products/sast-rules), fijadas al commit `c2968c5442acb50587b79c1c510f8fc3d5929a5f`. Se usan solo las carpetas `java/`, `javascript/` y `python/` de la raíz del repo (31 reglas ERROR; las de JavaScript son todas WARNING y hoy no cortan nada). Se bajan con un checkout parcial y superficial a `ci-cache-tools`; nada de ese repo se copia aquí. Sus propias pruebas pasan con Opengrep 2.1.0 (java 50/50, javascript 8/8, python 64/64).
- **Reglas del lab** (`resources/lab/opengrep/rules/`): `lab.admin-permitall` (ruta `/admin` o `/api/admin` abierta con `permitAll()` en Spring Security) y `lab.sql-concat` (SQL armado por concatenación enviado a JDBC/JPA).

Solo cuentan las reglas de severidad **ERROR**. Las WARNING/INFO son de auditoría y dan ruido; para incluirlas se cambia `SEVERITY` en `scan.sh`. Los Dockerfile no se analizan aquí: los cubre `trivy fs` con misconfig.

Licencia: las reglas de la raíz de `java/`, `javascript/` y `python/` son MIT (cada archivo lo declara). Las carpetas `rules/gitlab` (licencia EE de GitLab), `rules/lgpl` (LGPL 3) y `rules/lgpl-cc` (LGPL 2.1 con Commons Clause) tienen otras licencias y **no se bajan**. Se descartó `opengrep/opengrep-rules`: está archivado desde ene-2025 y es LGPL 2.1 con Commons Clause. Cambiar de base es editar `RULES_REPO`, `RULES_SHA` y la lista de carpetas en `scan.sh`.

### Cómo agregar una regla SAST

1. Escribe la regla en `resources/lab/opengrep/rules/<nombre>.yaml`. El `id` lleva el prefijo `lab.` (por ejemplo `lab.mi-regla`) y `severity: ERROR` si debe cortar el pipeline.
2. Escribe su archivo de pruebas junto a ella, con el mismo nombre y la extensión del lenguaje (`<nombre>.java`). Cada caso lleva el comentario `// ruleid: lab.mi-regla` en la línea anterior (debe detectarse) o `// ok: lab.mi-regla` (no debe detectarse). Incluye varios casos de cada tipo.
3. Registra el nombre en `labRules()` de `vars/labResources.groovy` (la librería no puede listar carpetas de recursos).
4. Corre las pruebas (en WSL/Linux o en un contenedor con `git` y `curl`; baja y verifica el binario fijado):
   ```sh
   OPENGREP_CACHE=$HOME/.cache/lab sh resources/lab/opengrep/scan.sh test resources/lab/opengrep/rules
   ```
   Debe terminar con `✓ All tests passed`.
5. Abre un PR a esta librería. Después de integrarlo en `main`, avanza la rama `v1` con fast-forward (`git push origin main:v1`).

## Cómo agregar un gate

1. Crea `vars/gateNombre.groovy` con `def call(Map ctx)` (o `(Map ctx, Component c)` si es por componente). El cuerpo va dentro de `runGate(ctx, 'Nombre', objetivo) { ... }` y **devuelve `null` si pasa o el motivo en una línea si falla**. `runGate` aplica la política de la rama, crea el stage y registra el resultado.
2. Si hay un reporte, guárdalo en `ci-reports/` y muéstralo con `recordIssues`.
3. Si necesita una herramienta nueva, agrega su contenedor a `resources/lab/pod.yaml` con versión y digest, y ajusta la cuota de `ci-agents` si hace falta.
4. Llama al gate en `runGates` de `vars/standardPipeline.groovy`, en el orden que corresponda.
5. Actualiza las tablas de este README y valida con el skill `jenkinsfile-validator`.

## Estructura

```
vars/
  standardPipeline.groovy   punto de entrada: pod, orden de los gates, resumen final
  gatePolicy.groovy         política enforce/warn por rama (único lugar)
  runGate.groovy            ejecuta un gate bajo la política y registra el resultado
  gateSecrets, gateBuild, gateSast, gateSonar, gateTrivyFs, gateImage, publishImages
  catalog.groovy            lee catalog-info.yaml
  expectedFindings.groovy   compara expected-findings.yaml con lo que encontraron los gates
  labResources.groovy       copia scripts y reglas al directorio temporal del build
src/lab/                    Component, GateResult, Summary
resources/lab/
  pod.yaml                  pod de build
  opengrep/scan.sh          descarga fijada + escaneo + pruebas de reglas
  opengrep/rules/           reglas del lab con sus pruebas
  buildkit/build.sh         build a OCI y push con BuildKit rootless
```
