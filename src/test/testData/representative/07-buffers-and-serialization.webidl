typedef double SampleTimestamp;
typedef (ArrayBufferView or ArrayBuffer) SampleBufferSource;
typedef (Int8Array or Int16Array or Int32Array or Uint8Array or Uint16Array or Uint32Array
         or Uint8ClampedArray or BigInt64Array or BigUint64Array or Float16Array
         or Float32Array or Float64Array or DataView) ArrayBufferView;

[Exposed=(Window, Worker), Serializable]
interface SampleBlob {
    constructor(optional sequence<SampleBlobPart> blobParts = [], optional SampleBlobOptions options = {});
    readonly attribute unsigned long long size;
    readonly attribute DOMString type;
    SampleBlob slice(optional long long start, optional long long end, optional DOMString contentType);
    Promise<ArrayBuffer> arrayBuffer();
};
typedef (SampleBufferSource or SampleBlob or USVString) SampleBlobPart;
dictionary SampleBlobOptions { DOMString type = ""; };
dictionary SampleSerializeOptions { sequence<object> transfer = []; };

[Exposed=(Window, Worker), Transferable]
interface SampleMessagePort : SampleEventTarget {
    undefined postMessage(any message, optional SampleSerializeOptions options = {});
    undefined start();
    undefined close();
};

[Exposed=(Window, Worker), Serializable, SameAgentCluster]
interface SampleSharedHandle { readonly attribute unsigned long identifier; };

[Exposed=(Window, Worker), SecureContext, CrossOriginIsolated]
interface SampleBufferProcessor {
    undefined consume([AllowShared, AllowResizable] ArrayBuffer buffer);
    undefined consumeView([AllowShared] Uint8Array bytes);
    undefined setCount([Clamp] octet count);
    undefined setLimit([EnforceRange] unsigned long limit);
    undefined observe(FrozenArray<SampleElement> elements);
    readonly attribute ObservableArray<SampleElement> observedElements;
};
