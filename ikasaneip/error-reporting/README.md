# Error Reporting Service

The error reporting service records the errors that happen in a module's flows. The recovery manager calls it when a
flow component throws an exception. Each error is stored as an `ErrorOccurrence`: module, flow, component, exception
class and message, stack trace, the resolved action (for example `Retry`, `Stop` or `ExcludeEvent`) and, when the
error happened on an event, the event's identifiers and its payload.

The errors can be searched in the module's console (see the
[console guide](../webconsole/docs/console-guide.md)) and through the module's REST API
(see [rest-module](../rest/rest-module/readme.md)). They are harvested to the Dashboard.

## The payload stored with an error

The payload of the event in error is stored in two forms:

| Column | Holds |
|---|---|
| `Event` | the payload serialised to bytes with the module's serialiser (Kryo) |
| `EventAsString` | the payload as text, which the console and the Dashboard show |

A payload can be very large, for example a file that an SFTP producer is delivering. To keep the error path from
running out of memory, and so losing the original error, both forms are limited in size (IKASAN-2722).

### Configuration

| Property | Default | Meaning |
|---|---|---|
| `ikasan.error-reporting.payload.persist` | `true` | Store the payload with the error. When `false`, only the error details and stack trace are stored. |
| `ikasan.error-reporting.payload.max-size` | `5242880` (5 MiB) | The largest payload stored: in bytes for `Event`, in characters for `EventAsString`. Zero or less means no limit. |

The properties apply to every flow in the module. A flow built with its own `ErrorReportingServiceFactory` or
`ErrorReportingService` can set the same values with `setPersistPayload(boolean)` and `setMaxPayloadSize(int)` on
`ErrorReportingServiceFactoryDefaultImpl` or `ErrorReportingServiceDefaultImpl`.

### How the payload is stored

The service takes the payload of the flow event (or the event itself, when it is not a flow event) and handles it in
this order:

1. **Storing turned off, or no payload:** neither form is stored.
2. **A payload that implements `org.ikasan.spec.event.PayloadSummary`:** the payload is not serialised. `Event` is
   empty and `EventAsString` holds the payload's summary. This applies whatever the size and the limit.
   The file transfer payloads, `DefaultPayload` (SFTP and FTP) and `FilePayload`, implement it. Their summary holds the
   payload id, its attributes (such as `fileName` and `relativePath`) and its size, for example:
   `DefaultPayload [id=null, attributes={fileName=large.out, ...}, size=67108864 bytes]`.
3. **Any other payload:**
   - `Event`: the payload is serialised into a buffer that does not grow past the limit. If the serialised form
     does not fit, `Event` is empty: a cut-off serialised form could not be read back.
   - `EventAsString`:
     - a `byte[]` payload: its first bytes, up to the limit, decoded with the platform's default character set;
     - a `String` or other `CharSequence`: its first characters, up to the limit;
     - any other type: its `toString()`, cut to the limit, but only if its serialised form fitted within the limit.
       Otherwise `toString()` is not called, because it could be as large as the payload, and the text is
       `[payload of type <class> not stored: larger than <limit> bytes]`.

Text that was cut ends with a marker that gives the stored and original sizes:

```
...[truncated: stored 5242880 of 67108864 bytes]
```

Each time a payload is cut or not stored, the service logs a `WARN` line with the module, flow, component, payload
type and limit.

Recording the payload never stops the error from being recorded. If the payload cannot be serialised, or
`toString()` or `getPayloadSummary()` throws, the error is stored without that form of the payload and the failure is
logged. For a failed `toString()` the text is `[payload of type <class> not stored: <exception class>]`.

### Memory use

With a limit, the memory the error path uses for a payload depends on the limit, not on the size of the payload:
about twice the limit for the serialised form and the limit for the text. Without a limit, the payload is copied
several times; with the 5.1.0 behaviour this was about 13 times the payload's size.

Serialisers other than the default Kryo serialiser (`GenericKryoToBytesSerialiser`) cannot be stopped part way: the
service serialises the whole payload and then drops the result if it is over the limit.

### Making your own payloads safe

If a flow carries a payload type of its own whose content can be large, implement `PayloadSummary` on it:

```java
public class Statement implements PayloadSummary
{
    private final String accountId;
    private final byte[] document;

    @Override
    public String getPayloadSummary()
    {
        return "Statement [accountId=" + accountId + ", size=" + document.length + " bytes]";
    }
}
```

The summary must be short and must not read or copy the content. Errors on that payload then store only the summary.

## What is not covered

- **Exclusions and replay** still serialise the whole event: they need it to resubmit or replay the event.
- **Wiretaps and message history** have their own limit, set by the `ikasan.wiretap.payload.*` properties. See the
  [wiretap readme](../wiretap/Readme.md#payload-size).
