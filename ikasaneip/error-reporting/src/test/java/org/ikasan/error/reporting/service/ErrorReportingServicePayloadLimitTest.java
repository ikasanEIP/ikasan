/* 
 * $Id$
 * $URL$
 *
 * ====================================================================
 * Ikasan Enterprise Integration Platform
 * 
 * Distributed under the Modified BSD License.
 * Copyright notice: The copyright for this software and a full listing 
 * of individual contributors are as shown in the packaged copyright.txt 
 * file. 
 * 
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without 
 * modification, are permitted provided that the following conditions are met:
 *
 *  - Redistributions of source code must retain the above copyright notice, 
 *    this list of conditions and the following disclaimer.
 *
 *  - Redistributions in binary form must reproduce the above copyright notice, 
 *    this list of conditions and the following disclaimer in the documentation 
 *    and/or other materials provided with the distribution.
 *
 *  - Neither the name of the ORGANIZATION nor the names of its contributors may
 *    be used to endorse or promote products derived from this software without 
 *    specific prior written permission.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" 
 * AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE 
 * IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE 
 * DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE 
 * FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL 
 * DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR 
 * SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER 
 * CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY,
 * OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE 
 * USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 * ====================================================================
 */
package org.ikasan.error.reporting.service;

import org.ikasan.error.reporting.dao.MapErrorReportingServiceDao;
import org.ikasan.error.reporting.model.ErrorOccurrencesLinkedHashMap;
import org.ikasan.serialiser.service.SerialiserFactoryKryoImpl;
import org.ikasan.spec.error.reporting.ErrorOccurrence;
import org.ikasan.spec.event.PayloadSummary;
import org.ikasan.spec.flow.FlowEvent;
import org.ikasan.spec.serialiser.Serialiser;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

import java.lang.management.ManagementFactory;
import java.util.Arrays;

/**
 * Test that ErrorReportingServiceDefaultImpl limits the payload it stores with an error.
 *
 * @author Ikasan Development Team
 */
public class ErrorReportingServicePayloadLimitTest
{
    private static final int LIMIT = 64 * 1024;

    private Serialiser<Object, byte[]> serialiser;

    private MapErrorReportingServiceDao<ErrorOccurrence> dao;

    private ErrorReportingServiceDefaultImpl<Object> service;

    @Before
    public void setup()
    {
        serialiser = new SerialiserFactoryKryoImpl().getDefaultSerialiser();
        dao = new MapErrorReportingServiceDao<>(new ErrorOccurrencesLinkedHashMap(100));
        service = new ErrorReportingServiceDefaultImpl<>("moduleName", "flowName", serialiser, dao);
        service.setMaxPayloadSize(LIMIT);
    }

    @Test
    public void default_limit_is_5_mib()
    {
        ErrorReportingServiceDefaultImpl<Object> defaults = new ErrorReportingServiceDefaultImpl<>("m", "f", serialiser, dao);
        Assert.assertEquals(5 * 1024 * 1024, defaults.maxPayloadSize);
        Assert.assertTrue(defaults.persistPayload);
        Assert.assertEquals(5 * 1024 * 1024, ((ErrorReportingServiceDefaultImpl<?>) new ErrorReportingServiceFactoryDefaultImpl().getErrorReportingService()).maxPayloadSize);
    }

    @Test
    public void payload_within_limit_is_stored_whole()
    {
        ErrorOccurrence<byte[]> error = notify(flowEvent("a small payload"));

        Assert.assertEquals("a small payload", serialiser.deserialise(error.getEvent()));
        Assert.assertEquals("a small payload", error.getEventAsString());
        Assert.assertEquals("life-id", error.getEventLifeIdentifier());
        Assert.assertEquals("related-id", error.getEventRelatedIdentifier());
    }

    @Test
    public void byte_array_over_limit_keeps_first_bytes_as_text_and_no_serialised_form()
    {
        byte[] payload = new byte[LIMIT * 4];
        Arrays.fill(payload, (byte) 'A');

        ErrorOccurrence<byte[]> error = notify(flowEvent(payload));

        Assert.assertNull(error.getEvent());
        Assert.assertTrue(error.getEventAsString().startsWith("AAAA"));
        Assert.assertTrue(error.getEventAsString().endsWith("...[truncated: stored " + LIMIT + " of " + (LIMIT * 4) + " bytes]"));
        Assert.assertTrue(error.getEventAsString().length() < LIMIT + 100);
    }

    @Test
    public void byte_array_within_limit_is_stored_as_text_not_array_reference()
    {
        ErrorOccurrence<byte[]> error = notify(flowEvent("bytes".getBytes()));

        Assert.assertEquals("bytes", error.getEventAsString());
        Assert.assertArrayEquals("bytes".getBytes(), (byte[]) serialiser.deserialise(error.getEvent()));
    }

    @Test
    public void string_over_limit_is_cut_with_marker()
    {
        String payload = "B".repeat(LIMIT + 10);

        ErrorOccurrence<byte[]> error = notify(flowEvent(payload));

        Assert.assertNull(error.getEvent());
        Assert.assertEquals("B".repeat(LIMIT) + "...[truncated: stored " + LIMIT + " of " + (LIMIT + 10) + " characters]", error.getEventAsString());
    }

    @Test
    public void object_over_limit_is_not_turned_into_text()
    {
        Opaque payload = new Opaque(LIMIT * 2);

        ErrorOccurrence<byte[]> error = notify(flowEvent(payload));

        Assert.assertNull(error.getEvent());
        Assert.assertEquals("[payload of type " + Opaque.class.getName() + " not stored: larger than " + LIMIT + " bytes]", error.getEventAsString());
        Assert.assertEquals("toString must not be called on an oversized payload", 0, payload.toStringCalls);
    }

    @Test
    public void object_within_limit_is_serialised_and_turned_into_text()
    {
        Opaque payload = new Opaque(10);

        ErrorOccurrence<byte[]> error = notify(flowEvent(payload));

        Assert.assertNotNull(error.getEvent());
        Assert.assertEquals("Opaque[10]", error.getEventAsString());
    }

    @Test
    public void payload_summary_is_stored_in_place_of_the_payload()
    {
        Summarised payload = new Summarised(LIMIT * 4);

        ErrorOccurrence<byte[]> error = notify(flowEvent(payload));

        Assert.assertNull(error.getEvent());
        Assert.assertEquals("Summarised [fileName=large.out, size=" + (LIMIT * 4) + " bytes]", error.getEventAsString());
        Assert.assertEquals(0, payload.toStringCalls);
    }

    @Test
    public void payload_summary_is_used_even_without_a_limit()
    {
        service.setMaxPayloadSize(0);

        ErrorOccurrence<byte[]> error = notify(flowEvent(new Summarised(10)));

        Assert.assertNull(error.getEvent());
        Assert.assertEquals("Summarised [fileName=large.out, size=10 bytes]", error.getEventAsString());
    }

    @Test
    public void no_limit_stores_the_whole_payload()
    {
        service.setMaxPayloadSize(0);
        String payload = "C".repeat(LIMIT * 2);

        ErrorOccurrence<byte[]> error = notify(flowEvent(payload));

        Assert.assertEquals(payload, serialiser.deserialise(error.getEvent()));
        Assert.assertEquals(payload, error.getEventAsString());
    }

    @Test
    public void persist_payload_off_stores_no_payload()
    {
        service.setPersistPayload(false);

        ErrorOccurrence<byte[]> error = notify(flowEvent("a payload"));

        Assert.assertNull(error.getEvent());
        Assert.assertNull(error.getEventAsString());
        Assert.assertEquals("life-id", error.getEventLifeIdentifier());
    }

    @Test
    public void null_payload_is_recorded_without_payload()
    {
        ErrorOccurrence<byte[]> error = notify(flowEvent(null));

        Assert.assertNull(error.getEvent());
        Assert.assertNull(error.getEventAsString());
    }

    @Test
    public void event_that_is_not_a_flow_event_is_treated_as_the_payload()
    {
        String uri = service.notify("component", "plain event", new RuntimeException("failed"));
        ErrorOccurrence<byte[]> error = dao.find(uri);

        Assert.assertEquals("plain event", error.getEventAsString());
        Assert.assertEquals("plain event", serialiser.deserialise(error.getEvent()));
    }

    @Test
    public void error_is_recorded_when_serialisation_fails()
    {
        service = new ErrorReportingServiceDefaultImpl<>("moduleName", "flowName", new FailingSerialiser(), dao);

        ErrorOccurrence<byte[]> error = notify(flowEvent("a payload"));

        Assert.assertNull(error.getEvent());
        Assert.assertEquals("a payload", error.getEventAsString());
        Assert.assertEquals("failed", error.getErrorMessage());
    }

    @Test
    public void error_is_recorded_when_to_string_fails()
    {
        ErrorOccurrence<byte[]> error = notify(flowEvent(new FailingToString()));

        Assert.assertNotNull(error.getEvent());
        Assert.assertEquals("[payload of type " + FailingToString.class.getName() + " not stored: java.lang.IllegalStateException]", error.getEventAsString());
        Assert.assertEquals("failed", error.getErrorMessage());
    }

    @Test
    public void other_serialiser_is_limited_after_serialising()
    {
        service = new ErrorReportingServiceDefaultImpl<>("moduleName", "flowName", new LengthSerialiser(), dao);
        service.setMaxPayloadSize(LIMIT);

        Assert.assertNotNull(notify(flowEvent("x".repeat(LIMIT))).getEvent());
        Assert.assertNull(notify(flowEvent("x".repeat(LIMIT + 1))).getEvent());
    }

    /**
     * A payload far larger than the limit must not cost memory in proportion to its size. Before IKASAN-2722 the
     * error path allocated about 13 times the payload.
     */
    @Test
    public void large_payload_allocates_in_proportion_to_the_limit_not_the_payload()
    {
        com.sun.management.ThreadMXBean threads = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
        long thread = Thread.currentThread().threadId();
        int payloadSize = 128 * 1024 * 1024;
        Opaque opaque = new Opaque(payloadSize);
        byte[] bytes = new byte[payloadSize];
        notify(flowEvent("warm up"));

        long before = threads.getThreadAllocatedBytes(thread);
        notify(flowEvent(opaque));
        notify(flowEvent(bytes));
        long allocated = threads.getThreadAllocatedBytes(thread) - before;

        Assert.assertTrue("allocated " + allocated + " bytes for two payloads of " + payloadSize + " bytes", allocated < 4L * 1024 * 1024);
    }

    private ErrorOccurrence<byte[]> notify(FlowEvent<String, Object> event)
    {
        String uri = service.notify("component", event, new RuntimeException("failed"));
        return dao.find(uri);
    }

    private static FlowEvent<String, Object> flowEvent(Object payload)
    {
        return new FlowEvent<>()
        {
            private Object current = payload;

            @Override public String getIdentifier() { return "life-id"; }
            @Override public String getRelatedIdentifier() { return "related-id"; }
            @Override public long getTimestamp() { return 0L; }
            @Override public Object getPayload() { return current; }
            @Override public void setPayload(Object payload) { this.current = payload; }
            @Override public void replace(FlowEvent<String, Object> flowEvent) { this.current = flowEvent.getPayload(); }
        };
    }

    /** A payload of unknown type whose toString() would be as large as its content */
    public static class Opaque
    {
        byte[] content;
        transient int toStringCalls;

        public Opaque() {}

        Opaque(int size) { this.content = new byte[size]; }

        @Override
        public String toString()
        {
            toStringCalls++;
            return content.length > 100 ? new String(content) : "Opaque[" + content.length + "]";
        }
    }

    /** A payload that summarises itself, like a file being transferred */
    public static class Summarised implements PayloadSummary
    {
        byte[] content;
        transient int toStringCalls;

        public Summarised() {}

        Summarised(int size) { this.content = new byte[size]; }

        @Override
        public String getPayloadSummary() { return "Summarised [fileName=large.out, size=" + content.length + " bytes]"; }

        @Override
        public String toString()
        {
            toStringCalls++;
            return new String(content);
        }
    }

    public static class FailingToString
    {
        @Override
        public String toString() { throw new IllegalStateException("no text"); }
    }

    private static class FailingSerialiser implements Serialiser<Object, byte[]>
    {
        @Override public byte[] serialise(Object source) { throw new IllegalStateException("cannot serialise"); }
        @Override public Object deserialise(byte[] source) { return null; }
    }

    /** A serialiser that is not Kryo, so the service can only check the length afterwards */
    private static class LengthSerialiser implements Serialiser<Object, byte[]>
    {
        @Override public byte[] serialise(Object source) { return source.toString().getBytes(); }
        @Override public Object deserialise(byte[] source) { return new String(source); }
    }
}
