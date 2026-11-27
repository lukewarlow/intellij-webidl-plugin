// EventTarget / Event-style inheritance, callbacks, constants and options.
[Exposed=*]
interface SampleEventTarget {
    undefined addEventListener(DOMString type, SampleEventListener? callback,
                              optional (SampleListenerOptions or boolean) options = {});
    undefined removeEventListener(DOMString type, SampleEventListener? callback,
                                 optional boolean capture = false);
    boolean dispatchEvent(SampleEvent event);
};

[Exposed=*]
interface SampleEvent {
    constructor(DOMString type, optional SampleEventInit eventInitDict = {});
    const unsigned short NONE = 0;
    const unsigned short CAPTURING_PHASE = 1;
    const unsigned short AT_TARGET = 2;
    const unsigned short BUBBLING_PHASE = 3;
    readonly attribute DOMString type;
    readonly attribute SampleEventTarget? target;
    readonly attribute unsigned short eventPhase;
    readonly attribute SampleTimestamp timeStamp;
    undefined preventDefault();
    undefined stopPropagation();
    sequence<SampleEventTarget> composedPath();
};

callback interface SampleEventListener {
    undefined handleEvent(SampleEvent event);
};

callback SampleTask = undefined ();
callback SampleEventHandler = any (SampleEvent event);

dictionary SampleEventInit {
    boolean bubbles = false;
    boolean cancelable = false;
    boolean composed = false;
};

dictionary SampleListenerOptions {
    boolean capture = false;
    boolean once = false;
    boolean passive;
};
