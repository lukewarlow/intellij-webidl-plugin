// Cross-file navigation back to primaries and to included mixins.
partial interface SampleElement {
    [CEReactions] undefined scrollIntoView(optional boolean alignToTop = true);
    SampleElement? closest(DOMString selectors);
};

interface mixin SampleParentNode {
    readonly attribute unsigned long childElementCount;
    [CEReactions] undefined prepend((SampleNode or DOMString)... nodes);
};

partial interface mixin SampleParentNode {
    [CEReactions] undefined replaceChildren((SampleNode or DOMString)... nodes);
};

SampleElement includes SampleParentNode;
SampleDocument includes SampleParentNode;

partial interface SampleWindow {
    [NewObject] Promise<SampleResponse> fetch(SampleRequestInfo input, optional SampleRequestInit init = {});
};

partial dictionary SampleListenerOptions { SampleMessagePort signal; };
