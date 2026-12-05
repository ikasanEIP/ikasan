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

import org.ikasan.security.dao.HibernateAuthorityDaoImpl;
import org.ikasan.security.dao.HibernateSecurityDaoImpl;
import org.ikasan.security.dao.HibernateUserDaoImpl;
import org.ikasan.security.service.AuthenticationServiceImpl;
import org.ikasan.security.service.DashboardUserServiceImpl;
import org.ikasan.security.service.SecurityServiceImpl;
import org.ikasan.security.service.UserServiceImpl;
import org.ikasan.security.service.authentication.AuthenticationProviderFactory;
import org.ikasan.security.service.authentication.CustomAuthenticationProvider;
import org.ikasan.security.service.authentication.ModuleAuthenticationProviderFactoryImpl;
import org.ikasan.spec.security.dao.AuthorityDao;
import org.ikasan.spec.security.dao.SecurityDao;
import org.ikasan.spec.security.dao.UserDao;
import org.ikasan.spec.security.service.AuthenticationService;
import org.ikasan.spec.security.service.SecurityService;
import org.ikasan.spec.security.service.UserService;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.DependsOn;
import org.springframework.core.env.Environment;
import org.springframework.orm.jpa.JpaVendorAdapter;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;

import javax.sql.DataSource;
import java.util.Properties;

/**
 * Security services used to authenticate users of the module's REST API and web console:
 * the user and security services, their DAOs and persistence unit, and the authentication provider.
 */
@Configuration
public class IkasanSecurityConfiguration
{
    @Value("${ikasan.dashboard.extract.enabled:false}")
    boolean preventLocalAuthentication;

    @Bean(name = "dashboardUserService")
    public UserService dashboardUserService(Environment environment)
    {
        return new DashboardUserServiceImpl(environment);
    }

    @Bean
    public AuthenticationProvider ikasanAuthenticationProvider(Environment environment, SecurityService securityService
        , @Qualifier("userService") UserService userService, @Qualifier("dashboardUserService") UserService dashboardUserService){

        AuthenticationProviderFactory authenticationProviderFactory = new ModuleAuthenticationProviderFactoryImpl(userService
            ,dashboardUserService,securityService, environment);
        AuthenticationService authenticationService = new AuthenticationServiceImpl(authenticationProviderFactory, securityService);
        return new CustomAuthenticationProvider(authenticationService);
    }

    @Bean
    public PasswordEncoder passwordEncoder()
    {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    @Bean
    @DependsOn("entityManagerFactory")
    public SecurityDao securityDao(){
        HibernateSecurityDaoImpl securityDao = new HibernateSecurityDaoImpl();
        return securityDao;
    }

    @Bean
    @DependsOn("entityManagerFactory")
    public UserDao userDao(){
        HibernateUserDaoImpl userDao = new HibernateUserDaoImpl();
        return userDao;
    }

    @Bean
    @DependsOn("entityManagerFactory")
    public AuthorityDao authorityDao(){
        HibernateAuthorityDaoImpl hibernateAuthorityDao = new HibernateAuthorityDaoImpl();
        return hibernateAuthorityDao;
    }

    @Bean
    public SecurityService securityService(SecurityDao securityDao)
    {
        return new SecurityServiceImpl(securityDao);
    }

    @Bean(name = "userService")
    public UserService userService(UserDao userDao, SecurityService securityService, PasswordEncoder passwordEncoder)
    {
        return new UserServiceImpl(userDao, securityService, passwordEncoder, this.preventLocalAuthentication);
    }

    @Bean(name = "entityManagerFactory") // todo work out why we need a been named entity manager factory in the context
    public LocalContainerEntityManagerFactoryBean entityManagerFactory(@Qualifier("ikasan.ds")DataSource dataSource
        , JpaVendorAdapter jpaVendorAdapter, @Qualifier("platformJpaProperties") Properties platformJpaProperties) {
        LocalContainerEntityManagerFactoryBean localContainerEntityManagerFactoryBean
            = new LocalContainerEntityManagerFactoryBean();
        localContainerEntityManagerFactoryBean.setDataSource(dataSource);
        localContainerEntityManagerFactoryBean.setJpaVendorAdapter(jpaVendorAdapter);
        localContainerEntityManagerFactoryBean.setJpaProperties(platformJpaProperties);
        localContainerEntityManagerFactoryBean.setPersistenceUnitName("security");
        localContainerEntityManagerFactoryBean.setPersistenceXmlLocation("classpath:security-persistence.xml");
        localContainerEntityManagerFactoryBean.setEntityManagerFactoryInterface(jakarta.persistence.EntityManagerFactory.class);

        return localContainerEntityManagerFactoryBean;
    }

    @Bean
    public JpaVendorAdapter jpaVendorAdapter() {
        HibernateJpaVendorAdapter hibernateJpaVendorAdapter
            = new HibernateJpaVendorAdapter();

        return hibernateJpaVendorAdapter;
    }

    @Bean
    Properties platformJpaProperties() {
        Properties platformJpaProperties = new Properties();
        platformJpaProperties.put("hibernate.show_sql", false);
        platformJpaProperties.put("hibernate.hbm2ddl.auto", "none");
        platformJpaProperties.put("hibernate.transaction.jta.platform",
            "org.hibernate.engine.transaction.jta.platform.internal.JBossStandAloneJtaPlatform");

        return platformJpaProperties;
    }

}

