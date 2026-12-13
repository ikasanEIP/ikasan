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

import org.ikasan.spec.error.reporting.ErrorReportingServiceDao;
import org.ikasan.error.reporting.dao.MapErrorReportingServiceDao;
import org.ikasan.error.reporting.model.ErrorOccurrencesLinkedHashMap;
import org.ikasan.serialiser.service.SerialiserFactoryKryoImpl;
import org.ikasan.spec.error.reporting.ErrorReportingService;
import org.ikasan.spec.error.reporting.ErrorReportingServiceFactory;
import org.ikasan.spec.serialiser.SerialiserFactory;

/**
 * ErrorReportingService Factory default implementation.
 *
 * @author Ikasan Development Team
 */
public class ErrorReportingServiceFactoryDefaultImpl implements ErrorReportingServiceFactory
{
    /** DAO handle */
    ErrorReportingServiceDao errorReportingServiceDao;

    /** handle to the serialiser factory */
    SerialiserFactory serialiserFactory;

    /** whether services store the payload of the event in error */
    boolean persistPayload = true;

    /** largest payload services store with an error; zero or less means no limit */
    int maxPayloadSize = ErrorReportingServiceDefaultImpl.DEFAULT_MAX_PAYLOAD_SIZE;

    /**
     * Constructor
     */
    public ErrorReportingServiceFactoryDefaultImpl()
    {
        this.serialiserFactory = new SerialiserFactoryKryoImpl();
        this.errorReportingServiceDao = new MapErrorReportingServiceDao( new ErrorOccurrencesLinkedHashMap(100) );
    }

    /**
     * Constructor
     * @param serialiserFactory
     * @param errorReportingServiceDao
     */
    public ErrorReportingServiceFactoryDefaultImpl(SerialiserFactory serialiserFactory, ErrorReportingServiceDao errorReportingServiceDao)
    {
        this.serialiserFactory = serialiserFactory;
        if(serialiserFactory == null)
        {
            throw new IllegalArgumentException("serialiserFactory cannot be 'null'");
        }

        this.errorReportingServiceDao = errorReportingServiceDao;
        if(errorReportingServiceDao == null)
        {
            throw new IllegalArgumentException("errorReportingServiceDao cannot be 'null'");
        }
    }

    /**
     * Set whether the services this factory creates store the payload of the event in error.
     * @param persistPayload
     */
    public void setPersistPayload(boolean persistPayload)
    {
        this.persistPayload = persistPayload;
    }

    /**
     * Set the largest payload the services this factory creates store with an error. Zero or less means no limit.
     * @param maxPayloadSize in bytes for the serialised form and characters for the text
     */
    public void setMaxPayloadSize(int maxPayloadSize)
    {
        this.maxPayloadSize = maxPayloadSize;
    }

    @Override
    public ErrorReportingService getErrorReportingService()
    {
        ErrorReportingServiceDefaultImpl errorReportingService = new ErrorReportingServiceDefaultImpl(serialiserFactory.getDefaultSerialiser(), errorReportingServiceDao);
        errorReportingService.setPersistPayload(this.persistPayload);
        errorReportingService.setMaxPayloadSize(this.maxPayloadSize);
        return errorReportingService;
    }

}
