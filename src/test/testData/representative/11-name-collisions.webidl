// Every occurrence of SampleValue in a TYPE position should target this interface.
// Member names and argument names must remain independent rename targets.
[Exposed=Window] interface SampleValue {};

[Exposed=Window]
interface SampleCollision {
    const long SampleValue = 1;
    attribute SampleValue value;
    SampleValue SampleValue(SampleValue SampleValue);
    undefined accept(optional sequence<SampleValue> values = []);
    undefined keywordNames(long attribute, DOMString getter, optional boolean required = false);
};

dictionary SampleCollisionOptions {
    required SampleValue SampleValue;
    SampleValue? fallback = null;
    DOMString attribute = "";
};

typedef (SampleValue or DOMString) SampleValueOrString;

// Operations are separate named declarations even when their names match.
partial interface SampleCollision {
    SampleValue SampleValue(DOMString text);
    SampleValue SampleValue(unsigned long index);
};
