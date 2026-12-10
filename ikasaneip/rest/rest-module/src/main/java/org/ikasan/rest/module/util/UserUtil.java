package org.ikasan.rest.module.util;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;

public class UserUtil
{
    public static String getUser()
    {
        String user = "unknown";
        SecurityContext context = SecurityContextHolder.getContext();
        if (context != null && context.getAuthentication() != null
            && context.getAuthentication().getPrincipal() != null)
        {
            user = context.getAuthentication().getPrincipal().toString();
        }
        return user;
    }

    /**
     * The user to record for a change requested through REST.
     * <p>
     * A request made with the console's login session records the logged-in user, and the name in the request is
     * ignored, so a console user cannot record a change under someone else's name. Any other request, such as the
     * Dashboard's HTTP Basic call through a service account, records the user it names, or the logged-in account
     * when it names none.
     *
     * @param request the REST request
     * @param requestedUserName the user named in the request, may be {@code null}
     * @return the user to record
     */
    public static String getUser(HttpServletRequest request, String requestedUserName)
    {
        if (requestedUserName == null || requestedUserName.isBlank() || isSessionLogin(request))
        {
            return getUser();
        }
        return requestedUserName;
    }

    /**
     * Whether the request is authenticated by a login session: the console's form login keeps its security context
     * in the HTTP session, while HTTP Basic authenticates each request and keeps nothing there.
     */
    static boolean isSessionLogin(HttpServletRequest request)
    {
        HttpSession session = request.getSession(false);
        return session != null
            && session.getAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY) != null;
    }
}
