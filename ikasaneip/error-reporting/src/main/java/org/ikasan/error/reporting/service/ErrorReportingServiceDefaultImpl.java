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

import org.ikasan.error.reporting.model.ErrorOccurrenceImpl;
import org.ikasan.serialiser.service.GenericKryoToBytesSerialiser;
import org.ikasan.spec.error.reporting.ErrorOccurrence;
import org.ikasan.spec.error.reporting.ErrorReportingService;
import org.ikasan.spec.error.reporting.ErrorReportingServiceDao;
import org.ikasan.spec.event.PayloadSummary;
import org.ikasan.spec.flow.FlowEvent;
import org.ikasan.spec.search.PagedSearchResult;
import org.ikasan.spec.serialiser.Serialiser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Date;
import java.util.List;
import java.util.Map;

/**
 * Default implementation of the ErrorReportingService.
 * <p>
 * The payload of the event in error is stored with the error twice: serialised to bytes and as text. To keep the
 * error path from running out of memory on a large payload, both are limited to {@link #setMaxPayloadSize(int)}:
 * <ul>
 *     <li>a payload that implements {@link PayloadSummary}, such as a file being transferred, is stored as its
 *     summary only, never serialised;</li>
 *     <li>the serialised form is written into a buffer that does not grow past the limit, and is not stored if the
 *     payload does not fit;</li>
 *     <li>the text is built from at most the limit, and ends with a truncation marker when it was cut.</li>
 * </ul>
 * Recording the payload never stops the error itself from being recorded: if the payload cannot be serialised or
 * turned into text, the error is stored without it.
 *
 * @author Ikasan Development Team
 */
public class ErrorReportingServiceDefaultImpl<EVENT> implements ErrorReportingService<EVENT,ErrorOccurrence>
{
    private static final Logger logger = LoggerFactory.getLogger(ErrorReportingServiceDefaultImpl.class);

    /** default largest payload stored with an error: 5 MiB */
    public static final int DEFAULT_MAX_PAYLOAD_SIZE = 5 * 1024 * 1024;

    /** module name */
    String moduleName;

    /** flowName */
    String flowName;

    /** handle to the underlying DAO */
    ErrorReportingServiceDao<ErrorOccurrence, String> errorReportingServiceDao;

    /** allow override of timeToLive */
    Long timeToLive = ErrorReportingService.DEFAULT_TIME_TO_LIVE;

    /** need a serialiser to serialise the incoming event payload of T */
    Serialiser<Object,byte[]> serialiser;

    /** whether the payload of the event in error is stored with the error */
    boolean persistPayload = true;

    /** largest payload stored with an error, in bytes for the serialised form and characters for the text */
    int maxPayloadSize = DEFAULT_MAX_PAYLOAD_SIZE;

    /**
     * Constructor
     * @param moduleName
     * @param flowName
     * @param serialiser
     * @param errorReportingServiceDao
     */
    public ErrorReportingServiceDefaultImpl(String moduleName, String flowName, Serialiser<Object,byte[]> serialiser, ErrorReportingServiceDao<ErrorOccurrence, String> errorReportingServiceDao)
    {
        this(serialiser,errorReportingServiceDao);
        this.moduleName = moduleName;
        if(moduleName == null)
        {
            throw new IllegalArgumentException("moduleName cannot be 'null'");
        }

        this.flowName = flowName;
        if(flowName == null)
        {
            throw new IllegalArgumentException("flowName cannot be 'null'");
        }
    }

    /**
     * Constructor
     * @param serialiser
     * @param errorReportingServiceDao
     */
    public ErrorReportingServiceDefaultImpl(Serialiser<Object,byte[]> serialiser, ErrorReportingServiceDao<ErrorOccurrence, String> errorReportingServiceDao)
    {
        this.serialiser = serialiser;
        if(serialiser == null)
        {
            throw new IllegalArgumentException("serialiser cannot be 'null'");
        }

        this.errorReportingServiceDao = errorReportingServiceDao;
        if(errorReportingServiceDao == null)
        {
            throw new IllegalArgumentException("errorReportingServiceDao cannot be 'null'");
        }
    }

    /**
     * Allow flowName to be overridden
     * @param moduleName
     */
    public void setModuleName(String moduleName)
    {
        this.moduleName = moduleName;
    }

    /**
     * Allow flowName to be overridden
     * @param flowName
     */
    public void setFlowName(String flowName)
    {
        this.flowName = flowName;
    }

    /**
     * Set whether the payload of the event in error is stored with the error. When <code>false</code>, only the
     * error details and stack trace are stored.
     * @param persistPayload
     */
    public void setPersistPayload(boolean persistPayload)
    {
        this.persistPayload = persistPayload;
    }

    /**
     * Set the largest payload stored with an error: in bytes for the serialised form and in characters for the
     * text. Zero or less means no limit.
     * @param maxPayloadSize
     */
    public void setMaxPayloadSize(int maxPayloadSize)
    {
        this.maxPayloadSize = maxPayloadSize;
    }

    @Override
    public ErrorOccurrence find(String uri)
    {
        return this.errorReportingServiceDao.find(uri);
    }

    @Override
    public Map<String, ErrorOccurrence> find(List<String> uris)
    {
        return this.errorReportingServiceDao.find(uris);
    }

    @Override
    public String notify(String flowElementName, EVENT event, Throwable throwable)
    {
        return this.notify(flowElementName, event, throwable, null);
    }

    @Override
    public String notify(String flowElementName, EVENT event, Throwable throwable, String resolvedAction)
    {
        ErrorOccurrence errorOccurrence = newErrorOccurrence(flowElementName, event, throwable);
        errorOccurrence.setAction(resolvedAction);
        this.errorReportingServiceDao.save(errorOccurrence);
        return errorOccurrence.getUri();
    }

    @Override
    public String notify(String flowElementName, Throwable throwable)
    {
        return this.notify(flowElementName, throwable, null);
    }

    @Override
    public String notify(String flowElementName, Throwable throwable, String resolvedAction)
    {
        ErrorOccurrence errorOccurrence = newErrorOccurrence(flowElementName, throwable);
        errorOccurrence.setAction(resolvedAction);
        this.errorReportingServiceDao.save(errorOccurrence);
        return errorOccurrence.getUri();
    }

    @Override
    public void setTimeToLive(Long timeToLive)
    {
        this.timeToLive = timeToLive;
    }

    @Override
    public void housekeep()
    {
        this.errorReportingServiceDao.deleteExpired();
    }

    /**
     * Instantiate an ErrorOccurrence for an error on an event
     * @param flowElementName
     * @param event
     * @param throwable
     * @return
     */
    private ErrorOccurrence newErrorOccurrence(String flowElementName, EVENT event, Throwable throwable)
    {
        Object payload = (event instanceof FlowEvent<?,?> flowEvent) ? flowEvent.getPayload() : event;
        byte[] payloadBytes = null;
        String payloadText = null;

        if(this.persistPayload && payload != null)
        {
            if(payload instanceof PayloadSummary payloadSummary)
            {
                payloadText = this.summarise(flowElementName, payloadSummary);
            }
            else
            {
                payloadBytes = this.serialise(flowElementName, payload);
                payloadText = this.toText(flowElementName, payload, payloadBytes != null);
            }
        }

        ErrorOccurrence errorOccurrence = new ErrorOccurrenceImpl(this.moduleName, this.flowName, flowElementName, this.flattenThrowable(throwable), throwable.getMessage(), throwable.getClass().getName(), this.timeToLive, payloadBytes, payloadText);
        if(event instanceof FlowEvent<?,?> flowEvent)
        {
            errorOccurrence.setEventLifeIdentifier((String) flowEvent.getIdentifier());
            errorOccurrence.setEventRelatedIdentifier((String) flowEvent.getRelatedIdentifier());
        }
        return errorOccurrence;
    }

    /**
     * Serialise the payload, within the limit.
     * @return the serialised payload, or <code>null</code> if it is larger than the limit or cannot be serialised
     */
    @SuppressWarnings("unchecked")
    private byte[] serialise(String flowElementName, Object payload)
    {
        try
        {
            if(!this.isLimited())
            {
                return this.serialiser.serialise(payload);
            }

            byte[] bytes = (this.serialiser instanceof GenericKryoToBytesSerialiser<?> kryoSerialiser)
                ? ((GenericKryoToBytesSerialiser<Object>) kryoSerialiser).serialise(payload, this.maxPayloadSize)
                : this.limit(this.serialiser.serialise(payload));
            if(bytes == null)
            {
                logger.warn("Payload of type [{}] for the error in module [{}] flow [{}] component [{}] is larger than the limit of [{}] bytes{}: its serialised form is not stored",
                    payload.getClass().getName(), this.moduleName, this.flowName, flowElementName, this.maxPayloadSize, this.describeSize(payload));
            }
            return bytes;
        }
        catch(RuntimeException e)
        {
            logger.warn("Could not serialise the payload of type [" + payload.getClass().getName() + "] for the error in module ["
                + this.moduleName + "] flow [" + this.flowName + "] component [" + flowElementName + "]: the error is stored without it", e);
            return null;
        }
    }

    /**
     * Turn the payload into text of at most the limit.
     * @param serialisedWithinLimit whether the serialised form fitted within the limit, which tells whether
     *                              <code>toString()</code> is safe to call on a payload of unknown type
     */
    private String toText(String flowElementName, Object payload, boolean serialisedWithinLimit)
    {
        try
        {
            if(payload instanceof byte[] bytes)
            {
                int length = this.isLimited() ? Math.min(bytes.length, this.maxPayloadSize) : bytes.length;
                return this.markIfCut(flowElementName, payload, new String(bytes, 0, length), length, bytes.length, "bytes");
            }

            if(payload instanceof CharSequence charSequence)
            {
                return this.limitText(flowElementName, payload, charSequence);
            }

            if(!this.isLimited() || serialisedWithinLimit)
            {
                return this.limitText(flowElementName, payload, payload.toString());
            }

            return "[payload of type " + payload.getClass().getName() + " not stored: larger than " + this.maxPayloadSize + " bytes]";
        }
        catch(RuntimeException e)
        {
            logger.warn("Could not turn the payload of type [" + payload.getClass().getName() + "] into text for the error in module ["
                + this.moduleName + "] flow [" + this.flowName + "] component [" + flowElementName + "]: the error is stored without it", e);
            return "[payload of type " + payload.getClass().getName() + " not stored: " + e.getClass().getName() + "]";
        }
    }

    /**
     * Get the summary of a payload that describes itself, within the limit.
     */
    private String summarise(String flowElementName, PayloadSummary payload)
    {
        try
        {
            String summary = payload.getPayloadSummary();
            return summary == null ? null : this.limitText(flowElementName, payload, summary);
        }
        catch(RuntimeException e)
        {
            logger.warn("Could not get the summary of the payload of type [" + payload.getClass().getName() + "] for the error in module ["
                + this.moduleName + "] flow [" + this.flowName + "] component [" + flowElementName + "]: the error is stored without it", e);
            return "[payload of type " + payload.getClass().getName() + " not stored: " + e.getClass().getName() + "]";
        }
    }

    private String limitText(String flowElementName, Object payload, CharSequence text)
    {
        int length = this.isLimited() ? Math.min(text.length(), this.maxPayloadSize) : text.length();
        return this.markIfCut(flowElementName, payload, text.subSequence(0, length).toString(), length, text.length(), "characters");
    }

    private String markIfCut(String flowElementName, Object payload, String text, int stored, int original, String unit)
    {
        if(stored == original)
        {
            return text;
        }

        logger.warn("Payload of type [{}] for the error in module [{}] flow [{}] component [{}] is larger than the limit of [{}]: storing [{}] of [{}] {}",
            payload.getClass().getName(), this.moduleName, this.flowName, flowElementName, this.maxPayloadSize, stored, original, unit);
        return text + "...[truncated: stored " + stored + " of " + original + " " + unit + "]";
    }

    private byte[] limit(byte[] bytes)
    {
        return bytes == null || bytes.length > this.maxPayloadSize ? null : bytes;
    }

    private String describeSize(Object payload)
    {
        return payload instanceof byte[] bytes ? " (payload is [" + bytes.length + "] bytes)" : "";
    }

    private boolean isLimited()
    {
        return this.maxPayloadSize > 0;
    }

    /**
     * Instantiate an ErrorOccurrence
     * @param flowElementName
     * @param throwable
     * @return
     */
    private ErrorOccurrenceImpl newErrorOccurrence(String flowElementName, Throwable throwable)
    {
        return new ErrorOccurrenceImpl(this.moduleName, this.flowName, flowElementName, this.flattenThrowable(throwable), throwable.getMessage(), throwable.getClass().getName(), this.timeToLive);
    }

    /**
     * @param throwable
     * @return
     */
    private String flattenThrowable(Throwable throwable) {
        StringBuffer flattenedBuffer = new StringBuffer();

        Throwable cause = throwable;
        while (cause!=null){
            flattenedBuffer.append(cause.toString());
            flattenedBuffer.append("\n");
            for (StackTraceElement stackTraceElement : cause.getStackTrace()){
                flattenedBuffer.append(stackTraceElement.toString());
                flattenedBuffer.append("\n");
            }
            if (cause.getCause()!=null){
                flattenedBuffer.append("caused by ...\n");
            }
            cause = cause.getCause();
        }
        return flattenedBuffer.toString();
    }

	/* (non-Javadoc)
	 * @see org.ikasan.spec.error.reporting.ErrorReportingService#find(java.util.List, java.util.List, java.util.List, java.util.Date, java.util.Date)
	 */
	@Override
	public List<ErrorOccurrence> find(List<String> moduleName, List<String> flowName, List<String> flowElementname,
                                          Date startDate, Date endDate, int size)
	{
		return this.errorReportingServiceDao.find(moduleName, flowName, flowElementname, startDate, endDate, size);
	}

    /* (non-Javadoc)
     * @see org.ikasan.spec.error.reporting.ErrorReportingService#find(int, int, java.lang.String, boolean, java.lang.String, java.lang.String, java.lang.String, java.util.Data, java.util.Data)
     */
    @Override
    public PagedSearchResult<ErrorOccurrence> find(final int pageNo, final int pageSize, final String orderBy, final boolean orderAscending,
        final String moduleName, final String flowName, final String componentName,  final Date fromDate, final Date untilDate)
    {
        return this.errorReportingServiceDao.find(pageNo, pageSize, orderBy, orderAscending, moduleName, flowName, componentName, fromDate, untilDate);
    }

    /* (non-Javadoc)
	 * @see org.ikasan.spec.error.reporting.ErrorReportingService#rowCount(java.util.List, java.util.List, java.util.List, java.util.Date, java.util.Date)
	 */
	@Override
	public Long rowCount(List<String> moduleName, List<String> flowName,
			List<String> flowElementname, Date startDate, Date endDate)
	{
		return this.errorReportingServiceDao.rowCount(moduleName, flowName, flowElementname, startDate, endDate);
	}

	/* (non-Javadoc)
	 * @see org.ikasan.spec.error.reporting.ErrorReportingService#find(java.util.List, java.util.List, java.util.List, java.util.Date, java.util.Date, java.lang.String, java.lang.String, int)
	 */
	@Override
	public List<ErrorOccurrence> find(List<String> moduleName,
                                          List<String> flowName, List<String> flowElementname,
                                          Date startDate, Date endDate, String action, String exceptionClass,
                                          int size)
	{
		return this.errorReportingServiceDao.find(moduleName, flowName, flowElementname, startDate, endDate, action, exceptionClass, size);
	}

}