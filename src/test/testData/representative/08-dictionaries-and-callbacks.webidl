// Required/default/nullable/inherited/partial dictionary members and nested types.
dictionary SampleBaseOptions {
    required USVString endpoint;
    DOMString label = "";
    boolean enabled = true;
};

dictionary SampleConnectionOptions : SampleBaseOptions {
    sequence<DOMString> protocols = [];
    record<DOMString, sequence<SampleElement>> groups;
    (SampleElement or DOMString)? target = null;
    unsigned long retries = 3;
    unrestricted double timeout = Infinity;
    SampleTimestamp startedAt = 0;
    SampleEventHandler? onready = null;
};

partial dictionary SampleConnectionOptions { boolean keepAlive = false; };

callback SampleComparator = long (SampleElement left, SampleElement right);
callback SampleTransform = Promise<SampleResponse> (SampleRequest request);
callback SampleLogger = undefined (DOMString message, any... values);

[Exposed=Window]
interface SampleConnection : SampleEventTarget {
    constructor(SampleConnectionOptions options);
    Promise<SampleResponse> send(SampleRequest request, optional SampleTransform? transform = null);
    undefined sort(SampleComparator compare);
};
