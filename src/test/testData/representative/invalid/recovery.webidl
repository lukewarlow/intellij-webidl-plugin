// Intentionally broken: syntax errors should stay local; RecoveryAfter must survive.
interface SampleBroken {
    attribute DOMString
interface SampleRecoveryAfter {
    undefined stillNamed(long argument);
};

// An unfinished global list should recover at the following interface.
[Exposed=(Window, Worker
interface SampleRecoveryGlobal {
    const long STILL_HERE = 1;
};
