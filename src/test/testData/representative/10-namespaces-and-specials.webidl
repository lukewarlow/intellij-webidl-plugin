[Exposed=(Window, Worker)]
namespace SampleConsole {
    undefined log(any... data);
    undefined warn(any... data);
    undefined assert(optional boolean condition = false, any... data);
};

partial namespace SampleConsole { undefined clear(); };

[Exposed=Window]
interface SampleIndexedStore {
    getter SampleElement? (unsigned long index);
    setter undefined (unsigned long index, SampleElement value);
    readonly attribute unsigned long length;
};

[Exposed=Window, LegacyOverrideBuiltIns, LegacyUnenumerableNamedProperties]
interface SampleNamedStore {
    getter SampleElement? namedItem(DOMString name);
    setter undefined (DOMString name, SampleElement value);
    deleter boolean (DOMString name);
};

[Exposed=Window, LegacyFactoryFunction=MakeSample(DOMString name)]
interface SampleLegacyFactory {
    [LegacyUnforgeable] readonly attribute DOMString name;
    [LegacyLenientSetter] readonly attribute long legacyValue;
    [LegacyLenientThis] undefined legacyOperation();
    [Unscopable] undefined remove();
};
