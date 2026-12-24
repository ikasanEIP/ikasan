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

import org.ikasan.spec.flow.FlowElement;

import java.util.List;

/**
 * Contract for a Route creation.
 *
 * @author Ikasan Development Team
 */
public interface Route
{
	/**
	 * Add flow elements to the end of the route.
	 * @param flowElement
     */
	public void addFlowElement(FlowElement flowElement);

    /**
     * Add flow elements to the top of the route.
     * @param flowElement
     */
    public void addFlowElementAsFirst(FlowElement flowElement);

    /**
	 * Add a nested route to the existing route.
	 * @param route
     */
	public void addNestedRoute(Route route);

	/**
	 * Get the flow elements within this route.
	 * @return
     */
	public List<FlowElement> getFlowElements();

	/**
	 * Get the nested routes within this route.
	 * @return
     */
	public List<Route> getNestedRoutes();

	/**
	 * Add a flow element to the end of the route together with its sub-flow, the route a concurrent splitter
	 * invokes for each split.
	 * @param flowElement
	 * @param subFlow
	 */
	default void addFlowElement(FlowElement flowElement, Route subFlow)
	{
		throw new UnsupportedOperationException("This route does not support sub-flows");
	}

	/**
	 * Get the sub-flow of a flow element within this route.
	 * @param flowElement
	 * @return the sub-flow or null if the flow element has none
	 */
	default Route getSubFlow(FlowElement flowElement)
	{
		return null;
	}
}
