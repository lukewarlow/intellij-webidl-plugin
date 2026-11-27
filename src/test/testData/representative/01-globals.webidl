// Window / worker-style globals. Worker deliberately names two interfaces.
[Global=Window, Exposed=Window]
interface SampleWindow : SampleEventTarget {
    readonly attribute SampleDocument document;
    [SameObject] readonly attribute SampleNavigator navigator;
    undefined queueTask(SampleTask callback);
};

[Global=(Worker, DedicatedWorker), Exposed=DedicatedWorker]
interface SampleDedicatedWorker : SampleEventTarget {
    undefined postMessage(any message, optional SampleSerializeOptions options = {});
};

[Global=(Worker, SharedWorker), Exposed=SharedWorker]
interface SampleSharedWorker : SampleEventTarget {
    readonly attribute DOMString name;
};

[Exposed=(Window, Worker)]
interface SampleNavigator {
    readonly attribute DOMString userAgent;
    readonly attribute boolean onLine;
};
