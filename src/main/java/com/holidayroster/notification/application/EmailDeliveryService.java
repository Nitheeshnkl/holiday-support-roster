package com.holidayroster.notification.application;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.env.Environment;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

@Component
public class EmailDeliveryService {
    private final ObjectProvider<JavaMailSender> mailSenders;
    private final Environment environment;

    public EmailDeliveryService(ObjectProvider<JavaMailSender> mailSenders, Environment environment) {
        this.mailSenders = mailSenders;
        this.environment = environment;
    }

    public void send(String recipient, String subject, String body) {
        JavaMailSender sender = mailSenders.getIfAvailable();
        if (sender == null) throw new EmailDeliveryUnavailableException();
        String from = environment.getProperty("app.mail.from");
        if (from == null || from.isBlank()) throw new EmailDeliveryUnavailableException();
        String provider = environment.getProperty("app.mail.provider", "smtp").trim().toLowerCase();
        if (!provider.equals("mailtrap") && !provider.equals("smtp")) {
            throw new EmailDeliveryUnavailableException();
        }
        String host = environment.getProperty("spring.mail.host");
        if (host == null || host.isBlank()) throw new EmailDeliveryUnavailableException();
        String fromName = environment.getProperty("app.mail.from-name");
        String senderAddress = (fromName == null || fromName.isBlank())
                ? from : fromName.trim() + " <" + from + ">";
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(senderAddress);
        message.setTo(recipient);
        message.setSubject(subject);
        message.setText(body);
        sender.send(message);
    }

    public String actionUrl(String route, String token) {
        String baseUrl = environment.getProperty("app.public-base-url");
        if (baseUrl == null || baseUrl.isBlank()) throw new EmailDeliveryUnavailableException();
        return baseUrl.replaceAll("/+$", "") + route + "?token="
                + java.net.URLEncoder.encode(token, java.nio.charset.StandardCharsets.UTF_8);
    }

    public long invitationExpirySeconds() {
        String raw = environment.getProperty("app.invitation.expiry-seconds", "86400");
        try {
            long seconds = Long.parseLong(raw);
            if (seconds < 300 || seconds > 30 * 24 * 3600L) return 86400L;
            return seconds;
        } catch (NumberFormatException exception) {
            return 86400L;
        }
    }

    public static final class EmailDeliveryUnavailableException extends RuntimeException {
        public EmailDeliveryUnavailableException() {
            super("Email delivery is not configured.");
        }
    }
}
