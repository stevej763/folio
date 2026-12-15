package app.folio.email;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import app.folio.calendar.TradingCalendar;
import app.folio.security.AuthProperties;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

class EmailMetricsTest {

    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();

    @Test
    void countsScheduledSendsByKindAndOutcome() {
        DailySummaryService daily = mock(DailySummaryService.class);
        MailConfiguration mail = mock(MailConfiguration.class);
        JavaMailSender sender = mock(JavaMailSender.class);
        when(daily.summary(any())).thenReturn(Optional.of(EmailPreviews.daily()), Optional.empty());
        when(sender.createMimeMessage()).thenReturn(new JavaMailSenderImpl().createMimeMessage());
        when(mail.sender()).thenReturn(Optional.of(sender));
        when(mail.from()).thenReturn("folio@example.test");
        EmailSettingsService settings = mock(EmailSettingsService.class);
        when(settings.get()).thenReturn(mock(EmailSettings.class));
        EmailService email = new EmailService(settings, daily, mock(PeriodSummaryService.class), mail,
                mock(AuthProperties.class), mock(TradingCalendar.class), registry, mock(WhatHappenedService.class));

        for (int i = 0; i < 2; i++) {
            email.attempt(EmailKind.DAILY, LocalDate.of(2026, 12, 15), "me@example.test", Instant.now());
        }

        assertThat(sends("sent")).isEqualTo(1);
        assertThat(sends("failed")).isEqualTo(1);
    }

    private double sends(String outcome) {
        return registry.get("folio.email.sends").tags("kind", "daily", "outcome", outcome).counter().count();
    }
}
