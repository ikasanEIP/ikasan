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

import org.hamcrest.core.AllOf;
import org.hamcrest.core.IsInstanceOf;
import org.ikasan.exceptionResolver.action.ExceptionAction;
import org.ikasan.exceptionResolver.action.ExcludeEventAction;
import org.ikasan.exceptionResolver.action.IgnoreAction;
import org.ikasan.exceptionResolver.action.RetryAction;
import org.ikasan.exceptionResolver.action.StopAction;
import org.ikasan.exceptionResolver.matcher.MatcherBasedExceptionGroup;
import org.ikasan.exceptionResolver.matcher.ThrowableCauseMatcher;
import org.junit.Test;

import java.sql.SQLException;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertSame;

/**
 * Tests for how {@link MatchingExceptionResolver} chooses between rules on the exception thrown and rules on its cause.
 */
public class MatchingExceptionResolverCauseTest
{
    private final RetryAction retry = new RetryAction(10, 3);

    private static ExceptionGroup classRule(Class exceptionClass, ExceptionAction action)
    {
        return new MatcherBasedExceptionGroup(new IsInstanceOf(exceptionClass), exceptionClass, action);
    }

    private static ExceptionGroup causeRule(Class exceptionClass, Class causeClass, ExceptionAction action)
    {
        ThrowableCauseMatcher causeMatcher = new ThrowableCauseMatcher(new IsInstanceOf(causeClass), false);
        return new MatcherBasedExceptionGroup(exceptionClass == null ? causeMatcher : AllOf.allOf(new IsInstanceOf(exceptionClass), causeMatcher),
            exceptionClass == null ? Throwable.class : exceptionClass, action, true);
    }

    @Test
    public void a_matching_cause_rule_wins_over_a_rule_on_the_exception_thrown()
    {
        ExceptionResolver resolver = new MatchingExceptionResolver(List.of(
            classRule(RuntimeException.class, StopAction.instance()),
            classRule(IllegalStateException.class, ExcludeEventAction.instance()),
            causeRule(null, SQLException.class, retry)));

        assertSame(retry, resolver.resolve("c", new IllegalStateException(new SQLException("down"))));
    }

    @Test
    public void without_a_matching_cause_the_rules_on_the_exception_thrown_decide_as_before()
    {
        ExceptionResolver resolver = new MatchingExceptionResolver(List.of(
            classRule(RuntimeException.class, StopAction.instance()),
            classRule(IllegalStateException.class, ExcludeEventAction.instance()),
            causeRule(null, SQLException.class, retry)));

        assertSame(ExcludeEventAction.instance(), resolver.resolve("c", new IllegalStateException(new IllegalArgumentException())));
        assertSame(StopAction.instance(), resolver.resolve("c", new RuntimeException()));
    }

    @Test
    public void a_cause_rule_with_an_exception_class_applies_only_to_that_exception()
    {
        ExceptionResolver resolver = new MatchingExceptionResolver(List.of(
            classRule(RuntimeException.class, StopAction.instance()),
            causeRule(IllegalStateException.class, SQLException.class, retry)));

        assertSame(retry, resolver.resolve("c", new IllegalStateException(new SQLException("down"))));
        assertSame(StopAction.instance(), resolver.resolve("c", new IllegalArgumentException(new SQLException("down"))));
    }

    @Test
    public void the_first_matching_cause_rule_wins()
    {
        ExceptionResolver resolver = new MatchingExceptionResolver(List.of(
            causeRule(null, Exception.class, IgnoreAction.instance()),
            causeRule(null, SQLException.class, retry)));

        assertSame(IgnoreAction.instance(), resolver.resolve("c", new RuntimeException(new SQLException("down"))));
    }

    @Test
    public void a_rule_for_the_component_wins_over_a_general_cause_rule()
    {
        ExceptionResolver resolver = new MatchingExceptionResolver(
            List.of(causeRule(null, SQLException.class, retry)),
            Map.of("component", List.of(classRule(RuntimeException.class, ExcludeEventAction.instance()))));

        assertSame(ExcludeEventAction.instance(), resolver.resolve("component", new RuntimeException(new SQLException("down"))));
        assertSame(retry, resolver.resolve("other", new RuntimeException(new SQLException("down"))));
    }

    @Test
    public void nothing_matching_stops_the_flow()
    {
        ExceptionResolver resolver = new MatchingExceptionResolver(List.of(causeRule(null, SQLException.class, retry)));

        assertSame(StopAction.instance(), resolver.resolve("c", new RuntimeException()));
    }
}
