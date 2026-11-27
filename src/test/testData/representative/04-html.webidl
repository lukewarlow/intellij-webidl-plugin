// HTMLConstructor, reactions and every HTML reflection extended attribute.
[Exposed=Window]
interface SampleHTMLElement : SampleElement {
    [HTMLConstructor] constructor();
    [CEReactions, Reflect] attribute DOMString title;
    [CEReactions, ReflectSetter] attribute long tabIndex;
    [CEReactions, ReflectURL="src"] attribute USVString source;
    [CEReactions, ReflectNonNegative] attribute long start;
    [CEReactions, ReflectPositive, ReflectDefault=1] attribute unsigned long span;
    [CEReactions, ReflectPositiveWithFallback, ReflectDefault=1.0] attribute double scale;
    [CEReactions, Reflect, ReflectRange=(0, 8), ReflectDefault=0] attribute unsigned long headingOffset;
    [CEReactions] attribute [LegacyNullToEmptyString] DOMString innerText;
    undefined focus(optional SampleFocusOptions options = {});
    boolean togglePopover(optional (SampleToggleOptions or boolean) options = {});
};

dictionary SampleFocusOptions { boolean preventScroll = false; };
dictionary SampleToggleOptions { boolean force; SampleElement source; };
