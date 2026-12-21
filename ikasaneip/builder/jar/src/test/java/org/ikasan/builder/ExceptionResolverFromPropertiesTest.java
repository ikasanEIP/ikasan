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
package org.ikasan.builder;

import org.ikasan.exceptionResolver.ExceptionConfig;
import org.ikasan.exceptionResolver.ExceptionResolver;
import org.ikasan.exceptionResolver.action.ExcludeEventAction;
import org.ikasan.exceptionResolver.action.IgnoreAction;
import org.ikasan.exceptionResolver.action.RetryAction;
import org.ikasan.exceptionResolver.action.ScheduledRetryAction;
import org.ikasan.exceptionResolver.action.StopAction;
import org.junit.Test;
import org.mockito.Mockito;
import org.springframework.boot.context.properties.bind.BindException;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

import java.io.IOException;
import java.sql.SQLException;
import java.sql.SQLRecoverableException;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

/**
 * Binds <code>ikasan.exceptions.*</code> properties, cause rules included, and builds the default
 * exception resolver from them as {@link IkasanBaseAutoConfiguration} does when a module starts.
 */
public class ExceptionResolverFromPropertiesTest
{
    private static ExceptionResolver resolverFrom(Map<String, String> properties)
    {
        Binder binder = new Binder(new MapConfigurationPropertySource(properties));
        ExceptionConfig config = binder.bind("ikasan.exceptions", Bindable.of(ExceptionConfig.class)).get();
        BuilderFactory builderFactory = Mockito.mock(BuilderFactory.class);
        Mockito.when(builderFactory.getExceptionResolverBuilder()).thenReturn(new ExceptionResolverBuilderImpl());
        return new IkasanBaseAutoConfiguration().exceptionResolver(builderFactory, config);
    }

    private static Map<String, String> standardRules()
    {
        Map<String, String> properties = new LinkedHashMap<>();
        properties.put("ikasan.exceptions.excludedClasses[0]", IllegalArgumentException.class.getName());
        properties.put("ikasan.exceptions.stopClasses[0]", RuntimeException.class.getName());
        return properties;
    }

    @Test
    public void a_cause_rule_wins_over_the_rules_on_the_exception_thrown()
    {
        Map<String, String> properties = standardRules();
        properties.put("ikasan.exceptions.cause-rules[0].causeClassName", SQLException.class.getName());
        properties.put("ikasan.exceptions.cause-rules[0].action", "retry");
        properties.put("ikasan.exceptions.cause-rules[0].delayInMillis", "250");
        properties.put("ikasan.exceptions.cause-rules[0].maxRetries", "3");
        ExceptionResolver resolver = resolverFrom(properties);

        RetryAction retry = resolver.resolve("component", new IllegalArgumentException(new SQLRecoverableException("down")));
        assertEquals(250L, retry.getDelay());
        assertEquals(3, retry.getMaxRetries());

        // the existing rules still apply when the cause does not match
        assertSame(ExcludeEventAction.instance(), resolver.resolve("component", new IllegalArgumentException(new IOException())));
        assertSame(StopAction.instance(), resolver.resolve("component", new RuntimeException()));
    }

    @Test
    public void a_cause_rule_with_a_class_name_needs_both_to_match()
    {
        Map<String, String> properties = standardRules();
        properties.put("ikasan.exceptions.cause-rules[0].className", IllegalStateException.class.getName());
        properties.put("ikasan.exceptions.cause-rules[0].causeClassName", SQLException.class.getName());
        properties.put("ikasan.exceptions.cause-rules[0].action", "ignore");
        ExceptionResolver resolver = resolverFrom(properties);

        assertSame(IgnoreAction.instance(), resolver.resolve("component", new IllegalStateException(new SQLException())));
        assertSame(StopAction.instance(), resolver.resolve("component", new UnsupportedOperationException(new SQLException())));
    }

    @Test
    public void direct_cause_only_looks_one_level_down()
    {
        Map<String, String> properties = standardRules();
        properties.put("ikasan.exceptions.cause-rules[0].causeClassName", SQLException.class.getName());
        properties.put("ikasan.exceptions.cause-rules[0].action", "exclude");
        properties.put("ikasan.exceptions.cause-rules[0].directCauseOnly", "true");
        ExceptionResolver resolver = resolverFrom(properties);

        assertSame(ExcludeEventAction.instance(), resolver.resolve("component", new RuntimeException(new SQLException())));
        assertSame(StopAction.instance(), resolver.resolve("component", new RuntimeException(new IllegalStateException(new SQLException()))));
    }

    @Test
    public void scheduled_retry_cause_rule()
    {
        Map<String, String> properties = standardRules();
        properties.put("ikasan.exceptions.cause-rules[0].causeClassName", SQLException.class.getName());
        properties.put("ikasan.exceptions.cause-rules[0].action", "scheduled-retry");
        properties.put("ikasan.exceptions.cause-rules[0].cronExpression", "0 0/5 * * * ?");
        ExceptionResolver resolver = resolverFrom(properties);

        ScheduledRetryAction action = resolver.resolve("component", new RuntimeException(new SQLException()));
        assertEquals("0 0/5 * * * ?", action.getCronExpression());
        assertEquals(-1, action.getMaxRetries());
    }

    @Test
    public void without_cause_rules_nothing_changes()
    {
        ExceptionResolver resolver = resolverFrom(standardRules());

        assertSame(StopAction.instance(), resolver.resolve("component", new IllegalStateException(new SQLException())));
        assertSame(ExcludeEventAction.instance(), resolver.resolve("component", new IllegalArgumentException(new SQLException())));
    }

    @Test
    public void an_unknown_action_stops_the_resolver_being_built()
    {
        Map<String, String> properties = standardRules();
        properties.put("ikasan.exceptions.cause-rules[0].causeClassName", SQLException.class.getName());
        properties.put("ikasan.exceptions.cause-rules[0].action", "later");

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> resolverFrom(properties));
        assertTrue(e.getMessage().contains("later"));
    }

    @Test
    public void a_cause_class_that_does_not_exist_fails_to_bind()
    {
        Map<String, String> properties = standardRules();
        properties.put("ikasan.exceptions.cause-rules[0].causeClassName", "com.example.NoSuchException");
        properties.put("ikasan.exceptions.cause-rules[0].action", "stop");

        assertThrows(BindException.class, () -> resolverFrom(properties));
    }
}
