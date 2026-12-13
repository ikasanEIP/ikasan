package org.ikasan.error.reporting;

import org.ikasan.error.reporting.dao.ErrorManagementDao;
import org.ikasan.error.reporting.dao.HibernateErrorManagementDao;
import org.ikasan.error.reporting.dao.HibernateErrorReportingServiceDao;
import org.ikasan.error.reporting.service.ErrorReportingManagementServiceImpl;
import org.ikasan.error.reporting.service.ErrorReportingServiceFactoryDefaultImpl;
import org.ikasan.spec.error.reporting.ErrorReportingManagementService;
import org.ikasan.spec.error.reporting.ErrorReportingService;
import org.ikasan.spec.error.reporting.ErrorReportingServiceDao;
import org.ikasan.spec.error.reporting.ErrorReportingServiceFactory;
import org.ikasan.spec.housekeeping.HousekeepService;
import org.ikasan.spec.serialiser.SerialiserFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.ImportResource;
import org.springframework.context.annotation.Scope;
import org.springframework.orm.jpa.JpaVendorAdapter;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;

import javax.sql.DataSource;
import java.util.Properties;

@Configuration
@ImportResource("classpath:error-reporting-transaction.xml")
public class ErrorReportingAutoConfiguration
{
    @Value("${errorReportingHousekeepingJob-deleteOnceHarvested:false}")
    private boolean deleteOnceHarvested;

    /** whether the payload of the event in error is stored with the error */
    @Value("${ikasan.error-reporting.payload.persist:true}")
    private boolean persistPayload;

    /** largest payload stored with an error; zero or less means no limit. Default 5 MiB */
    @Value("${ikasan.error-reporting.payload.max-size:5242880}")
    private int maxPayloadSize;

    @Bean
    @Scope(value = ConfigurableBeanFactory.SCOPE_PROTOTYPE)
    public ErrorReportingService errorReportingService(ErrorReportingServiceFactory errorReportingServiceFactory) {
        return errorReportingServiceFactory.getErrorReportingService();
    }

    @Bean
    public ErrorReportingServiceFactory errorReportingServiceFactory(SerialiserFactory serialiserFactory
        , ErrorReportingServiceDao errorReportingServiceDao) {
        ErrorReportingServiceFactoryDefaultImpl errorReportingServiceFactory
            = new ErrorReportingServiceFactoryDefaultImpl(serialiserFactory, errorReportingServiceDao);
        errorReportingServiceFactory.setPersistPayload(this.persistPayload);
        errorReportingServiceFactory.setMaxPayloadSize(this.maxPayloadSize);
        return errorReportingServiceFactory;
    }

    @Bean(name = "errorReportingManagementService")
    public ErrorReportingManagementService errorReportingManagementService(ErrorReportingServiceDao errorReportingServiceDao
        , @Qualifier("errorManagementDao") ErrorManagementDao errorManagementDao) {
        return new ErrorReportingManagementServiceImpl(errorManagementDao, errorReportingServiceDao);
    }

    @Bean
    public ErrorReportingServiceDao errorReportingServiceDao() {
        return new HibernateErrorReportingServiceDao();
    }

    @Bean(name = "errorManagementDao")
    public ErrorManagementDao errorManagementDao() {
        return new HibernateErrorManagementDao(this.deleteOnceHarvested);
    }

    @Bean
    public LocalContainerEntityManagerFactoryBean errorReportingEntityManager(@Qualifier("ikasan.ds")DataSource dataSource
        , JpaVendorAdapter jpaVendorAdapter, @Qualifier("platformJpaProperties")Properties platformJpaProperties) {
        LocalContainerEntityManagerFactoryBean localContainerEntityManagerFactoryBean
            = new LocalContainerEntityManagerFactoryBean();
        localContainerEntityManagerFactoryBean.setDataSource(dataSource);
        localContainerEntityManagerFactoryBean.setJpaVendorAdapter(jpaVendorAdapter);
        localContainerEntityManagerFactoryBean.setJpaProperties(platformJpaProperties);
        localContainerEntityManagerFactoryBean.setPersistenceUnitName("error-reporting");
        localContainerEntityManagerFactoryBean.setPersistenceXmlLocation("classpath:error-reporting-persistence.xml");
        localContainerEntityManagerFactoryBean.setEntityManagerFactoryInterface(jakarta.persistence.EntityManagerFactory.class);

        return localContainerEntityManagerFactoryBean;
    }
}
