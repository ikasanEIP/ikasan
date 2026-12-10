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

import org.ikasan.rest.module.dto.ErrorDto;
import org.ikasan.rest.module.dto.ErrorSummaryDto;
import org.ikasan.rest.module.util.DateTimeConverter;
import org.ikasan.spec.error.reporting.ErrorOccurrence;
import org.ikasan.spec.error.reporting.ErrorReportingService;
import org.ikasan.spec.module.ModuleService;
import org.ikasan.spec.search.PagedSearchResult;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.ikasan.rest.module.security.IkasanRead;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.text.ParseException;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Module application implementing the REST contract
 */
@RequestMapping("/rest/error")
@RestController
public class ErrorApplication
{

    @Autowired
    private ErrorReportingService errorReportingService;

    @Autowired
    /** The module container (effectively holds the DTO) */
    private ModuleService moduleService;

    private DateTimeConverter dateTimeConverter = new DateTimeConverter();

    /**
     * Retrieves a paginated list of error occurrences based on the specified parameters.
     *
     * @param pageNumber The page number to retrieve (default is 0)
     * @param pageSize The number of items per page (default is 20)
     * @param orderBy The field by which to order the results (default is timestamp)
     * @param orderAscending Flag indicating whether the results should be ordered in ascending order (default is false)
     * @param flow The flow to filter the results by, can be null
     * @param componentName The component name to filter the results by, can be null
     * @param fromDateTime The starting date and time in format yyyy-MM-dd'T'HH:mm:ss, can be null
     * @param untilDateTime The ending date and time in format yyyy-MM-dd'T'HH:mm:ss, can be null
     * @return ResponseEntity containing a paginated list of error occurrences or an error message in case of
     * invalid date format
     */
    @RequestMapping(method = RequestMethod.GET,
        value = "/")
    @IkasanRead
    public ResponseEntity get(
        @RequestParam(value = "pageNumber",defaultValue = "0") int pageNumber,
        @RequestParam(value = "pageSize",defaultValue = "20") int pageSize,
        @RequestParam(value = "orderBy",defaultValue = "timestamp") String orderBy,
        @RequestParam(value = "orderAscending",defaultValue = "false") boolean orderAscending,
        @RequestParam(value = "flow",required = false) String flow,
        @RequestParam(value = "componentName",required = false) String componentName,
        @RequestParam(value= "fromDateTime",required = false) String fromDateTime,
        @RequestParam(value= "untilDateTime",required = false) String untilDateTime
        ) {

        String moduleName = moduleService.getModules().get(0).getName();
        PagedSearchResult<ErrorOccurrence> errors = null;
        try
        {
            errors = errorReportingService.find(
                pageNumber,
                pageSize,
                orderBy,
                orderAscending,
                moduleName,
                flow,
                componentName,
                dateTimeConverter.getDate(fromDateTime),
                dateTimeConverter.getDate(untilDateTime)
                );
            return new ResponseEntity(errors, HttpStatus.OK);

        }
        catch (ParseException e)
        {
            return new ResponseEntity(new ErrorDto("fromDateTime or untilDateTime has invalid dateTime format not following yyyy-MM-dd'T'HH:mm:ss."),
                HttpStatus.BAD_REQUEST);
        }

    }

    /** The most errors {@link #getErrors(List)} returns at once: the largest page the console shows. */
    static final int MAX_URIS = 100;

    /**
     * Returns the errors with the given uris, for example those of a page of exclusions, in one request. Each error
     * is summarised, without its stack trace or event. Uris with no error in this module are left out, so the caller
     * can tell which errors the module no longer holds.
     *
     * @param uris the errors' uris, at most {@value #MAX_URIS}
     * @return the errors found, in the order of the uris, or HTTP 400 when more than {@value #MAX_URIS} uris are given
     */
    @RequestMapping(method = RequestMethod.GET,
        value = "/uris")
    @IkasanRead
    public ResponseEntity getErrors(@RequestParam(value = "uri", required = false) List<String> uris)
    {
        if (uris == null || uris.isEmpty())
        {
            return new ResponseEntity(List.of(), HttpStatus.OK);
        }
        if (uris.size() > MAX_URIS)
        {
            return new ResponseEntity(new ErrorDto("At most " + MAX_URIS + " uris can be given at once."),
                HttpStatus.BAD_REQUEST);
        }
        String moduleName = moduleService.getModules().get(0).getName();
        Map<String, ErrorOccurrence> errors = errorReportingService.find(uris);
        List<ErrorSummaryDto> found = uris.stream().distinct()
            .map(errors::get)
            .filter(Objects::nonNull)
            .filter(error -> moduleName.equals(error.getModuleName()))
            .map(ErrorSummaryDto::from)
            .toList();
        return new ResponseEntity(found, HttpStatus.OK);
    }

    /**
     * Returns one error occurrence, with its details and event.
     *
     * @param uri the error's uri, as returned by the search
     * @return the error, or HTTP 404 when there is no such error in this module
     */
    @RequestMapping(method = RequestMethod.GET,
        value = "/{uri}")
    @IkasanRead
    public ResponseEntity getError(@PathVariable("uri") String uri)
    {
        ErrorOccurrence error = (ErrorOccurrence) errorReportingService.find(uri);
        String moduleName = moduleService.getModules().get(0).getName();
        if (error == null || !moduleName.equals(error.getModuleName()))
        {
            return new ResponseEntity(new ErrorDto("Error [" + uri + "] was not found."), HttpStatus.NOT_FOUND);
        }
        return new ResponseEntity(error, HttpStatus.OK);
    }

}
