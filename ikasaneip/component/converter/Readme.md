![IKASAN](../../developer/docs/quickstart-images/Ikasan-title-transparent.png)
## Converters

### Purpose

<img src="../../developer/docs/quickstart-images/message-translator.png" width="200px" align="left">The main responsibility of a converter is to convert from one POJO type to another. Coverter acts as an adapter between components requiring different input types.
Read more about EIP [Translators](http://www.enterpriseintegrationpatterns.com/patterns/messaging/MessageTranslator.html)
In order to create your own converter you need to implement [Converter Interface](../../spec/component/src/main/java/org/ikasan/spec/component/transformation/Converter.java)
<br/>

### Types
- [JSON to XML Converter](./JsonToXmlConverter.md)
- [Map Message to Object Converter](./MapMessageToObjectConverter.md)
- [Map Message to Payload Converter](./MapMessageToPayloadConverter.md)
- [Object Message to Object Converter](./ObjectMessageToObjectConverter.md)
- [Object to XML String Converter](./ObjectToXmlStringConverter.md)
- [To XML Document Converter](./ToXmlDocumentConverter.md)
- [Text Message to String Converter](./TextMessageToStringConverter.md)
- [Threadsafe XSLT Converter](./ThreadSafeXsltConverter.md)
- [XML Byte Array to Object Converter](./XmlByteArrayToObjectConverter.md)
- [XML String to Object Converter](./XmlStringToObjectConverter.md)
- [XML to JSON Converter](./XmlToJsonConverter.md)
- [XSLT Configuration Parameter Converter](./XsltConfigurationParameterConverter.md)
- [XSLT Converter](./XsltConverter.md)
