package io.klibs.core.owner

enum class ScmProvider(
    /**
     * Name used for serialization, be it DB or other documents.
     * Should be careful with changing the name of this property
     * to avoid deserialization errors and breaking backward compatibility
     */
    val serializableName: String
) {
    GITHUB("github"),
    GITLAB("gitlab");

    companion object {
        fun findBySerializableName(input: String): ScmProvider {
            return when (input) {
                GITHUB.serializableName -> GITHUB
                GITLAB.serializableName -> GITLAB
                else -> throw IllegalArgumentException("Unknown scm provider: $input")
            }
        }
    }
}
