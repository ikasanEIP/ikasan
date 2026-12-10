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
package org.ikasan.rest.module;

import org.ikasan.model.ArrayListPagedSearchResult;
import org.ikasan.rest.module.dto.ErrorDto;
import org.ikasan.rest.module.dto.ExclusionEventActionDto;
import org.ikasan.rest.module.security.IkasanRead;
import org.ikasan.rest.module.util.DateTimeConverter;
import org.ikasan.spec.hospital.model.ExclusionEventAction;
import org.ikasan.spec.hospital.service.ExclusionEventActionSearchService;
import org.ikasan.spec.hospital.service.HospitalManagementService;
import org.ikasan.spec.module.ModuleService;
import org.ikasan.spec.search.PagedSearchResult;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.text.ParseException;
import java.util.Date;
import java.util.List;

/**
 * The actions taken on this module's excluded events: which exclusions were resubmitted or ignored, by whom and when.
 * A resubmit or ignore removes the exclusion, so this is where a user finds what happened to it.
 */
@RequestMapping("/rest/exclusion/action")
@RestController
public class ExclusionActionApplication
{
    @Autowired
    private ExclusionEventActionSearchService<ExclusionEventAction> exclusionEventActionSearchService;

    @Autowired
    private HospitalManagementService<ExclusionEventAction, ?> hospitalManagementService;

    @Autowired
    private ModuleService moduleService;

    /**
     * Returns one page of this module's actions, without their events.
     *
     * @param pageNumber the page number, from 0
     * @param pageSize the number of actions in a page
     * @param orderBy timestamp, flowName, errorUri, action or actionedBy
     * @param orderAscending true to order ascending
     * @param flow only actions of this flow, can be null
     * @param action only actions of this kind, {@code re-submitted} or {@code ignored}, can be null
     * @param actionedBy only actions by this user, can be null
     * @param fromDateTime only actions after this time, in format yyyy-MM-dd'T'HH:mm:ss, can be null
     * @param untilDateTime only actions before this time, in format yyyy-MM-dd'T'HH:mm:ss, can be null
     * @return the page of actions, or HTTP 400 for a badly formatted date or an unknown orderBy
     */
    @RequestMapping(method = RequestMethod.GET,
        value = "/")
    @IkasanRead
    public ResponseEntity search(
        @RequestParam(value = "pageNumber", defaultValue = "0") int pageNumber,
        @RequestParam(value = "pageSize", defaultValue = "20") int pageSize,
        @RequestParam(value = "orderBy", defaultValue = "timestamp") String orderBy,
        @RequestParam(value = "orderAscending", defaultValue = "false") boolean orderAscending,
        @RequestParam(value = "flow", required = false) String flow,
        @RequestParam(value = "action", required = false) String action,
        @RequestParam(value = "actionedBy", required = false) String actionedBy,
        @RequestParam(value = "fromDateTime", required = false) String fromDateTime,
        @RequestParam(value = "untilDateTime", required = false) String untilDateTime)
    {
        Date fromDate;
        Date untilDate;
        try
        {
            DateTimeConverter dateTimeConverter = new DateTimeConverter();
            fromDate = dateTimeConverter.getDate(fromDateTime);
            untilDate = dateTimeConverter.getDate(untilDateTime);
        }
        catch (ParseException e)
        {
            return new ResponseEntity(new ErrorDto("fromDateTime or untilDateTime has invalid dateTime format not following yyyy-MM-dd'T'HH:mm:ss."),
                HttpStatus.BAD_REQUEST);
        }

        PagedSearchResult<ExclusionEventAction> actions;
        try
        {
            actions = exclusionEventActionSearchService.find(pageNumber, pageSize, orderBy, orderAscending,
                moduleName(), flow, action, actionedBy, fromDate, untilDate);
        }
        catch (IllegalArgumentException e)
        {
            return new ResponseEntity(new ErrorDto(e.getMessage()), HttpStatus.BAD_REQUEST);
        }

        List<ExclusionEventActionDto> page = actions.getPagedResults().stream().map(ExclusionEventActionDto::from).toList();
        return new ResponseEntity(new ArrayListPagedSearchResult<>(page, actions.getFirstResultIndex(),
            actions.getResultSize()), HttpStatus.OK);
    }

    /**
     * Returns the action taken on one exclusion, with its event.
     *
     * @param errorUri the uri of the error that excluded the event, as returned by the search
     * @return the action, or HTTP 404 when no action on that exclusion is held for this module
     */
    @RequestMapping(method = RequestMethod.GET,
        value = "/{errorUri}")
    @IkasanRead
    public ResponseEntity getAction(@PathVariable("errorUri") String errorUri)
    {
        ExclusionEventAction action = hospitalManagementService.getExclusionEventActionByErrorUri(errorUri);
        if (action == null || !moduleName().equals(action.getModuleName()))
        {
            return new ResponseEntity(new ErrorDto("Action on exclusion [" + errorUri + "] was not found."),
                HttpStatus.NOT_FOUND);
        }
        return new ResponseEntity(action, HttpStatus.OK);
    }

    private String moduleName()
    {
        return moduleService.getModules().get(0).getName();
    }
}
