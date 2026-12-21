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

import org.springframework.core.convert.converter.Converter;

/**
 * Reads a {@code logTriggers[n]} entry: {@code <flow name>,<before or after>,<component name>[,<action>]}.
 * The action is {@code INSERT} (the default) or {@code DELETE}, in any case.
 */
public class LogTriggerConfigurationConverter implements Converter<String, LogTriggerConfiguration> {

    @Override
    public LogTriggerConfiguration convert(String source) {
        String[] fields = source.split(",");
        if (fields.length < 3 || fields.length > 4) {
            throw new IllegalArgumentException("A log trigger is <flow name>,<before or after>,<component name>"
                + "[,INSERT or DELETE], not [" + source + "]");
        }
        LogTriggerConfiguration configuration = new LogTriggerConfiguration();
        configuration.setFlowName(fields[0].trim());
        configuration.setRelationship(fields[1].trim().toLowerCase());
        configuration.setComponentName(fields[2].trim());
        configuration.setAction(fields.length == 4
            ? WiretapTriggerAction.valueOf(fields[3].trim().toUpperCase())
            : WiretapTriggerAction.INSERT);
        return configuration;
    }
}
