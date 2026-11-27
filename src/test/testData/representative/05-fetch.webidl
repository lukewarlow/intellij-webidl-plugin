// Fetch / URL-style overloads, typedefs, records, promises and mixins.
[Exposed=(Window, Worker)]
interface SampleURL {
    constructor(USVString url, optional USVString base);
    stringifier attribute USVString href;
    readonly attribute USVString origin;
    attribute USVString pathname;
    [SameObject] readonly attribute SampleSearchParams searchParams;
    static SampleURL? parse(USVString url, optional USVString base);
};

[Exposed=(Window, Worker)]
interface SampleRequest {
    constructor(SampleRequestInfo input, optional SampleRequestInit init = {});
    readonly attribute ByteString method;
    readonly attribute USVString url;
    [SameObject] readonly attribute SampleHeaders headers;
    [NewObject] SampleRequest clone();
};

[Exposed=(Window, Worker)]
interface SampleResponse {
    constructor(optional SampleBodyInit? body = null, optional SampleResponseInit init = {});
    readonly attribute unsigned short status;
    readonly attribute boolean ok;
    [SameObject] readonly attribute SampleHeaders headers;
    [NewObject] SampleResponse clone();
    [NewObject] static SampleResponse error();
    [NewObject] static SampleResponse redirect(USVString url, optional unsigned short status = 302);
};

interface mixin SampleBody {
    readonly attribute boolean bodyUsed;
    Promise<USVString> text();
    Promise<any> json();
    Promise<ArrayBuffer> arrayBuffer();
};

SampleRequest includes SampleBody;
SampleResponse includes SampleBody;

typedef (SampleRequest or USVString) SampleRequestInfo;
typedef (SampleBlob or SampleBufferSource or USVString) SampleBodyInit;
typedef (sequence<sequence<ByteString>> or record<ByteString, ByteString>) SampleHeadersInit;

dictionary SampleRequestInit {
    ByteString method = "GET";
    SampleHeadersInit headers;
    SampleBodyInit? body = null;
    SampleRequestMode mode = "cors";
};

dictionary SampleResponseInit {
    unsigned short status = 200;
    ByteString statusText = "";
    SampleHeadersInit headers;
};

enum SampleRequestMode { "navigate", "same-origin", "no-cors", "cors" };
