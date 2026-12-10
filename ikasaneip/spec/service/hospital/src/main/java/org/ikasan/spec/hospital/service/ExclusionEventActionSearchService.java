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
package org.ikasan.spec.hospital.service;

import org.ikasan.spec.search.PagedSearchResult;

import java.util.Date;

/**
 * Searches the actions taken on excluded events: which exclusions were resubmitted or ignored, by whom and when.
 *
 * @param <ACTION> the exclusion event action type
 */
public interface ExclusionEventActionSearchService<ACTION>
{
    /**
     * Returns one page of actions. Each filter is optional: a null filter matches every action.
     *
     * @param pageNo the page number, from 0
     * @param pageSize the number of actions in a page
     * @param orderBy the property to order by: timestamp, moduleName, flowName, errorUri, action or actionedBy;
     *                null orders by timestamp
     * @param orderAscending true to order ascending, false descending
     * @param moduleName only actions of this module
     * @param flowName only actions of this flow
     * @param action only actions of this kind, as stored: {@code re-submitted} or {@code ignored}
     * @param actionedBy only actions by this user
     * @param fromDate only actions taken after this time
     * @param untilDate only actions taken before this time
     * @return the page of actions and the number of actions that match
     * @throws IllegalArgumentException when orderBy is not one of the properties above
     */
    PagedSearchResult<ACTION> find(int pageNo, int pageSize, String orderBy, boolean orderAscending,
        String moduleName, String flowName, String action, String actionedBy, Date fromDate, Date untilDate);
}
