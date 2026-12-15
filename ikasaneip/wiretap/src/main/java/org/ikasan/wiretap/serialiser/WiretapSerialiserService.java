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

import java.util.Map;

import org.ikasan.spec.wiretap.WiretapSerialiser;

/**
 * Implementation of the WiretapSerialiser factory.
 * <p>
 * A serialiser registered for the payload's class is used when there is one. Otherwise the payload is turned into
 * text by the default rules. Either way the text is limited by the {@link PayloadTextLimiter}; see there for the rules.
 * 
 * @author Ikasan Development Team
 * 
 */
public class WiretapSerialiserService implements WiretapSerialiser<Object, String>
{
    private Map<Class<?>, WiretapSerialiser<Object,String>> serialisers;

    private PayloadTextLimiter payloadTextLimiter;

    /**
     * Create a service that stores payloads in full, with no limit.
     *
     * @param serialisers serialisers by payload class
     */
    public WiretapSerialiserService(Map<Class<?>, WiretapSerialiser<Object,String>> serialisers)
    {
        this(serialisers, new PayloadTextLimiter());
    }

    /**
     * @param serialisers serialisers by payload class
     * @param payloadTextLimiter the limit on the text stored
     */
    public WiretapSerialiserService(Map<Class<?>, WiretapSerialiser<Object,String>> serialisers, PayloadTextLimiter payloadTextLimiter)
    {
        this.serialisers = serialisers;
        this.payloadTextLimiter = payloadTextLimiter;
        if(payloadTextLimiter == null)
        {
            throw new IllegalArgumentException("payloadTextLimiter cannot be 'null'");
        }
    }

    public String serialise(Object source)
    {
        WiretapSerialiser<Object,String> serialiser = source == null || this.serialisers == null ? null : this.serialisers.get(source.getClass());
        return this.payloadTextLimiter.toText(source, serialiser);
    }

    /**
     * @return the limit on the text stored
     */
    public PayloadTextLimiter getPayloadTextLimiter()
    {
        return payloadTextLimiter;
    }
}
