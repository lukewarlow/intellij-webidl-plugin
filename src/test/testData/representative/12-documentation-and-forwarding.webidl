/** A writable style-like object for forwarded assignments. */
[Exposed=(Window, Worker)]
interface SampleStyleDeclaration {
    // Replaces the complete declaration text.
    attribute DOMString cssText;
    DOMString getPropertyValue(DOMString property);
};

partial interface SampleStyleDeclaration {
    attribute DOMString color;
};

typedef SampleStyleDeclaration SampleStyleAlias;

/** Hover style's type, or navigate from its PutForwards value to cssText. */
[Exposed=Window]
interface SampleStyledElement : SampleHTMLElement {
    [SameObject, PutForwards=cssText] readonly attribute SampleStyleAlias style;
    [PutForwards=color] readonly attribute SampleStyleDeclaration colors;
};
