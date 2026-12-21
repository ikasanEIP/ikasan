/*
 *  ====================================================================
 *  Ikasan Enterprise Integration Platform
 *
 *  Distributed under the Modified BSD License.
 *  Copyright notice: The copyright for this software and a full listing
 *  of individual contributors are as shown in the packaged copyright.txt
 *  file.
 *
 *  All rights reserved.
 *
 *  Redistribution and use in source and binary forms, with or without
 *  modification, are permitted provided that the following conditions are met:
 *
 *   - Redistributions of source code must retain the above copyright notice,
 *     this list of conditions and the following disclaimer.
 *
 *   - Redistributions in binary form must reproduce the above copyright notice,
 *     this list of conditions and the following disclaimer in the documentation
 *     and/or other materials provided with the distribution.
 *
 *   - Neither the name of the ORGANIZATION nor the names of its contributors may
 *     be used to endorse or promote products derived from this software without
 *     specific prior written permission.
 *
 *  THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS"
 *  AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE
 *  IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
 *  DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE
 *  FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL
 *  DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR
 *  SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER
 *  CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY,
 *  OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE
 *  USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 *  ====================================================================
 *
 */
package org.ikasan.module.service;

import org.junit.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;
import org.springframework.core.convert.support.DefaultConversionService;

import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class LogTriggerConfigurationConverterTest {

    private final LogTriggerConfigurationConverter converter = new LogTriggerConfigurationConverter();

    @Test
    public void reads_flow_relationship_component_and_action() {
        LogTriggerConfiguration configuration = converter.convert("Orders Flow , AFTER,Orders Converter, delete");
        assertEquals("Orders Flow", configuration.getFlowName());
        assertEquals("after", configuration.getRelationship());
        assertEquals("Orders Converter", configuration.getComponentName());
        assertEquals(WiretapTriggerAction.DELETE, configuration.getAction());
    }

    @Test
    public void action_defaults_to_insert() {
        LogTriggerConfiguration configuration = converter.convert("Orders Flow,before,Orders Consumer");
        assertEquals("before", configuration.getRelationship());
        assertEquals(WiretapTriggerAction.INSERT, configuration.getAction());
    }

    @Test(expected = IllegalArgumentException.class)
    public void too_few_fields_are_refused() {
        converter.convert("Orders Flow,before");
    }

    @Test(expected = IllegalArgumentException.class)
    public void a_time_to_live_is_refused() {
        // log triggers have no time to live: "720" is not an action
        converter.convert("Orders Flow,before,Orders Consumer,720");
    }

    @Test(expected = IllegalArgumentException.class)
    public void too_many_fields_are_refused() {
        converter.convert("Orders Flow,before,Orders Consumer,720,INSERT");
    }

    @Test
    public void module_properties_bind_log_triggers_next_to_wiretap_triggers() {
        MapConfigurationPropertySource properties = new MapConfigurationPropertySource(Map.of(
            "ikasan.module.activator.wiretap.triggers[0]", "Orders Flow,before,Orders Consumer,720",
            "ikasan.module.activator.wiretap.logTriggers[0]", "Orders Flow,before,Orders Consumer",
            "ikasan.module.activator.wiretap.logTriggers[1]", "Orders Flow,after,Orders Converter,DELETE",
            "ikasan.module.activator.wiretap.deleteAllLogTriggers", "true"));
        DefaultConversionService conversionService = new DefaultConversionService();
        conversionService.addConverter(new WiretapTriggerConfigurationConverter());
        conversionService.addConverter(converter);
        WiretapTriggerSetupServiceConfiguration configuration = new Binder(List.of(properties), null,
            conversionService).bind("ikasan.module.activator.wiretap", WiretapTriggerSetupServiceConfiguration.class)
            .get();

        assertEquals("720", configuration.getTriggers().get(0).getTimeToLive());
        assertEquals(2, configuration.getLogTriggers().size());
        assertEquals("Orders Consumer", configuration.getLogTriggers().get(0).getComponentName());
        assertEquals(WiretapTriggerAction.DELETE, configuration.getLogTriggers().get(1).getAction());
        assertTrue(configuration.getDeleteAllLogTriggers());
    }
}
