package dev.lukewarlow.intellijwebidlplugin

enum class WebIDLAttributeForm(val exampleSuffix: String) {
    NO_ARGS(""), IDENT("=identifier"), IDENT_LIST("=(identifier, ...)"), WILDCARD("=*"),
    STRING("=\"string\""), STRING_LIST("=(\"string\", ...)"), INTEGER("=integer"), DECIMAL("=decimal"),
    INTEGER_LIST("=(integer, integer)"), ARG_LIST("(Global Feature, ...)"), NAMED_ARG_LIST("=Name(arguments)"),
}

data class WebIDLAttributeDefinition(
    val specUrl: String,
    val standardForms: Set<WebIDLAttributeForm>,
    val browserForms: Set<WebIDLAttributeForm> = emptySet(),
) {
    val acceptedForms get() = standardForms + browserForms
}

/** Shared by validation, completion, documentation and specification navigation. */
object WebIDLExtendedAttributes {
    private val compatibilityForms = mapOf(
        // WebKit uses CEReactions=Needed / CEReactions=NotNeeded, whereas HTML specifies NoArgs.
        // Source: WebKit Source/WebCore/bindings/scripts/IDLAttributes.json (CEReactions).
        // Accepted in all projects for now; revisit when browser-specific validation is available.
        "CEReactions" to setOf(WebIDLAttributeForm.IDENT),

        // Blink supports Exposed(Window Feature1, Worker Feature2) for conditional exposure.
        // Revisit to restrict this to Blink projects in future. General support for quoted
        // attribute values in Blink's parser does not establish an Exposed string form.
        // https://chromium.googlesource.com/chromium/src/+/main/third_party/blink/renderer/bindings/IDLExtendedAttributes.md
        // Source: bindings/scripts/validator/rules/supported_extended_attributes.py.
        "Exposed" to setOf(WebIDLAttributeForm.ARG_LIST),

        // Blink documents Reflect=class; HTML's reflection attributes take NoArgs or a String.
        // Also used by WebKit. Keep this explicit so it can become browser-specific later.
        "Reflect" to setOf(WebIDLAttributeForm.IDENT),

        // Gecko uses identifier-only LegacyFactoryFunction in SpeechGrammar, SpeechGrammarList,
        // and SpeechRecognition.webidl. Revisit when compatibility rules can be browser-specific.
        "LegacyFactoryFunction" to setOf(WebIDLAttributeForm.IDENT),
    )

    val definitions: Map<String, WebIDLAttributeDefinition> = buildMap {
        fun webIdl(name: String, vararg forms: WebIDLAttributeForm) {
            put(name, WebIDLAttributeDefinition("https://webidl.spec.whatwg.org/#$name", forms.toSet()))
        }
        fun html(name: String, section: String, vararg forms: WebIDLAttributeForm) {
            put(name, WebIDLAttributeDefinition("https://html.spec.whatwg.org/multipage/$section", forms.toSet()))
        }
        for (name in listOf("AllowResizable", "AllowShared", "Clamp", "CrossOriginIsolated", "Default", "EnforceRange",
            "NewObject", "Replaceable", "SameObject", "SecureContext", "Unscopable", "LegacyLenientSetter",
            "LegacyLenientThis", "LegacyNoInterfaceObject", "LegacyNullToEmptyString", "LegacyOverrideBuiltIns",
            "LegacyTreatNonObjectAsNull", "LegacyUnenumerableNamedProperties", "LegacyUnforgeable")) {
            webIdl(name, WebIDLAttributeForm.NO_ARGS)
        }
        webIdl("Exposed", WebIDLAttributeForm.IDENT, WebIDLAttributeForm.IDENT_LIST, WebIDLAttributeForm.WILDCARD)
        webIdl("Global", WebIDLAttributeForm.IDENT, WebIDLAttributeForm.IDENT_LIST)
        webIdl("PutForwards", WebIDLAttributeForm.IDENT)
        webIdl("LegacyNamespace", WebIDLAttributeForm.IDENT)
        webIdl("LegacyWindowAlias", WebIDLAttributeForm.IDENT, WebIDLAttributeForm.IDENT_LIST)
        webIdl("LegacyFactoryFunction", WebIDLAttributeForm.NAMED_ARG_LIST)
        for (name in listOf("Reflect", "ReflectSetter", "ReflectURL", "ReflectNonNegative", "ReflectPositive", "ReflectPositiveWithFallback")) {
            html(name, "common-dom-interfaces.html#xattr-${name.lowercase()}", WebIDLAttributeForm.NO_ARGS, WebIDLAttributeForm.STRING)
        }
        html("ReflectRange", "common-dom-interfaces.html#xattr-reflectrange", WebIDLAttributeForm.INTEGER_LIST)
        html("ReflectDefault", "common-dom-interfaces.html#xattr-reflectdefault", WebIDLAttributeForm.INTEGER, WebIDLAttributeForm.DECIMAL)
        html("CEReactions", "custom-elements.html#cereactions", WebIDLAttributeForm.NO_ARGS)
        html("HTMLConstructor", "dom.html#htmlconstructor", WebIDLAttributeForm.NO_ARGS)
        html("Serializable", "structured-data.html#serializable", WebIDLAttributeForm.NO_ARGS)
        html("Transferable", "structured-data.html#transferable", WebIDLAttributeForm.NO_ARGS)
        html("SameAgentCluster", "structured-data.html#sameagentcluster", WebIDLAttributeForm.NO_ARGS)
    }.mapValues { (name, definition) -> definition.copy(browserForms = compatibilityForms[name].orEmpty()) }
}
