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
package org.ikasan.wiretap.serialiser;

import org.ikasan.spec.event.PayloadSummary;
import org.ikasan.spec.wiretap.WiretapSerialiser;
import org.junit.Assert;
import org.junit.Test;

import java.lang.management.ManagementFactory;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * Test the limit on the payload text that wiretap and message history store.
 *
 * @author Ikasan Development Team
 */
public class PayloadTextLimiterTest
{
    private static final int LIMIT = 16;

    private final PayloadTextLimiter limiter = new PayloadTextLimiter(true, LIMIT);

    @Test
    public void text_within_the_limit_is_stored_in_full()
    {
        Assert.assertEquals("0123456789ABCDEF", limiter.toText("0123456789ABCDEF", null));
    }

    @Test
    public void text_over_the_limit_is_cut_and_marked()
    {
        Assert.assertEquals("0123456789ABCDEF...[truncated: stored 16 of 17 characters]",
            limiter.toText("0123456789ABCDEFG", null));
    }

    @Test
    public void bytes_over_the_limit_decode_only_the_limit()
    {
        byte[] bytes = new byte[100];
        Arrays.fill(bytes, (byte) 'b');

        Assert.assertEquals("bbbbbbbbbbbbbbbb...[truncated: stored 16 of 100 bytes]", limiter.toText(bytes, null));
    }

    @Test
    public void bytes_within_the_limit_are_decoded_in_full()
    {
        Assert.assertEquals("abc", limiter.toText("abc".getBytes(), null));
    }

    @Test
    public void other_types_use_to_string_and_are_cut()
    {
        Assert.assertEquals("aaaaaaaaaaaaaaaa...[truncated: stored 16 of 40 characters]",
            limiter.toText(new Opaque(40), null));
    }

    @Test
    public void summarised_payload_within_the_limit_keeps_its_content()
    {
        Summarised payload = new Summarised(10);

        Assert.assertEquals("cccccccccc", limiter.toText(payload, null));
    }

    @Test
    public void summarised_payload_over_the_limit_stores_its_summary_without_to_string()
    {
        Summarised payload = new Summarised(1000);

        Assert.assertEquals("summary of 1000", limiter.toText(payload, null));
        Assert.assertFalse("toString must not be called", payload.toStringCalled);
    }

    @Test
    public void summarised_payload_of_unknown_size_stores_its_summary()
    {
        Summarised payload = new Summarised(-1);

        Assert.assertEquals("summary of -1", limiter.toText(payload, null));
        Assert.assertFalse("toString must not be called", payload.toStringCalled);
    }

    @Test
    public void summarised_payload_with_no_limit_keeps_its_content()
    {
        Summarised payload = new Summarised(1000);

        Assert.assertEquals(1000, new PayloadTextLimiter().toText(payload, null).length());
    }

    @Test
    public void a_given_serialiser_decides_what_is_read_and_its_output_is_cut()
    {
        Summarised payload = new Summarised(1000);
        WiretapSerialiser<Object,String> serialiser = source -> "x".repeat(20);

        Assert.assertEquals("xxxxxxxxxxxxxxxx...[truncated: stored 16 of 20 characters]", limiter.toText(payload, serialiser));
        Assert.assertFalse("toString must not be called", payload.toStringCalled);
    }

    @Test
    public void nothing_is_stored_when_persist_is_off()
    {
        PayloadTextLimiter off = new PayloadTextLimiter(false, LIMIT);
        WiretapSerialiser<Object,String> serialiser = source -> { throw new AssertionError("must not be called"); };

        Assert.assertEquals(PayloadTextLimiter.NOT_STORED, off.toText(new Opaque(40), null));
        Assert.assertEquals(PayloadTextLimiter.NOT_STORED, off.toText("text", serialiser));
    }

    @Test
    public void null_payload_is_stored_as_null()
    {
        Assert.assertEquals("null", limiter.toText(null, null));
    }

    @Test
    public void failing_to_string_is_stored_as_a_marker()
    {
        Assert.assertEquals("[payload of type " + FailingToString.class.getName() + " not stored: java.lang.IllegalStateException]",
            limiter.toText(new FailingToString(), null));
    }

    @Test
    public void failing_serialiser_is_stored_as_a_marker()
    {
        WiretapSerialiser<Object,String> serialiser = source -> { throw new IllegalStateException("broken"); };

        Assert.assertEquals("[payload of type java.lang.String not stored: java.lang.IllegalStateException]",
            limiter.toText("text", serialiser));
    }

    @Test
    public void no_limit_stores_everything()
    {
        Assert.assertEquals(1000, new PayloadTextLimiter(true, 0).toText("z".repeat(1000), null).length());
        Assert.assertEquals(1000, new PayloadTextLimiter(true, -1).toText(new byte[1000], null).length());
    }

    @Test
    public void service_uses_a_serialiser_registered_for_the_class_and_cuts_its_output()
    {
        Map<Class<?>, WiretapSerialiser<Object,String>> serialisers = new HashMap<>();
        serialisers.put(Integer.class, source -> "n".repeat(20));
        WiretapSerialiserService service = new WiretapSerialiserService(serialisers, limiter);

        Assert.assertEquals("nnnnnnnnnnnnnnnn...[truncated: stored 16 of 20 characters]", service.serialise(Integer.valueOf(1)));
        Assert.assertEquals("abc", service.serialise("abc"));
        Assert.assertEquals("null", service.serialise(null));
    }

    @Test(expected = IllegalArgumentException.class)
    public void service_needs_a_limiter()
    {
        new WiretapSerialiserService(new HashMap<>(), null);
    }

    /**
     * A large payload must cost memory in proportion to the limit, not to the payload.
     */
    @Test
    public void large_payloads_allocate_in_proportion_to_the_limit()
    {
        int payloadSize = 128 * 1024 * 1024;
        PayloadTextLimiter limiter = new PayloadTextLimiter(true, 64 * 1024);
        byte[] bytes = new byte[payloadSize];
        Arrays.fill(bytes, (byte) 'q');
        Summarised summarised = new Summarised(payloadSize);

        com.sun.management.ThreadMXBean threads = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
        long threadId = Thread.currentThread().threadId();
        long before = threads.getThreadAllocatedBytes(threadId);

        String fromBytes = limiter.toText(bytes, null);
        String fromSummary = limiter.toText(summarised, null);

        long allocated = threads.getThreadAllocatedBytes(threadId) - before;
        Assert.assertTrue(fromBytes, fromBytes.endsWith("[truncated: stored 65536 of 134217728 bytes]"));
        Assert.assertEquals("summary of 134217728", fromSummary);
        Assert.assertTrue("allocated [" + allocated + "] bytes", allocated < 4L * 1024 * 1024);
    }

    /** a payload that only turns into text with toString */
    private static class Opaque
    {
        private final int size;

        Opaque(int size)
        {
            this.size = size;
        }

        @Override
        public String toString()
        {
            return "a".repeat(size);
        }
    }

    /** a payload that describes itself, and counts calls to toString */
    private static class Summarised implements PayloadSummary
    {
        private final long size;

        private boolean toStringCalled;

        Summarised(long size)
        {
            this.size = size;
        }

        @Override
        public String getPayloadSummary()
        {
            return "summary of " + size;
        }

        @Override
        public long getPayloadSize()
        {
            return size;
        }

        @Override
        public String toString()
        {
            toStringCalled = true;
            return "c".repeat((int) Math.max(size, 0));
        }
    }

    private static class FailingToString
    {
        @Override
        public String toString()
        {
            throw new IllegalStateException("broken");
        }
    }
}
