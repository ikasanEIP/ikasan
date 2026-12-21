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
package org.ikasan.exceptionResolver.matcher;

import org.hamcrest.core.IsInstanceOf;
import org.junit.Test;

import java.io.IOException;
import java.sql.SQLException;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Tests for {@link ThrowableCauseMatcher}.
 */
public class ThrowableCauseMatcherTest
{
    private final ThrowableCauseMatcher anyDepth = new ThrowableCauseMatcher(new IsInstanceOf(SQLException.class), false);

    private final ThrowableCauseMatcher direct = new ThrowableCauseMatcher(new IsInstanceOf(SQLException.class), true);

    @Test
    public void matches_the_throwable_itself()
    {
        assertTrue(anyDepth.matches(new SQLException("down")));
        assertTrue(direct.matches(new SQLException("down")));
    }

    @Test
    public void matches_a_subclass_of_the_cause()
    {
        assertTrue(anyDepth.matches(new RuntimeException(new java.sql.SQLRecoverableException("down"))));
    }

    @Test
    public void matches_the_direct_cause_either_way()
    {
        Throwable throwable = new RuntimeException(new SQLException("down"));
        assertTrue(anyDepth.matches(throwable));
        assertTrue(direct.matches(throwable));
    }

    @Test
    public void matches_a_deeper_cause_only_when_not_direct()
    {
        Throwable throwable = new RuntimeException(new IllegalStateException(new IOException(new SQLException("down"))));
        assertTrue(anyDepth.matches(throwable));
        assertFalse(direct.matches(throwable));
    }

    @Test
    public void does_not_match_when_no_cause_is_of_the_class()
    {
        assertFalse(anyDepth.matches(new RuntimeException(new IOException("io"))));
        assertFalse(anyDepth.matches(new RuntimeException()));
    }

    @Test
    public void a_chain_of_causes_that_loops_back_does_not_recurse_for_ever()
    {
        LoopingException first = new LoopingException();
        LoopingException second = new LoopingException();
        first.next = second;
        second.next = first;
        assertFalse(anyDepth.matches(first));
    }

    @Test
    public void a_very_long_chain_of_causes_is_cut_off()
    {
        Throwable throwable = new SQLException("deep");
        for (int i = 0; i < ThrowableCauseMatcher.MAX_CAUSE_DEPTH + 10; i++)
        {
            throwable = new RuntimeException(throwable);
        }
        assertFalse(anyDepth.matches(throwable));
    }

    /** An exception whose cause can point back up the chain, which Throwable.initCause would refuse. */
    private static class LoopingException extends RuntimeException
    {
        private Throwable next;

        @Override
        public synchronized Throwable getCause()
        {
            return next;
        }
    }
}
