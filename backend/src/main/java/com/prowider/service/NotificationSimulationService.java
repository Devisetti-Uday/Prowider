package com.prowider.service;

import com.prowider.dto.NotificationConfigDto;
import com.prowider.entity.LeadEntity;
import com.prowider.entity.ProviderEntity;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

@Service
@Slf4j
public class NotificationSimulationService {

    private final AtomicBoolean failNextLead = new AtomicBoolean(false);
    private final AtomicInteger failureRatePercent = new AtomicInteger(0);

    public NotificationConfigDto getConfig() {
        return new NotificationConfigDto(failNextLead.get(), failureRatePercent.get());
    }

    public NotificationConfigDto updateConfig(NotificationConfigDto config) {
        failNextLead.set(config.failNextLead());
        int rate = Math.max(0, Math.min(100, config.failureRatePercent()));
        failureRatePercent.set(rate);
        return new NotificationConfigDto(failNextLead.get(), failureRatePercent.get());
    }

    /**
     * Consumes the one-shot "fail next lead" toggle atomically so all 3 provider
     * notifications for that lead simulate an SMTP outage, ready to be retried.
     */
    public boolean consumeFailNextLeadFlag() {
        return failNextLead.getAndSet(false);
    }

    public record SendResult(boolean success, String errorMessage) {}

    public SendResult sendLeadEmail(LeadEntity lead, ProviderEntity provider, boolean forceFail) {
        if (forceFail) {
            String err = "Simulated SMTP outage (fail-next-lead toggle active) for " + provider.getEmail();
            log.warn("Email failed for lead={} provider={}: {}", lead.getId(), provider.getName(), err);
            return new SendResult(false, err);
        }

        int rate = failureRatePercent.get();
        if (rate > 0 && ThreadLocalRandom.current().nextInt(100) < rate) {
            String err = "Simulated transient SMTP timeout (" + rate + "% failure rate) for " + provider.getEmail();
            log.warn("Email failed for lead={} provider={}: {}", lead.getId(), provider.getName(), err);
            return new SendResult(false, err);
        }

        log.info("Simulated email SENT to {} ({}) for Lead #{} [{} - {}]",
                provider.getName(), provider.getEmail(), lead.getId(), lead.getService().getCode(), lead.getCustomerName());
        return new SendResult(true, null);
    }
}
