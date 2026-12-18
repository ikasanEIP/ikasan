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
package org.ikasan.web.console.ui;

import org.ikasan.builder.BuilderFactory;
import org.ikasan.builder.IkasanApplication;
import org.ikasan.builder.IkasanApplicationFactory;
import org.ikasan.builder.ModuleBuilder;
import org.ikasan.error.reporting.model.ErrorOccurrenceImpl;
import org.ikasan.exclusion.model.ExclusionEventImpl;
import org.ikasan.hospital.dao.HospitalDao;
import org.ikasan.hospital.model.ExclusionEventActionImpl;
import org.ikasan.spec.error.reporting.ErrorReportingService;
import org.ikasan.spec.error.reporting.ErrorOccurrence;
import org.ikasan.spec.error.reporting.ErrorReportingServiceDao;
import org.ikasan.spec.exclusion.ExclusionEventDao;
import org.ikasan.spec.component.filter.Filter;
import org.ikasan.spec.component.routing.SingleRecipientRouter;
import org.ikasan.spec.component.transformation.Converter;
import org.ikasan.spec.configuration.ConfiguredResource;
import org.ikasan.spec.flow.Flow;
import org.ikasan.spec.module.ModuleService;
import org.ikasan.spec.resubmission.ResubmissionEventFactory;
import org.ikasan.spec.resubmission.ResubmissionService;
import org.ikasan.spec.module.Module;
import org.ikasan.spec.flow.FlowEvent;
import org.ikasan.spec.wiretap.WiretapService;
import org.ikasan.spec.systemevent.SystemEventService;
import org.ikasan.flow.event.FlowEventFactory;
import org.ikasan.spec.security.service.SecurityService;
import org.ikasan.spec.security.service.UserService;
import org.ikasan.spec.security.model.IkasanPrincipal;
import org.ikasan.spec.security.model.Policy;
import org.ikasan.spec.security.model.Role;
import org.ikasan.spec.security.model.User;
import org.ikasan.builder.IkasanApplicationSpringBoot;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.ImportResource;
import org.springframework.test.util.TestSocketUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * A module the browser tests log in to: two flows, an in-memory database and a user for each console role.
 * It is started once for all test classes and stopped when the JVM ends.
 */
public final class ConsoleTestModule
{
    public static final String MODULE_NAME = "ui-test-module";

    public static final String CONTEXT_PATH = "/ui-test";

    public static final String FLOW_NAME = "Scheduled Flow";

    /** A flow with one component of each common kind and a router, to show the order of a flow's components. */
    public static final String ORDER_FLOW_NAME = "Order Flow";

    /**
     * A running flow that accepts resubmitted events. Its resubmission service records what it receives instead of
     * sending it through the flow, so that tests can see that an event was resubmitted.
     */
    public static final String RESUBMISSION_FLOW_NAME = "Resubmission Flow";

    private static final List<Object> RESUBMITTED_EVENTS = new CopyOnWriteArrayList<>();

    /** Seeded by the Ikasan database set-up, with the {@code ALL} authority. */
    public static final TestUser ADMIN = new TestUser("admin", "admin", null);

    public static final TestUser OPERATOR = new TestUser("operator", "operator-pw", "WriteBlueConsole");

    public static final TestUser VIEWER = new TestUser("viewer", "viewer-pw", "ReadBlueConsole");

    /**
     * Can log in but has no console authority. Ikasan refuses a login with no authority at all, so this user has
     * an authority the console does not use.
     */
    public static final TestUser OUTSIDER = new TestUser("outsider", "outsider-pw", "UiTestUnrelatedAuthority");

    private static ConsoleTestModule instance;

    private final IkasanApplication ikasanApplication;

    private final String baseUrl;

    public record TestUser(String username, String password, String authority) { }

    /** The default Ikasan Spring Boot application plus the H2 datasource, as a module's own application class adds it. */
    @Configuration
    @Import(IkasanApplicationSpringBoot.class)
    @ImportResource("classpath:h2-datasource-conf.xml")
    public static class Application { }

    private ConsoleTestModule()
    {
        int port = TestSocketUtils.findAvailableTcpPort();
        ikasanApplication = IkasanApplicationFactory.getIkasanApplication(Application.class, new String[] { "--server.port=" + port });
        ikasanApplication.run(module(ikasanApplication.getBuilderFactory()));
        baseUrl = "http://127.0.0.1:" + port + CONTEXT_PATH + "/";
        createUsers();
        moduleService().startFlow(MODULE_NAME, RESUBMISSION_FLOW_NAME, "ui-tests");
    }

    public static synchronized ConsoleTestModule get()
    {
        if (instance == null)
        {
            instance = new ConsoleTestModule();
            Runtime.getRuntime().addShutdownHook(new Thread(instance.ikasanApplication::close));
        }
        return instance;
    }

    /** The module's URL, ending with "/". */
    public String baseUrl()
    {
        return baseUrl;
    }

    public String url(String path)
    {
        return baseUrl + path.replaceFirst("^/+", "");
    }

    /**
     * Stores a wiretap event for the test flow, as a wiretap trigger would. Tests share the module, so each test
     * should use its own event ids and payloads.
     */
    @SuppressWarnings("unchecked")
    public void tapEvent(String componentName, String eventId, String payload)
    {
        WiretapService<FlowEvent, ?, Long> wiretapService = ikasanApplication.getBean(WiretapService.class);
        PlatformTransactionManager transactionManager =
            ikasanApplication.getBean("transactionManager", PlatformTransactionManager.class);
        FlowEvent<String, String> event = new FlowEventFactory().newEvent(eventId, payload);
        new TransactionTemplate(transactionManager).executeWithoutResult(status ->
            wiretapService.tapEvent(event, componentName, MODULE_NAME, FLOW_NAME, 60L));
    }

    /** Records a system event, as the module does when a user changes something. */
    public void logSystemEvent(String subject, String action, String actor)
    {
        SystemEventService<?> systemEventService = ikasanApplication.getBean(SystemEventService.class);
        PlatformTransactionManager transactionManager =
            ikasanApplication.getBean("transactionManager", PlatformTransactionManager.class);
        new TransactionTemplate(transactionManager).executeWithoutResult(status ->
            systemEventService.logSystemEvent(MODULE_NAME, subject, action, actor));
    }

    /** An error to store with {@link #reportError(TestError)}. Leave a field null for the error not to have it. */
    public record TestError(String flowName, String componentName, String message, String eventAsString, String action,
                        boolean harvested)
    {
        /** An error with a message and an event, whose action stopped the flow; not harvested. */
        public static TestError of(String componentName, String message, String eventAsString)
        {
            return new TestError(FLOW_NAME, componentName, message, eventAsString, "Stop", false);
        }

        public TestError withAction(String newAction)
        {
            return new TestError(flowName, componentName, message, eventAsString, newAction, harvested);
        }

        public TestError asHarvested()
        {
            return new TestError(flowName, componentName, message, eventAsString, action, true);
        }

        public TestError inFlow(String newFlowName)
        {
            return new TestError(newFlowName, componentName, message, eventAsString, action, harvested);
        }
    }

    /**
     * Stores an error, as the flow's recovery manager does when a component fails, with an
     * {@code IllegalStateException} carrying the message. Tests share the module, so each test should use its own
     * component name and search by it.
     *
     * @return the error's uri
     */
    @SuppressWarnings("unchecked")
    public String reportError(TestError error)
    {
        ErrorReportingServiceDao<ErrorOccurrence, String> dao =
            ikasanApplication.getBean("errorReportingServiceDao", ErrorReportingServiceDao.class);
        IllegalStateException exception = new IllegalStateException(error.message());
        java.io.StringWriter stackTrace = new java.io.StringWriter();
        exception.printStackTrace(new java.io.PrintWriter(stackTrace));
        ErrorOccurrenceImpl occurrence = new ErrorOccurrenceImpl(MODULE_NAME, error.flowName(), error.componentName(),
            stackTrace.toString(), error.message(), exception.getClass().getName(),
            ErrorReportingService.DEFAULT_TIME_TO_LIVE,
            error.eventAsString() == null ? null : error.eventAsString().getBytes(StandardCharsets.UTF_8),
            error.eventAsString());
        occurrence.setAction(error.action());
        occurrence.setEventLifeIdentifier(error.componentName() + "-event");
        if (error.harvested())
        {
            occurrence.setHarvested(true);
            occurrence.setHarvestedDateTime(System.currentTimeMillis());
        }
        inTransaction(() -> dao.save(occurrence));
        return occurrence.getUri();
    }

    /** Stores the exclusion of an error's event in the test flow, with the event id as its payload. */
    public void exclude(String errorUri, String eventId, boolean harvested)
    {
        exclude(FLOW_NAME, errorUri, eventId, eventId, harvested);
    }

    /**
     * Stores the exclusion of an error's event, as the flow does when the error's action is to exclude it. The payload
     * is serialised with the flow's serialiser, as the flow stores it, so that it can be resubmitted.
     */
    public void exclude(String flowName, String errorUri, String eventId, String payload, boolean harvested)
    {
        exclude(flowName, errorUri, eventId, payload, harvested, 0L);
    }

    /**
     * As {@link #exclude(String, String, String, String, boolean)}, excluded at the given time (milliseconds since the
     * epoch), or now when it is 0.
     */
    @SuppressWarnings("unchecked")
    public void exclude(String flowName, String errorUri, String eventId, String payload, boolean harvested, long timestamp)
    {
        ExclusionEventDao<String, ExclusionEventImpl> dao =
            ikasanApplication.getBean("exclusionServiceExclusionEventDao", ExclusionEventDao.class);
        Flow flow = (Flow) moduleService().getModule(MODULE_NAME).getFlow(flowName);
        byte[] event = (byte[]) flow.getSerialiserFactory().getDefaultSerialiser().serialise(payload);
        ExclusionEventImpl exclusion = new ExclusionEventImpl(MODULE_NAME, flowName, eventId, event, errorUri);
        if (timestamp != 0L)
        {
            exclusion.setTimestamp(timestamp);
        }
        if (harvested)
        {
            exclusion.setHarvested(true);
            exclusion.setHarvestedDateTime(System.currentTimeMillis());
        }
        inTransaction(() -> dao.save(exclusion));
    }

    /** The events resubmitted to {@link #RESUBMISSION_FLOW_NAME} so far. */
    public List<Object> resubmittedEvents()
    {
        return List.copyOf(RESUBMITTED_EVENTS);
    }

    /**
     * Stores what a user did with an exclusion, as resubmitting or ignoring it does.
     *
     * @param action {@code re-submitted} or {@code ignored}, as the hospital stores them
     */
    public void actionExclusion(String errorUri, String actionedBy, String action)
    {
        HospitalDao dao = ikasanApplication.getBean("hospitalDao", HospitalDao.class);
        inTransaction(() -> dao.saveOrUpdate(new ExclusionEventActionImpl(errorUri, actionedBy, action,
            new byte[0], MODULE_NAME, FLOW_NAME)));
    }

    private ModuleService moduleService()
    {
        ModuleService moduleService = ikasanApplication.getBean(ModuleService.class);
        return moduleService;
    }

    private void inTransaction(Runnable work)
    {
        PlatformTransactionManager transactionManager =
            ikasanApplication.getBean("transactionManager", PlatformTransactionManager.class);
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> work.run());
    }

    private static Module module(BuilderFactory builderFactory)
    {
        ModuleBuilder moduleBuilder = builderFactory.getModuleBuilder(MODULE_NAME).withDescription("Console browser tests");
        Flow flow = moduleBuilder.getFlowBuilder(FLOW_NAME)
            .withDescription("Runs once a year")
            .consumer("Scheduled Consumer", builderFactory.getComponentBuilder().scheduledConsumer()
                .setCronExpression("0 0 0 1 1 ?")
                .setConfiguredResourceId("uiTestScheduledConsumer")
                .setScheduledJobGroupName("uiTestGroup")
                .setScheduledJobName("uiTestJob")
                .build())
            .producer("Dev Null Producer", builderFactory.getComponentBuilder().devNullProducer().build())
            .build();
        Flow orderFlow = moduleBuilder.getFlowBuilder(ORDER_FLOW_NAME)
            .withDescription("Routes orders by size")
            .consumer("Order Consumer", builderFactory.getComponentBuilder().scheduledConsumer()
                .setCronExpression("0 0 0 1 1 ?")
                .setConfiguredResourceId("uiTestOrderConsumer")
                .setScheduledJobGroupName("uiTestGroup")
                .setScheduledJobName("uiTestOrderJob")
                .build())
            .filter("Order Filter", (Filter<Object>) message -> message)
            .converter("Order Converter", new OrderConverter())
            .singleRecipientRouter("Order Router", (SingleRecipientRouter<Object>) message -> "large")
                .when("large", builderFactory.getRouteBuilder()
                    .producer("Large Order Producer", builderFactory.getComponentBuilder().devNullProducer().build()))
                .otherwise(builderFactory.getRouteBuilder()
                    .producer("Small Order Producer", builderFactory.getComponentBuilder().devNullProducer().build()));
        Flow resubmissionFlow = moduleBuilder.getFlowBuilder(RESUBMISSION_FLOW_NAME)
            .withDescription("Takes resubmitted events")
            .withResubmissionService(new RecordingResubmissionService())
            .consumer("Resubmission Consumer", builderFactory.getComponentBuilder().scheduledConsumer()
                .setCronExpression("0 0 0 1 1 ?")
                .setConfiguredResourceId("uiTestResubmissionConsumer")
                .setScheduledJobGroupName("uiTestGroup")
                .setScheduledJobName("uiTestResubmissionJob")
                .build())
            .producer("Resubmission Producer", builderFactory.getComponentBuilder().devNullProducer().build())
            .build();
        return moduleBuilder.addFlow(flow).addFlow(orderFlow).addFlow(resubmissionFlow).build();
    }

    /** Records each resubmitted event, for {@link #resubmittedEvents()}. */
    public static class RecordingResubmissionService implements ResubmissionService<Object>
    {
        @Override
        public void onResubmission(Object event)
        {
            RESUBMITTED_EVENTS.add(event);
        }

        @Override
        public void setResubmissionEventFactory(ResubmissionEventFactory resubmissionEventFactory)
        {
            // events are recorded, not sent through the flow
        }
    }

    /** A converter with its own configuration, so that its page shows a component configuration. */
    public static class OrderConverter implements Converter<Object, Object>, ConfiguredResource<OrderConverterConfiguration>
    {
        private String configuredResourceId = "uiTestOrderConverter";

        private OrderConverterConfiguration configuration = new OrderConverterConfiguration();

        @Override
        public Object convert(Object payload)
        {
            return payload;
        }

        @Override
        public String getConfiguredResourceId()
        {
            return configuredResourceId;
        }

        @Override
        public void setConfiguredResourceId(String configuredResourceId)
        {
            this.configuredResourceId = configuredResourceId;
        }

        @Override
        public OrderConverterConfiguration getConfiguration()
        {
            return configuration;
        }

        @Override
        public void setConfiguration(OrderConverterConfiguration configuration)
        {
            this.configuration = configuration;
        }
    }

    public static class OrderConverterConfiguration
    {
        private String currency = "GBP";

        private Integer largeOrderThreshold = 1000;

        public String getCurrency()
        {
            return currency;
        }

        public void setCurrency(String currency)
        {
            this.currency = currency;
        }

        public Integer getLargeOrderThreshold()
        {
            return largeOrderThreshold;
        }

        public void setLargeOrderThreshold(Integer largeOrderThreshold)
        {
            this.largeOrderThreshold = largeOrderThreshold;
        }
    }

    /**
     * Creates the test users, each with its own role so that an authority given to one user is not given to the
     * others. The security services are not transactional on their own, so this runs in a transaction.
     */
    private void createUsers()
    {
        UserService userService = ikasanApplication.getBean("userService", UserService.class);
        SecurityService securityService = ikasanApplication.getBean(SecurityService.class);
        PlatformTransactionManager transactionManager =
            ikasanApplication.getBean("transactionManager", PlatformTransactionManager.class);

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            for (TestUser testUser : new TestUser[] { OPERATOR, VIEWER, OUTSIDER })
            {
                User user = userService.createUser(testUser.username(), testUser.password(),
                    testUser.username() + "@example.com", true);
                userService.createUser(user);
                if (testUser.authority() == null)
                {
                    continue;
                }
                Policy policy = securityService.findPolicyByName(testUser.authority());
                if (policy == null)
                {
                    policy = securityService.createNewPolicy(testUser.authority(), testUser.authority());
                }
                Role role = securityService.createNewRole("ui-test-" + testUser.username(), "Console browser tests");
                role.addPolicy(policy);
                securityService.saveRole(role);
                IkasanPrincipal principal = securityService.findPrincipalByName(testUser.username());
                principal.addRole(role);
                securityService.savePrincipal(principal);
            }
        });
    }
}
