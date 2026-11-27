// Node / Element-style references with inherited, nullable and collection types.
[Exposed=Window]
interface SampleNode : SampleEventTarget {
    const unsigned short ELEMENT_NODE = 1;
    const unsigned short TEXT_NODE = 3;
    readonly attribute unsigned short nodeType;
    readonly attribute SampleNode? parentNode;
    [SameObject] readonly attribute SampleNodeList childNodes;
    [CEReactions] SampleNode appendChild(SampleNode node);
    [CEReactions] SampleNode removeChild(SampleNode child);
    [NewObject] SampleNode cloneNode(optional boolean deep = false);
};

[Exposed=Window]
interface SampleElement : SampleNode {
    [CEReactions, Reflect] attribute DOMString id;
    [CEReactions, Reflect="class"] attribute DOMString className;
    [SameObject, PutForwards=value] readonly attribute SampleTokenList classList;
    [CEReactions] undefined setAttribute(DOMString name, DOMString value);
    DOMString? getAttribute(DOMString name);
    [CEReactions] undefined append((SampleNode or DOMString)... nodes);
    SampleElement? querySelector(DOMString selectors);
};

[Exposed=Window]
interface SampleDocument : SampleNode {
    [NewObject] SampleElement createElement(DOMString localName);
    SampleElement? getElementById(DOMString elementId);
};

[Exposed=Window]
interface SampleNodeList {
    getter SampleNode? item(unsigned long index);
    readonly attribute unsigned long length;
    iterable<SampleNode>;
};
