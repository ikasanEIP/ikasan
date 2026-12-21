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
package org.ikasan.exceptionResolver;

import org.ikasan.exceptionResolver.action.ExceptionAction;
import org.ikasan.exceptionResolver.action.ExcludeEventAction;
import org.ikasan.exceptionResolver.action.IgnoreAction;
import org.ikasan.exceptionResolver.action.RetryAction;
import org.ikasan.exceptionResolver.action.ScheduledRetryAction;
import org.ikasan.exceptionResolver.action.StopAction;
import org.quartz.CronExpression;

import java.util.Locale;

/**
 * One rule from the <code>ikasan.exceptions.cause-rules</code> properties: an action for an exception
 * recognised by its cause, optionally only when that cause is wrapped in a given exception class.
 *
 * <pre>
 * ikasan.exceptions.cause-rules[0].causeClassName=java.sql.SQLRecoverableException
 * ikasan.exceptions.cause-rules[0].className=org.ikasan.spec.component.endpoint.EndpointException
 * ikasan.exceptions.cause-rules[0].action=retry
 * ikasan.exceptions.cause-rules[0].delayInMillis=5000
 * ikasan.exceptions.cause-rules[0].maxRetries=-1
 * </pre>
 *
 * @author Ikasan Development Team
 */
public class ExceptionCauseRuleConfig
{
    /** The cause to look for. Required. Subclasses match. */
    private Class causeClassName;

    /** The exception the cause must be wrapped in. Optional: any exception when left out. */
    private Class className;

    /** One of exclude, ignore, retry, scheduled-retry or stop. Required. */
    private String action;

    /** Retry only: milliseconds between retries. Left out, the retry action's own default (5000) is used. */
    private Long delayInMillis;

    /** Retry and scheduled-retry: the most retries. -1, the default, means no limit. */
    private int maxRetries = RetryAction.RETRY_INFINITE;

    /** Scheduled-retry only: the Quartz cron expression for when to retry. */
    private String cronExpression;

    /** When true only the direct cause is looked at; when false, the default, the whole chain of causes is. */
    private boolean directCauseOnly;

    /**
     * Create the action this rule names, checking that the rule is complete.
     *
     * @return the action
     * @throws IllegalArgumentException if the rule is incomplete or names an unknown action
     */
    public ExceptionAction createAction()
    {
        if (causeClassName == null)
        {
            throw new IllegalArgumentException("An exception cause rule needs a causeClassName: " + this);
        }
        if (action == null || action.isBlank())
        {
            throw new IllegalArgumentException("An exception cause rule needs an action (exclude, ignore, retry, scheduled-retry or stop): " + this);
        }

        switch (action.trim().toLowerCase(Locale.ROOT).replace("_", "-"))
        {
            case "exclude":
                return ExcludeEventAction.instance();
            case "ignore":
                return IgnoreAction.instance();
            case "stop":
                return StopAction.instance();
            case "retry":
                long delay = delayInMillis != null ? delayInMillis : new RetryAction().getDelay();
                return new RetryAction(delay, maxRetries);
            case "scheduled-retry":
                if (cronExpression == null || !CronExpression.isValidExpression(cronExpression))
                {
                    throw new IllegalArgumentException("An exception cause rule with action scheduled-retry needs a valid cronExpression: " + this);
                }
                return new ScheduledRetryAction(cronExpression, maxRetries);
            default:
                throw new IllegalArgumentException("Unknown action [" + action + "] in an exception cause rule; use exclude, ignore, retry, scheduled-retry or stop: " + this);
        }
    }

    public Class getCauseClassName()
    {
        return causeClassName;
    }

    public void setCauseClassName(Class causeClassName)
    {
        this.causeClassName = causeClassName;
    }

    public Class getClassName()
    {
        return className;
    }

    public void setClassName(Class className)
    {
        this.className = className;
    }

    public String getAction()
    {
        return action;
    }

    public void setAction(String action)
    {
        this.action = action;
    }

    public Long getDelayInMillis()
    {
        return delayInMillis;
    }

    public void setDelayInMillis(Long delayInMillis)
    {
        this.delayInMillis = delayInMillis;
    }

    public int getMaxRetries()
    {
        return maxRetries;
    }

    public void setMaxRetries(int maxRetries)
    {
        this.maxRetries = maxRetries;
    }

    public String getCronExpression()
    {
        return cronExpression;
    }

    public void setCronExpression(String cronExpression)
    {
        this.cronExpression = cronExpression;
    }

    public boolean isDirectCauseOnly()
    {
        return directCauseOnly;
    }

    public void setDirectCauseOnly(boolean directCauseOnly)
    {
        this.directCauseOnly = directCauseOnly;
    }

    @Override
    public String toString()
    {
        return "ExceptionCauseRuleConfig[causeClassName=" + causeClassName + ", className=" + className
            + ", action=" + action + ", delayInMillis=" + delayInMillis + ", maxRetries=" + maxRetries
            + ", cronExpression=" + cronExpression + ", directCauseOnly=" + directCauseOnly + "]";
    }
}
