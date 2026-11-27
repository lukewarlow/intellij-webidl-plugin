// Deliberately nonstandard browser syntax accepted by the editor parser.
// No preprocessor directives are supported.
[RuntimeEnabled=SampleFeature, ImplementedAs=NativeSample,
 CustomValues=("first", "second"), CustomPayload=(Nested, [Flags], {Data}),]
interface SampleDialect {
    [RaisesException] void legacyCall(optional long count = 0);
    async_iterable<DOMString>;
};

interface SampleAsyncSequenceDialect {
    async_sequence<DOMString> stream();
};

// Blink's conditional exposure uses global/feature pairs, not an '=' value.
[Exposed(Window SampleWindowFeature, Worker SampleWorkerFeature)]
interface SampleConditionalExposure {};

// WebKit uses an identifier-valued CEReactions; HTML specifies the bare form.
[Exposed=Window]
interface SampleWebKitForms {
    [CEReactions=Needed, Reflect=class] attribute DOMString className;
    [CEReactions=NotNeeded, ReflectURL="href"] attribute USVString link;
};

