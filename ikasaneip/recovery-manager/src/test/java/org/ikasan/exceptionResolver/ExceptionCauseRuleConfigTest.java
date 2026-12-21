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

import org.ikasan.exceptionResolver.action.ExcludeEventAction;
import org.ikasan.exceptionResolver.action.IgnoreAction;
import org.ikasan.exceptionResolver.action.RetryAction;
import org.ikasan.exceptionResolver.action.ScheduledRetryAction;
import org.ikasan.exceptionResolver.action.StopAction;
import org.junit.Test;

import java.sql.SQLException;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

/**
 * Tests for {@link ExceptionCauseRuleConfig}.
 */
public class ExceptionCauseRuleConfigTest
{
    private static ExceptionCauseRuleConfig rule(String action)
    {
        ExceptionCauseRuleConfig rule = new ExceptionCauseRuleConfig();
        rule.setCauseClassName(SQLException.class);
        rule.setAction(action);
        return rule;
    }

    @Test
    public void creates_the_simple_actions_whatever_the_case()
    {
        assertSame(ExcludeEventAction.instance(), rule("exclude").createAction());
        assertSame(IgnoreAction.instance(), rule("Ignore").createAction());
        assertSame(StopAction.instance(), rule(" STOP ").createAction());
    }

    @Test
    public void retry_defaults_to_the_retry_action_delay_and_no_limit()
    {
        RetryAction action = (RetryAction) rule("retry").createAction();
        assertEquals(new RetryAction().getDelay(), action.getDelay());
        assertEquals(RetryAction.RETRY_INFINITE.intValue(), action.getMaxRetries());
    }

    @Test
    public void retry_takes_the_delay_and_limit_given()
    {
        ExceptionCauseRuleConfig rule = rule("retry");
        rule.setDelayInMillis(250L);
        rule.setMaxRetries(4);
        RetryAction action = (RetryAction) rule.createAction();
        assertEquals(250L, action.getDelay());
        assertEquals(4, action.getMaxRetries());
    }

    @Test
    public void scheduled_retry_takes_the_cron_expression_and_limit()
    {
        ExceptionCauseRuleConfig rule = rule("scheduled-retry");
        rule.setCronExpression("0 0/5 * * * ?");
        rule.setMaxRetries(2);
        ScheduledRetryAction action = (ScheduledRetryAction) rule.createAction();
        assertEquals("0 0/5 * * * ?", action.getCronExpression());
        assertEquals(2, action.getMaxRetries());

        ExceptionCauseRuleConfig underscore = rule("scheduled_retry");
        underscore.setCronExpression("0 0/5 * * * ?");
        assertTrue(underscore.createAction() instanceof ScheduledRetryAction);
    }

    @Test
    public void scheduled_retry_without_a_valid_cron_expression_is_refused()
    {
        assertThrows(IllegalArgumentException.class, () -> rule("scheduled-retry").createAction());
        ExceptionCauseRuleConfig rule = rule("scheduled-retry");
        rule.setCronExpression("not a cron");
        assertThrows(IllegalArgumentException.class, rule::createAction);
    }

    @Test
    public void an_unknown_or_missing_action_is_refused()
    {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> rule("retry-later").createAction());
        assertTrue(e.getMessage().contains("retry-later"));
        assertThrows(IllegalArgumentException.class, () -> rule(null).createAction());
    }

    @Test
    public void a_rule_without_a_cause_is_refused()
    {
        ExceptionCauseRuleConfig rule = new ExceptionCauseRuleConfig();
        rule.setAction("stop");
        assertThrows(IllegalArgumentException.class, rule::createAction);
    }
}
