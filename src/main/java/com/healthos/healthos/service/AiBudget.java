package com.healthos.healthos.service;

import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Map;

/**
 * Caps paid AI calls per day. Device keys are free to create, so the per-person limit is only for fairness.
 * The limit per internet address stops one script from using up everyone's calls. It needs the name of the header in which
 * the host puts the visitor's address (healthos.client-address-header): behind a proxy every visitor looks the same without
 * it, and a header the host does not overwrite can be faked. The total limit is what protects the bill. Counts live in memory and restart with the server.
 */
@Component
public class AiBudget {

    private final CurrentUserService currentUserService;
    private final int perUser;
    private final int perAddress;
    private final int total;
    private final String addressHeader;
    private final Map<Object, Integer> used = new HashMap<>();
    private int usedInTotal;
    private LocalDate day;

    public AiBudget(CurrentUserService currentUserService,
                    @Value("${healthos.ai-calls-per-user-per-day}") int perUser,
                    @Value("${healthos.ai-calls-per-address-per-day}") int perAddress,
                    @Value("${healthos.ai-calls-per-day}") int total,
                    @Value("${healthos.client-address-header}") String addressHeader,
                    @Value("${healthos.require-device-key}") boolean shared) {
        this.currentUserService = currentUserService;
        this.perUser = perUser;
        this.perAddress = perAddress;
        this.total = total;
        this.addressHeader = addressHeader;
        if (shared && addressHeader.isBlank()) {
            LoggerFactory.getLogger(AiBudget.class).warn("CLIENT_ADDRESS_HEADER is not set, so one script can use up everyone's AI calls for the day. See the README.");
        }
    }

    /** @return false when today's calls are used up; the caller then answers without AI */
    public boolean spend() {
        return spend(currentUserService.id(), address(), LocalDate.now(ZoneOffset.UTC));
    }

    private String address() {
        return addressHeader == null || addressHeader.isBlank()
                || !(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes request)
                ? null : network(request.getRequest().getHeader(addressHeader));
    }

    /** One home or phone has a whole IPv6 /64 to pick addresses from, so that counts as one. */
    static String network(String address) {
        if (address == null || address.isBlank()) {
            return null;
        }
        String clean = address.trim();
        if (clean.indexOf(':') < 0 || !clean.matches("[0-9a-fA-F:.]{2,45}")) {
            return clean.substring(0, Math.min(45, clean.length()));
        }
        try {
            byte[] bytes = InetAddress.getByName(clean).getAddress(); // only digits and colons: no name lookup
            return bytes.length == 16 ? HexFormat.of().formatHex(bytes, 0, 8) : clean;
        } catch (UnknownHostException ex) {
            return clean;
        }
    }

    synchronized boolean spend(Long userId, String address, LocalDate today) {
        if (!today.equals(day)) {
            day = today;
            usedInTotal = 0;
            used.clear();
        }
        if (usedInTotal >= total || used.getOrDefault(userId, 0) >= perUser
                || address != null && used.getOrDefault(address, 0) >= perAddress) {
            return false;
        }
        usedInTotal++;
        used.merge(userId, 1, Integer::sum);
        if (address != null) {
            used.merge(address, 1, Integer::sum);
        }
        return true;
    }
}
