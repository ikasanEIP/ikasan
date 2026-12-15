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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Turns a payload into the text that wiretap and message history store, within a size limit.
 * <p>
 * In order:
 * <ol>
 *     <li>If payloads are not to be persisted, the text is {@link #NOT_STORED}.</li>
 *     <li>If a serialiser is given for the payload, its output is used, cut to the limit.
 *     That serialiser decides what to read from the payload.</li>
 *     <li>A {@link PayloadSummary} payload whose size is over the limit, or not known, is stored as its summary.
 *     Within the limit it is handled like any other payload, so small files can still be searched by content.</li>
 *     <li>A <code>byte[]</code> payload is decoded from at most the limit of bytes.</li>
 *     <li>A {@link CharSequence} payload is cut to the limit of characters.</li>
 *     <li>Any other payload is turned into text with <code>toString()</code>, then cut to the limit.
 *     <code>toString()</code> itself builds the whole text once: implement {@link PayloadSummary} or register a
 *     serialiser for payload types that can be large.</li>
 * </ol>
 * Text that is cut ends with <code>...[truncated: stored N of M bytes|characters]</code>.
 * If the payload cannot be turned into text, the text says so and the failure is logged; it is never thrown,
 * so recording a payload cannot fail the flow.
 * <p>
 * A limit of zero or less means no limit.
 *
 * @author Ikasan Development Team
 */
public class PayloadTextLimiter
{
    private static final Logger logger = LoggerFactory.getLogger(PayloadTextLimiter.class);

    /** default limit of the stored payload, 5 MiB */
    public static final int DEFAULT_MAX_PAYLOAD_SIZE = 5 * 1024 * 1024;

    /** the text stored when payloads are not to be persisted */
    public static final String NOT_STORED = "[payload not stored]";

    private final boolean persistPayload;

    private final int maxPayloadSize;

    /**
     * Create a limiter that stores payloads in full, with no limit.
     */
    public PayloadTextLimiter()
    {
        this(true, 0);
    }

    /**
     * @param persistPayload whether to store the payload at all
     * @param maxPayloadSize the most bytes or characters to store; zero or less means no limit
     */
    public PayloadTextLimiter(boolean persistPayload, int maxPayloadSize)
    {
        this.persistPayload = persistPayload;
        this.maxPayloadSize = maxPayloadSize;
    }

    public boolean isPersistPayload()
    {
        return persistPayload;
    }

    public int getMaxPayloadSize()
    {
        return maxPayloadSize;
    }

    /**
     * Turn the payload into text of at most the limit.
     *
     * @param payload the payload, which may be null
     * @param serialiser a serialiser chosen for this payload, or null to use the default rules
     * @return the text to store; never null
     */
    public String toText(Object payload, WiretapSerialiser<Object,String> serialiser)
    {
        if(!this.persistPayload)
        {
            return NOT_STORED;
        }

        if(payload == null)
        {
            return String.valueOf((Object) null);
        }

        try
        {
            if(serialiser != null)
            {
                return this.limitText(payload, String.valueOf(serialiser.serialise(payload)));
            }

            if(payload instanceof PayloadSummary summary && this.isLimited())
            {
                long size = summary.getPayloadSize();
                if(size < 0 || size > this.maxPayloadSize)
                {
                    logger.debug("Payload of type [{}] is [{}] bytes, over the limit of [{}] or unknown: storing its summary",
                        payload.getClass().getName(), size, this.maxPayloadSize);
                    return this.limitText(payload, String.valueOf(summary.getPayloadSummary()));
                }
            }

            if(payload instanceof byte[] bytes)
            {
                int length = this.isLimited() ? Math.min(bytes.length, this.maxPayloadSize) : bytes.length;
                return this.markIfCut(payload, new String(bytes, 0, length), length, bytes.length, "bytes");
            }

            if(payload instanceof CharSequence charSequence)
            {
                return this.limitText(payload, charSequence);
            }

            return this.limitText(payload, String.valueOf(payload.toString()));
        }
        catch(RuntimeException e)
        {
            logger.warn("Could not turn the payload of type [" + payload.getClass().getName()
                + "] into text: it is stored without its content", e);
            return "[payload of type " + payload.getClass().getName() + " not stored: " + e.getClass().getName() + "]";
        }
    }

    private String limitText(Object payload, CharSequence text)
    {
        int length = this.isLimited() ? Math.min(text.length(), this.maxPayloadSize) : text.length();
        return this.markIfCut(payload, text.subSequence(0, length).toString(), length, text.length(), "characters");
    }

    private String markIfCut(Object payload, String text, int stored, int original, String unit)
    {
        if(stored == original)
        {
            return text;
        }

        logger.info("Payload of type [{}] is larger than the limit of [{}]: storing [{}] of [{}] {}",
            payload.getClass().getName(), this.maxPayloadSize, stored, original, unit);
        return text + "...[truncated: stored " + stored + " of " + original + " " + unit + "]";
    }

    private boolean isLimited()
    {
        return this.maxPayloadSize > 0;
    }

    @Override
    public String toString()
    {
        return "PayloadTextLimiter [persistPayload=" + persistPayload + ", maxPayloadSize=" + maxPayloadSize + "]";
    }
}
