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
package org.ikasan.rest.module.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import java.util.ArrayList;
import java.util.List;

@Configuration
@EnableWebSecurity
@EnableWebMvc
@EnableMethodSecurity
public class WebSecurityConfig {

    @Value("${ikasan.additional.unsecured.endpoint:}")
    private List<String> additionalUnsecuredEndpoints = new ArrayList<>();

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration authenticationConfiguration) throws Exception {
        return authenticationConfiguration.getAuthenticationManager();
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        additionalUnsecuredEndpoints.addAll(List.of("/login.jsp", "/css/**", "/images/**", "/js/**", "/rest/**", "/actuator/**"));
        http
            .httpBasic(httpSecurityHttpBasicConfigurer -> {})
            .authorizeHttpRequests(authorizationManagerRequestMatcherRegistry
                -> authorizationManagerRequestMatcherRegistry
                    .requestMatchers(additionalUnsecuredEndpoints.toArray(new String[additionalUnsecuredEndpoints.size()]))
                    .permitAll()
                    .requestMatchers("/admin/**")
                    .hasAnyAuthority("ALL", "WebServiceAdmin", "WriteBlueConsole")
                    .requestMatchers("/**")
                    .hasAnyAuthority("ALL", "ReadBlueConsole")
                    .anyRequest().authenticated())
            .formLogin(httpSecurityFormLoginConfigurer
                -> httpSecurityFormLoginConfigurer.loginPage("/login.jsp")
                .loginProcessingUrl("/j_spring_security_check")
                .usernameParameter("j_username")
                .passwordParameter("j_password")
                .defaultSuccessUrl("/home.htm",true)
                .permitAll())
            .logout(httpSecurityLogoutConfigurer -> httpSecurityLogoutConfigurer
                .logoutSuccessUrl("/")
                .logoutUrl("/j_spring_security_logout")
                .deleteCookies("JSESSIONID"))
            .csrf(httpSecurityCsrfConfigurer
                -> httpSecurityCsrfConfigurer.ignoringRequestMatchers("/rest/**", "/modules/**", "/j_spring_security_check"))
            .headers(httpSecurityHeadersConfigurer
                -> {httpSecurityHeadersConfigurer.frameOptions(frameOptionsConfig
                    -> frameOptionsConfig.sameOrigin());
                    httpSecurityHeadersConfigurer.contentSecurityPolicy(contentSecurityPolicy
                    -> contentSecurityPolicy.policyDirectives("script-src 'self'"));
            });

        return http.build();
    }
}
