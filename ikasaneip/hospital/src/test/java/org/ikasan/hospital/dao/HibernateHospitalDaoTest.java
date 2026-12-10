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
package org.ikasan.hospital.dao;

import org.ikasan.hospital.HospitalAutoConfiguration;
import org.ikasan.hospital.HospitalTestAutoConfiguration;
import org.ikasan.hospital.model.ExclusionEventActionImpl;
import org.ikasan.spec.hospital.model.ExclusionEventAction;
import org.ikasan.spec.search.PagedSearchResult;
import org.junit.Assert;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit4.SpringJUnit4ClassRunner;

import java.util.Date;
import java.util.List;

/**
 * 
 * @author Ikasan Development Team
 *
 */
@SuppressWarnings("unqualified-field-access")
@RunWith(SpringJUnit4ClassRunner.class)
@ContextConfiguration(classes = {HospitalAutoConfiguration.class, HospitalTestAutoConfiguration.class})
public class HibernateHospitalDaoTest
{

	@Autowired
    HospitalDao hospitalDao;
	
	@Test
    @DirtiesContext
	public void test_SaveExclusionEvent_success()
	{
		ExclusionEventAction action = new ExclusionEventActionImpl("errorUri", "actionedBy", "state", "event".getBytes(), "moduleName", "flowName");
		
		this.hospitalDao.saveOrUpdate(action);
	}

    @Test
    @DirtiesContext
    public void test_getExclusionEventAction_success()
    {
        // setup
        ExclusionEventAction action = new ExclusionEventActionImpl("errorUri", "actionedBy", "state", "event".getBytes(), "moduleName", "flowName");

        this.hospitalDao.saveOrUpdate(action);

        // test
        ExclusionEventAction result = this.hospitalDao.getExclusionEventActionByErrorUri("errorUri");

        Assert.assertEquals(action,result);
    }

    // ---- paged search ----

    private void action(String errorUri, String moduleName, String flowName, String action, String actionedBy, long timestamp)
    {
        ExclusionEventAction exclusionEventAction = new ExclusionEventActionImpl(errorUri, actionedBy, action,
            "event".getBytes(), moduleName, flowName);
        exclusionEventAction.setTimestamp(timestamp);
        this.hospitalDao.saveOrUpdate(exclusionEventAction);
    }

    private void someActions()
    {
        action("1", "moduleA", "flowA", ExclusionEventActionImpl.RESUBMIT, "alice", 1000L);
        action("2", "moduleA", "flowA", ExclusionEventActionImpl.IGNORED, "bob", 2000L);
        action("3", "moduleA", "flowB", ExclusionEventActionImpl.RESUBMIT, "bob", 3000L);
        action("4", "moduleB", "flowA", ExclusionEventActionImpl.RESUBMIT, "alice", 4000L);
        action("5", "moduleA", "flowA", ExclusionEventActionImpl.RESUBMIT, "carol", 5000L);
    }

    private static List<String> errorUris(PagedSearchResult<ExclusionEventAction> result)
    {
        return result.getPagedResults().stream().map(ExclusionEventAction::getErrorUri).toList();
    }

    @Test
    @DirtiesContext
    public void search_without_filters_returns_every_action_newest_first()
    {
        someActions();

        PagedSearchResult<ExclusionEventAction> result = this.hospitalDao.find(0, 20, null, false,
            null, null, null, null, null, null);

        Assert.assertEquals(List.of("5", "4", "3", "2", "1"), errorUris(result));
        Assert.assertEquals(5, result.getResultSize());
    }

    @Test
    @DirtiesContext
    public void search_filters_by_module_flow_action_and_user()
    {
        someActions();

        Assert.assertEquals(List.of("5", "3", "2", "1"), errorUris(this.hospitalDao.find(0, 20, "timestamp", false,
            "moduleA", null, null, null, null, null)));
        Assert.assertEquals(List.of("5", "2", "1"), errorUris(this.hospitalDao.find(0, 20, "timestamp", false,
            "moduleA", "flowA", null, null, null, null)));
        Assert.assertEquals(List.of("2"), errorUris(this.hospitalDao.find(0, 20, "timestamp", false,
            "moduleA", null, ExclusionEventActionImpl.IGNORED, null, null, null)));
        Assert.assertEquals(List.of("3", "2"), errorUris(this.hospitalDao.find(0, 20, "timestamp", false,
            "moduleA", null, null, "bob", null, null)));
    }

    @Test
    @DirtiesContext
    public void search_filters_by_time_after_from_and_before_until()
    {
        someActions();

        PagedSearchResult<ExclusionEventAction> result = this.hospitalDao.find(0, 20, "timestamp", true,
            null, null, null, null, new Date(1000L), new Date(4000L));

        Assert.assertEquals(List.of("2", "3"), errorUris(result));
    }

    @Test
    @DirtiesContext
    public void search_returns_one_page_and_counts_every_match()
    {
        someActions();

        PagedSearchResult<ExclusionEventAction> result = this.hospitalDao.find(1, 2, "timestamp", false,
            "moduleA", null, null, null, null, null);

        Assert.assertEquals(List.of("2", "1"), errorUris(result));
        Assert.assertEquals(2, result.getFirstResultIndex());
        Assert.assertEquals(4, result.getResultSize());
        Assert.assertTrue(result.isLastPage());
    }

    @Test
    @DirtiesContext
    public void search_orders_by_the_given_property()
    {
        someActions();

        PagedSearchResult<ExclusionEventAction> result = this.hospitalDao.find(0, 20, "actionedBy", true,
            "moduleA", null, null, null, null, null);

        Assert.assertEquals(List.of("alice", "bob", "bob", "carol"),
            result.getPagedResults().stream().map(ExclusionEventAction::getActionedBy).toList());
    }

    @Test(expected = IllegalArgumentException.class)
    public void search_cannot_order_by_an_unknown_property()
    {
        this.hospitalDao.find(0, 20, "event", false, null, null, null, null, null, null);
    }
}
