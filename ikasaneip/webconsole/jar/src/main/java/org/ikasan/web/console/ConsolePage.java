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
package org.ikasan.web.console;

import java.util.List;
import java.util.Optional;

/**
 * A page of the console, shown in the navigation.
 *
 * @param id the last part of the page's path, {@code /console/{id}}
 * @param title the name shown in the navigation
 * @param level the REST authorisation level the page needs, {@code read} or {@code write}; the browser hides the page
 *              from users without it
 * @param jspConsolePath where the same page is in the JSP console, or {@code null} once the page has moved to this
 *                       console; a moved page runs the script {@code assets/js/pages/{id}.js}
 */
public record ConsolePage(String id, String title, String level, String jspConsolePath)
{
    /** The pages in navigation order. */
    public static final List<ConsolePage> PAGES = List.of(
        new ConsolePage("modules", "Modules", "read", null),
        new ConsolePage("wiretap", "Wiretap events", "read", "/events/search.htm"),
        new ConsolePage("system-events", "System events", "read", "/admin/systemEvents/search.htm"),
        new ConsolePage("scheduler", "Scheduler", "read", "/admin/viewScheduler.htm"));

    /** Whether the page has moved to this console. Pages that have not yet link to the JSP console instead. */
    public boolean migrated()
    {
        return jspConsolePath == null;
    }

    public static Optional<ConsolePage> find(String id)
    {
        return PAGES.stream().filter(page -> page.id().equals(id)).findFirst();
    }
}
