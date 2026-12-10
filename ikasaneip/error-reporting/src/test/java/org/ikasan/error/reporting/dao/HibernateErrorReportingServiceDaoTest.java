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
package org.ikasan.error.reporting.dao;

import org.ikasan.error.reporting.ErrorReportingAutoConfiguration;
import org.ikasan.error.reporting.ErrorReportingTestAutoConfiguration;
import org.ikasan.error.reporting.model.ErrorOccurrenceImpl;
import org.ikasan.spec.error.reporting.ErrorOccurrence;
import org.ikasan.spec.error.reporting.ErrorReportingService;
import org.ikasan.spec.error.reporting.ErrorReportingServiceDao;
import org.junit.Assert;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.junit4.SpringJUnit4ClassRunner;

import java.util.ArrayList;
import java.util.List;

import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.BEFORE_TEST_METHOD;

/**
 * Test class for HibernateExclusionServiceDao.
 * 
 * @author Ikasan Development Team
 */
@RunWith(SpringJUnit4ClassRunner.class)
//specifies the Spring configuration to load for this test fixture
@ContextConfiguration(classes = {ErrorReportingAutoConfiguration.class, ErrorReportingTestAutoConfiguration.class})
@Sql(scripts = {"/modifyErrorOccurrenceTable.sql"}, executionPhase = BEFORE_TEST_METHOD)
public class HibernateErrorReportingServiceDaoTest
{
    @Autowired
    ErrorReportingServiceDao<ErrorOccurrence, String> errorReportingServiceDao;

    Exception exception = new Exception("failed error occurence msg");

    /**
     * Test save of errorOccurrence
     */
    @DirtiesContext
    @Test
    public void test_save_and_find()
    {
        ErrorOccurrenceImpl errorOccurrence = new ErrorOccurrenceImpl("moduleName", "flowName", "componentName", "error detail", exception.getMessage(), exception.getClass().getName(), ErrorReportingService.DEFAULT_TIME_TO_LIVE);

        ErrorOccurrence persistedErrorOccurrence = errorReportingServiceDao.find(errorOccurrence.getUri());
        Assert.assertNull("Should not be found", persistedErrorOccurrence);

        errorReportingServiceDao.save(errorOccurrence);
        persistedErrorOccurrence = errorReportingServiceDao.find(errorOccurrence.getUri());
        Assert.assertTrue("Should be found", persistedErrorOccurrence.equals(errorOccurrence));
    }

    /**
     * Test save of errorOccurrence
     */
    @DirtiesContext
    @Test
    public void test_batch_save_and_find()
    {
        ErrorOccurrenceImpl errorOccurrence = new ErrorOccurrenceImpl("moduleName", "flowName", "componentName", "error detail", exception.getMessage(), exception.getClass().getName(), ErrorReportingService.DEFAULT_TIME_TO_LIVE);

        List<ErrorOccurrence> errorOccurrences = new ArrayList<>();
        errorOccurrences.add(errorOccurrence);

        ErrorOccurrence persistedErrorOccurrence = errorReportingServiceDao.find(errorOccurrence.getUri());
        Assert.assertNull("Should not be found", persistedErrorOccurrence);

        errorReportingServiceDao.save(errorOccurrences);

        persistedErrorOccurrence = errorReportingServiceDao.find(errorOccurrence.getUri());
        Assert.assertTrue("Should be found", persistedErrorOccurrence.equals(errorOccurrence));
    }

    /**
     * Finds several errors by uri, leaving out uris with no error. In a running module, reading these results as a
     * stream outside a transaction failed because the connection was closed first; that case is covered by the
     * console's browser tests ({@code ExclusionsPageTest}), as this test's set-up does not close it.
     */
    @DirtiesContext
    @Test
    public void test_find_by_uris()
    {
        ErrorOccurrenceImpl first = new ErrorOccurrenceImpl("moduleName", "flowName", "firstComponent", "error detail", exception.getMessage(), exception.getClass().getName(), ErrorReportingService.DEFAULT_TIME_TO_LIVE);
        ErrorOccurrenceImpl second = new ErrorOccurrenceImpl("moduleName", "flowName", "secondComponent", "error detail", exception.getMessage(), exception.getClass().getName(), ErrorReportingService.DEFAULT_TIME_TO_LIVE);
        errorReportingServiceDao.save(first);
        errorReportingServiceDao.save(second);

        java.util.Map<String, ErrorOccurrence> found =
            errorReportingServiceDao.find(List.of(first.getUri(), second.getUri(), "unknown"));

        Assert.assertEquals(2, found.size());
        Assert.assertEquals(first, found.get(first.getUri()));
        Assert.assertEquals(second, found.get(second.getUri()));
    }

    /**
     * Test exclusion
     */
    @DirtiesContext
    @Test
    public void test_deleteExpired_operation()
    {
        // new event with 1 milli expiry
        ErrorOccurrenceImpl errorOccurrenceExpired = new ErrorOccurrenceImpl("moduleName", "flowName", "componentName", "error detail", exception.getMessage(), exception.getClass().getName(), 1L);

        try
        {
            Thread.sleep(1);
        }
        catch(InterruptedException e)
        {
            Assert.fail("sleep woken early!");
        }

        ErrorOccurrenceImpl errorOccurrence = new ErrorOccurrenceImpl("moduleName", "flowName", "componentName", "error detail", exception.getMessage(), exception.getClass().getName(), ErrorReportingService.DEFAULT_TIME_TO_LIVE);
        Assert.assertNull("Non expired should not be found", errorReportingServiceDao.find(errorOccurrence.getUri()));
        Assert.assertNull("Expired should not be found", errorReportingServiceDao.find(errorOccurrenceExpired.getUri()) );

        errorReportingServiceDao.save(errorOccurrence);
        errorReportingServiceDao.save(errorOccurrenceExpired);
        Assert.assertNotNull("Non expired should not be found", errorReportingServiceDao.find(errorOccurrence.getUri()));
        Assert.assertNotNull("Expired should not be found", errorReportingServiceDao.find(errorOccurrenceExpired.getUri()) );

        try
        {
            Thread.sleep(100);
        }
        catch(InterruptedException e)
        {
            Assert.fail("sleep woken early!");
        }

        errorReportingServiceDao.deleteExpired();
        Assert.assertNull("Expired should not be found", errorReportingServiceDao.find(errorOccurrenceExpired.getUri()) );
        Assert.assertNotNull("Non expired should be found", errorReportingServiceDao.find(errorOccurrence.getUri()));
    }

}