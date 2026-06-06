package com.api.eligibility.config;

import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;

/**
 * AOP aspect that records execution time for the eligibility service layer.
 *
 * <p>Logs a single INFO line per eligibility check with wall-clock duration.
 * This feeds into Prometheus via Micrometer (enabled via spring-boot-actuator)
 * without any explicit metric registration.
 *
 * <p>Extend this class to add custom Micrometer counters / histograms if
 * you need finer-grained metrics per journey, per rule phase, etc.
 */
@Slf4j
@Aspect
@Component
public class EligibilityTimingAspect {

    @Around("execution(* com.api.eligibility.service.EligibilityService.checkEligibility(..))")
    public Object timeEligibilityCheck(ProceedingJoinPoint pjp) throws Throwable {
        long start = System.currentTimeMillis();
        Object[] args = pjp.getArgs();
        String journey    = args.length > 0 ? String.valueOf(args[0]) : "unknown";
        String customerId = args.length > 1 ? String.valueOf(args[1]) : "unknown";

        try {
            Object result = pjp.proceed();
            long elapsed = System.currentTimeMillis() - start;
            log.info("Eligibility check completed: journey={} customerId={} durationMs={}",
                    journey, customerId, elapsed);
            return result;
        } catch (Throwable t) {
            long elapsed = System.currentTimeMillis() - start;
            log.warn("Eligibility check failed: journey={} customerId={} durationMs={} error={}",
                    journey, customerId, elapsed, t.getMessage());
            throw t;
        }
    }
}
