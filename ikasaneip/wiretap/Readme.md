[../](../../README.md)
![Problem Domain](../developer/docs/quickstart-images/Ikasan-title-transparent.png)
 # Wiretap Service
<img src="../developer/docs/quickstart-images/wiretap.gif" width="200px" align="left" style="margin-right: 10px"> 
The Wiretap Service allows for data to be collected and inspected, as it flows through the Ikasan service bus. This Wiretap Service is an invaluable tool allowing for end to
end tracking of data events, in real time, as data flows and mutates. Wiretap events are captured with a time stamp with millisecond precision along with the location of where the wiretap was triggered.
They are also captured with a life identifier that remains immutable for the data event for its entire journey throughout the bus, even if the undelying data mutates. The correalting elements of the wiretap
build a full chronolonogical picture of the flow of data which can then be queried via the Ikasan Dashboard.</br> 
Wiretap jobs are configured on a component at runtime and record all data events that are received by the component. The Wiretap events can
be written to the underlying persistent data store or alternatively written to the log file. Wiretap events are also written to a text index in order to facilitate a fast and efficient context based search facility.
This service provides a high level of visibility on all data events, and coupled with the transactional, guaranteed data delivery features of Ikasan, provides support users assurance that data has been delivered
to all of the intended endpoints.</br>
The Wiretap Service works out of the box and requires no coding. See the Dashboard documentation for details on how to set up wiretaps on a component.

Wiretap triggers can also be set from the module's application properties, so they are created, updated or deleted
each time the module starts. See [Wiretap triggers](../module/README.md#wiretap-triggers) in the module README.

## Payload size
Wiretaps, message history snapshots and the logging wiretap job store the payload as text. So that a large payload
cannot run the module out of memory, that text is limited (IKASAN-2849).

| Property | Default | Meaning |
|---|---|---|
| `ikasan.wiretap.payload.persist` | `true` | `false` stores `[payload not stored]` in place of every payload. |
| `ikasan.wiretap.payload.max-size` | `5242880` (5 MiB) | The most bytes or characters stored per payload. Zero or less means no limit. |

The payload is turned into text in this order:
1. **A serialiser you registered** for the payload's class, or for the component, decides what is read from the
   payload. Its output is cut to the limit.
2. **File transfer payloads** (`DefaultPayload` for SFTP and FTP, `FilePayload`), and any payload implementing
   `org.ikasan.spec.event.PayloadSummary`, are stored in full while their size is within the limit, so small files
   can still be searched by content. Over the limit, or when the size is not known, they are stored as their summary:
   id, attributes such as `fileName`, and size. The content is not read.
3. **`byte[]`** payloads are decoded from at most the limit of bytes.
4. **Text** (`String` and other `CharSequence`) is cut to the limit.
5. **Any other type** is turned into text with `toString()`, then cut to the limit.

Text that is cut ends with `...[truncated: stored N of M bytes]` (or `characters`), and an INFO line is logged.
If the payload cannot be turned into text, for example because `toString()` throws, the event is stored with
`[payload of type <class> not stored: <exception>]` and a WARN line is logged. The flow carries on.

**Memory use.** For the first four cases, memory use is bounded by the limit. For any other type, `toString()`
still builds the whole text once before it is cut. For payload types that can be large, implement
`PayloadSummary` or register a wiretap serialiser for the class:

```java
public class Statement implements PayloadSummary
{
    @Override
    public String getPayloadSummary()
    {
        return "Statement [account=" + account + ", lines=" + lines.size() + "]";
    }

    @Override
    public long getPayloadSize()
    {
        return estimatedSizeInBytes;   // or -1 when not known
    }
}
```
