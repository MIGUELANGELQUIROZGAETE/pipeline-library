package lab

/** Resultado de un gate para un objetivo (un componente o el repo completo). */
class GateResult implements Serializable {
    static final String PASSED = 'PASSED'
    static final String FAILED = 'FAILED'
    static final String SKIPPED = 'SKIPPED'

    String gate
    String target
    String status
    String reason
}
