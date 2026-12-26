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
package org.ikasan.wiretap.service;

import org.ikasan.spec.persistence.BatchInsert;
import org.ikasan.wiretap.dao.WiretapEventConverter;
import org.ikasan.wiretap.model.WiretapFlowEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.ikasan.spec.flow.FlowEvent;
import org.ikasan.spec.harvest.HarvestService;
import org.ikasan.spec.housekeeping.HousekeepService;
import org.ikasan.spec.module.ModuleService;
import org.ikasan.spec.search.PagedSearchResult;
import org.ikasan.spec.wiretap.WiretapEvent;
import org.ikasan.spec.wiretap.WiretapService;
import org.ikasan.spec.wiretap.WiretapDao;
import org.ikasan.wiretap.model.WiretapEventFactory;
import org.springframework.beans.factory.InitializingBean;

import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collector;
import java.util.stream.Collectors;

/**
 * Default implementation of the <code>WiretapService</code>
 * 
 * @author Ikasan Development Team
 */
public class WiretapServiceImpl implements WiretapService<FlowEvent,PagedSearchResult<WiretapEvent>, Long>
        , InitializingBean, HousekeepService, HarvestService<WiretapEvent>, BatchInsert<WiretapEvent>
{
    /** Data access object for the persistence of <code>WiretapFlowEvent</code> */
    private WiretapDao wiretapDao;

    /** Logger for this class */
    private static Logger logger = LoggerFactory.getLogger(WiretapServiceImpl.class);

    /** Optional service configuration for the persistence service */
    private WiretapServiceConfiguration wiretapServiceConfiguration;

    /**
     * Container for modules
     */
    private ModuleService moduleService;

    /** */
    private WiretapEventFactory wiretapEventFactory;


    private WiretapEventConverter eventConverter;
    
    /**
     * Constructor
     * 
     * @param wiretapDao - The wire tap DAO
     * @param moduleService - The module service to use
     */
    public WiretapServiceImpl(WiretapDao wiretapDao, ModuleService moduleService, WiretapEventFactory wiretapEventFactory)
    {
        this.wiretapDao = wiretapDao;
        if(wiretapDao == null)
        {
            throw new IllegalArgumentException("wiretapDao cannot be 'null'");
        }
        
        this.moduleService = moduleService;
        if(moduleService == null)
        {
            throw new IllegalArgumentException("moduleService cannot be 'null'");
        }

        this.wiretapEventFactory = wiretapEventFactory;
        if(wiretapEventFactory == null)
        {
            throw new IllegalArgumentException("wiretapEventFactory cannot be 'null'");
        }

        this.eventConverter = new WiretapEventConverter();
    }

    /**
     * Allows previously stored FlowEvents to be searched for.
     * 
     * @param pageNo - page index into the greater result set
     * @param pageSize - how many results to return in the result
     * @param orderBy - The field to order by
     * @param orderAscending - Ascending flag
     * @param moduleNames - Set of names of modules to include in search - must
     *            contain at least one moduleName
     * @param moduleFlow - The name of Flow internal to the Module
     * @param componentName - The name of the component
     * @param eventId - The FlowEvent Id
     * @param payloadId - The Payload Id
     * @param fromDate - Include only events after fromDate
     * @param untilDate - Include only events before untilDate
     * @param payloadContent - The Payload content
     * 
     * @throws IllegalArgumentException - if moduleNames is null or empty
     * @return List of <code>WiretapFlowEventHeader</code> representing the result
     *         of the search
     */
    public PagedSearchResult<WiretapEvent> findWiretapEvents(int pageNo, int pageSize, String orderBy, boolean orderAscending, Set<String> moduleNames,
            String moduleFlow, String componentName, String eventId, String payloadId, Date fromDate, Date untilDate, String payloadContent)
    {
        if (pageNo < 0)
        {
            throw new IllegalArgumentException("pageNo must be >= 0");
        }
        if (pageSize < 1)
        {
            throw new IllegalArgumentException("pageSize must be > 0");
        }
        return wiretapDao.findWiretapEvents(pageNo, pageSize, orderBy, orderAscending, moduleNames, moduleFlow, componentName, eventId, payloadId, fromDate, untilDate,
            payloadContent);
    }

    @Override
    public PagedSearchResult<WiretapEvent> findWiretapEvents(int pageNo, int pageSize, String orderBy, boolean orderAscending, Set<String> moduleNames, Set<String> moduleFlow, Set<String> componentName, String eventId, String payloadId, Date fromDate, Date untilDate, String payloadContent)
    {
        if (pageNo < 0)
        {
            throw new IllegalArgumentException("pageNo must be >= 0");
        }
        if (pageSize < 1)
        {
            throw new IllegalArgumentException("pageSize must be > 0");
        }
        return wiretapDao.findWiretapEvents(pageNo, pageSize, orderBy, orderAscending, moduleNames, moduleFlow, componentName, eventId, payloadId, fromDate, untilDate,
                payloadContent);
    }

    /**
     * Get a wireTap event given its Id
     * 
     * @param wiretapEventId - The Id to search with
     * @return The WiretapFlowEvent
     */
    public WiretapEvent getWiretapEvent(Long wiretapEventId)
    {
        WiretapEvent wiretapEvent = wiretapDao.findById(wiretapEventId);
        if (wiretapEvent != null)
        {
            // before returning wiretapFlowEvent, check that we can access the
            // associated module
            // this is an easier security check that access controlling every
            // WiretapFlowEvent individually
            // If the user can 'read' the module, then they are allowed to read
            // its associated WiretapFlowEvents
            moduleService.getModule(wiretapEvent.getModuleName());
        }
        return wiretapEvent;
    }

    /**
     * Wiretap an FlowEvent
     * 
     * @param event - FlowEvent to be wiretapped
     * @param componentName - The component this FlowEvent is currently in
     * @param moduleName - The module this FlowEvent is currently in
     * @param flowName - The Flow this FlowEvent is currently in
     * @param timeToLive - Time to live for the persistence
     */
    public void tapEvent(FlowEvent event, String componentName, String moduleName, String flowName, Long timeToLive)
    {
        tapEvent(event, componentName, moduleName, flowName, timeToLive, Runnable::run);
    }

    @Override
    public void tapEvent(FlowEvent event, String componentName, String moduleName, String flowName, Long timeToLive, Consumer<Runnable> transactionalWork)
    {
        long expiry = System.currentTimeMillis() + (timeToLive * 60000l);
        WiretapEvent wiretapEvent = wiretapEventFactory.newEvent(moduleName, flowName, componentName, event, expiry);
        transactionalWork.accept(() -> {
            this.wiretapDao.save(wiretapEvent);
            if (logger.isDebugEnabled())
            {
                logger.debug("Created wiretapFlowEvent [" + wiretapEvent.toString() + "]");
            }
        });
    }

    @Override
    public void afterPropertiesSet() throws Exception
    {
        if (wiretapServiceConfiguration != null)
        {
            wiretapDao.setHousekeepingBatchSize(wiretapServiceConfiguration.getHousekeepingBatchSize());
            wiretapDao.setBatchHousekeepDelete(wiretapServiceConfiguration.isBatchHousekeepDelete());
            wiretapDao.setTransactionBatchSize(wiretapServiceConfiguration.getTransactionBatchSize());
        }
    }

    public WiretapServiceConfiguration getWiretapServiceConfiguration()
    {
        return wiretapServiceConfiguration;
    }

    public void setWiretapServiceConfiguration(WiretapServiceConfiguration wiretapServiceConfiguration)
    {
        this.wiretapServiceConfiguration = wiretapServiceConfiguration;
    }

	/* (non-Javadoc)
	 * @see org.ikasan.spec.management.HousekeeperService#houseKeepablesExist()
	 */
	@Override
	public boolean housekeepablesExist()
	{
		return this.wiretapDao.housekeepablesExist();
	}

    @Override
    public void setHousekeepingBatchSize(Integer housekeepingBatchSize)
    {
        wiretapDao.setBatchHousekeepDelete(true);
        wiretapDao.setHousekeepingBatchSize(housekeepingBatchSize);
    }

    @Override
    public void setTransactionBatchSize(Integer transactionBatchSize)
    {
        wiretapDao.setTransactionBatchSize(transactionBatchSize);
    }

    /* (non-Javadoc)
     * @see org.ikasan.spec.persistence.WiretapService#housekeep()
     */
	@Override
    public void housekeep()
    {
    	logger.info("persistence housekeep called");
    	long startTime = System.currentTimeMillis();
        wiretapDao.deleteAllExpired();
        long endTime = System.currentTimeMillis();
        logger.info("persistence housekeep completed in ["+(endTime-startTime)+" ms]");
    }

    @Override
    public List<WiretapEvent> harvest(int transactionBatchSize)
    {
        return this.wiretapDao.getHarvestableRecords(transactionBatchSize);
    }

    @Override
    public boolean harvestableRecordsExist()
    {
        return true;
    }

    @Override
    public void save(WiretapEvent event)
    {
        this.wiretapDao.save(event);
    }

    @Override
    public void saveHarvestedRecord(WiretapEvent harvestedRecord)
    {
        this.save(harvestedRecord);
    }

    @Override
    public void updateAsHarvested(List<WiretapEvent> events)
    {
        this.wiretapDao.updateAsHarvested(events);
    }

    @Override
    public void insert(List<WiretapEvent> entities)
    {
        // Convert to hibernate specific domain objects
        entities = this.eventConverter.convert(entities);
        wiretapDao.save(entities);
    }
}
