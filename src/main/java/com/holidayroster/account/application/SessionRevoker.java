package com.holidayroster.account.application;

import org.springframework.security.core.session.SessionInformation;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Component;

@Component
public class SessionRevoker {
    private final SessionRegistry sessions;

    public SessionRevoker(SessionRegistry sessions) {
        this.sessions = sessions;
    }

    public void revoke(String username) {
        for (Object principal : sessions.getAllPrincipals()) {
            if (principal instanceof UserDetails details
                    && username.equalsIgnoreCase(details.getUsername())) {
                for (SessionInformation session : sessions.getAllSessions(principal, false)) {
                    session.expireNow();
                }
            }
        }
    }
}
