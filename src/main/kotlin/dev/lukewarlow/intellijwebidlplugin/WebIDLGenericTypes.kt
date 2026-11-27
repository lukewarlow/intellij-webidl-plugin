package dev.lukewarlow.intellijwebidlplugin

/** Required argument counts for built-in generic types and collection declarations. */
internal object WebIDLGenericTypes {
    val typeArities = mapOf("sequence" to 1..1, "async_sequence" to 1..1, "FrozenArray" to 1..1,
        "ObservableArray" to 1..1, "Promise" to 1..1, "record" to 2..2)
    val collectionArities = mapOf("iterable" to 1..2, "async_iterable" to 1..2, "maplike" to 2..2, "setlike" to 1..1)
    val arities = typeArities + collectionArities
}
