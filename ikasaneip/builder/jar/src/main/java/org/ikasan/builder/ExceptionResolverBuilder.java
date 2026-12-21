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

import org.ikasan.builder.component.Builder;
import org.ikasan.exceptionResolver.ExceptionResolver;
import org.ikasan.exceptionResolver.action.ExceptionAction;
import org.ikasan.spec.flow.FlowElement;

/**
 * Contract for an Exception Resolver Builder.
 *
 * @author Ikasan Development Team.
 */
public interface ExceptionResolverBuilder extends Builder<ExceptionResolver>
{
    /**
     * Map the specified class to the given exception action.
     * @param exceptionClass
     * @param exceptionAction
     * @return
     */
    public ExceptionResolverBuilder addExceptionToAction(Class exceptionClass, ExceptionAction exceptionAction);

    /**
     * Associate a mapped class to a given exception action specific to a component name.
     * @param componentName
     * @param exceptionClass
     * @param exceptionAction
     * @return
     */
    public ExceptionResolverBuilder addExceptionToAction(String componentName, Class exceptionClass, ExceptionAction exceptionAction);

    /**
     * Associate a mapped class to a given exception action specific to a flow element
     * @param flowElement
     * @param exceptionClass
     * @param exceptionAction
     * @return
     */
    public ExceptionResolverBuilder addExceptionToAction(FlowElement flowElement, Class exceptionClass, ExceptionAction exceptionAction);

    /**
     * Take the given action when the exception thrown, or any exception in its chain of causes, is an instance of
     * the given cause class. A matching cause rule wins over a rule added with <code>addExceptionToAction</code>.
     *
     * @param causeClass the cause to look for; subclasses match
     * @param exceptionAction the action to take
     * @return this builder
     */
    public ExceptionResolverBuilder addExceptionCauseToAction(Class causeClass, ExceptionAction exceptionAction);

    /**
     * Take the given action when an instance of the given exception class is thrown and it, or an exception in its
     * chain of causes, is an instance of the given cause class.
     *
     * @param exceptionClass the exception thrown, or null for any exception
     * @param causeClass the cause to look for; subclasses match
     * @param directCauseOnly true to look only at the direct cause, false to look down the whole chain of causes
     * @param exceptionAction the action to take
     * @return this builder
     */
    public ExceptionResolverBuilder addExceptionCauseToAction(Class exceptionClass, Class causeClass, boolean directCauseOnly, ExceptionAction exceptionAction);

    /**
     * As {@link #addExceptionCauseToAction(Class, Class, boolean, ExceptionAction)}, for one component only.
     *
     * @param componentName the component the rule applies to
     * @param exceptionClass the exception thrown, or null for any exception
     * @param causeClass the cause to look for; subclasses match
     * @param directCauseOnly true to look only at the direct cause, false to look down the whole chain of causes
     * @param exceptionAction the action to take
     * @return this builder
     */
    public ExceptionResolverBuilder addExceptionCauseToAction(String componentName, Class exceptionClass, Class causeClass, boolean directCauseOnly, ExceptionAction exceptionAction);
}
